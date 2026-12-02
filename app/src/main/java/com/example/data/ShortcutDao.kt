package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ShortcutDao {

    @Query("SELECT * FROM shortcuts ORDER BY updatedAt DESC, id DESC")
    fun observeAll(): Flow<List<ShortcutEntity>>

    @Query("SELECT * FROM shortcuts WHERE isEnabled = 1")
    suspend fun getAllEnabledOnce(): List<ShortcutEntity>

    @Query("SELECT * FROM shortcuts ORDER BY updatedAt DESC, id DESC")
    suspend fun getAllOnce(): List<ShortcutEntity>

    @Query("SELECT * FROM shortcuts WHERE trigger = :trigger LIMIT 1")
    suspend fun findByTrigger(trigger: String): ShortcutEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrReplace(shortcut: ShortcutEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrReplaceAll(shortcuts: List<ShortcutEntity>)

    @Update
    suspend fun update(shortcut: ShortcutEntity)

    @Query("UPDATE shortcuts SET isEnabled = :enabled, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM shortcuts WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM shortcuts")
    suspend fun deleteAll()
}
