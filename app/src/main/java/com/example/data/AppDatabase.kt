package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [ShortcutEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun shortcutDao(): ShortcutDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        @Volatile
        private var INSTANCE_APP_CTX: Context? = null

        fun getInstance(context: Context): AppDatabase {
            val appCtx = context.applicationContext ?: context
            val existing = INSTANCE
            if (existing != null && INSTANCE_APP_CTX === appCtx) {
                return existing
            }
            return synchronized(this) {
                val rechecked = INSTANCE
                if (rechecked != null && INSTANCE_APP_CTX === appCtx) {
                    rechecked
                } else {
                    Room.databaseBuilder(
                        appCtx,
                        AppDatabase::class.java,
                        "abdo_police_keyboard.db"
                    ).build().also {
                        INSTANCE = it
                        INSTANCE_APP_CTX = appCtx
                    }
                }
            }
        }
    }
}
