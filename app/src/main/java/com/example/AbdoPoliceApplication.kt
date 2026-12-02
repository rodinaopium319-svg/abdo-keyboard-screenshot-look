package com.example

import android.app.Application
import com.example.autotyper.ScriptManager
import com.example.autotyper.TypingController
import com.example.data.AppDatabase
import com.example.data.SettingsRepository
import com.example.data.ShortcutRepository

class AbdoPoliceApplication : Application() {

    val database: AppDatabase by lazy { AppDatabase.getInstance(this) }
    val shortcutRepository: ShortcutRepository by lazy {
        ShortcutRepository(database.shortcutDao())
    }
    val settingsRepository: SettingsRepository by lazy {
        SettingsRepository(this)
    }
    val scriptManager: ScriptManager by lazy {
        ScriptManager(this)
    }
    val typingController: TypingController by lazy {
        TypingController(scriptManager, settingsRepository)
    }
}
