package com.example.engine

import com.android.tools.smali.baksmali.Baksmali
import com.android.tools.smali.baksmali.BaksmaliOptions
import com.android.tools.smali.dexlib2.DexFileFactory
import com.android.tools.smali.dexlib2.Opcodes
import com.android.tools.smali.smali.Smali
import com.android.tools.smali.smali.SmaliOptions
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.PrintStream

data class SmaliErrorItem(
  val filePath: String,
  val lineNumber: Int,
  val message: String,
)

data class SmaliAssembleResult(
  val success: Boolean,
  val outputDex: File,
  val rawLog: String,
  val errors: List<SmaliErrorItem>,
)

object SmaliToolchain {

  fun disassembleDex(dexFile: File, outputSmaliDir: File, apiLevel: Int = 33): Int {
    outputSmaliDir.mkdirs()
    val loadedDex = DexFileFactory.loadDexFile(dexFile, Opcodes.forApi(apiLevel))
    val options = BaksmaliOptions().apply {
      this.apiLevel = apiLevel
      this.parameterRegisters = true
      this.localsDirective = true
      this.sequentialLabels = false
      this.debugInfo = true
      this.codeOffsets = false
      this.accessorComments = true
    }
    val jobs = Runtime.getRuntime().availableProcessors().coerceIn(1, 4)
    Baksmali.disassembleDexFile(loadedDex, outputSmaliDir, jobs, options)
    return loadedDex.classes.size
  }

  fun assembleSmaliDir(smaliDir: File, outputDexFile: File, apiLevel: Int = 33): SmaliAssembleResult {
    outputDexFile.parentFile?.mkdirs()
    val options = SmaliOptions().apply {
      this.outputDexFile = outputDexFile.absolutePath
      this.apiLevel = apiLevel
      this.jobs = Runtime.getRuntime().availableProcessors().coerceIn(1, 4)
      this.verboseErrors = true
      this.allowOdexOpcodes = false
    }

    val errBuffer = ByteArrayOutputStream()
    val prevErr = System.err
    val capturedErr = PrintStream(errBuffer, true, Charsets.UTF_8.name())
    val ok = try {
      System.setErr(capturedErr)
      Smali.assemble(options, listOf(smaliDir.absolutePath))
    } catch (t: Throwable) {
      capturedErr.println("Smali assembly exception: ${t.message}")
      false
    } finally {
      System.setErr(prevErr)
      capturedErr.flush()
    }

    val rawLog = errBuffer.toString(Charsets.UTF_8.name())
    val errors = parseSmaliErrors(rawLog, smaliDir)
    return SmaliAssembleResult(
      success = ok && outputDexFile.exists(),
      outputDex = outputDexFile,
      rawLog = rawLog,
      errors = if (!ok && errors.isEmpty() && rawLog.isNotBlank()) {
        listOf(SmaliErrorItem(smaliDir.name, 1, rawLog.lines().firstOrNull { it.isNotBlank() } ?: "Smali assembly failed"))
      } else {
        errors
      },
    )
  }

  private fun parseSmaliErrors(log: String, rootDir: File): List<SmaliErrorItem> {
    if (log.isBlank()) return emptyList()
    val pattern = Regex("""^(.+?\.smali)\[(\d+),(\d+)]\s*(.+)$""")
    val issues = mutableListOf<SmaliErrorItem>()
    for (line in log.lines()) {
      val match = pattern.find(line.trim())
      if (match != null) {
        val rawPath = match.groupValues[1]
        val lineNum = match.groupValues[2].toIntOrNull() ?: 1
        val msg = match.groupValues[4]
        val rel = rawPath.removePrefix(rootDir.absolutePath).trimStart('/')
        issues += SmaliErrorItem(filePath = rel, lineNumber = lineNum, message = msg)
      }
    }
    return issues
  }
}
