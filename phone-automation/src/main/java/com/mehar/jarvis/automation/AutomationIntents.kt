package com.mehar.jarvis.automation

import java.net.URI
import java.net.URLEncoder

/**
 * Pure URI/URL builders and validation helpers. These never send, call or launch anything;
 * they only prepare safe targets for explicit user-facing intents.
 */
object AutomationIntents {

    const val MAX_PHONE_LENGTH = 24
    const val MAX_MESSAGE_LENGTH = 1_500
    const val MAX_QUERY_LENGTH = 200

    private val PHONE_REGEX = Regex("^\\+?[0-9*#]{3,24}$")
    private val VIDEO_ID_REGEX = Regex("^[A-Za-z0-9_-]{11}$")
    private val WHITESPACE = Regex("\\s+")

    fun normalizePhone(raw: String): Result<String> {
        val clean = raw.trim().replace(Regex("[\\s()\\-]"), "")
        if (clean.isEmpty()) return Result.failure(IllegalArgumentException("Phone number is required."))
        if (clean.length > MAX_PHONE_LENGTH || !PHONE_REGEX.matches(clean)) {
            return Result.failure(IllegalArgumentException("Phone number contains unsupported characters."))
        }
        return Result.success(clean)
    }

    fun dialUri(rawPhone: String): Result<String> =
        normalizePhone(rawPhone).map { phone -> "tel:$phone" }

    fun smsComposeUri(rawPhone: String, body: String): Result<String> =
        normalizePhone(rawPhone).mapCatching { phone ->
            val message = body.trim().replace(WHITESPACE, " ").take(MAX_MESSAGE_LENGTH)
            if (message.isEmpty()) "smsto:$phone"
            else "smsto:$phone?body=${encode(message)}"
        }

    fun whatsAppMessageUrl(rawPhone: String, message: String): Result<String> =
        normalizePhone(rawPhone).mapCatching { phone ->
            val digits = phone.removePrefix("+")
            val cleanMessage = message.trim().replace(WHITESPACE, " ").take(MAX_MESSAGE_LENGTH)
            if (cleanMessage.isEmpty()) "https://wa.me/$digits"
            else "https://wa.me/$digits?text=${encode(cleanMessage)}"
        }

    fun youtubeSearchUrl(rawQuery: String): Result<String> {
        val query = rawQuery.trim().replace(WHITESPACE, " ").take(MAX_QUERY_LENGTH)
        if (query.isEmpty()) return Result.failure(IllegalArgumentException("Search query is required."))
        return Result.success("https://www.youtube.com/results?search_query=${encode(query)}")
    }

    fun youtubeWatchUrl(videoId: String): Result<String> {
        val clean = videoId.trim()
        if (!VIDEO_ID_REGEX.matches(clean)) {
            return Result.failure(IllegalArgumentException("Invalid YouTube video id."))
        }
        return Result.success("https://www.youtube.com/watch?v=$clean")
    }

    /**
     * Validates an HTTPS URL using java.net.URI without network access. Rejects embedded
     * credentials, cleartext HTTP, and non-HTTPS schemes.
     */
    fun httpsUrl(raw: String): Result<String> {
        val candidate = raw.trim()
        if (candidate.isEmpty()) return Result.failure(IllegalArgumentException("URL is required."))
        return runCatching {
            val uri = URI(candidate)
            require(uri.scheme?.equals("https", ignoreCase = true) == true) {
                "Only HTTPS URLs are allowed."
            }
            require(!uri.host.isNullOrBlank()) { "URL host is required." }
            require(uri.userInfo.isNullOrBlank()) { "URL must not embed credentials." }
            uri.toASCIIString()
        }
    }

    private fun encode(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")
}
