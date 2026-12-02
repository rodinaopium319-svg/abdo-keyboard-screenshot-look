package com.example.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "shortcuts",
    indices = [Index(value = ["trigger"], unique = true)]
)
data class ShortcutEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val trigger: String,
    val replacement: String,
    val isEnabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
