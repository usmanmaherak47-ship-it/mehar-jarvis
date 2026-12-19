package com.mehar.jarvis.memory

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.mehar.jarvis.core.database.EncryptedDatabaseKeyProvider
import com.mehar.jarvis.core.database.SqlCipherSupport
import com.mehar.jarvis.core.security.SecureKeyStoreProvider

/**
 * Room database stored in a SQLCipher-encrypted file. The passphrase is a random 256-bit
 * key persisted in Android-Keystore-backed EncryptedSharedPreferences. Opening fails closed
 * if secure storage or the SQLCipher native library is unavailable.
 */
@Database(entities = [OwnerMemoryEntity::class], version = 1, exportSchema = false)
abstract class OwnerMemoryDatabase : RoomDatabase() {
    abstract fun ownerMemoryDao(): OwnerMemoryDao
}

object OwnerMemoryDatabaseFactory {
    const val DATABASE_NAME = "mehar_owner_memory.db"

    fun open(context: Context): Result<OwnerMemoryDatabase> = runCatching {
        val appContext = context.applicationContext
        val keyStore = SecureKeyStoreProvider.get(appContext)
        val key = EncryptedDatabaseKeyProvider(keyStore).getOrCreateKey().getOrThrow()
        try {
            val factory = SqlCipherSupport.createFactory(key).getOrThrow()
            Room.databaseBuilder(appContext, OwnerMemoryDatabase::class.java, DATABASE_NAME)
                .openHelperFactory(factory)
                .build()
        } finally {
            EncryptedDatabaseKeyProvider.zeroize(key)
        }
    }
}
