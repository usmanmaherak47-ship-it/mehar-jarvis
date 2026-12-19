package com.mehar.jarvis.settings

import com.mehar.jarvis.core.security.SecureKeyStore

enum class AppTheme(val storageKey: String, val displayName: String) {
    COSMIC_NEON("cosmic_neon", "Cosmic Neon"),
    MIDNIGHT_CYAN("midnight_cyan", "Midnight Cyan"),
    SUNSET_EMBER("sunset_ember", "Sunset Ember");

    companion object {
        fun fromKey(key: String?): AppTheme =
            entries.firstOrNull { it.storageKey == key } ?: COSMIC_NEON
    }
}

enum class AppLanguage(val code: String, val displayName: String) {
    ENGLISH("en", "English"),
    URDU("ur", "اردو");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code == code } ?: ENGLISH
    }
}

enum class AssistantPersona(val storageKey: String, val displayName: String) {
    WARM("warm", "Warm & Supportive"),
    CONCISE("concise", "Concise & Direct"),
    PROFESSIONAL("professional", "Professional");

    companion object {
        fun fromKey(key: String?): AssistantPersona =
            entries.firstOrNull { it.storageKey == key } ?: WARM
    }
}

data class SettingsState(
    val ownerName: String = "Owner",
    val assistantPersona: AssistantPersona = AssistantPersona.WARM,
    val customPersonaNote: String = "",
    val theme: AppTheme = AppTheme.COSMIC_NEON,
    val language: AppLanguage = AppLanguage.ENGLISH,
    val biometricUnlockEnabled: Boolean = true,
    val activityHistoryEnabled: Boolean = true
)

/**
 * Persistent, failure-tolerant settings backed by [SecureKeyStore] (Android Keystore encrypted
 * preferences in production, in-memory store in JVM tests). Invalid stored values fall back to
 * safe defaults instead of crashing.
 */
class SettingsStore(private val store: SecureKeyStore) {

    fun load(): SettingsState = SettingsState(
        ownerName = read(KEY_OWNER_NAME)?.trim()?.takeIf { it.isNotEmpty() } ?: "Owner",
        assistantPersona = AssistantPersona.fromKey(read(KEY_PERSONA)),
        customPersonaNote = read(KEY_PERSONA_NOTE).orEmpty(),
        theme = AppTheme.fromKey(read(KEY_THEME)),
        language = AppLanguage.fromCode(read(KEY_LANGUAGE)),
        biometricUnlockEnabled = read(KEY_BIOMETRIC_ENABLED)?.toBooleanStrictOrNull() ?: true,
        activityHistoryEnabled = read(KEY_ACTIVITY_HISTORY)?.toBooleanStrictOrNull() ?: true
    )

    fun saveOwnerName(value: String): Boolean {
        val clean = value.trim().take(60).ifEmpty { "Owner" }
        return write(KEY_OWNER_NAME, clean)
    }

    fun savePersona(persona: AssistantPersona, customNote: String): Boolean {
        val note = customNote.trim().take(280)
        return write(KEY_PERSONA, persona.storageKey) && write(KEY_PERSONA_NOTE, note)
    }

    fun saveTheme(theme: AppTheme): Boolean = write(KEY_THEME, theme.storageKey)

    fun saveLanguage(language: AppLanguage): Boolean = write(KEY_LANGUAGE, language.code)

    fun saveBiometricEnabled(enabled: Boolean): Boolean =
        write(KEY_BIOMETRIC_ENABLED, enabled.toString())

    fun saveActivityHistoryEnabled(enabled: Boolean): Boolean =
        write(KEY_ACTIVITY_HISTORY, enabled.toString())

    private fun read(key: String): String? = runCatching { store.getString(key) }.getOrNull()

    private fun write(key: String, value: String): Boolean =
        runCatching { store.putString(key, value) }.getOrDefault(false)

    companion object {
        const val KEY_OWNER_NAME = "settings_owner_name_v1"
        const val KEY_PERSONA = "settings_persona_v1"
        const val KEY_PERSONA_NOTE = "settings_persona_note_v1"
        const val KEY_THEME = "settings_theme_v1"
        const val KEY_LANGUAGE = "settings_language_v1"
        const val KEY_BIOMETRIC_ENABLED = "settings_biometric_enabled_v1"
        const val KEY_ACTIVITY_HISTORY = "settings_activity_history_enabled_v1"
    }
}
