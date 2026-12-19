package com.mehar.jarvis.memory

import android.content.Context
import android.net.Uri
import com.mehar.jarvis.core.RedactingLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream

enum class RestoreMode {
    /** Insert restored items as new rows, keeping existing memories. */
    MERGE,
    /** Replace all rows in every category present in the backup. */
    REPLACE_TOUCHED_CATEGORIES
}

/**
 * Storage Access Framework export/restore for Owner Memory `.mjbk` backups. Uses the
 * encrypted [OwnerMemoryBackupCodec]; the passphrase and plaintext are never logged.
 */
class OwnerMemoryBackupManager(
    private val store: OwnerMemoryStore,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {

    suspend fun exportToUri(
        context: Context,
        uri: Uri,
        passphrase: CharArray
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val items = store.exportAll()
            val encrypted = OwnerMemoryBackupCodec.encrypt(
                items = items,
                passphrase = passphrase,
                exportedAtMillis = clock()
            ).getOrThrow()
            val resolver = context.applicationContext.contentResolver
            val stream = resolver.openOutputStream(uri, "wt")
                ?: error("Unable to open the selected backup file for writing.")
            stream.use { output ->
                output.write(encrypted)
                output.flush()
            }
            items.size
        }.recoverCatching { error ->
            throw IllegalStateException("Backup export failed: ${safeMessage(error)}")
        }
    }

    suspend fun restoreFromUri(
        context: Context,
        uri: Uri,
        passphrase: CharArray,
        mode: RestoreMode = RestoreMode.MERGE
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.applicationContext.contentResolver
            val stream = resolver.openInputStream(uri)
                ?: error("Unable to open the selected backup file.")
            val bytes = stream.use { readBounded(it, OwnerMemoryBackupCodec.MAX_BACKUP_BYTES + 1) }
            require(bytes.size <= OwnerMemoryBackupCodec.MAX_BACKUP_BYTES) {
                "Backup file exceeds maximum allowed size."
            }
            val restored = OwnerMemoryBackupCodec.decrypt(bytes, passphrase).getOrThrow()
            if (mode == RestoreMode.REPLACE_TOUCHED_CATEGORIES) {
                restored.map { it.category }.distinct().forEach { category ->
                    store.clearCategory(category)
                }
            }
            restored.forEach { item ->
                store.upsert(item.copy(id = 0L))
            }
            restored.size
        }.recoverCatching { error ->
            throw IllegalStateException("Backup restore failed: ${safeMessage(error)}")
        }
    }

    private fun safeMessage(error: Throwable): String {
        val raw = error.message ?: error.javaClass.simpleName
        return RedactingLogger.redact(raw).take(240)
    }

    companion object {
        fun readBounded(input: InputStream, maxBytes: Int): ByteArray {
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(8_192)
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                if (total > maxBytes) {
                    out.write(buffer, 0, read)
                    break
                }
                out.write(buffer, 0, read)
            }
            return out.toByteArray()
        }
    }
}
