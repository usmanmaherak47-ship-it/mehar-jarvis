package com.mehar.jarvis.ai.gemini

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.mehar.jarvis.core.RedactingLogger
import com.mehar.jarvis.core.network.NetworkClientFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Fail-closed endpoint validation. Only HTTPS base URLs are accepted and credentials may not
 * be embedded in the URL.
 */
object GeminiEndpointPolicy {
    private val MODEL_ID_REGEX = Regex("^[A-Za-z0-9._-]{1,80}$")

    fun resolveBaseUrl(customEndpoint: String): Result<String> {
        val candidate = customEndpoint.trim().ifEmpty { GeminiApiConfig.BASE_REST_URL }.trimEnd('/')
        val parsed = candidate.toHttpUrlOrNull()
            ?: return Result.failure(IllegalArgumentException("Gemini endpoint URL is invalid."))
        if (!parsed.isHttps) {
            return Result.failure(IllegalArgumentException("Only HTTPS Gemini endpoints are allowed."))
        }
        if (parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) {
            return Result.failure(IllegalArgumentException("Endpoint URL must not contain embedded credentials."))
        }
        return Result.success(candidate)
    }

    private fun normalizeModel(model: String): Result<String> {
        val clean = model.trim().removePrefix("models/").trim('/')
        if (!MODEL_ID_REGEX.matches(clean)) {
            return Result.failure(IllegalArgumentException("Gemini model identifier is invalid."))
        }
        return Result.success(clean)
    }

    /**
     * Official Gemini REST model-metadata endpoint used for a real connection test:
     * GET {base}/models/{model} with the key supplied only in x-goog-api-key.
     */
    fun modelMetadataUrl(customEndpoint: String = "", model: String = GeminiApiConfig.MODEL_TEXT_DEFAULT): Result<String> =
        resolveBaseUrl(customEndpoint).mapCatching { base ->
            val cleanModel = normalizeModel(model).getOrThrow()
            "${base.trimEnd('/')}/models/$cleanModel"
        }

    /**
     * Official Gemini REST text generation endpoint:
     * POST {base}/models/{model}:generateContent
     */
    fun generateContentUrl(
        customEndpoint: String = "",
        model: String = GeminiApiConfig.MODEL_TEXT_DEFAULT
    ): Result<String> =
        resolveBaseUrl(customEndpoint).mapCatching { base ->
            val cleanModel = normalizeModel(model).getOrThrow()
            "${base.trimEnd('/')}/models/$cleanModel:generateContent"
        }
}

/** Pure request/response helpers kept separate so they can be unit-tested without network. */
object GeminiPayloads {
    private val gson = Gson()
    const val MAX_PROMPT_CHARS = 16_000
    const val MAX_INSTRUCTION_CHARS = 12_000

    fun buildGenerateContentBody(prompt: String, systemInstruction: String): String {
        val root = JsonObject()
        if (systemInstruction.isNotBlank()) {
            val instruction = JsonObject()
            instruction.add("parts", singleTextPart(systemInstruction.take(MAX_INSTRUCTION_CHARS)))
            root.add("system_instruction", instruction)
        }
        val content = JsonObject()
        content.addProperty("role", "user")
        content.add("parts", singleTextPart(prompt.take(MAX_PROMPT_CHARS)))
        root.add("contents", gson.toJsonTree(listOf(content)))
        val generationConfig = JsonObject()
        generationConfig.addProperty("temperature", 0.7)
        generationConfig.addProperty("maxOutputTokens", 2048)
        root.add("generationConfig", generationConfig)
        return gson.toJson(root)
    }

    private fun singleTextPart(text: String): com.google.gson.JsonArray {
        val part = JsonObject()
        part.addProperty("text", text)
        val parts = com.google.gson.JsonArray()
        parts.add(part)
        return parts
    }

    /** Extracts concatenated non-thought candidate text, or null when the response has none. */
    fun extractReplyText(responseBody: String): String? {
        val root = runCatching { JsonParser.parseString(responseBody) }.getOrNull() ?: return null
        if (!root.isJsonObject) return null
        val candidates = root.asJsonObject.getAsJsonArray("candidates") ?: return null
        val first = candidates.firstOrNull()?.takeIf { it.isJsonObject }?.asJsonObject ?: return null
        val content = first.getAsJsonObject("content") ?: return null
        val parts = content.getAsJsonArray("parts") ?: return null
        val text = parts.mapNotNull { element ->
            if (!element.isJsonObject) return@mapNotNull null
            val part = element.asJsonObject
            val thought = part.get("thought")?.takeIf { it.isJsonPrimitive }?.asBoolean ?: false
            if (thought) return@mapNotNull null
            part.get("text")?.takeIf { it.isJsonPrimitive }?.asString
        }.joinToString("").trim()
        return text.takeIf { it.isNotEmpty() }
    }

    fun extractErrorMessage(body: String): String {
        if (body.isBlank()) return ""
        val message = runCatching {
            val root = JsonParser.parseString(body)
            if (!root.isJsonObject) return@runCatching ""
            val error = root.asJsonObject.get("error")
            if (error == null || !error.isJsonObject) return@runCatching ""
            val messageElement = error.asJsonObject.get("message")
            if (messageElement != null && messageElement.isJsonPrimitive) {
                messageElement.asString
            } else {
                ""
            }
        }.getOrDefault("")
        return RedactingLogger.redact(message.take(240))
    }

    fun extractFinishReason(responseBody: String): String? {
        val root = runCatching { JsonParser.parseString(responseBody) }.getOrNull() ?: return null
        if (!root.isJsonObject) return null
        val candidates = root.asJsonObject.getAsJsonArray("candidates") ?: return null
        val first = candidates.firstOrNull()?.takeIf { it.isJsonObject }?.asJsonObject ?: return null
        val reason = first.get("finishReason") ?: return null
        return if (reason.isJsonPrimitive) reason.asString else null
    }
}

/**
 * Real Gemini REST client built on the shared OkHttp client factory.
 *
 * The API key is always sent in the `x-goog-api-key` header (never in the URL) and is never
 * logged. Network failures and non-2xx responses are returned as failures; nothing is faked.
 */
class GeminiApiClient(
    private val client: OkHttpClient = NetworkClientFactory.build(),
    private val model: String = GeminiApiConfig.MODEL_TEXT_DEFAULT
) : AiBrainProvider {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    override suspend fun testConnection(apiKey: String, customEndpoint: String): Result<Long> =
        withContext(Dispatchers.IO) {
            val key = apiKey.trim()
            if (key.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("Gemini API key is required."))
            }
            val url = GeminiEndpointPolicy.modelMetadataUrl(customEndpoint, model)
                .getOrElse { return@withContext Result.failure(it) }
            val startedNanos = System.nanoTime()
            try {
                val request = Request.Builder()
                    .url(url)
                    .get()
                    .header("x-goog-api-key", key)
                    .header("Accept", "application/json")
                    .build()
                client.newCall(request).execute().use { response ->
                    val elapsedMillis = (System.nanoTime() - startedNanos) / 1_000_000L
                    if (response.isSuccessful) {
                        Result.success(elapsedMillis)
                    } else {
                        val detail = GeminiPayloads.extractErrorMessage(response.body?.string().orEmpty())
                        val suffix = if (detail.isBlank()) "" else ": $detail"
                        Result.failure(
                            IllegalStateException("Gemini connection failed (HTTP ${response.code})$suffix")
                        )
                    }
                }
            } catch (error: Exception) {
                val safe = RedactingLogger.redact(error.message ?: error.javaClass.simpleName)
                Result.failure(IllegalStateException("Gemini connection failed: $safe"))
            }
        }

    override suspend fun generateTextReply(
        apiKey: String,
        prompt: String,
        systemInstruction: String,
        customEndpoint: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val key = apiKey.trim()
        val cleanPrompt = prompt.trim()
        if (key.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("Gemini API key is not configured."))
        }
        if (cleanPrompt.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Prompt must not be empty."))
        }
        val url = GeminiEndpointPolicy.generateContentUrl(customEndpoint, model)
            .getOrElse { return@withContext Result.failure(it) }
        try {
            val body = GeminiPayloads.buildGenerateContentBody(cleanPrompt, systemInstruction)
                .toRequestBody(jsonMediaType)
            val request = Request.Builder()
                .url(url)
                .post(body)
                .header("x-goog-api-key", key)
                .header("Accept", "application/json")
                .build()
            client.newCall(request).execute().use { response ->
                val responseBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val detail = GeminiPayloads.extractErrorMessage(responseBody)
                    val suffix = if (detail.isBlank()) "" else ": $detail"
                    return@withContext Result.failure(
                        IllegalStateException("Gemini request failed (HTTP ${response.code})$suffix")
                    )
                }
                val reply = GeminiPayloads.extractReplyText(responseBody)
                if (reply != null) {
                    Result.success(reply)
                } else {
                    val reason = GeminiPayloads.extractFinishReason(responseBody)
                    val suffix = if (reason.isNullOrBlank()) "" else " (finishReason=$reason)"
                    Result.failure(
                        IllegalStateException("Gemini returned no text response$suffix.")
                    )
                }
            }
        } catch (error: Exception) {
            val safe = RedactingLogger.redact(error.message ?: error.javaClass.simpleName)
            Result.failure(IllegalStateException("Gemini request failed: $safe"))
        }
    }
}
