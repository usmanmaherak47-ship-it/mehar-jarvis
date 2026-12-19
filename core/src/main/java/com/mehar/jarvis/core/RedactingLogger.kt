package com.mehar.jarvis.core

import android.util.Log

/**
 * Central logger that scrubs API keys, bearer tokens, query-string secrets,
 * PIN/OTP values and common credential assignments before anything is written.
 *
 * Policy: never log raw request bodies, message text, passwords, PINs, OTPs or keys.
 */
object RedactingLogger {

    private val URL_PARAM_REGEX = Regex(
        "(?i)([?&](?:key|api[_-]?key|apikey|token|access_token|refresh_token|auth|authorization|password|passwd|pwd|pin|otp|secret|client_secret)=)([^&#\\s]+)"
    )
    private val HEADER_REGEX = Regex(
        "(?i)((?:x-goog-api-key|authorization|proxy-authorization|x-api-key)\\s*[:=]\\s*)(?:Bearer\\s+)?([^\\s,;]+)"
    )
    private val BEARER_REGEX = Regex("(?i)(Bearer\\s+)([A-Za-z0-9._~+/=-]{6,})")
    private val GOOGLE_KEY_REGEX = Regex("\\bAIza[0-9A-Za-z_\\-]{20,}\\b")
    private val API_STYLE_KEY_REGEX = Regex("\\b(?:sk|rk|pk)-[A-Za-z0-9_\\-]{16,}\\b")
    private val SUPABASE_KEY_REGEX = Regex("\\bsb_(?:publishable|secret)_[A-Za-z0-9_\\-]{10,}\\b")
    private val GENERIC_SECRET_ASSIGNMENT = Regex(
        "(?i)\\b(api[_-]?key|apikey|access_token|refresh_token|token|secret|password|passwd|pin|otp)\\b\\s*[:=]\\s*[\"']?([^\\s\"'&,;]+)"
    )

    fun redact(input: String): String {
        if (input.isEmpty()) return input
        var output = input
        output = URL_PARAM_REGEX.replace(output) { match ->
            "${match.groupValues[1]}[REDACTED]"
        }
        output = HEADER_REGEX.replace(output) { match ->
            "${match.groupValues[1]}[REDACTED]"
        }
        output = BEARER_REGEX.replace(output) { match ->
            "${match.groupValues[1]}[REDACTED]"
        }
        output = GOOGLE_KEY_REGEX.replace(output, "[REDACTED]")
        output = API_STYLE_KEY_REGEX.replace(output, "[REDACTED]")
        output = SUPABASE_KEY_REGEX.replace(output, "[REDACTED]")
        output = GENERIC_SECRET_ASSIGNMENT.replace(output) { match ->
            "${match.groupValues[1]}=[REDACTED]"
        }
        return output
    }

    fun d(tag: String, message: String) {
        Log.d(tag, redact(message))
    }

    fun i(tag: String, message: String) {
        Log.i(tag, redact(message))
    }

    fun w(tag: String, message: String) {
        Log.w(tag, redact(message))
    }

    fun e(tag: String, message: String, throwable: Throwable? = null) {
        val safe = redact(message)
        if (throwable == null) {
            Log.e(tag, safe)
        } else {
            Log.e(tag, safe, throwable)
        }
    }
}
