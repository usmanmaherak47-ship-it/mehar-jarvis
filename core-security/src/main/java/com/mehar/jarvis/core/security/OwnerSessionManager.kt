package com.mehar.jarvis.core.security

import kotlinx.coroutines.flow.StateFlow

/**
 * Result of a PIN unlock attempt with honest failure details for the UI.
 */
sealed interface PinUnlockResult {
    object Unlocked : PinUnlockResult
    data class Invalid(val attemptsRemaining: Int) : PinUnlockResult
    data class LockedOut(val remainingMillis: Long) : PinUnlockResult
    object NotConfigured : PinUnlockResult
}

/**
 * Central Owner authentication gate.
 *
 * Owner Memory, encrypted backups and sensitive settings must check
 * [isAuthenticated] before exposing or mutating Owner data, and must observe the
 * corresponding StateFlow so the UI locks immediately when [lock] is called.
 */
interface OwnerSessionManager {
    val isAuthenticated: StateFlow<Boolean>
    val isOwnerLockConfigured: StateFlow<Boolean>
    val lockoutRemainingMillis: StateFlow<Long>

    /**
     * First-time Owner PIN setup. Rejected once a PIN already exists (use [changeOwnerPin]).
     */
    fun configureOwnerPin(pin: String, confirmPin: String): Result<Unit>

    /**
     * Change an existing PIN after verifying the current PIN.
     */
    fun changeOwnerPin(currentPin: String, newPin: String, confirmNewPin: String): Result<Unit>

    fun tryUnlockWithPin(pin: String): PinUnlockResult

    fun unlockWithPin(pin: String): Boolean = tryUnlockWithPin(pin) is PinUnlockResult.Unlocked

    /**
     * Recomputes [lockoutRemainingMillis] against the current wall clock. UI screens call this
     * on entry so an expired lockout is not displayed as still active.
     */
    fun refreshLockoutStatus()

    /**
     * Call ONLY after a successful device BiometricPrompt confirmation (or an explicit
     * device credential confirmation flow). Never call this without real authentication.
     */
    fun markBiometricAuthenticated()

    fun lock()
}
