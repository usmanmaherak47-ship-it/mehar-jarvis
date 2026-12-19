package com.mehar.jarvis.settings

import com.mehar.jarvis.core.security.InMemorySecureKeyStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsStoreTest {

    @Test
    fun emptyStoreReturnsSafeDefaults() {
        val store = SettingsStore(InMemorySecureKeyStore())
        val state = store.load()
        assertEquals("Owner", state.ownerName)
        assertEquals(AssistantPersona.WARM, state.assistantPersona)
        assertEquals(AppTheme.COSMIC_NEON, state.theme)
        assertEquals(AppLanguage.ENGLISH, state.language)
        assertTrue(state.biometricUnlockEnabled)
        assertTrue(state.activityHistoryEnabled)
        assertEquals("", state.customPersonaNote)
    }

    @Test
    fun savedSettingsRoundTripThroughStore() {
        val backing = InMemorySecureKeyStore()
        val store = SettingsStore(backing)
        assertTrue(store.saveOwnerName("  Mehar  "))
        assertTrue(store.savePersona(AssistantPersona.CONCISE, "Keep answers short"))
        assertTrue(store.saveTheme(AppTheme.SUNSET_EMBER))
        assertTrue(store.saveLanguage(AppLanguage.URDU))
        assertTrue(store.saveBiometricEnabled(false))
        assertTrue(store.saveActivityHistoryEnabled(false))

        val reloaded = SettingsStore(backing).load()
        assertEquals("Mehar", reloaded.ownerName)
        assertEquals(AssistantPersona.CONCISE, reloaded.assistantPersona)
        assertEquals("Keep answers short", reloaded.customPersonaNote)
        assertEquals(AppTheme.SUNSET_EMBER, reloaded.theme)
        assertEquals(AppLanguage.URDU, reloaded.language)
        assertFalse(reloaded.biometricUnlockEnabled)
        assertFalse(reloaded.activityHistoryEnabled)
    }

    @Test
    fun invalidStoredValuesFallBackToDefaults() {
        val backing = InMemorySecureKeyStore()
        backing.putString(SettingsStore.KEY_PERSONA, "not-a-persona")
        backing.putString(SettingsStore.KEY_THEME, "neon-unknown")
        backing.putString(SettingsStore.KEY_LANGUAGE, "xx")
        backing.putString(SettingsStore.KEY_OWNER_NAME, "   ")
        backing.putString(SettingsStore.KEY_BIOMETRIC_ENABLED, "maybe")

        val loaded = SettingsStore(backing).load()
        assertEquals("Owner", loaded.ownerName)
        assertEquals(AssistantPersona.WARM, loaded.assistantPersona)
        assertEquals(AppTheme.COSMIC_NEON, loaded.theme)
        assertEquals(AppLanguage.ENGLISH, loaded.language)
        assertTrue(loaded.biometricUnlockEnabled)
    }

    @Test
    fun ownerNameIsNormalisedAndBounded() {
        val backing = InMemorySecureKeyStore()
        val store = SettingsStore(backing)
        store.saveOwnerName("   ")
        assertEquals("Owner", store.load().ownerName)
        store.saveOwnerName("A".repeat(100))
        assertEquals(60, store.load().ownerName.length)
    }
}
