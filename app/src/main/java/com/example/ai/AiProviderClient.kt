package com.example.ai

import com.example.model.AiOperator
import com.example.model.AiProviderProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class AiChatMessage(
    val role: String, // "user" or "assistant"
    val content: String
)

class AiProviderClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun complete(
        operator: AiOperator,
        profile: AiProviderProfile,
        systemPrompt: String,
        messages: List<AiChatMessage>
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val apiKey = profile.apiKey.trim()
            require(apiKey.isNotEmpty()) {
                "API Key is missing for ${operator.displayName}. Tap the AI Operator badge to add your key."
            }
            val model = profile.model.trim().ifBlank { operator.defaultModel }
            val baseUrl = profile.baseUrl.trim().ifBlank { operator.defaultBaseUrl }.trimEnd('/')

            when (operator.protocol) {
                "GEMINI" -> callGemini(baseUrl, model, apiKey, systemPrompt, messages)
                "ANTHROPIC" -> callAnthropic(baseUrl, model, apiKey, systemPrompt, messages)
                else -> callOpenAiCompatible(operator, baseUrl, model, apiKey, systemPrompt, messages)
            }
        }
    }

    private fun callGemini(
        baseUrl: String,
        model: String,
        apiKey: String,
        systemPrompt: String,
        messages: List<AiChatMessage>
    ): String {
        val url = "$baseUrl/models/$model:generateContent"
        val contents = JSONArray()
        messages.forEach { msg ->
            contents.put(
                JSONObject().apply {
                    put("role", if (msg.role == "assistant") "model" else "user")
                    put("parts", JSONArray().put(JSONObject().put("text", msg.content)))
                }
            )
        }
        val payload = JSONObject().apply {
            put(
                "system_instruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
            )
            put("contents", contents)
            put(
                "generationConfig",
                JSONObject().apply {
                    put("temperature", 0.2)
                    put("responseMimeType", "application/json")
                }
            )
        }

        val req = Request.Builder()
            .url(url)
            .addHeader("x-goog-api-key", apiKey)
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Gemini HTTP ${resp.code}: ${extractErrorMessage(raw)}")
            }
            val root = JSONObject(raw)
            val text = root.optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?.optJSONObject(0)
                ?.optString("text")
                .orEmpty()
            if (text.isBlank()) throw IllegalStateException("Empty response from Gemini ($model)")
            return text
        }
    }

    private fun callAnthropic(
        baseUrl: String,
        model: String,
        apiKey: String,
        systemPrompt: String,
        messages: List<AiChatMessage>
    ): String {
        val url = "$baseUrl/messages"
        val msgArr = JSONArray()
        messages.forEach { msg ->
            msgArr.put(
                JSONObject().apply {
                    put("role", if (msg.role == "assistant") "assistant" else "user")
                    put("content", msg.content)
                }
            )
        }
        val payload = JSONObject().apply {
            put("model", model)
            put("max_tokens", 4096)
            put("temperature", 0.2)
            put("system", systemPrompt)
            put("messages", msgArr)
        }

        val req = Request.Builder()
            .url(url)
            .addHeader("x-api-key", apiKey)
            .addHeader("anthropic-version", "2023-06-01")
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Anthropic HTTP ${resp.code}: ${extractErrorMessage(raw)}")
            }
            val root = JSONObject(raw)
            val contentArr = root.optJSONArray("content")
            val text = buildString {
                if (contentArr != null) {
                    for (i in 0 until contentArr.length()) {
                        val block = contentArr.optJSONObject(i)
                        if (block?.optString("type") == "text") {
                            append(block.optString("text"))
                        }
                    }
                }
            }
            if (text.isBlank()) throw IllegalStateException("Empty response from Anthropic ($model)")
            return text
        }
    }

    private fun callOpenAiCompatible(
        operator: AiOperator,
        baseUrl: String,
        model: String,
        apiKey: String,
        systemPrompt: String,
        messages: List<AiChatMessage>
    ): String {
        val url = if (baseUrl.endsWith("/chat/completions")) baseUrl else "$baseUrl/chat/completions"
        val msgArr = JSONArray().apply {
            put(JSONObject().apply {
                put("role", "system")
                put("content", systemPrompt)
            })
            messages.forEach { msg ->
                put(JSONObject().apply {
                    put("role", if (msg.role == "assistant") "assistant" else "user")
                    put("content", msg.content)
                })
            }
        }
        val payload = JSONObject().apply {
            put("model", model)
            put("messages", msgArr)
            put("temperature", 0.2)
        }

        val builder = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(jsonMediaType))

        if (operator == AiOperator.OPENROUTER) {
            builder.addHeader("HTTP-Referer", "https://webforge.local")
            builder.addHeader("X-Title", "WebForge IDE")
        }

        client.newCall(builder.build()).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("${operator.displayName} HTTP ${resp.code}: ${extractErrorMessage(raw)}")
            }
            val root = JSONObject(raw)
            val text = root.optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content")
                .orEmpty()
            if (text.isBlank()) throw IllegalStateException("Empty response from ${operator.displayName} ($model)")
            return text
        }
    }

    private fun extractErrorMessage(raw: String): String {
        if (raw.isBlank()) return "Unknown error"
        return runCatching {
            val obj = JSONObject(raw)
            obj.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
                ?: obj.optString("message").takeIf { it.isNotBlank() }
                ?: raw.take(220)
        }.getOrElse { raw.take(220) }
    }
}
