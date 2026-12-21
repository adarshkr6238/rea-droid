package com.example.data.model

import kotlinx.serialization.Serializable

enum class ProjectType {
  IMPORTED_APK,
  JAVA_APP,
  SAMPLE_APK,
}

enum class BuildStatus {
  IDLE,
  DECOMPILING,
  READY,
  COMPILING_JAVA,
  ASSEMBLING_SMALI,
  PACKAGING,
  SIGNING,
  ERROR,
}

enum class DiagnosticSeverity {
  ERROR,
  WARNING,
  INFO,
}

enum class DiagnosticSource {
  ECJ,
  D8,
  JADX,
  SMALI,
  MANIFEST,
  SIGNER,
  PLUGIN,
  AI,
}

enum class AiProvider(
  val displayName: String,
  val defaultModel: String,
  val defaultBaseUrl: String,
  val hintModels: List<String>,
) {
  OPENAI(
    displayName = "OpenAI",
    defaultModel = "gpt-6.2-sol",
    defaultBaseUrl = "https://api.openai.com/v1/chat/completions",
    hintModels = listOf(
      "gpt-6.3-astra",
      "gpt-6.2-sol",
      "gpt-6.1-terra",
      "gpt-6-luna",
      "gpt-4.1",
    ),
  ),
  ANTHROPIC(
    displayName = "Anthropic",
    defaultModel = "claude-sonnet-5-5",
    defaultBaseUrl = "https://api.anthropic.com/v1/messages",
    hintModels = listOf(
      "claude-opus-5-5",
      "claude-sonnet-5-5",
      "claude-haiku-5-5",
      "claude-fable-5-2",
      "claude-sonnet-4-20250514",
    ),
  ),
  GEMINI(
    displayName = "Google Gemini",
    defaultModel = "gemini-3.8-flash",
    defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta",
    hintModels = listOf(
      "gemini-4-carbon",
      "gemini-4-neon",
      "gemini-4-hydrogen",
      "gemini-3.8-flash",
      "gemini-3.5-flash-lite",
      "gemini-3.1-pro-preview",
      "gemini-2.5-pro",
      "gemini-2.5-flash",
    ),
  ),
  NVIDIA_NIM(
    displayName = "NVIDIA NIM",
    defaultModel = "deepseek-ai/deepseek-v4.1-flash",
    defaultBaseUrl = "https://integrate.api.nvidia.com/v1/chat/completions",
    hintModels = listOf(
      "deepseek-ai/deepseek-v4.1-flash",
      "deepseek-ai/deepseek-v4-flash",
      "nvidia/nemotron-3-ultra-550b-a55b",
      "nvidia/nemotron-3.5-super-vl-120b-a12b",
      "Qwen/Qwen3-Coder-480B-A35B-Instruct",
      "deepseek-ai/deepseek-r1",
    ),
  ),
}

data class AiProviderConfig(
  val provider: AiProvider,
  val apiKey: String = "",
  val model: String = provider.defaultModel,
  val baseUrl: String = provider.defaultBaseUrl,
  val isConfigured: Boolean = apiKey.isNotBlank(),
)

enum class PluginMode {
  BEGINNER_RECIPE,
  PRO_SCRIPT,
}

enum class PluginCategory {
  AUDIT,
  TRANSFORM,
  EXTRACTOR,
  BUILD_HOOK,
}

@Serializable
data class ReaPluginAction(
  val actionType: String, // "AUDIT_REGEX", "AUDIT_MANIFEST", "REPLACE_REGEX", "INJECT_SMALI_LOG", "EXTRACT_STRINGS"
  val targetScope: String, // "SMALI", "JAVA", "MANIFEST", "ALL"
  val pattern: String = "",
  val replacement: String = "",
  val severity: String = "WARNING",
  val message: String = "",
)

@Serializable
data class ReaPluginScript(
  val version: Int = 1,
  val description: String = "",
  val steps: List<ReaPluginAction> = emptyList(),
)

enum class LogLevel(val code: String, val priority: Int) {
  VERBOSE("V", 0),
  DEBUG("D", 1),
  INFO("I", 2),
  WARN("W", 3),
  ERROR("E", 4),
  FATAL("F", 5),
}

data class LogcatEntry(
  val id: Long,
  val timestamp: String,
  val pid: String,
  val tid: String,
  val level: LogLevel,
  val tag: String,
  val message: String,
)

enum class CodeLanguage {
  SMALI,
  JAVA,
  XML,
  TEXT,
}

data class WorkspaceFileItem(
  val relativePath: String,
  val name: String,
  val isDirectory: Boolean,
  val language: CodeLanguage,
  val sizeBytes: Long,
  val depth: Int,
)

data class SignatureVerificationResult(
  val isSigned: Boolean,
  val verified: Boolean,
  val schemes: List<String>,
  val signerSubject: String,
  val sha256Fingerprint: String,
  val details: String,
)

data class PipelineProgress(
  val stage: String,
  val progress: Float,
  val detail: String,
  val isActive: Boolean,
)

data class AiPatchProposal(
  val provider: AiProvider,
  val model: String,
  val explanation: String,
  val suggestedCode: String?,
  val targetLanguage: CodeLanguage,
)

data class AiAgentStep(
  val id: Long,
  val action: String,
  val target: String,
  val resultSummary: String,
  val isError: Boolean = false,
)

data class PluginDryRunMatch(
  val filePath: String,
  val lineNumber: Int,
  val previewLine: String,
  val proposedLine: String? = null,
)

data class PluginRunResult(
  val pluginName: String,
  val dryRun: Boolean,
  val scannedFiles: Int,
  val findingsCount: Int,
  val modifiedFilesCount: Int,
  val matches: List<PluginDryRunMatch>,
  val summary: String,
)
