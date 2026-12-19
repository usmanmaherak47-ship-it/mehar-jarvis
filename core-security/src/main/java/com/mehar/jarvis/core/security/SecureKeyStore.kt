package com.mehar.jarvis.core.security

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.mehar.jarvis.core.RedactingLogger

/**
 * Encrypted key/value storage abstraction so security logic can be unit tested on the JVM.
 * Production implementation is backed by Android Keystore (AES-256-GCM) via
 * [EncryptedSecureKeyStore].
 */
interface SecureKeyStore {
    fun putString(key: String, value: String): Boolean
    fun getString(key: String): String?
    fun remove(key: String)
    fun contains(key: String): Boolean
    fun clear()
}

/**
 * EncryptedSharedPreferences backed by an Android Keystore MasterKey (AES256_GCM).
 * If the Keystore or encrypted file is unavailable, operations fail closed (return false/null)
 * rather than silently falling back to plaintext storage.
 */
class EncryptedSecureKeyStore(context: Context) : SecureKeyStore {

    private val prefs: SharedPreferences? = runCatching {
        val app = context.applicationContext
        val masterKey = MasterKey.Builder(app)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            app,
            PREFS_FILE_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }.onFailure { error ->
        RedactingLogger.e("SecureKeyStore", "Encrypted storage unavailable: ${error.javaClass.simpleName}")
    }.getOrNull()

    val isAvailable: Boolean
        get() = prefs != null

    override fun putString(key: String, value: String): Boolean {
        val p = prefs ?: return false
        return runCatching { p.edit().putString(key, value).commit() }.getOrDefault(false)
    }

    override fun getString(key: String): String? {
        val p = prefs ?: return null
        return runCatching { p.getString(key, null) }.getOrNull()
    }

    override fun remove(key: String) {
        val p = prefs ?: return
        runCatching { p.edit().remove(key).commit() }
    }

    override fun contains(key: String): Boolean {
        val p = prefs ?: return false
        return runCatching { p.contains(key) }.getOrDefault(false)
    }

    override fun clear() {
        val p = prefs ?: return
        runCatching { p.edit().clear().commit() }
    }

    companion object {
        private const val PREFS_FILE_NAME = "mehar_jarvis_secure_prefs"
    }
}

/**
 * In-memory store for unit tests and previews only. Never use as a production fallback.
 */
class InMemorySecureKeyStore : SecureKeyStore {
    private val values = mutableMapOf<String, String>()

    override fun putString(key: String, value: String): Boolean {
        values[key] = value
        return true
    }

    override fun getString(key: String): String? = values[key]

    override fun remove(key: String) {
        values.remove(key)
    }

    override fun contains(key: String): Boolean = values.containsKey(key)

    override fun clear() {
        values.clear()
    }
}

object SecureKeyStoreProvider {
    @Volatile
    private var instance: SecureKeyStore? = null

    fun get(context: Context): SecureKeyStore {
        return instance ?: synchronized(this) {
            instance ?: EncryptedSecureKeyStore(context.applicationContext).also { instance = it }
        }
    }
}
