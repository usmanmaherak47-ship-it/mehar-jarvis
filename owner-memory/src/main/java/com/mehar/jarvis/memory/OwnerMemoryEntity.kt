package com.mehar.jarvis.memory

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "owner_memories",
    indices = [
        Index(value = ["category"]),
        Index(value = ["updatedAtMillis"])
    ]
)
data class OwnerMemoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val category: String,
    val title: String,
    val content: String,
    val updatedAtMillis: Long
)
