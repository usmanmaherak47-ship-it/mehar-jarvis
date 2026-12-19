package com.mehar.jarvis.integrations

import com.mehar.jarvis.core.security.InMemorySecureKeyStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IntegrationKeyStoreTest {

    private val validGeminiKey = "AIza" + "A".repeat(32)
    private val validYouTubeKey = "AIza" + "B".repeat(32)

    @Test
    fun rejectsEmptyMalformedAndWrongPrefixKeys() {
        val store = IntegrationKeyStore(InMemorySecureKeyStore())
        assertTrue(store.saveGeminiApiKey("").isFailure)
        assertTrue(store.saveGeminiApiKey("short").isFailure)
        assertTrue(store.saveGeminiApiKey("sk-" + "x".repeat(30)).isFailure)
        assertTrue(store.saveGeminiApiKey("AIza" + " ".repeat(20)).isFailure)
        assertTrue(store.saveGeminiApiKey("AIza" + "!".repeat(20)).isFailure)
        assertFalse(store.hasGeminiApiKey())
        assertNull(store.getGeminiApiKey())
    }

    @Test
    fun trimsSavesReadsAndClearsKeys() {
        val backing = InMemorySecureKeyStore()
        val store = IntegrationKeyStore(backing)

        assertTrue(store.saveGeminiApiKey("  $validGeminiKey  ").isSuccess)
        assertTrue(store.hasGeminiApiKey())
        assertEquals(validGeminiKey, store.getGeminiApiKey())
        assertEquals(validGeminiKey, backing.getString(IntegrationKeyStore.KEY_GEMINI_API_KEY))

        assertTrue(store.saveYouTubeApiKey(validYouTubeKey).isSuccess)
        assertEquals(validYouTubeKey, store.getYouTubeApiKey())

        assertTrue(store.clearGeminiApiKey())
        assertFalse(store.hasGeminiApiKey())
        assertTrue(store.hasYouTubeApiKey())
        assertTrue(store.clearYouTubeApiKey())
        assertFalse(store.hasYouTubeApiKey())
    }

    @Test
    fun reportsFailureWhenSecureStoreWriteDoesNotPersist() {
        val failingStore = object : com.mehar.jarvis.core.security.SecureKeyStore {
            override fun putString(key: String, value: String): Boolean = false
            override fun getString(key: String): String? = null
            override fun remove(key: String) = Unit
            override fun contains(key: String): Boolean = false
            override fun clear() = Unit
        }
        val store = IntegrationKeyStore(failingStore)
        val result = store.saveGeminiApiKey(validGeminiKey)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is IllegalStateException)
    }
}
