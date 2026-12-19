package com.mehar.jarvis.memory

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Room-backed [OwnerMemoryStore]. All access can be gated by an [authorize] predicate so
 * UI layers can require [com.mehar.jarvis.core.security.OwnerSessionManager.isAuthenticated]
 * before any Owner Memory read, write, export or prompt-context query.
 */
class RoomOwnerMemoryStore(
    private val dao: OwnerMemoryDao,
    private val authorize: () -> Boolean = { true },
    private val clock: () -> Long = { System.currentTimeMillis() }
) : OwnerMemoryStore {

    override fun observeAll(): Flow<List<OwnerMemoryItem>> =
        dao.observeAll().map { entities ->
            // Fail closed with an empty list instead of crashing a UI collector after lock.
            if (authorize()) entities.map(::toItem) else emptyList()
        }

    override suspend fun search(query: String): List<OwnerMemoryItem> {
        requireAuthorized()
        val clean = query.trim().take(MAX_QUERY_LENGTH)
        val rows = if (clean.isEmpty()) {
            dao.getAll().take(MAX_SEARCH_RESULTS)
        } else {
            dao.search(clean, MAX_SEARCH_RESULTS)
        }
        return rows.map(::toItem)
    }

    override suspend fun exportAll(): List<OwnerMemoryItem> {
        requireAuthorized()
        return dao.getAll()
            .take(OwnerMemoryBackupCodec.MAX_ITEMS)
            .map(::toItem)
    }

    override suspend fun upsert(item: OwnerMemoryItem): Long {
        requireAuthorized()
        val title = normalizeTitle(item.title)
        val content = normalizeContent(item.content)
        require(title.isNotEmpty()) { "Memory title must not be empty." }
        require(content.isNotEmpty()) { "Memory content must not be empty." }
        val normalized = item.copy(
            id = if (item.id < 0L) 0L else item.id,
            title = title,
            content = content,
            updatedAtMillis = if (item.updatedAtMillis > 0L) item.updatedAtMillis else clock()
        )
        return dao.upsert(toEntity(normalized))
    }

    override suspend fun delete(id: Long) {
        requireAuthorized()
        if (id > 0L) dao.deleteById(id)
    }

    override suspend fun clearCategory(category: OwnerMemoryCategory) {
        requireAuthorized()
        dao.clearCategory(category.name)
    }

    override suspend fun buildPromptContext(queryHint: String): String {
        requireAuthorized()
        val categories = listOf(
            OwnerMemoryCategory.OWNER_PROFILE,
            OwnerMemoryCategory.PERSONAL_PREFERENCES,
            OwnerMemoryCategory.IMPORTANT_INSTRUCTIONS,
            OwnerMemoryCategory.ACTIVE_PROJECTS,
            OwnerMemoryCategory.CUSTOM_AI_BEHAVIOR
        ).map { it.name }

        val recent = dao.recentInCategories(categories, MAX_PROMPT_ITEMS)
        val hint = queryHint.trim().take(MAX_QUERY_LENGTH)
        val matched = if (hint.isEmpty()) emptyList() else dao.search(hint, MAX_PROMPT_ITEMS)

        val combined = (recent + matched)
            .distinctBy { it.id }
            .take(MAX_PROMPT_ITEMS)
        if (combined.isEmpty()) return ""

        val builder = StringBuilder()
        builder.append("Owner Memory context (local encrypted device vault):\n")
        for (entity in combined) {
            val line = "[${entity.category}] ${entity.title}: ${entity.content}"
            if (builder.length + line.length + 1 > MAX_PROMPT_CONTEXT_CHARS) break
            builder.append(line).append('\n')
        }
        return builder.toString().trim()
    }

    private fun requireAuthorized() {
        check(authorize()) { "Owner session is locked; authenticate to access Owner Memory." }
    }

    private fun toItem(entity: OwnerMemoryEntity): OwnerMemoryItem = OwnerMemoryItem(
        id = entity.id,
        category = runCatching { OwnerMemoryCategory.valueOf(entity.category) }
            .getOrDefault(OwnerMemoryCategory.LONG_TERM_MEMORY),
        title = entity.title,
        content = entity.content,
        updatedAtMillis = entity.updatedAtMillis
    )

    private fun toEntity(item: OwnerMemoryItem): OwnerMemoryEntity = OwnerMemoryEntity(
        id = item.id,
        category = item.category.name,
        title = item.title,
        content = item.content,
        updatedAtMillis = item.updatedAtMillis
    )

    companion object {
        const val MAX_TITLE_LENGTH = 160
        const val MAX_CONTENT_LENGTH = 8_000
        const val MAX_QUERY_LENGTH = 200
        const val MAX_SEARCH_RESULTS = 100
        const val MAX_PROMPT_ITEMS = 12
        const val MAX_PROMPT_CONTEXT_CHARS = 4_000

        fun normalizeTitle(raw: String): String =
            raw.replace(Regex("\\s+"), " ").trim().take(MAX_TITLE_LENGTH)

        fun normalizeContent(raw: String): String = raw.trim().take(MAX_CONTENT_LENGTH)
    }
}
