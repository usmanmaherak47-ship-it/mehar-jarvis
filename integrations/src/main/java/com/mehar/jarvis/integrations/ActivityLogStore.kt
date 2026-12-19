package com.mehar.jarvis.integrations

import com.mehar.jarvis.core.RedactingLogger
import com.mehar.jarvis.core.security.SecureKeyStore
import java.util.Base64

data class ActivityLogEntry(
    val timestampMillis: Long,
    val message: String
)

/**
 * Persistent activity-history foundation stored in [SecureKeyStore]. Entries are redacted
 * before persistence and capped at [MAX_ENTRIES], newest last.
 */
class ActivityLogStore(
    private val store: SecureKeyStore,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {

    fun append(rawMessage: String): Boolean {
        val sanitized = RedactingLogger.redact(rawMessage)
            .replace(Regex("[\\r\\n]+"), " ")
            .trim()
            .take(MAX_MESSAGE_LENGTH)
        if (sanitized.isEmpty()) return false

        val updated = (entries() + ActivityLogEntry(clock(), sanitized)).takeLast(MAX_ENTRIES)
        val encoded = updated.joinToString("\n") { encodeEntry(it) }
        val written = runCatching { store.putString(KEY_ACTIVITY_LOG, encoded) }.getOrDefault(false)
        return written && readRaw() == encoded
    }

    fun entries(): List<ActivityLogEntry> {
        val raw = readRaw() ?: return emptyList()
        if (raw.isBlank()) return emptyList()
        return raw.lineSequence()
            .mapNotNull(::decodeEntry)
            .toList()
            .takeLast(MAX_ENTRIES)
    }

    fun clear(): Boolean {
        runCatching { store.remove(KEY_ACTIVITY_LOG) }
        return readRaw() == null
    }

    private fun readRaw(): String? = runCatching { store.getString(KEY_ACTIVITY_LOG) }.getOrNull()

    private fun encodeEntry(entry: ActivityLogEntry): String {
        val message = Base64.getUrlEncoder().withoutPadding()
            .encodeToString(entry.message.toByteArray(Charsets.UTF_8))
        return "${entry.timestampMillis}:$message"
    }

    private fun decodeEntry(line: String): ActivityLogEntry? {
        val separator = line.indexOf(':')
        if (separator <= 0 || separator >= line.lastIndex) return null
        val timestamp = line.substring(0, separator).toLongOrNull() ?: return null
        val message = runCatching {
            String(Base64.getUrlDecoder().decode(line.substring(separator + 1)), Charsets.UTF_8)
        }.getOrNull() ?: return null
        if (message.isBlank()) return null
        return ActivityLogEntry(timestamp, message)
    }

    companion object {
        const val KEY_ACTIVITY_LOG = "integration_activity_log_v1"
        const val MAX_ENTRIES = 50
        const val MAX_MESSAGE_LENGTH = 240
    }
}
