package com.mehar.jarvis.memory

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface OwnerMemoryDao {

    @Query("SELECT * FROM owner_memories ORDER BY updatedAtMillis DESC, id DESC")
    fun observeAll(): Flow<List<OwnerMemoryEntity>>

    @Query("SELECT * FROM owner_memories ORDER BY updatedAtMillis DESC, id DESC")
    suspend fun getAll(): List<OwnerMemoryEntity>

    @Query(
        "SELECT * FROM owner_memories WHERE title LIKE '%' || :query || '%' " +
            "OR content LIKE '%' || :query || '%' ORDER BY updatedAtMillis DESC, id DESC LIMIT :limit"
    )
    suspend fun search(query: String, limit: Int): List<OwnerMemoryEntity>

    @Query(
        "SELECT * FROM owner_memories WHERE category IN (:categories) " +
            "ORDER BY updatedAtMillis DESC, id DESC LIMIT :limit"
    )
    suspend fun recentInCategories(categories: List<String>, limit: Int): List<OwnerMemoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: OwnerMemoryEntity): Long

    @Query("DELETE FROM owner_memories WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM owner_memories WHERE category = :category")
    suspend fun clearCategory(category: String)

    @Query("SELECT COUNT(*) FROM owner_memories")
    suspend fun count(): Int
}
