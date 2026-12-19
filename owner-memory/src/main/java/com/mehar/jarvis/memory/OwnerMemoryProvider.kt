package com.mehar.jarvis.memory

import android.content.Context
import com.mehar.jarvis.core.security.OwnerSessionManager
import com.mehar.jarvis.core.security.OwnerSessionManagerProvider

/**
 * Process-wide access to the SQLCipher-backed Owner Memory database. The database is
 * opened lazily and fails closed (null) when secure storage or SQLCipher is unavailable.
 * Every returned store enforces the central Owner authentication gate at call time.
 */
object OwnerMemoryProvider {

    @Volatile
    private var database: OwnerMemoryDatabase? = null

    fun getStoreOrNull(context: Context): OwnerMemoryStore? {
        val appContext = context.applicationContext
        val manager = OwnerSessionManagerProvider.get(appContext)
        return getCleanStore(appContext, manager)
    }

    fun getStoreOrNull(
        context: Context,
        ownerSessionManager: OwnerSessionManager
    ): OwnerMemoryStore? = getCleanStore(context.applicationContext, ownerSessionManager)

    @Synchronized
    private fun databaseOrNull(appContext: Context): OwnerMemoryDatabase? {
        database?.let { return it }
        val opened = OwnerMemoryDatabaseFactory.open(appContext).getOrNull() ?: return null
        database = opened
        return opened
    }

    private fun getCleanStore(
        appContext: Context,
        manager: OwnerSessionManager
    ): OwnerMemoryStore? {
        val db = databaseOrNull(appContext) ?: return null
        return RoomOwnerMemoryStore(
            dao = db.ownerMemoryDao(),
            authorize = { manager.isAuthenticated.value }
        )
    }

    @Synchronized
    fun closeForTests() {
        database?.close()
        database = null
    }
}
