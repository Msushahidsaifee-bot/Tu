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
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val userAgent = "WebForge-Android/1.0"

    suspend fun testConnection(
        operator: AiOperator,
        profile: AiProviderProfile
    ): Result<String> = complete(
        operator = operator,
        profile = profile,
        systemPrompt = "Reply with a single word: OK",
        messages = listOf(AiChatMessage("user", "ping")),
        maxOutputTokens = 32,
        forceJsonMime = false
    )

    suspend fun complete(
        operator: AiOperator,
        profile: AiProviderProfile,
        systemPrompt: String,
        messages: List<AiChatMessage>,
        maxOutputTokens: Int = 2048,
        forceJsonMime: Boolean = true
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val apiKey = profile.apiKey.trim()
            require(apiKey.isNotEmpty()) {
                "No valid API key for ${operator.displayName}. Open AI Settings to add your key."
            }
            val model = profile.model.trim().ifBlank { operator.defaultModel }
            val rawBaseUrl = profile.baseUrl.trim().ifBlank { operator.defaultBaseUrl }.trimEnd('/')
            val baseUrl = normalizeBaseUrl(operator, rawBaseUrl)

            when (operator.protocol) {
                "GEMINI" -> callGemini(baseUrl, model, apiKey, systemPrompt, messages, maxOutputTokens, forceJsonMime)
                "ANTHROPIC" -> callAnthropic(baseUrl, model, apiKey, systemPrompt, messages, maxOutputTokens)
                else -> callOpenAiCompatible(operator, baseUrl, model, apiKey, systemPrompt, messages, maxOutputTokens)
            }
        }
    }

    private fun normalizeBaseUrl(operator: AiOperator, raw: String): String {
        if (raw.endsWith("/chat/completions") || raw.endsWith("/messages")) return raw
        return when (operator) {
            AiOperator.OPENROUTER -> {
                if (raw.endsWith("/api/v1") || raw.endsWith("/v1")) raw else "$raw/api/v1"
            }
            AiOperator.GROQ -> {
                if (raw.endsWith("/openai/v1") || raw.endsWith("/v1")) raw else "$raw/openai/v1"
            }
            AiOperator.GEMINI, AiOperator.CUSTOM -> raw
            else -> {
                if (raw.endsWith("/v1")) raw else "$raw/v1"
            }
        }
    }

    private fun callGemini(
        baseUrl: String,
        model: String,
        apiKey: String,
        systemPrompt: String,
        messages: List<AiChatMessage>,
        maxOutputTokens: Int,
        forceJsonMime: Boolean
    ): String {
        val cleanModel = model.removePrefix("models/")
        val url = "$baseUrl/models/$cleanModel:generateContent"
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
                    put("maxOutputTokens", maxOutputTokens)
                    if (forceJsonMime) {
                        put("responseMimeType", "application/json")
                    }
                }
            )
        }

        val req = Request.Builder()
            .url(url)
            .addHeader("x-goog-api-key", apiKey)
            .addHeader("Content-Type", "application/json")
            .addHeader("Accept", "application/json")
            .addHeader("User-Agent", userAgent)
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
            if (text.isBlank()) throw IllegalStateException("Empty response from Gemini ($cleanModel)")
            return text
        }
    }

    private fun callAnthropic(
        baseUrl: String,
        model: String,
        apiKey: String,
        systemPrompt: String,
        messages: List<AiChatMessage>,
        maxOutputTokens: Int
    ): String {
        val url = if (baseUrl.endsWith("/messages")) baseUrl else "$baseUrl/messages"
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
            put("max_tokens", maxOutputTokens)
            put("temperature", 0.2)
            put("system", systemPrompt)
            put("messages", msgArr)
        }

        val req = Request.Builder()
            .url(url)
            .addHeader("x-api-key", apiKey)
            .addHeader("anthropic-version", "2023-06-01")
            .addHeader("Content-Type", "application/json")
            .addHeader("Accept", "application/json")
            .addHeader("User-Agent", userAgent)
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
        messages: List<AiChatMessage>,
        maxOutputTokens: Int
    ): String {
        val url = if (baseUrl.endsWith("/chat/completions")) baseUrl else "$baseUrl/chat/completions"
        val lowerModel = model.lowercase()
        val isReasoningModel = lowerModel.startsWith("o1") ||
            lowerModel.startsWith("o3") ||
            lowerModel.startsWith("o4") ||
            lowerModel.contains("reasoner") ||
            lowerModel.contains("deepseek-r1")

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
            put("stream", false)
            // Capping max_tokens prevents OpenRouter/AgentRouter from reserving 128K credits upfront!
            if (operator == AiOperator.OPENAI && (lowerModel.startsWith("o1") || lowerModel.startsWith("o3") || lowerModel.startsWith("o4"))) {
                put("max_completion_tokens", maxOutputTokens)
            } else {
                put("max_tokens", maxOutputTokens)
            }
            if (!isReasoningModel) {
                put("temperature", 0.2)
            }
        }

        val builder = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .addHeader("Accept", "application/json")
            .addHeader("User-Agent", userAgent)
            .post(payload.toString().toRequestBody(jsonMediaType))

        if (operator == AiOperator.OPENROUTER) {
            builder.addHeader("HTTP-Referer", "https://webforge.local")
            builder.addHeader("X-Title", "WebForge Studio")
        }

        client.newCall(builder.build()).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("${operator.displayName} HTTP ${resp.code}: ${extractErrorMessage(raw)}")
            }
            val parsedText = extractOpenAiChoiceText(raw)
            if (parsedText.isBlank()) {
                throw IllegalStateException("Empty response from ${operator.displayName} ($model)")
            }
            return parsedText
        }
    }

    private fun extractOpenAiChoiceText(raw: String): String {
        val trimmed = raw.trim()
        // Handle accidental SSE stream chunks if router ignores stream=false
        if (trimmed.startsWith("data:")) {
            val sb = StringBuilder()
            trimmed.lines().forEach { line ->
                val data = line.removePrefix("data:").trim()
                if (data.isNotEmpty() && data != "[DONE]") {
                    runCatching {
                        val chunk = JSONObject(data)
                        val delta = chunk.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("delta")
                        sb.append(delta?.optString("content").orEmpty())
                    }
                }
            }
            val result = stripThinkTags(sb.toString())
            if (result.isNotBlank()) return result
        }

        val root = JSONObject(trimmed)
        if (root.has("error")) {
            throw IllegalStateException(extractErrorMessage(trimmed))
        }
        val choice = root.optJSONArray("choices")?.optJSONObject(0) ?: return ""
        val message = choice.optJSONObject("message") ?: return choice.optString("text").orEmpty()

        val rawContent = message.opt("content")
        val contentText = when (rawContent) {
            is String -> rawContent
            is JSONArray -> buildString {
                for (i in 0 until rawContent.length()) {
                    val part = rawContent.opt(i)
                    when (part) {
                        is JSONObject -> append(part.optString("text", part.optString("content")))
                        is String -> append(part)
                    }
                }
            }
            else -> ""
        }

        val cleaned = stripThinkTags(contentText)
        if (cleaned.isNotBlank()) return cleaned

        // Fallback if model returned text in reasoning_content / reasoning
        val reasoning = message.optString("reasoning_content").ifBlank { message.optString("reasoning") }
        return stripThinkTags(reasoning)
    }

    private fun stripThinkTags(text: String): String {
        return text.replace(Regex("<think>[\\s\\S]*?</think>", RegexOption.IGNORE_CASE), "").trim()
    }

    private fun extractErrorMessage(raw: String): String {
        if (raw.isBlank()) return "Unknown server error"
        return runCatching {
            val obj = JSONObject(raw)
            val errObj = obj.optJSONObject("error")
            val meta = errObj?.optJSONObject("metadata")?.optString("raw")?.takeIf { it.isNotBlank() }
            val errMsg = errObj?.optString("message")?.takeIf { it.isNotBlank() }
                ?: obj.optString("message").takeIf { it.isNotBlank() }
                ?: obj.optString("detail").takeIf { it.isNotBlank() }
            listOfNotNull(errMsg, meta).joinToString(" — ").ifBlank { raw.take(240) }
        }.getOrElse { raw.take(240) }
    }
}
