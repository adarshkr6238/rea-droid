package com.example.engine

import com.example.data.model.AiPatchProposal
import com.example.data.model.AiProvider
import com.example.data.model.AiProviderConfig
import com.example.data.model.CodeLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class AiCopilotService {

  private val client = OkHttpClient.Builder()
    .connectTimeout(25, TimeUnit.SECONDS)
    .readTimeout(90, TimeUnit.SECONDS)
    .writeTimeout(30, TimeUnit.SECONDS)
    .build()

  private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

  suspend fun testConnection(config: AiProviderConfig): Result<String> = withContext(Dispatchers.IO) {
    if (config.apiKey.isBlank()) {
      return@withContext Result.failure(IllegalArgumentException("API key is empty for ${config.provider.displayName}."))
    }
    val reply = sendPrompt(
      config = config,
      systemPrompt = "You are a connectivity check. Reply concisely with: OK",
      userPrompt = "Reply with OK and your model name.",
      targetLanguage = CodeLanguage.TEXT,
    )
    reply.map { "Connected to ${config.provider.displayName} (${config.model})" }
  }

  suspend fun sendPrompt(
    config: AiProviderConfig,
    systemPrompt: String,
    userPrompt: String,
    targetLanguage: CodeLanguage,
  ): Result<AiPatchProposal> = withContext(Dispatchers.IO) {
    if (config.apiKey.isBlank()) {
      return@withContext Result.failure(
        IllegalStateException("No API key saved for ${config.provider.displayName}. Configure your key in Settings.")
      )
    }

    return@withContext try {
      val rawResponse = when (config.provider) {
        AiProvider.OPENAI, AiProvider.NVIDIA_NIM -> callOpenAiCompatible(config, systemPrompt, userPrompt)
        AiProvider.ANTHROPIC -> callAnthropic(config, systemPrompt, userPrompt)
        AiProvider.GEMINI -> callGemini(config, systemPrompt, userPrompt)
      }
      val extractedCode = extractFirstCodeBlock(rawResponse)
      Result.success(
        AiPatchProposal(
          provider = config.provider,
          model = config.model,
          explanation = rawResponse.trim(),
          suggestedCode = extractedCode,
          targetLanguage = targetLanguage,
        )
      )
    } catch (t: Throwable) {
      Result.failure(t)
    }
  }

  private fun callOpenAiCompatible(
    config: AiProviderConfig,
    systemPrompt: String,
    userPrompt: String,
  ): String {
    val bodyJson = JSONObject().apply {
      put("model", config.model)
      put("temperature", 0.2)
      put(
        "messages",
        JSONArray().apply {
          put(JSONObject().apply {
            put("role", "system")
            put("content", systemPrompt)
          })
          put(JSONObject().apply {
            put("role", "user")
            put("content", userPrompt)
          })
        },
      )
    }
    val req = Request.Builder()
      .url(config.baseUrl.trimEnd('/'))
      .header("Authorization", "Bearer ${config.apiKey}")
      .header("Content-Type", "application/json")
      .post(bodyJson.toString().toRequestBody(jsonMediaType))
      .build()

    client.newCall(req).execute().use { resp ->
      val text = resp.body?.string().orEmpty()
      if (!resp.isSuccessful) {
        throw IllegalStateException("${config.provider.displayName} HTTP ${resp.code}: ${extractErrorMsg(text)}")
      }
      val json = JSONObject(text)
      return json.getJSONArray("choices")
        .getJSONObject(0)
        .getJSONObject("message")
        .getString("content")
    }
  }

  private fun callAnthropic(
    config: AiProviderConfig,
    systemPrompt: String,
    userPrompt: String,
  ): String {
    val bodyJson = JSONObject().apply {
      put("model", config.model)
      put("max_tokens", 8192)
      put("system", systemPrompt)
      put(
        "messages",
        JSONArray().apply {
          put(JSONObject().apply {
            put("role", "user")
            put("content", userPrompt)
          })
        },
      )
    }
    val req = Request.Builder()
      .url(config.baseUrl.trimEnd('/'))
      .header("x-api-key", config.apiKey)
      .header("anthropic-version", "2023-06-01")
      .header("Content-Type", "application/json")
      .post(bodyJson.toString().toRequestBody(jsonMediaType))
      .build()

    client.newCall(req).execute().use { resp ->
      val text = resp.body?.string().orEmpty()
      if (!resp.isSuccessful) {
        throw IllegalStateException("Anthropic HTTP ${resp.code}: ${extractErrorMsg(text)}")
      }
      val json = JSONObject(text)
      val contentArr = json.getJSONArray("content")
      return buildString {
        for (i in 0 until contentArr.length()) {
          val item = contentArr.getJSONObject(i)
          if (item.optString("type") == "text") {
            append(item.optString("text"))
          }
        }
      }
    }
  }

  private fun callGemini(
    config: AiProviderConfig,
    systemPrompt: String,
    userPrompt: String,
  ): String {
    val base = config.baseUrl.trimEnd('/')
    val url = "$base/models/${config.model}:generateContent"
    val bodyJson = JSONObject().apply {
      put(
        "systemInstruction",
        JSONObject().apply {
          put("parts", JSONArray().apply {
            put(JSONObject().put("text", systemPrompt))
          })
        },
      )
      put(
        "contents",
        JSONArray().apply {
          put(JSONObject().apply {
            put("role", "user")
            put("parts", JSONArray().apply {
              put(JSONObject().put("text", userPrompt))
            })
          })
        },
      )
      put(
        "generationConfig",
        JSONObject().apply {
          put("temperature", 0.2)
        },
      )
    }
    val req = Request.Builder()
      .url(url)
      .header("x-goog-api-key", config.apiKey)
      .header("Content-Type", "application/json")
      .post(bodyJson.toString().toRequestBody(jsonMediaType))
      .build()

    client.newCall(req).execute().use { resp ->
      val text = resp.body?.string().orEmpty()
      if (!resp.isSuccessful) {
        throw IllegalStateException("Gemini HTTP ${resp.code}: ${extractErrorMsg(text)}")
      }
      val json = JSONObject(text)
      val candidates = json.getJSONArray("candidates")
      val parts = candidates.getJSONObject(0)
        .getJSONObject("content")
        .getJSONArray("parts")
      return buildString {
        for (i in 0 until parts.length()) {
          append(parts.getJSONObject(i).optString("text"))
        }
      }
    }
  }

  private fun extractErrorMsg(raw: String): String {
    return try {
      val obj = JSONObject(raw)
      when {
        obj.has("error") && obj.get("error") is JSONObject -> obj.getJSONObject("error").optString("message", raw)
        obj.has("detail") -> obj.optString("detail", raw)
        else -> raw.take(280)
      }
    } catch (_: Exception) {
      raw.take(280)
    }
  }

  private fun extractFirstCodeBlock(markdown: String): String? {
    val regex = Regex("""```(?:smali|java|xml|kotlin)?\s*\n([\s\S]*?)```""")
    val match = regex.find(markdown) ?: return null
    val code = match.groupValues[1].trimEnd()
    return code.takeIf { it.isNotBlank() }
  }

  /**
   * Parses a provider-agnostic agent tool JSON command from a model response.
   * Supports fenced ```json blocks or raw JSON objects containing an "action" field.
   */
  fun extractAgentActionJson(rawText: String): JSONObject? {
    val fenced = Regex("""```(?:json)?\s*(\{[\s\S]*\})\s*```""").find(rawText)?.groupValues?.get(1)
    val candidates = buildList {
      if (fenced != null) add(fenced)
      val firstBrace = rawText.indexOf('{')
      val lastBrace = rawText.lastIndexOf('}')
      if (firstBrace in 0 until lastBrace) {
        add(rawText.substring(firstBrace, lastBrace + 1))
      }
    }
    for (candidate in candidates) {
      try {
        val obj = JSONObject(candidate)
        if (obj.has("action")) return obj
      } catch (_: Throwable) {
      }
    }
    return null
  }
}
