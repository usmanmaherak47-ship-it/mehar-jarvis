package com.mehar.jarvis.core.database

import com.mehar.jarvis.core.security.InMemorySecureKeyStore
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DatabaseKeyProviderTest {

    @Test
    fun createsAndPersistsA256BitKey() {
        val backing = InMemorySecureKeyStore()
        val provider = EncryptedDatabaseKeyProvider(backing)

        val first = provider.getOrCreateKey().getOrThrow()
        val second = EncryptedDatabaseKeyProvider(backing).getOrCreateKey().getOrThrow()

        assertEquals(32, first.size)
        assertArrayEquals(first, second)
        assertTrue(backing.getString(EncryptedDatabaseKeyProvider.KEY_DATABASE_PASSPHRASE)!!.isNotBlank())
    }

    @Test
    fun distinctStoresGetIndependentKeys() {
        val a = EncryptedDatabaseKeyProvider(InMemorySecureKeyStore()).getOrCreateKey().getOrThrow()
        val b = EncryptedDatabaseKeyProvider(InMemorySecureKeyStore()).getOrCreateKey().getOrThrow()
        assertNotEquals(a.toList(), b.toList())
    }

    @Test
    fun corruptedStoredKeyFailsClosedInsteadOfOverwriting() {
        val backing = InMemorySecureKeyStore()
        backing.putString(EncryptedDatabaseKeyProvider.KEY_DATABASE_PASSPHRASE, "not-base64!!")
        val result = EncryptedDatabaseKeyProvider(backing).getOrCreateKey()
        assertTrue(result.isFailure)
        assertEquals("not-base64!!", backing.getString(EncryptedDatabaseKeyProvider.KEY_DATABASE_PASSPHRASE))
    }

    @Test
    fun wrongLengthStoredKeyFailsClosed() {
        val backing = InMemorySecureKeyStore()
        val short = java.util.Base64.getEncoder().encodeToString(ByteArray(8) { 7 })
        backing.putString(EncryptedDatabaseKeyProvider.KEY_DATABASE_PASSPHRASE, short)
        assertTrue(EncryptedDatabaseKeyProvider(backing).getOrCreateKey().isFailure)
    }

    @Test
    fun zeroizeClearsKeyMaterial() {
        val key = ByteArray(32) { 1 }
        EncryptedDatabaseKeyProvider.zeroize(key)
        assertTrue(key.all { it == 0.toByte() })
    }

    @Test
    fun sqlCipherFactoryRejectsWrongSizedPassphrase() {
        assertTrue(SqlCipherSupport.createFactory(ByteArray(16)).isFailure)
    }
}
