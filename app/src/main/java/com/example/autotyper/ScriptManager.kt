package com.example.autotyper

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.engine.TextUnitSplitter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private val Context.autoScriptDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "abdo_police_auto_script"
)

data class AutoScriptState(
    val scriptText: String = "",
    val pausedUnitIndex: Int = 0,
    val totalUnits: Int = 0,
    val lastSavedAt: Long = 0L
) {
    val hasScript: Boolean get() = scriptText.isNotEmpty()
    val progressFraction: Float
        get() = if (totalUnits <= 0) 0f else (pausedUnitIndex.toFloat() / totalUnits.toFloat()).coerceIn(0f, 1f)
}

class ScriptManager(private val context: Context) {

    private val mutex = Mutex()

    @Volatile
    var cachedState: AutoScriptState = AutoScriptState()
        private set

    private object Keys {
        val SCRIPT_TEXT = stringPreferencesKey("script_text")
        val PAUSED_UNIT_INDEX = intPreferencesKey("paused_unit_index")
        val TOTAL_UNITS = intPreferencesKey("total_units")
        val LAST_SAVED_AT = longPreferencesKey("last_saved_at")
    }

    val scriptFlow: Flow<AutoScriptState> = context.autoScriptDataStore.data.map { prefs ->
        mapPrefs(prefs).also { cachedState = it }
    }

    suspend fun loadOnce(): AutoScriptState = mutex.withLock {
        val prefs = context.autoScriptDataStore.data.first()
        mapPrefs(prefs).also { cachedState = it }
    }

    suspend fun saveScript(text: String, resetProgressIfChanged: Boolean = true) = mutex.withLock {
        val unitsCount = TextUnitSplitter.splitCodePoints(text).size
        val now = System.currentTimeMillis()
        context.autoScriptDataStore.edit { prefs ->
            val prevText = prefs[Keys.SCRIPT_TEXT] ?: ""
            val prevIdx = prefs[Keys.PAUSED_UNIT_INDEX] ?: 0
            val nextIdx = if (resetProgressIfChanged && prevText != text) {
                0
            } else {
                prevIdx.coerceIn(0, unitsCount)
            }
            prefs[Keys.SCRIPT_TEXT] = text
            prefs[Keys.PAUSED_UNIT_INDEX] = nextIdx
            prefs[Keys.TOTAL_UNITS] = unitsCount
            prefs[Keys.LAST_SAVED_AT] = now
            cachedState = AutoScriptState(
                scriptText = text,
                pausedUnitIndex = nextIdx,
                totalUnits = unitsCount,
                lastSavedAt = now
            )
        }
    }

    suspend fun updatePausedIndex(unitIndex: Int) = mutex.withLock {
        context.autoScriptDataStore.edit { prefs ->
            val currentText = prefs[Keys.SCRIPT_TEXT] ?: cachedState.scriptText
            val total = TextUnitSplitter.splitCodePoints(currentText).size
            val clamped = unitIndex.coerceIn(0, total)
            prefs[Keys.PAUSED_UNIT_INDEX] = clamped
            prefs[Keys.TOTAL_UNITS] = total
            cachedState = cachedState.copy(
                scriptText = currentText,
                pausedUnitIndex = clamped,
                totalUnits = total
            )
        }
    }

    private fun mapPrefs(prefs: Preferences): AutoScriptState {
        val text = prefs[Keys.SCRIPT_TEXT] ?: ""
        val total = prefs[Keys.TOTAL_UNITS] ?: TextUnitSplitter.splitCodePoints(text).size
        val idx = (prefs[Keys.PAUSED_UNIT_INDEX] ?: 0).coerceIn(0, total)
        val savedAt = prefs[Keys.LAST_SAVED_AT] ?: 0L
        return AutoScriptState(
            scriptText = text,
            pausedUnitIndex = idx,
            totalUnits = total,
            lastSavedAt = savedAt
        )
    }
}
