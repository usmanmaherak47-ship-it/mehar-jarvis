package com.mehar.jarvis.core.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

private const val TEST_ITERATIONS = 1_000
private const val LOCKOUT_MILLIS = 30_000L
private const val CREDENTIAL_KEY = "owner_pin_credential_v1"

private fun base64Pbkdf2(pin: String, salt: ByteArray, iterations: Int): String {
    val spec = PBEKeySpec(pin.toCharArray(), salt, iterations, 256)
    return try {
        val hash = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(spec)
            .encoded
        Base64.getEncoder().encodeToString(hash)
    } finally {
        spec.clearPassword()
    }
}

/**
 * Pure-JVM tests for [LocalOwnerSessionManager]. These avoid Android framework APIs by using
 * [InMemorySecureKeyStore] and an injected clock.
 */
class OwnerSessionManagerTest {

    private class MutableClock(var now: Long = 1_700_000_000_000L) {
        fun advance(millis: Long) {
            now += millis
        }
    }

    private fun newManager(
        store: SecureKeyStore = InMemorySecureKeyStore(),
        clock: MutableClock = MutableClock()
    ): LocalOwnerSessionManager = LocalOwnerSessionManager(
        store = store,
        clock = { clock.now },
        iterations = TEST_ITERATIONS
    )

    private fun configure(manager: LocalOwnerSessionManager, pin: String = "1234") {
        val result = manager.configureOwnerPin(pin, pin)
        assertTrue(result.isSuccess)
    }

    private fun assertInvalidWithRemaining(result: PinUnlockResult, expectedRemaining: Int) {
        assertTrue("Expected Invalid, was $result", result is PinUnlockResult.Invalid)
        assertEquals(expectedRemaining, (result as PinUnlockResult.Invalid).attemptsRemaining)
    }

    private fun assertLockedOut(result: PinUnlockResult, expectedRemainingMillis: Long) {
        assertTrue("Expected LockedOut, was $result", result is PinUnlockResult.LockedOut)
        assertEquals(
            expectedRemainingMillis,
            (result as PinUnlockResult.LockedOut).remainingMillis
        )
    }

    // ---------------------------------------------------------------------------------------
    // configureOwnerPin
    // ---------------------------------------------------------------------------------------

    @Test
    fun configureOwnerPin_validatesInputAndSavesCredential() {
        val manager = newManager()

        assertFalse(manager.isOwnerLockConfigured.value)
        assertFalse(manager.isAuthenticated.value)

        listOf("123", "1234567890123", "12ab", "").forEach { invalidPin ->
            val result = manager.configureOwnerPin(invalidPin, invalidPin)
            assertTrue("PIN '$invalidPin' should be rejected", result.isFailure)
            assertTrue(result.exceptionOrNull() is IllegalArgumentException)
        }
        val mismatch = manager.configureOwnerPin("1234", "1235")
        assertTrue(mismatch.isFailure)
        assertTrue(mismatch.exceptionOrNull() is IllegalArgumentException)
        assertFalse(manager.isOwnerLockConfigured.value)

        assertTrue(manager.configureOwnerPin("1234", "1234").isSuccess)
        assertTrue(manager.isOwnerLockConfigured.value)
        assertFalse("Setup alone must not create an unlocked session", manager.isAuthenticated.value)
        assertFalse(manager.tryUnlockWithPin("0000") is PinUnlockResult.Unlocked)
    }

    @Test
    fun configureOwnerPin_rejectsSecondSetupAndKeepsOriginalPin() {
        val manager = newManager()
        configure(manager, "1234")

        val second = manager.configureOwnerPin("5678", "5678")
        assertTrue(second.isFailure)
        assertTrue(second.exceptionOrNull() is IllegalStateException)

        manager.lock()
        assertTrue(manager.tryUnlockWithPin("1234") is PinUnlockResult.Unlocked)
        manager.lock()
        assertInvalidWithRemaining(manager.tryUnlockWithPin("5678"), 4)
    }

    @Test
    fun configureOwnerPin_cleansUpPartialRecordOnWriteFailure() {
        val store = FaultInjectingSecureKeyStore()
        val manager = newManager(store)

        store.writeThenCorruptNextCredential = true
        assertTrue(manager.configureOwnerPin("1234", "1234").isFailure)
        assertFalse(manager.isOwnerLockConfigured.value)
        assertFalse(store.contains(CREDENTIAL_KEY))
        assertTrue(manager.tryUnlockWithPin("1234") is PinUnlockResult.NotConfigured)

        store.corruptSilentlyNextCredential = true
        assertTrue(manager.configureOwnerPin("1234", "1234").isFailure)
        assertFalse(manager.isOwnerLockConfigured.value)
        assertFalse(store.contains(CREDENTIAL_KEY))

        assertTrue(manager.configureOwnerPin("1234", "1234").isSuccess)
        assertTrue(manager.tryUnlockWithPin("1234") is PinUnlockResult.Unlocked)
    }

    // ---------------------------------------------------------------------------------------
    // tryUnlockWithPin / lockout
    // ---------------------------------------------------------------------------------------

    @Test
    fun unconfiguredManager_reportsNotConfiguredAndBlocksChange() {
        val manager = newManager()

        assertTrue(manager.tryUnlockWithPin("1234") is PinUnlockResult.NotConfigured)
        assertFalse(manager.isAuthenticated.value)

        val change = manager.changeOwnerPin("1234", "5678", "5678")
        assertTrue(change.isFailure)
        assertTrue(change.exceptionOrNull() is IllegalStateException)
    }

    @Test
    fun tryUnlockWithPin_countsFailuresReportsRemainingAndLocksOutAtFive() {
        val clock = MutableClock()
        val manager = newManager(clock = clock)
        configure(manager, "2468")

        for (attempt in 1..4) {
            assertInvalidWithRemaining(
                manager.tryUnlockWithPin("0000"),
                expectedRemaining = 5 - attempt
            )
            assertFalse(manager.isAuthenticated.value)
            assertEquals(0L, manager.lockoutRemainingMillis.value)
        }

        assertLockedOut(manager.tryUnlockWithPin("0000"), LOCKOUT_MILLIS)
        assertFalse(manager.isAuthenticated.value)
        assertEquals(LOCKOUT_MILLIS, manager.lockoutRemainingMillis.value)

        // Correct PIN must not bypass an active lockout.
        clock.advance(10_000L)
        assertLockedOut(manager.tryUnlockWithPin("2468"), 20_000L)
        assertEquals(20_000L, manager.lockoutRemainingMillis.value)

        clock.advance(20_000L)
        assertTrue(manager.tryUnlockWithPin("2468") is PinUnlockResult.Unlocked)
        assertTrue(manager.isAuthenticated.value)
        assertEquals(0L, manager.lockoutRemainingMillis.value)
    }

    @Test
    fun wrongPinAfterLockoutExpiryStartsNewAttemptCycle() {
        val clock = MutableClock()
        val manager = newManager(clock = clock)
        configure(manager, "1357")

        repeat(5) { manager.tryUnlockWithPin("0000") }
        assertEquals(LOCKOUT_MILLIS, manager.lockoutRemainingMillis.value)

        clock.advance(LOCKOUT_MILLIS + 1L)
        assertInvalidWithRemaining(manager.tryUnlockWithPin("0000"), 4)
        assertTrue(manager.tryUnlockWithPin("1357") is PinUnlockResult.Unlocked)
    }

    @Test
    fun lockoutState_persistsAcrossManagerInstances() {
        val store = InMemorySecureKeyStore()
        val clock = MutableClock()
        val first = newManager(store, clock)
        configure(first, "2468")
        repeat(5) { first.tryUnlockWithPin("0000") }
        assertEquals(LOCKOUT_MILLIS, first.lockoutRemainingMillis.value)

        val restarted = LocalOwnerSessionManager(
            store = store,
            clock = { clock.now },
            iterations = TEST_ITERATIONS
        )
        assertTrue(restarted.isOwnerLockConfigured.value)
        assertFalse(restarted.isAuthenticated.value)
        assertEquals(LOCKOUT_MILLIS, restarted.lockoutRemainingMillis.value)
        assertLockedOut(restarted.tryUnlockWithPin("2468"), LOCKOUT_MILLIS)
    }

    @Test
    fun lockAndBiometricSessionTransitionsUpdateAuthenticatedFlag() {
        val manager = newManager()
        configure(manager, "1234")
        assertTrue(manager.tryUnlockWithPin("1234") is PinUnlockResult.Unlocked)
        assertTrue(manager.isAuthenticated.value)

        manager.lock()
        assertFalse(manager.isAuthenticated.value)

        manager.markBiometricAuthenticated()
        assertTrue(manager.isAuthenticated.value)

        manager.lock()
        assertFalse(manager.isAuthenticated.value)
    }

    @Test
    fun biometricCannotUnlockBeforePinConfigured() {
        val manager = newManager()
        manager.markBiometricAuthenticated()
        assertFalse(manager.isAuthenticated.value)
        assertFalse(manager.isOwnerLockConfigured.value)
    }

    @Test
    fun refreshLockoutStatusClearsExpiredLockout() {
        val clock = MutableClock()
        val manager = newManager(clock = clock)
        configure(manager, "1357")
        repeat(5) { manager.tryUnlockWithPin("0000") }
        assertEquals(LOCKOUT_MILLIS, manager.lockoutRemainingMillis.value)

        clock.advance(LOCKOUT_MILLIS)
        manager.refreshLockoutStatus()
        assertEquals(0L, manager.lockoutRemainingMillis.value)
        assertTrue(manager.tryUnlockWithPin("1357") is PinUnlockResult.Unlocked)
    }

    // ---------------------------------------------------------------------------------------
    // changeOwnerPin security: lockout bypass fix + atomic credential update
    // ---------------------------------------------------------------------------------------

    @Test
    fun changeOwnerPin_wrongCurrentPinCountsTowardLockoutAndKeepsOldPin() {
        val clock = MutableClock()
        val manager = newManager(clock = clock)
        configure(manager, "1234")

        for (attempt in 1..4) {
            val result = manager.changeOwnerPin("0000", "5678", "5678")
            assertTrue(result.isFailure)
            assertTrue(result.exceptionOrNull() is IllegalArgumentException)
            assertTrue(
                result.exceptionOrNull()?.message.orEmpty().contains("Attempts remaining: ${5 - attempt}")
            )
            assertFalse(manager.isAuthenticated.value)
            assertEquals(0L, manager.lockoutRemainingMillis.value)
        }

        val fifth = manager.changeOwnerPin("0000", "5678", "5678")
        assertTrue(fifth.isFailure)
        assertTrue(fifth.exceptionOrNull() is IllegalStateException)
        assertTrue(fifth.exceptionOrNull()?.message.orEmpty().contains("Too many failed attempts"))
        assertEquals(LOCKOUT_MILLIS, manager.lockoutRemainingMillis.value)

        // Lockout from the Change PIN flow blocks ordinary unlock as well.
        assertLockedOut(manager.tryUnlockWithPin("1234"), LOCKOUT_MILLIS)
        assertFalse(manager.isAuthenticated.value)

        clock.advance(LOCKOUT_MILLIS)
        assertTrue(manager.tryUnlockWithPin("1234") is PinUnlockResult.Unlocked)
        manager.lock()
        assertInvalidWithRemaining(manager.tryUnlockWithPin("5678"), 4)
    }

    @Test
    fun changeOwnerPin_isBlockedWhileLockedOutWithoutChangingCredential() {
        val clock = MutableClock()
        val manager = newManager(clock = clock)
        configure(manager, "1234")

        repeat(5) { manager.tryUnlockWithPin("0000") }
        assertLockedOut(manager.tryUnlockWithPin("1234"), LOCKOUT_MILLIS)

        val blocked = manager.changeOwnerPin("1234", "5678", "5678")
        assertTrue(blocked.isFailure)
        assertTrue(blocked.exceptionOrNull() is IllegalStateException)
        assertTrue(blocked.exceptionOrNull()?.message.orEmpty().contains("Too many failed attempts"))
        assertFalse(manager.isAuthenticated.value)

        clock.advance(LOCKOUT_MILLIS)
        assertTrue(manager.tryUnlockWithPin("1234") is PinUnlockResult.Unlocked)
        manager.lock()
        assertInvalidWithRemaining(manager.tryUnlockWithPin("5678"), 4)
    }

    @Test
    fun changeOwnerPin_mixedFailuresShareSingleAttemptCounter() {
        val manager = newManager()
        configure(manager, "1234")

        assertInvalidWithRemaining(manager.tryUnlockWithPin("0000"), 4)
        assertInvalidWithRemaining(manager.tryUnlockWithPin("0000"), 3)

        val third = manager.changeOwnerPin("0000", "5678", "5678")
        assertTrue(third.exceptionOrNull()?.message.orEmpty().contains("Attempts remaining: 2"))
        val fourth = manager.changeOwnerPin("0000", "5678", "5678")
        assertTrue(fourth.exceptionOrNull()?.message.orEmpty().contains("Attempts remaining: 1"))
        assertFalse(manager.isAuthenticated.value)

        assertLockedOut(manager.tryUnlockWithPin("0000"), LOCKOUT_MILLIS)
        assertLockedOut(manager.tryUnlockWithPin("1234"), LOCKOUT_MILLIS)
    }

    @Test
    fun changeOwnerPin_rejectsInvalidNewPinWithoutChangingOrCountingAttempt() {
        val manager = newManager()
        configure(manager, "1234")

        val tooShort = manager.changeOwnerPin("1234", "12", "12")
        assertTrue(tooShort.isFailure)
        assertTrue(tooShort.exceptionOrNull() is IllegalArgumentException)

        val mismatch = manager.changeOwnerPin("1234", "5678", "5679")
        assertTrue(mismatch.isFailure)
        assertTrue(mismatch.exceptionOrNull() is IllegalArgumentException)

        // No failed current-PIN verification happened, and the old credential is intact.
        assertInvalidWithRemaining(manager.tryUnlockWithPin("0000"), 4)
        assertTrue(manager.tryUnlockWithPin("1234") is PinUnlockResult.Unlocked)
        manager.lock()
        assertInvalidWithRemaining(manager.tryUnlockWithPin("5678"), 4)
    }

    @Test
    fun changeOwnerPin_replacesCredentialAndInvalidatesOldPin() {
        val manager = newManager()
        configure(manager, "1234")

        assertTrue(manager.changeOwnerPin("1234", "5678", "5678").isSuccess)
        assertTrue(manager.isAuthenticated.value)

        manager.lock()
        assertInvalidWithRemaining(manager.tryUnlockWithPin("1234"), 4)
        manager.lock()
        assertTrue(manager.tryUnlockWithPin("5678") is PinUnlockResult.Unlocked)
    }

    @Test
    fun changeOwnerPin_rollsBackWhenWriteFailsAfterPartialOverwrite() {
        val store = FaultInjectingSecureKeyStore()
        val manager = newManager(store = store)
        configure(manager, "1234")

        store.writeThenCorruptNextCredential = true
        val change = manager.changeOwnerPin("1234", "5678", "5678")
        assertTrue(change.isFailure)
        assertTrue(change.exceptionOrNull() is IllegalStateException)
        assertFalse(manager.isAuthenticated.value)

        // Previous complete credential is restored, so old PIN still works and new PIN does not.
        assertTrue(manager.tryUnlockWithPin("1234") is PinUnlockResult.Unlocked)
        manager.lock()
        assertInvalidWithRemaining(manager.tryUnlockWithPin("5678"), 4)
    }

    @Test
    fun changeOwnerPin_rollsBackWhenStoreReportsSuccessButReadbackIsCorrupt() {
        val store = FaultInjectingSecureKeyStore()
        val manager = newManager(store = store)
        configure(manager, "1234")

        store.corruptSilentlyNextCredential = true
        val change = manager.changeOwnerPin("1234", "5678", "5678")
        assertTrue(change.isFailure)
        assertFalse(manager.isAuthenticated.value)

        assertTrue(manager.tryUnlockWithPin("1234") is PinUnlockResult.Unlocked)
        manager.lock()
        assertInvalidWithRemaining(manager.tryUnlockWithPin("5678"), 4)
    }

    @Test
    fun legacyThreeKeyCredential_isReadableAndMigratedOnChange() {
        val store = InMemorySecureKeyStore()
        val salt = ByteArray(16) { index -> (index + 1).toByte() }
        val saltEncoded = Base64.getEncoder().encodeToString(salt)
        val hashEncoded = base64Pbkdf2("1234", salt, TEST_ITERATIONS)
        assertTrue(store.putString("owner_pin_hash_v1", hashEncoded))
        assertTrue(store.putString("owner_pin_salt_v1", saltEncoded))
        assertTrue(store.putString("owner_pin_iterations_v1", TEST_ITERATIONS.toString()))

        val manager = newManager(store)
        assertTrue(manager.isOwnerLockConfigured.value)
        assertTrue(manager.tryUnlockWithPin("1234") is PinUnlockResult.Unlocked)
        manager.lock()

        assertTrue(manager.changeOwnerPin("1234", "5678", "5678").isSuccess)
        assertTrue(store.contains(CREDENTIAL_KEY))
        assertFalse(store.contains("owner_pin_hash_v1"))
        assertFalse(store.contains("owner_pin_salt_v1"))
        assertFalse(store.contains("owner_pin_iterations_v1"))

        manager.lock()
        assertInvalidWithRemaining(manager.tryUnlockWithPin("1234"), 4)
        manager.lock()
        assertTrue(manager.tryUnlockWithPin("5678") is PinUnlockResult.Unlocked)
    }

    // ---------------------------------------------------------------------------------------
    // Test fixtures
    // ---------------------------------------------------------------------------------------

    private class FaultInjectingSecureKeyStore(
        private val delegate: SecureKeyStore = InMemorySecureKeyStore()
    ) : SecureKeyStore {
        var failNextCredentialWrite: Boolean = false
        var writeThenCorruptNextCredential: Boolean = false
        var corruptSilentlyNextCredential: Boolean = false

        override fun putString(key: String, value: String): Boolean {
            if (key == CREDENTIAL_KEY) {
                when {
                    failNextCredentialWrite -> {
                        failNextCredentialWrite = false
                        return false
                    }
                    writeThenCorruptNextCredential -> {
                        writeThenCorruptNextCredential = false
                        delegate.putString(key, value.take(8))
                        return false
                    }
                    corruptSilentlyNextCredential -> {
                        corruptSilentlyNextCredential = false
                        delegate.putString(key, "v1:corrupted:record")
                        return true
                    }
                }
            }
            return delegate.putString(key, value)
        }

        override fun getString(key: String): String? = delegate.getString(key)

        override fun remove(key: String) {
            delegate.remove(key)
        }

        override fun contains(key: String): Boolean = delegate.contains(key)

        override fun clear() {
            delegate.clear()
        }
    }
}
