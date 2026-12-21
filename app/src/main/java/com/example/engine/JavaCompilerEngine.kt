package com.example.engine

import com.android.tools.r8.CompilationMode
import com.android.tools.r8.D8
import com.android.tools.r8.D8Command
import com.android.tools.r8.OutputMode
import org.eclipse.jdt.internal.compiler.batch.Main
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.PrintWriter

data class JavaCompilerError(
  val tool: String, // "ECJ" or "D8"
  val filePath: String,
  val lineNumber: Int,
  val message: String,
  val isWarning: Boolean = false,
)

data class JavaCompileResult(
  val success: Boolean,
  val outputDexFile: File?,
  val compiledClassCount: Int,
  val diagnostics: List<JavaCompilerError>,
  val rawLog: String,
)

/**
 * Embedded JDK-compatible Java compilation pipeline:
 * 1. Compiles .java sources to JVM .class bytecode using Eclipse Compiler for Java (ECJ)
 *    against an on-device ART-reflected Android/Java stub classpath JAR.
 * 2. Compiles .class bytecode into Android classes.dex using Google's D8 compiler.
 */
object JavaCompilerEngine {

  fun compileJavaToDex(
    javaSourceDir: File,
    classesOutputDir: File,
    dexOutputDir: File,
    stubJarFile: File,
    minSdk: Int = 24,
  ): JavaCompileResult {
    val javaFiles = javaSourceDir.walkTopDown()
      .filter { it.isFile && it.extension == "java" }
      .toList()

    if (javaFiles.isEmpty()) {
      return JavaCompileResult(
        success = true,
        outputDexFile = null,
        compiledClassCount = 0,
        diagnostics = emptyList(),
        rawLog = "No .java source files to compile.",
      )
    }

    StubJarBuilder.ensureStubJar(stubJarFile)
    classesOutputDir.deleteRecursively()
    classesOutputDir.mkdirs()
    dexOutputDir.mkdirs()

    val outBuf = ByteArrayOutputStream()
    val errBuf = ByteArrayOutputStream()
    val outWriter = PrintWriter(outBuf, true)
    val errWriter = PrintWriter(errBuf, true)

    val args = mutableListOf(
      "-1.8",
      "-nowarn",
      "-encoding", "UTF-8",
      "-bootclasspath", stubJarFile.absolutePath,
      "-classpath", stubJarFile.absolutePath,
      "-sourcepath", javaSourceDir.absolutePath,
      "-d", classesOutputDir.absolutePath,
    )
    javaFiles.forEach { args += it.absolutePath }

    val ecjOk = try {
      Main.compile(args.toTypedArray(), outWriter, errWriter, null)
    } catch (t: Throwable) {
      errWriter.println("ECJ compiler exception: ${t.message}")
      false
    } finally {
      outWriter.flush()
      errWriter.flush()
    }

    val ecjLog = buildString {
      val o = outBuf.toString(Charsets.UTF_8.name())
      val e = errBuf.toString(Charsets.UTF_8.name())
      if (o.isNotBlank()) appendLine(o)
      if (e.isNotBlank()) appendLine(e)
    }
    val ecjDiagnostics = parseEcjErrors(ecjLog, javaSourceDir)

    val classFiles = classesOutputDir.walkTopDown()
      .filter { it.isFile && it.extension == "class" }
      .toList()

    if (!ecjOk || classFiles.isEmpty()) {
      val fallbackErrors = if (ecjDiagnostics.isEmpty()) {
        listOf(JavaCompilerError("ECJ", javaFiles.first().name, 1, ecjLog.ifBlank { "ECJ compilation failed" }))
      } else {
        ecjDiagnostics
      }
      return JavaCompileResult(
        success = false,
        outputDexFile = null,
        compiledClassCount = 0,
        diagnostics = fallbackErrors,
        rawLog = ecjLog,
      )
    }

    // Step 2: Run Google D8 to compile .class -> classes.dex
    return try {
      val d8Command = D8Command.builder()
        .addProgramFiles(classFiles.map { it.toPath() })
        .addLibraryFiles(stubJarFile.toPath())
        .setMinApiLevel(minSdk.coerceAtLeast(24))
        .setMode(CompilationMode.RELEASE)
        .setOutput(dexOutputDir.toPath(), OutputMode.DexIndexed)
        .build()

      D8.run(d8Command)
      val producedDex = File(dexOutputDir, "classes.dex")
      JavaCompileResult(
        success = producedDex.exists(),
        outputDexFile = producedDex.takeIf { it.exists() },
        compiledClassCount = classFiles.size,
        diagnostics = ecjDiagnostics,
        rawLog = ecjLog + "\nD8 dexed ${classFiles.size} classes into ${producedDex.name}",
      )
    } catch (t: Throwable) {
      JavaCompileResult(
        success = false,
        outputDexFile = null,
        compiledClassCount = classFiles.size,
        diagnostics = ecjDiagnostics + JavaCompilerError(
          tool = "D8",
          filePath = "classes.dex",
          lineNumber = 1,
          message = t.message ?: "D8 dex compilation failed",
        ),
        rawLog = ecjLog + "\nD8 Error: ${t.message}",
      )
    }
  }

  private fun parseEcjErrors(log: String, sourceRoot: File): List<JavaCompilerError> {
    if (log.isBlank()) return emptyList()
    val result = mutableListOf<JavaCompilerError>()
    val lines = log.lines()
    val headerRegex = Regex("""^\d+\.\s+(ERROR|WARNING)\s+in\s+(.+?\.java)\s+\(at line (\d+)\)$""")
    var i = 0
    while (i < lines.size) {
      val m = headerRegex.find(lines[i].trim())
      if (m != null) {
        val isWarning = m.groupValues[1] == "WARNING"
        val rawPath = m.groupValues[2]
        val lineNum = m.groupValues[3].toIntOrNull() ?: 1
        // Collect message lines following caret marker
        var msg = ""
        var j = i + 1
        while (j < lines.size && j <= i + 6) {
          val candidate = lines[j].trim()
          if (candidate.startsWith("----------") || headerRegex.matches(candidate)) break
          if (candidate.isNotEmpty() && !candidate.startsWith("^") && !candidate.contains(";")) {
            msg = candidate
          } else if (j == i + 3 && candidate.isNotEmpty()) {
            msg = candidate
          }
          j++
        }
        val rel = rawPath.removePrefix(sourceRoot.absolutePath).trimStart('/')
        result += JavaCompilerError(
          tool = "ECJ",
          filePath = rel,
          lineNumber = lineNum,
          message = msg.ifBlank { "Java syntax or type error at line $lineNum" },
          isWarning = isWarning,
        )
      }
      i++
    }
    return result
  }
}
