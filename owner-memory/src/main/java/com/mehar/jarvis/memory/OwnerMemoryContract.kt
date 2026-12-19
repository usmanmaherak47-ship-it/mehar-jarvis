package com.mehar.jarvis.memory

import kotlinx.coroutines.flow.Flow

enum class OwnerMemoryCategory {
    OWNER_PROFILE,
    PERSONAL_PREFERENCES,
    PREVIOUS_CONVERSATIONS,
    LONG_TERM_MEMORY,
    ACTIVE_PROJECTS,
    IMPORTANT_INSTRUCTIONS,
    KNOWLEDGE_AND_NOTES,
    TASK_HISTORY,
    CUSTOM_AI_BEHAVIOR
}

data class OwnerMemoryItem(
    val id: Long = 0L,
    val category: OwnerMemoryCategory,
    val title: String,
    val content: String,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

interface OwnerMemoryStore {
    fun observeAll(): Flow<List<OwnerMemoryItem>>
    suspend fun search(query: String): List<OwnerMemoryItem>

    /** Returns every stored memory (bounded by the backup codec limit) for encrypted export. */
    suspend fun exportAll(): List<OwnerMemoryItem> = search("")

    suspend fun upsert(item: OwnerMemoryItem): Long
    suspend fun delete(id: Long)
    suspend fun clearCategory(category: OwnerMemoryCategory)
    suspend fun buildPromptContext(queryHint: String = ""): String
}
