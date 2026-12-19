package com.mehar.jarvis.browser

import java.net.URI
import java.net.URLEncoder

/**
 * Pure-JVM URL sanitizer and HTTPS-only policy for the Browser Workspace.
 * Non-URL input becomes a Google HTTPS search; unsafe schemes, embedded credentials and
 * local-network hosts are rejected.
 */
object BrowserUrlPolicy {

    const val HOME_URL = "https://www.google.com"

    private val SCHEME_PREFIX = Regex("^[A-Za-z][A-Za-z0-9+.-]*:")
    private val HOST_LIKE = Regex("^[A-Za-z0-9.-]+(?::\\d{1,5})?(?:[/?#].*)?$")

    fun normalizeAndValidateUrl(rawInput: String): Result<String> {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return Result.success(HOME_URL)

        val lower = trimmed.lowercase()
        if (lower.startsWith("http://")) {
            return Result.failure(IllegalArgumentException("Only HTTPS URLs are allowed."))
        }
        if (lower.startsWith("https://")) {
            return validateHttpsUrl(trimmed)
        }
        if (SCHEME_PREFIX.containsMatchIn(trimmed)) {
            return Result.failure(IllegalArgumentException("Unsafe URL scheme blocked."))
        }

        return if (looksLikeHost(trimmed)) {
            validateHttpsUrl("https://$trimmed")
        } else {
            val encoded = URLEncoder.encode(trimmed, Charsets.UTF_8.name()).replace("+", "%20")
            Result.success("$HOME_URL/search?q=$encoded")
        }
    }

    fun isAllowedHttpsUrl(candidate: String?): Boolean {
        if (candidate.isNullOrBlank()) return false
        return validateHttpsUrl(candidate).isSuccess
    }

    private fun looksLikeHost(trimmed: String): Boolean {
        if (trimmed.any { it.isWhitespace() } || !HOST_LIKE.matches(trimmed)) return false
        val authority = trimmed.substringBefore('/').substringBefore('?').substringBefore('#')
        val host = authority.substringBefore(':')
        return host.length in 3..253 &&
            host.contains('.') &&
            !host.startsWith('.') &&
            !host.endsWith('.') &&
            !host.contains("..")
    }

    private fun validateHttpsUrl(candidate: String): Result<String> {
        if (candidate.any { it.isWhitespace() }) {
            return Result.failure(IllegalArgumentException("URL must not contain whitespace."))
        }
        val uri = runCatching { URI(candidate) }.getOrNull()
            ?: return Result.failure(IllegalArgumentException("URL is malformed."))
        if (!uri.scheme.equals("https", ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("Only HTTPS URLs are allowed."))
        }
        if (uri.userInfo != null) {
            return Result.failure(IllegalArgumentException("Credentials are not allowed inside URLs."))
        }
        val host = uri.host
        if (host.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("URL host is missing or invalid."))
        }
        if (uri.port !in -1..65535) {
            return Result.failure(IllegalArgumentException("URL port is invalid."))
        }
        val normalizedHost = host.lowercase().trimEnd('.')
        if (normalizedHost.contains(':')) {
            return Result.failure(IllegalArgumentException("IPv6 literal hosts are blocked in the browser."))
        }
        if (normalizedHost == "localhost" || normalizedHost.endsWith(".localhost") || isPrivateIpv4(normalizedHost)) {
            return Result.failure(IllegalArgumentException("Local network addresses are blocked in the browser."))
        }
        return Result.success(candidate)
    }

    private fun isPrivateIpv4(host: String): Boolean {
        val parts = host.split('.')
        if (parts.size != 4) return false
        val octets = parts.map { it.toIntOrNull() ?: return false }
        if (octets.any { it !in 0..255 }) return false
        val first = octets[0]
        val second = octets[1]
        return first == 10 ||
            first == 127 ||
            first == 0 ||
            (first == 169 && second == 254) ||
            (first == 172 && second in 16..31) ||
            (first == 192 && second == 168)
    }
}
