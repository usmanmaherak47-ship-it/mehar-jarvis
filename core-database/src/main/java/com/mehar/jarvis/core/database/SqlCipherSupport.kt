package com.mehar.jarvis.core.database

import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

/**
 * Loads the SQLCipher native library and builds Room-compatible encrypted open-helper
 * factories. Fails closed (returns a failure) if the native library cannot be loaded or
 * the passphrase is invalid, so callers never silently fall back to plaintext SQLite.
 */
object SqlCipherSupport {

    @Volatile
    private var nativeLoaded: Boolean = false

    @Synchronized
    fun ensureNativeLoaded(): Boolean {
        if (nativeLoaded) return true
        return runCatching {
            System.loadLibrary("sqlcipher")
            nativeLoaded = true
            true
        }.getOrDefault(false)
    }

    fun createFactory(passphrase: ByteArray): Result<SupportOpenHelperFactory> = runCatching {
        require(passphrase.size == EncryptedDatabaseKeyProvider.KEY_BYTES) {
            "SQLCipher passphrase must be ${EncryptedDatabaseKeyProvider.KEY_BYTES} bytes."
        }
        check(ensureNativeLoaded()) { "SQLCipher native library could not be loaded." }
        SupportOpenHelperFactory(passphrase.copyOf())
    }
}
