package com.example.engine

import com.example.data.local.ApkProjectEntity
import com.example.data.local.DiagnosticIssueEntity
import com.example.data.local.PluginScriptEntity
import com.example.data.model.DiagnosticSeverity
import com.example.data.model.DiagnosticSource
import com.example.data.model.PluginDryRunMatch
import com.example.data.model.PluginRunResult
import com.example.data.model.ReaPluginScript
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Sandboxed REA plugin and script automation interpreter.
 * Executes declarative Beginner recipes and Pro DSL transform scripts safely on-device
 * without dynamic binary code loading.
 */
object PluginInterpreter {

  private val json = Json {
    ignoreUnknownKeys = true
    prettyPrint = true
  }

  fun parseScript(scriptJson: String): Result<ReaPluginScript> = try {
    Result.success(json.decodeFromString<ReaPluginScript>(scriptJson))
  } catch (t: Throwable) {
    Result.failure(t)
  }

  fun executePlugin(
    plugin: PluginScriptEntity,
    project: ApkProjectEntity,
    dryRun: Boolean,
  ): Pair<PluginRunResult, List<DiagnosticIssueEntity>> {
    val parsed = parseScript(plugin.scriptJson).getOrElse { err ->
      val result = PluginRunResult(
        pluginName = plugin.name,
        dryRun = dryRun,
        scannedFiles = 0,
        findingsCount = 1,
        modifiedFilesCount = 0,
        matches = emptyList(),
        summary = "Invalid script JSON: ${err.message}",
      )
      return result to listOf(
        DiagnosticIssueEntity(
          projectId = project.id,
          severity = DiagnosticSeverity.ERROR,
          source = DiagnosticSource.PLUGIN,
          title = "Plugin Script Syntax Error",
          message = "${plugin.name}: ${err.message}",
          filePath = plugin.name,
          lineNumber = 1,
        )
      )
    }

    val root = File(project.workspaceDir)
    val matches = mutableListOf<PluginDryRunMatch>()
    val diagnostics = mutableListOf<DiagnosticIssueEntity>()
    var scannedFiles = 0
    var modifiedFiles = 0

    for (step in parsed.steps) {
      val regex = try {
        Regex(step.pattern)
      } catch (t: Throwable) {
        diagnostics += DiagnosticIssueEntity(
          projectId = project.id,
          severity = DiagnosticSeverity.ERROR,
          source = DiagnosticSource.PLUGIN,
          title = "Invalid Regex in ${plugin.name}",
          message = t.message ?: "Regex error",
          filePath = plugin.name,
          lineNumber = 1,
        )
        continue
      }

      val targetFiles = collectScopeFiles(root, step.targetScope)
      for (file in targetFiles) {
        scannedFiles++
        val relPath = file.absolutePath.removePrefix(root.absolutePath).trimStart('/')
        val lines = file.readLines()
        var fileDirty = false
        val updatedLines = lines.toMutableList()

        lines.forEachIndexed { idx, line ->
          if (regex.containsMatchIn(line)) {
            val lineNum = idx + 1
            val proposed = if (step.actionType == "REPLACE_REGEX" || step.actionType == "INJECT_SMALI_LOG") {
              if (step.actionType == "INJECT_SMALI_LOG") {
                "$line\n    const-string v0, \"REA_TRACE\"\n    const-string v1, \"Entered method in $relPath\"\n    invoke-static {v0, v1}, Landroid/util/Log;->d(Ljava/lang/String;Ljava/lang/String;)I"
              } else {
                regex.replace(line, step.replacement)
              }
            } else {
              null
            }

            if (matches.size < 120) {
              matches += PluginDryRunMatch(
                filePath = relPath,
                lineNumber = lineNum,
                previewLine = line.trim().take(120),
                proposedLine = proposed?.trim()?.take(120),
              )
            }

            if (proposed != null && !dryRun) {
              updatedLines[idx] = proposed
              fileDirty = true
            } else if (!dryRun) {
              val sev = when (step.severity.uppercase()) {
                "ERROR" -> DiagnosticSeverity.ERROR
                "INFO" -> DiagnosticSeverity.INFO
                else -> DiagnosticSeverity.WARNING
              }
              diagnostics += DiagnosticIssueEntity(
                projectId = project.id,
                severity = sev,
                source = DiagnosticSource.PLUGIN,
                title = plugin.name,
                message = "${step.message.ifBlank { "Matched rule" }}: ${line.trim().take(90)}",
                filePath = relPath,
                lineNumber = lineNum,
              )
            }
          }
        }

        if (fileDirty && !dryRun) {
          file.writeText(updatedLines.joinToString("\n"))
          modifiedFiles++
        }
      }
    }

    val summary = buildString {
      append(if (dryRun) "[Dry Run] " else "")
      append("Scanned $scannedFiles file(s), ${matches.size} match(es)")
      if (modifiedFiles > 0) append(", patched $modifiedFiles file(s)")
    }
    return PluginRunResult(
      pluginName = plugin.name,
      dryRun = dryRun,
      scannedFiles = scannedFiles,
      findingsCount = matches.size,
      modifiedFilesCount = modifiedFiles,
      matches = matches,
      summary = summary,
    ) to diagnostics
  }

  private fun collectScopeFiles(workspaceRoot: File, scope: String): List<File> {
    val dirs = when (scope.uppercase()) {
      "MANIFEST" -> listOf(File(workspaceRoot, "decoded"))
      "SMALI" -> listOf(File(workspaceRoot, "smali"))
      "JAVA" -> listOf(File(workspaceRoot, "java"))
      else -> listOf(
        File(workspaceRoot, "decoded"),
        File(workspaceRoot, "java"),
        File(workspaceRoot, "smali"),
      )
    }
    return dirs.filter { it.exists() }
      .flatMap { dir ->
        dir.walkTopDown()
          .filter {
            it.isFile && it.length() < 512_000L && when (scope.uppercase()) {
              "MANIFEST" -> it.name == "AndroidManifest.xml"
              "SMALI" -> it.extension == "smali"
              "JAVA" -> it.extension == "java"
              else -> it.extension in setOf("smali", "java", "xml")
            }
          }
          .take(350)
          .toList()
      }
  }
}
