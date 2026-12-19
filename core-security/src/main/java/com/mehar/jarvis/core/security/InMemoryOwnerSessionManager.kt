package com.mehar.jarvis.core.security

import kotlinx.coroutines.flow.StateFlow

/**
 * Simple in-memory Owner session manager for previews and lightweight tests.
 * Production code must use [OwnerSessionManagerProvider] / [LocalOwnerSessionManager]
 * backed by [EncryptedSecureKeyStore].
 */
class InMemoryOwnerSessionManager(
    configuredPin: String? = null
) : OwnerSessionManager {

    private val delegate = LocalOwnerSessionManager(
        store = InMemorySecureKeyStore(),
        iterations = 1_000
    ).also { manager ->
        if (!configuredPin.isNullOrBlank()) {
            manager.configureOwnerPin(configuredPin, configuredPin)
        }
    }

    override val isAuthenticated: StateFlow<Boolean> get() = delegate.isAuthenticated
    override val isOwnerLockConfigured: StateFlow<Boolean> get() = delegate.isOwnerLockConfigured
    override val lockoutRemainingMillis: StateFlow<Long> get() = delegate.lockoutRemainingMillis

    override fun configureOwnerPin(pin: String, confirmPin: String): Result<Unit> =
        delegate.configureOwnerPin(pin, confirmPin)

    override fun changeOwnerPin(
        currentPin: String,
        newPin: String,
        confirmNewPin: String
    ): Result<Unit> = delegate.changeOwnerPin(currentPin, newPin, confirmNewPin)

    override fun tryUnlockWithPin(pin: String): PinUnlockResult =
        delegate.tryUnlockWithPin(pin)

    override fun refreshLockoutStatus() = delegate.refreshLockoutStatus()

    override fun markBiometricAuthenticated() = delegate.markBiometricAuthenticated()

    override fun lock() = delegate.lock()
}
