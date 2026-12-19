package com.mehar.jarvis.integrations

import com.mehar.jarvis.core.security.SecureKeyStore

/**
 * Google API key format validation. Keys are trimmed and validated before storage so malformed
 * values fail early with a clear message. The value itself is never logged or included in errors.
 */
object ApiKeyFormat {
    fun normalizeAndValidate(rawInput: String, label: String): Result<String> {
        val clean = rawInput.trim()
        if (clean.isEmpty()) {
            return Result.failure(IllegalArgumentException("$label is required."))
        }
        if (clean.length !in 20..200) {
            return Result.failure(IllegalArgumentException("$label format is invalid."))
        }
        if (clean.any { it.isWhitespace() }) {
            return Result.failure(IllegalArgumentException("$label must not contain spaces."))
        }
        if (!clean.startsWith("AIza")) {
            return Result.failure(IllegalArgumentException("$label must be a Google API key beginning with AIza."))
        }
        if (!clean.all { it.isLetterOrDigit() || it == '_' || it == '-' }) {
            return Result.failure(IllegalArgumentException("$label contains invalid characters."))
        }
        return Result.success(clean)
    }
}

/**
 * Encrypted store for integration credentials backed by [SecureKeyStore]. Never falls back to
 * plaintext preferences and never logs credential values.
 */
class IntegrationKeyStore(private val store: SecureKeyStore) {

    fun getGeminiApiKey(): String? = read(KEY_GEMINI_API_KEY)?.takeIf { it.isNotBlank() }

    fun hasGeminiApiKey(): Boolean = getGeminiApiKey() != null

    fun saveGeminiApiKey(rawInput: String): Result<Unit> =
        save(KEY_GEMINI_API_KEY, rawInput, "Gemini API key")

    fun clearGeminiApiKey(): Boolean = clear(KEY_GEMINI_API_KEY)

    fun getYouTubeApiKey(): String? = read(KEY_YOUTUBE_API_KEY)?.takeIf { it.isNotBlank() }

    fun hasYouTubeApiKey(): Boolean = getYouTubeApiKey() != null

    fun saveYouTubeApiKey(rawInput: String): Result<Unit> =
        save(KEY_YOUTUBE_API_KEY, rawInput, "YouTube API key")

    fun clearYouTubeApiKey(): Boolean = clear(KEY_YOUTUBE_API_KEY)

    private fun save(key: String, rawInput: String, label: String): Result<Unit> {
        val normalized = ApiKeyFormat.normalizeAndValidate(rawInput, label)
            .getOrElse { return Result.failure(it) }
        val written = runCatching { store.putString(key, normalized) }.getOrDefault(false)
        if (!written || read(key) != normalized) {
            return Result.failure(IllegalStateException("Secure storage unavailable. $label was not saved."))
        }
        return Result.success(Unit)
    }

    private fun clear(key: String): Boolean {
        runCatching { store.remove(key) }
        return read(key) == null
    }

    private fun read(key: String): String? = runCatching { store.getString(key) }.getOrNull()

    companion object {
        const val KEY_GEMINI_API_KEY = "integration_gemini_api_key_v1"
        const val KEY_YOUTUBE_API_KEY = "integration_youtube_api_key_v1"
    }
}
