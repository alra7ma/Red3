package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "custom_counters",
    indices = [Index(value = ["counterKey"], unique = true)],
)
data class CustomCounterEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val counterKey: String,
    val name: String,
    val url: String,
    val cssSelector: String = "",
    val includeInParallel: Boolean = true,
    val createdAtMs: Long = System.currentTimeMillis(),
)
