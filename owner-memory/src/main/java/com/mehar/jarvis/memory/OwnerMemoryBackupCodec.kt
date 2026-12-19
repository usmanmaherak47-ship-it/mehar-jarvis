package com.mehar.jarvis.memory

import com.google.gson.Gson
import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class OwnerMemoryBackupPayload(
    val schemaVersion: Int = OwnerMemoryBackupCodec.SCHEMA_VERSION,
    val exportedAtMillis: Long,
    val items: List<OwnerMemoryBackupItem>
)

data class OwnerMemoryBackupItem(
    val category: String,
    val title: String,
    val content: String,
    val updatedAtMillis: Long
)

/**
 * Encrypted `.mjbk` Owner Memory backup envelope.
 *
 * Format: `MJBK1` magic (5 bytes) | PBKDF2 salt (16 bytes) | AES-GCM IV (12 bytes) |
 * AES-256-GCM ciphertext+tag. The passphrase is never stored in the backup, and the plain
 * JSON payload never touches disk.
 */
object OwnerMemoryBackupCodec {
    const val SCHEMA_VERSION = 1
    const val EXTENSION = ".mjbk"
    const val MIN_PASSPHRASE_LENGTH = 4
    const val PBKDF2_ITERATIONS = 120_000
    const val SALT_BYTES = 16
    const val IV_BYTES = 12
    const val TAG_BITS = 128
    const val MAX_BACKUP_BYTES = 8 * 1024 * 1024
    const val MAX_ITEMS = 5_000

    private const val MAGIC = "MJBK1"
    private const val HEADER_BYTES = 5 + SALT_BYTES + IV_BYTES
    private const val MIN_CIPHERTEXT_BYTES = TAG_BITS / 8
    private val gson = Gson()

    fun encrypt(
        items: List<OwnerMemoryItem>,
        passphrase: CharArray,
        exportedAtMillis: Long = System.currentTimeMillis(),
        random: SecureRandom = SecureRandom()
    ): Result<ByteArray> = runCatching {
        require(passphrase.size >= MIN_PASSPHRASE_LENGTH) {
            "Backup passphrase must be at least $MIN_PASSPHRASE_LENGTH characters."
        }
        require(items.size <= MAX_ITEMS) { "Too many memory items for a backup." }

        val payload = OwnerMemoryBackupPayload(
            schemaVersion = SCHEMA_VERSION,
            exportedAtMillis = exportedAtMillis,
            items = items.map { item ->
                OwnerMemoryBackupItem(
                    category = item.category.name,
                    title = item.title,
                    content = item.content,
                    updatedAtMillis = item.updatedAtMillis
                )
            }
        )
        val plaintext = gson.toJson(payload).toByteArray(Charsets.UTF_8)
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val keyBytes = deriveKeyBytes(passphrase, salt, PBKDF2_ITERATIONS)
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.ENCRYPT_MODE,
                SecretKeySpec(keyBytes, "AES"),
                GCMParameterSpec(TAG_BITS, iv)
            )
            val ciphertext = cipher.doFinal(plaintext)
            plaintext.fill(0)
            ByteArrayOutputStream(HEADER_BYTES + ciphertext.size).use { out ->
                out.write(MAGIC.toByteArray(Charsets.US_ASCII))
                out.write(salt)
                out.write(iv)
                out.write(ciphertext)
                val result = out.toByteArray()
                require(result.size <= MAX_BACKUP_BYTES) { "Backup exceeds maximum size." }
                result
            }
        } finally {
            keyBytes.fill(0)
        }
    }

    fun decrypt(
        backupBytes: ByteArray,
        passphrase: CharArray
    ): Result<List<OwnerMemoryItem>> = runCatching {
        require(passphrase.size >= MIN_PASSPHRASE_LENGTH) {
            "Backup passphrase must be at least $MIN_PASSPHRASE_LENGTH characters."
        }
        require(backupBytes.size in (HEADER_BYTES + MIN_CIPHERTEXT_BYTES)..MAX_BACKUP_BYTES) {
            "Backup file is invalid or too large."
        }
        val magic = String(backupBytes, 0, MAGIC.length, Charsets.US_ASCII)
        require(magic == MAGIC) { "Unsupported or corrupted backup file." }

        val salt = backupBytes.copyOfRange(MAGIC.length, MAGIC.length + SALT_BYTES)
        val ivStart = MAGIC.length + SALT_BYTES
        val iv = backupBytes.copyOfRange(ivStart, ivStart + IV_BYTES)
        val ciphertext = backupBytes.copyOfRange(ivStart + IV_BYTES, backupBytes.size)

        val keyBytes = deriveKeyBytes(passphrase, salt, PBKDF2_ITERATIONS)
        val plaintext = try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(keyBytes, "AES"),
                GCMParameterSpec(TAG_BITS, iv)
            )
            cipher.doFinal(ciphertext)
        } finally {
            keyBytes.fill(0)
        }

        try {
            val json = String(plaintext, Charsets.UTF_8)
            val payload = gson.fromJson(json, OwnerMemoryBackupPayload::class.java)
                ?: error("Backup payload is empty.")
            require(payload.schemaVersion == SCHEMA_VERSION) {
                "Unsupported backup schema version."
            }
            require(payload.items.size <= MAX_ITEMS) { "Backup contains too many items." }
            payload.items.map { item ->
                val title = RoomOwnerMemoryStore.normalizeTitle(item.title)
                val content = RoomOwnerMemoryStore.normalizeContent(item.content)
                require(title.isNotEmpty() && content.isNotEmpty()) {
                    "Backup contains an empty memory item."
                }
                OwnerMemoryItem(
                    id = 0L,
                    category = OwnerMemoryCategory.valueOf(item.category),
                    title = title,
                    content = content,
                    updatedAtMillis = item.updatedAtMillis.takeIf { it > 0L }
                        ?: payload.exportedAtMillis
                )
            }
        } finally {
            plaintext.fill(0)
        }
    }

    private fun deriveKeyBytes(passphrase: CharArray, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(passphrase, salt, iterations, 256)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(spec)
                .encoded
        } finally {
            spec.clearPassword()
        }
    }

    fun encodeBase64(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)
}
