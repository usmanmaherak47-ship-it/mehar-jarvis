package com.mehar.jarvis.core.security

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Pure-JVM PBKDF2-HMAC-SHA256 PIN hashing helpers (salted, 120,000 iterations by default).
 */
internal object PinHasher {
    private const val SALT_BYTES = 16
    private const val KEY_BITS = 256

    fun generateSalt(): ByteArray =
        ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }

    fun hash(pin: String, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, iterations.coerceAtLeast(1), KEY_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(spec)
                .encoded
        } finally {
            spec.clearPassword()
        }
    }

    fun encode(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)

    fun decode(text: String): ByteArray =
        runCatching { Base64.getDecoder().decode(text) }.getOrDefault(ByteArray(0))
}

/**
 * Owner session manager backed by [SecureKeyStore]. Works with EncryptedSharedPreferences
 * in production and InMemorySecureKeyStore in JVM unit tests.
 *
 * Storage safety: the PIN salt, hash and iteration count are persisted together as ONE
 * versioned credential record ([KEY_PIN_CREDENTIAL]). A configure/change operation therefore
 * writes the complete new credential in a single store operation; if that write fails, the
 * previous credential stays authoritative and the manager attempts to restore it defensively.
 * Legacy three-key credentials written by earlier builds are still readable and are migrated
 * to the single record on the next successful PIN change.
 *
 * Threading: public methods are synchronized for state-transition safety, but PBKDF2 is
 * CPU-bound. Android callers MUST invoke PIN configure/change/unlock work off the main
 * thread, for example through the suspending helpers in `OwnerSessionCoroutines.kt`.
 */
class LocalOwnerSessionManager(
    private val store: SecureKeyStore,
    private val clock: () -> Long = { System.currentTimeMillis() },
    iterations: Int = DEFAULT_ITERATIONS
) : OwnerSessionManager {

    private val hashIterations: Int = iterations.coerceAtLeast(1)

    private val _isAuthenticated = MutableStateFlow(false)
    override val isAuthenticated: StateFlow<Boolean> = _isAuthenticated.asStateFlow()

    private val _isOwnerLockConfigured = MutableStateFlow(isPinStored())
    override val isOwnerLockConfigured: StateFlow<Boolean> = _isOwnerLockConfigured.asStateFlow()

    private val _lockoutRemainingMillis = MutableStateFlow(currentLockoutRemaining())
    override val lockoutRemainingMillis: StateFlow<Long> = _lockoutRemainingMillis.asStateFlow()

    @Synchronized
    override fun configureOwnerPin(pin: String, confirmPin: String): Result<Unit> {
        if (isPinStored()) {
            return Result.failure(IllegalStateException("Owner PIN is already configured. Use Change PIN."))
        }
        validatePinFormat(pin)?.let { return Result.failure(IllegalArgumentException(it)) }
        if (pin != confirmPin) {
            return Result.failure(IllegalArgumentException("PIN and confirmation do not match."))
        }

        val credential = createCredential(pin)
        val saved = try {
            writeCredential(credential)
        } finally {
            credential.hash.fill(0)
        }
        if (!saved) {
            return Result.failure(IllegalStateException("Secure storage unavailable. Owner PIN not saved."))
        }

        resetFailures()
        _isOwnerLockConfigured.value = true
        return Result.success(Unit)
    }

    @Synchronized
    override fun changeOwnerPin(
        currentPin: String,
        newPin: String,
        confirmNewPin: String
    ): Result<Unit> {
        val credential = readCredential()
            ?: return Result.failure(IllegalStateException("Owner PIN is not configured yet."))

        val now = clock()
        val remainingLockout = lockoutRemainingAt(now)
        if (remainingLockout > 0L) {
            _lockoutRemainingMillis.value = remainingLockout
            return Result.failure(IllegalStateException(lockoutMessage(remainingLockout)))
        }

        validatePinFormat(newPin)?.let { return Result.failure(IllegalArgumentException(it)) }
        if (newPin != confirmNewPin) {
            return Result.failure(IllegalArgumentException("New PIN and confirmation do not match."))
        }

        // Same attempt counter + lockout path as tryUnlockWithPin(); changing the PIN
        // must never bypass the Owner lockout rules.
        when (val verification = verifyPinWithLockout(currentPin, credential, now)) {
            PinUnlockResult.Unlocked -> Unit
            is PinUnlockResult.LockedOut -> {
                return Result.failure(IllegalStateException(lockoutMessage(verification.remainingMillis)))
            }
            is PinUnlockResult.Invalid -> {
                return Result.failure(
                    IllegalArgumentException(
                        "Current PIN is incorrect. Attempts remaining: ${verification.attemptsRemaining}."
                    )
                )
            }
            PinUnlockResult.NotConfigured -> {
                return Result.failure(IllegalStateException("Owner PIN is not configured yet."))
            }
        }

        val newCredential = createCredential(newPin)
        val saved = try {
            writeCredential(newCredential)
        } finally {
            newCredential.hash.fill(0)
        }
        if (!saved) {
            // The previous single credential record was never replaced (or was restored),
            // so the old PIN remains usable and the Owner is not locked out.
            return Result.failure(IllegalStateException("Secure storage unavailable. PIN was not changed."))
        }

        resetFailures()
        _isAuthenticated.value = true
        return Result.success(Unit)
    }

    @Synchronized
    override fun tryUnlockWithPin(pin: String): PinUnlockResult {
        val credential = readCredential() ?: return PinUnlockResult.NotConfigured
        val result = verifyPinWithLockout(pin, credential, clock())
        if (result is PinUnlockResult.Unlocked) {
            _isAuthenticated.value = true
        }
        return result
    }

    @Synchronized
    override fun refreshLockoutStatus() {
        _lockoutRemainingMillis.value = currentLockoutRemaining()
    }

    @Synchronized
    override fun markBiometricAuthenticated() {
        // Never unlock the Owner session unless an Owner PIN has actually been configured.
        if (!isPinStored()) return
        resetFailures()
        _isAuthenticated.value = true
    }

    @Synchronized
    override fun lock() {
        _isAuthenticated.value = false
    }

    private data class PinCredential(
        val iterations: Int,
        val salt: ByteArray,
        val hash: ByteArray
    )

    private fun validatePinFormat(pin: String): String? {
        if (!PIN_REGEX.matches(pin)) return "PIN must be 4 to 12 digits."
        return null
    }

    private fun isPinStored(): Boolean = readCredential() != null

    private fun createCredential(pin: String): PinCredential {
        val salt = PinHasher.generateSalt()
        val hash = PinHasher.hash(pin, salt, hashIterations)
        return PinCredential(iterations = hashIterations, salt = salt, hash = hash)
    }

    private fun encodeCredential(credential: PinCredential): String =
        "$CREDENTIAL_VERSION:${credential.iterations}:${PinHasher.encode(credential.salt)}:${PinHasher.encode(credential.hash)}"

    private fun decodeCredential(encoded: String): PinCredential? {
        val parts = encoded.split(':')
        if (parts.size != 4 || parts[0] != CREDENTIAL_VERSION) return null
        val iterations = parts[1].toIntOrNull()?.takeIf { it > 0 } ?: return null
        val salt = PinHasher.decode(parts[2])
        val hash = PinHasher.decode(parts[3])
        if (salt.isEmpty() || hash.isEmpty()) return null
        return PinCredential(iterations = iterations, salt = salt, hash = hash)
    }

    private fun readCredential(): PinCredential? {
        val record = readString(KEY_PIN_CREDENTIAL)
        if (!record.isNullOrBlank()) {
            decodeCredential(record)?.let { return it }
        }
        return readLegacyCredential()
    }

    @Suppress("DEPRECATION")
    private fun readLegacyCredential(): PinCredential? {
        // Compatibility with the original three-key format. Removed after a successful
        // migration write; never used to write new credentials.
        val legacyHash = readString(KEY_PIN_HASH)?.takeIf { it.isNotBlank() } ?: return null
        val legacySalt = readString(KEY_PIN_SALT)?.takeIf { it.isNotBlank() } ?: return null
        val hash = PinHasher.decode(legacyHash)
        val salt = PinHasher.decode(legacySalt)
        if (hash.isEmpty() || salt.isEmpty()) return null
        val legacyIterations = readString(KEY_PIN_ITERATIONS)
            ?.toIntOrNull()
            ?.takeIf { it > 0 }
            ?: hashIterations
        return PinCredential(iterations = legacyIterations, salt = salt, hash = hash)
    }

    /**
     * Writes the complete credential as one record. If the store reports failure we
     * defensively restore the previous record (or remove a partially-written new one), so
     * a faulty store cannot leave a salt/hash/iterations mismatch behind.
     */
    private fun writeCredential(credential: PinCredential): Boolean {
        val encoded = encodeCredential(credential)
        val previousRecord = readString(KEY_PIN_CREDENTIAL)
        val saved = writeString(KEY_PIN_CREDENTIAL, encoded) &&
            readString(KEY_PIN_CREDENTIAL) == encoded
        if (!saved) {
            if (previousRecord != null) {
                writeString(KEY_PIN_CREDENTIAL, previousRecord)
            } else {
                runCatching { store.remove(KEY_PIN_CREDENTIAL) }
            }
            return false
        }
        removeLegacyKeysBestEffort()
        return true
    }

    private fun removeLegacyKeysBestEffort() {
        listOf(KEY_PIN_SALT, KEY_PIN_HASH, KEY_PIN_ITERATIONS).forEach { key ->
            runCatching { store.remove(key) }
        }
    }

    private fun verifyPin(pin: String, credential: PinCredential): Boolean {
        val actual = runCatching {
            PinHasher.hash(pin, credential.salt, credential.iterations)
        }.getOrNull() ?: return false
        return try {
            MessageDigest.isEqual(actual, credential.hash)
        } finally {
            actual.fill(0)
        }
    }

    /**
     * Shared current-PIN verification path used by both unlocking and PIN changes.
     * Counts failed attempts and activates the 30-second lockout on the fifth failure.
     */
    private fun verifyPinWithLockout(pin: String, credential: PinCredential, now: Long): PinUnlockResult {
        val lockoutUntil = readLong(KEY_LOCKOUT_UNTIL)
        if (lockoutUntil > now) {
            val remaining = lockoutUntil - now
            _lockoutRemainingMillis.value = remaining
            return PinUnlockResult.LockedOut(remaining)
        }
        if (lockoutUntil > 0L) {
            resetFailures()
        }

        if (verifyPin(pin, credential)) {
            resetFailures()
            return PinUnlockResult.Unlocked
        }

        val attempts = readInt(KEY_FAILED_ATTEMPTS) + 1
        if (attempts >= MAX_ATTEMPTS) {
            val until = now + LOCKOUT_DURATION_MILLIS
            writeString(KEY_LOCKOUT_UNTIL, until.toString())
            writeString(KEY_FAILED_ATTEMPTS, "0")
            _lockoutRemainingMillis.value = LOCKOUT_DURATION_MILLIS
            return PinUnlockResult.LockedOut(LOCKOUT_DURATION_MILLIS)
        }
        writeString(KEY_FAILED_ATTEMPTS, attempts.toString())
        _lockoutRemainingMillis.value = 0L
        return PinUnlockResult.Invalid(attemptsRemaining = MAX_ATTEMPTS - attempts)
    }

    private fun lockoutRemainingAt(now: Long): Long {
        val remaining = readLong(KEY_LOCKOUT_UNTIL) - now
        return if (remaining > 0L) remaining else 0L
    }

    private fun currentLockoutRemaining(): Long = lockoutRemainingAt(clock())

    private fun lockoutMessage(remainingMillis: Long): String {
        val seconds = ((remainingMillis + 999L) / 1000L).coerceAtLeast(1L)
        return "Too many failed attempts. Try again in ${seconds}s."
    }

    private fun resetFailures() {
        writeString(KEY_FAILED_ATTEMPTS, "0")
        writeString(KEY_LOCKOUT_UNTIL, "0")
        _lockoutRemainingMillis.value = 0L
    }

    private fun readString(key: String): String? = try {
        store.getString(key)
    } catch (_: Exception) {
        null
    }

    private fun writeString(key: String, value: String): Boolean = try {
        store.putString(key, value)
    } catch (_: Exception) {
        false
    }

    private fun readInt(key: String): Int = readString(key)?.toIntOrNull() ?: 0

    private fun readLong(key: String): Long = readString(key)?.toLongOrNull() ?: 0L

    companion object {
        const val DEFAULT_ITERATIONS = 120_000
        const val MAX_ATTEMPTS = 5
        const val LOCKOUT_DURATION_MILLIS = 30_000L

        private const val CREDENTIAL_VERSION = "v1"
        private const val KEY_PIN_CREDENTIAL = "owner_pin_credential_v1"

        // Legacy three-key format, read-only compatibility.
        private const val KEY_PIN_HASH = "owner_pin_hash_v1"
        private const val KEY_PIN_SALT = "owner_pin_salt_v1"
        private const val KEY_PIN_ITERATIONS = "owner_pin_iterations_v1"

        private const val KEY_FAILED_ATTEMPTS = "owner_pin_failed_attempts_v1"
        private const val KEY_LOCKOUT_UNTIL = "owner_pin_lockout_until_v1"

        private val PIN_REGEX = Regex("^\\d{4,12}$")
    }
}

object OwnerSessionManagerProvider {
    @Volatile
    private var instance: OwnerSessionManager? = null

    fun get(context: Context): OwnerSessionManager {
        return instance ?: synchronized(this) {
            instance ?: LocalOwnerSessionManager(
                store = SecureKeyStoreProvider.get(context.applicationContext)
            ).also { instance = it }
        }
    }
}
