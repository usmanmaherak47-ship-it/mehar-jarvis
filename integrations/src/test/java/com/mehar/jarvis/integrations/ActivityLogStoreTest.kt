package com.mehar.jarvis.integrations

import com.mehar.jarvis.core.security.InMemorySecureKeyStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ActivityLogStoreTest {

    @Test
    fun appendsEntriesInOrderAndPersistsAcrossInstances() {
        val backing = InMemorySecureKeyStore()
        var now = 1_000L
        val store = ActivityLogStore(backing) { now }

        assertTrue(store.append("Gemini API key saved."))
        now = 2_000L
        assertTrue(store.append("Gemini connection test succeeded in 42ms."))

        val reloaded = ActivityLogStore(backing) { now }.entries()
        assertEquals(2, reloaded.size)
        assertEquals(1_000L, reloaded[0].timestampMillis)
        assertEquals("Gemini API key saved.", reloaded[0].message)
        assertEquals(2_000L, reloaded[1].timestampMillis)
        assertEquals("Gemini connection test succeeded in 42ms.", reloaded[1].message)
    }

    @Test
    fun redactsSecretsAndFlattensNewlinesBeforePersisting() {
        val backing = InMemorySecureKeyStore()
        val store = ActivityLogStore(backing) { 5_000L }
        val key = "AIza" + "Z".repeat(32)

        assertTrue(store.append("Header x-goog-api-key: $key\nsecond line"))

        val entry = ActivityLogStore(backing).entries().single()
        assertFalse(entry.message.contains(key))
        assertTrue(entry.message.contains("[REDACTED]"))
        assertFalse(entry.message.contains("\n"))
    }

    @Test
    fun capsEntriesAndClearsSafely() {
        val backing = InMemorySecureKeyStore()
        val store = ActivityLogStore(backing) { 1L }
        repeat(ActivityLogStore.MAX_ENTRIES + 7) { index ->
            assertTrue(store.append("Entry $index"))
        }
        val entries = store.entries()
        assertEquals(ActivityLogStore.MAX_ENTRIES, entries.size)
        assertEquals("Entry 7", entries.first().message)
        assertEquals("Entry 56", entries.last().message)

        assertTrue(store.clear())
        assertTrue(store.entries().isEmpty())
        assertFalse(store.append("   "))
    }

    @Test
    fun corruptStoredLinesAreSkippedInsteadOfCrashing() {
        val backing = InMemorySecureKeyStore()
        backing.putString(ActivityLogStore.KEY_ACTIVITY_LOG, "bad-line\nnot-a-time:AAAA\n1000:aGVsbG8")
        val entries = ActivityLogStore(backing).entries()
        assertEquals(1, entries.size)
        assertEquals("hello", entries.single().message)
    }
}
