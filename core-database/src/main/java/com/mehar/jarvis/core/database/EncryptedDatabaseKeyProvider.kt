package com.mehar.jarvis.core.database

import com.mehar.jarvis.core.security.SecureKeyStore
import java.security.SecureRandom
import java.util.Base64

/**
 * Generates and stores the random 256-bit SQLCipher passphrase inside [SecureKeyStore]
 * (Android Keystore backed EncryptedSharedPreferences in production).
 *
 * The key never leaves secure storage in plaintext; callers receive a transient copy only
 * when opening the encrypted database and must zeroize it when finished.
 */
class EncryptedDatabaseKeyProvider(
    private val store: SecureKeyStore,
    private val random: SecureRandom = SecureRandom()
) {

    fun getOrCreateKey(): Result<ByteArray> = runCatching {
        val existing = store.getString(KEY_DATABASE_PASSPHRASE)
        if (existing != null) {
            val decoded = runCatching { Base64.getDecoder().decode(existing) }.getOrNull()
                ?: error("Stored database key is corrupted.")
            check(decoded.size == KEY_BYTES) { "Stored database key has an invalid length." }
            return@runCatching decoded
        }

        val generated = ByteArray(KEY_BYTES).also(random::nextBytes)
        val encoded = Base64.getEncoder().encodeToString(generated)
        check(store.putString(KEY_DATABASE_PASSPHRASE, encoded)) {
            "Secure storage is unavailable; database key could not be persisted."
        }
        check(store.getString(KEY_DATABASE_PASSPHRASE) == encoded) {
            "Secure storage read-back verification failed for the database key."
        }
        generated
    }

    companion object {
        const val KEY_DATABASE_PASSPHRASE = "mehar_db_passphrase_v1"
        const val KEY_BYTES = 32

        fun zeroize(bytes: ByteArray) {
            bytes.fill(0)
        }
    }
}
