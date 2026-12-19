package com.mehar.jarvis.memory

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomOwnerMemoryStoreTest {

    private class FakeDao : OwnerMemoryDao {
        private val rows = MutableStateFlow<List<OwnerMemoryEntity>>(emptyList())
        private var nextId = 1L

        override fun observeAll(): Flow<List<OwnerMemoryEntity>> = rows

        override suspend fun getAll(): List<OwnerMemoryEntity> = rows.value

        override suspend fun search(query: String, limit: Int): List<OwnerMemoryEntity> =
            rows.value.filter {
                it.title.contains(query, ignoreCase = true) ||
                    it.content.contains(query, ignoreCase = true)
            }.take(limit)

        override suspend fun recentInCategories(
            categories: List<String>,
            limit: Int
        ): List<OwnerMemoryEntity> =
            rows.value.filter { it.category in categories }.take(limit)

        override suspend fun upsert(entity: OwnerMemoryEntity): Long {
            val id = if (entity.id == 0L) nextId++ else entity.id
            val stored = entity.copy(id = id)
            rows.value = rows.value.filterNot { it.id == id } + stored
            return id
        }

        override suspend fun deleteById(id: Long) {
            rows.value = rows.value.filterNot { it.id == id }
        }

        override suspend fun clearCategory(category: String) {
            rows.value = rows.value.filterNot { it.category == category }
        }

        override suspend fun count(): Int = rows.value.size
    }

    @Test
    fun upsertSearchAndPromptContextWorkWhenAuthorized() = runBlocking {
        val store = RoomOwnerMemoryStore(FakeDao(), authorize = { true }, clock = { 42L })
        val id = store.upsert(
            OwnerMemoryItem(
                category = OwnerMemoryCategory.OWNER_PROFILE,
                title = "  My   Profile ",
                content = "  Name: Mehar  ",
                updatedAtMillis = 0L
            )
        )
        assertEquals(1L, id)
        assertEquals(listOf("My Profile"), store.exportAll().map { it.title })
        assertEquals("My Profile", store.search("")[0].title)
        assertEquals(42L, store.search("mehar")[0].updatedAtMillis)
        assertEquals(1, store.search("PROFILE").size)
        assertTrue(store.buildPromptContext("").contains("My Profile"))
    }

    @Test
    fun rejectsEmptyMemoryContent() = runBlocking {
        val store = RoomOwnerMemoryStore(FakeDao())
        val result = runCatching {
            store.upsert(
                OwnerMemoryItem(
                    category = OwnerMemoryCategory.KNOWLEDGE_AND_NOTES,
                    title = "Valid",
                    content = "   "
                )
            )
        }
        assertTrue(result.isFailure)
    }

    @Test
    fun clearCategoryAndDeleteRemoveOnlyTargetRows() = runBlocking {
        val store = RoomOwnerMemoryStore(FakeDao())
        val a = store.upsert(
            OwnerMemoryItem(category = OwnerMemoryCategory.LONG_TERM_MEMORY, title = "A", content = "one")
        )
        store.upsert(
            OwnerMemoryItem(category = OwnerMemoryCategory.ACTIVE_PROJECTS, title = "B", content = "two")
        )
        store.delete(a)
        assertEquals(listOf("B"), store.search("").map { it.title })
        store.clearCategory(OwnerMemoryCategory.ACTIVE_PROJECTS)
        assertTrue(store.search("").isEmpty())
    }

    @Test
    fun lockedOwnerSessionBlocksReadsWritesAndContext() = runBlocking {
        var unlocked = false
        val store = RoomOwnerMemoryStore(FakeDao(), authorize = { unlocked })
        assertFalse(runCatching { store.search("") }.isSuccess)
        assertFalse(
            runCatching {
                store.upsert(
                    OwnerMemoryItem(
                        category = OwnerMemoryCategory.OWNER_PROFILE,
                        title = "X",
                        content = "Y"
                    )
                )
            }.isSuccess
        )
        assertFalse(runCatching { store.buildPromptContext("x") }.isSuccess)

        unlocked = true
        store.upsert(
            OwnerMemoryItem(category = OwnerMemoryCategory.OWNER_PROFILE, title = "X", content = "Y")
        )
        assertEquals(1, store.search("").size)
    }

    @Test
    fun promptContextIsBounded() = runBlocking {
        val dao = FakeDao()
        val store = RoomOwnerMemoryStore(dao)
        repeat(30) { index ->
            store.upsert(
                OwnerMemoryItem(
                    category = OwnerMemoryCategory.IMPORTANT_INSTRUCTIONS,
                    title = "Rule $index",
                    content = "A".repeat(1_000)
                )
            )
        }
        val context = store.buildPromptContext("")
        assertTrue(context.length <= RoomOwnerMemoryStore.MAX_PROMPT_CONTEXT_CHARS + 200)
        assertTrue(context.lines().count { it.startsWith("[IMPORTANT_INSTRUCTIONS]") } <= RoomOwnerMemoryStore.MAX_PROMPT_ITEMS)
    }
}
