package com.mehar.jarvis.core.security

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Suspending calling-layer helpers for [OwnerSessionManager].
 *
 * All PIN operations run PBKDF2-HMAC-SHA256 (120,000 iterations by default), which is
 * deliberately CPU-expensive. Android UI / ViewModel callers MUST use these helpers (or
 * otherwise wrap the synchronous manager calls in `withContext(Dispatchers.Default)` /
 * an IO dispatcher) so PIN hashing never runs on the Android main thread.
 *
 * A dispatcher can be injected for tests; the default is always [Dispatchers.Default],
 * never `Dispatchers.Main`.
 */
suspend fun OwnerSessionManager.configureOwnerPinOffMain(
    pin: String,
    confirmPin: String,
    dispatcher: CoroutineDispatcher = Dispatchers.Default
): Result<Unit> = withContext(dispatcher) {
    configureOwnerPin(pin, confirmPin)
}

suspend fun OwnerSessionManager.changeOwnerPinOffMain(
    currentPin: String,
    newPin: String,
    confirmNewPin: String,
    dispatcher: CoroutineDispatcher = Dispatchers.Default
): Result<Unit> = withContext(dispatcher) {
    changeOwnerPin(currentPin, newPin, confirmNewPin)
}

suspend fun OwnerSessionManager.tryUnlockWithPinOffMain(
    pin: String,
    dispatcher: CoroutineDispatcher = Dispatchers.Default
): PinUnlockResult = withContext(dispatcher) {
    tryUnlockWithPin(pin)
}
