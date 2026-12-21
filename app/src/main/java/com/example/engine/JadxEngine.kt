package com.example.engine

import jadx.api.JadxArgs
import jadx.api.JadxDecompiler
import java.io.File

data class JadxClassResult(
  val fullName: String,
  val javaCode: String,
  val success: Boolean,
  val errorMessage: String? = null,
)

/**
 * On-device JADX Java decompiler engine for turning DEX/APK bytecode into
 * readable Java source code on demand.
 */
object JadxEngine {

  /**
   * Decompiles a single class (matching [targetClassName] like "com.example.MainActivity")
   * from [apkOrDexFile] and caches the resulting .java file into [javaOutputDir].
   */
  fun decompileSingleClass(
    apkOrDexFile: File,
    targetClassName: String,
    javaOutputDir: File,
  ): JadxClassResult {
    if (!apkOrDexFile.exists()) {
      return JadxClassResult(targetClassName, "// Source binary not found: ${apkOrDexFile.name}", false, "Source binary missing")
    }
    val relativeJava = targetClassName.replace('.', '/') + ".java"
    val cachedFile = File(javaOutputDir, relativeJava)
    if (cachedFile.exists() && cachedFile.length() > 0L) {
      return JadxClassResult(targetClassName, cachedFile.readText(), true)
    }

    return try {
      val args = JadxArgs().apply {
        setInputFile(apkOrDexFile)
        threadsCount = 2
        isShowInconsistentCode = true
        isDeobfuscationOn = false
        isSkipResources = true
      }
      JadxDecompiler(args).use { jadx ->
        jadx.load()
        val match = jadx.classes.firstOrNull { cls ->
          cls.fullName == targetClassName ||
            cls.rawName == targetClassName ||
            cls.fullName.endsWith(".$targetClassName")
        }
        if (match == null) {
          JadxClassResult(
            fullName = targetClassName,
            javaCode = "// Class '$targetClassName' was not found in ${apkOrDexFile.name}.\n// Switch to Smali view to inspect raw Dalvik instructions.",
            success = false,
            errorMessage = "Class not found in DEX index",
          )
        } else {
          val code = match.code
          cachedFile.parentFile?.mkdirs()
          cachedFile.writeText(code)
          JadxClassResult(match.fullName, code, true)
        }
      }
    } catch (t: Throwable) {
      JadxClassResult(
        fullName = targetClassName,
        javaCode = "// JADX decompilation error on device: ${t.message}\n// Tip: Use Smali view or ask AI Copilot to translate the Smali class.",
        success = false,
        errorMessage = t.message ?: "JADX decompilation failed",
      )
    }
  }

  /**
   * Batch decompiles up to [maxClasses] non-framework classes from [apkOrDexFile] into [javaOutputDir]
   * so large APKs stay within mobile memory bounds.
   */
  fun decompileProjectClasses(
    apkOrDexFile: File,
    javaOutputDir: File,
    maxClasses: Int = 80,
    preferredPackage: String = "",
  ): Pair<Int, List<String>> {
    if (!apkOrDexFile.exists()) return 0 to listOf("Missing APK/DEX input for JADX")
    javaOutputDir.mkdirs()
    val warnings = mutableListOf<String>()
    var count = 0
    try {
      val args = JadxArgs().apply {
        setInputFile(apkOrDexFile)
        threadsCount = 2
        isShowInconsistentCode = true
        isSkipResources = true
      }
      JadxDecompiler(args).use { jadx ->
        jadx.load()
        val nonFramework = jadx.classes.filter { cls ->
          val pkg = cls.fullName.substringBeforeLast('.', "")
          !pkg.startsWith("androidx.") &&
            !pkg.startsWith("android.support.") &&
            !pkg.startsWith("kotlin.") &&
            !pkg.startsWith("kotlinx.")
        }.ifEmpty { jadx.classes }

        val pkgPrefix = preferredPackage.trim().takeIf { it.isNotBlank() && it != "unknown" }
        val appClasses = if (pkgPrefix != null) {
          val matching = nonFramework.filter { it.fullName.startsWith(pkgPrefix) }
          val others = nonFramework.filterNot { cls ->
            cls.fullName.startsWith(pkgPrefix) ||
              cls.fullName.startsWith("com.google.") ||
              cls.fullName.startsWith("com.facebook.") ||
              cls.fullName.startsWith("io.grpc.")
          }
          (matching + others).ifEmpty { nonFramework }
        } else {
          nonFramework
        }

        for (cls in appClasses.take(maxClasses)) {
          try {
            val rel = cls.fullName.replace('.', '/') + ".java"
            val out = File(javaOutputDir, rel)
            out.parentFile?.mkdirs()
            out.writeText(cls.code)
            count++
          } catch (e: Throwable) {
            warnings += "${cls.fullName}: ${e.message}"
          }
        }
        if (appClasses.size > maxClasses) {
          warnings += "Decompiled first $maxClasses of ${appClasses.size} classes upfront; remaining classes decompile lazily on open."
        }
      }
    } catch (t: Throwable) {
      warnings += "JADX pass notice: ${t.message}"
    }
    return count to warnings
  }
}
