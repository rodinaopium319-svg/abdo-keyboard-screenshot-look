package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "abdo_police_keyboard_settings"
)

class SettingsRepository(private val context: Context) {

    @Volatile
    var cachedSettings: KeyboardSettings = KeyboardSettings()
        private set

    private object Keys {
        val THEME = stringPreferencesKey("theme")
        val TYPING_SPEED_MS = intPreferencesKey("typing_speed_ms")
        val KEYBOARD_HEIGHT_DP = intPreferencesKey("keyboard_height_dp")
        val KEYBOARD_WIDTH_PERCENT = intPreferencesKey("keyboard_width_percent")
        val KEY_SIZE_SCALE = floatPreferencesKey("key_size_scale")
        val FONT_SIZE_SP = floatPreferencesKey("font_size_sp")
        val LETTER_CLARITY = intPreferencesKey("letter_clarity")
        val HAPTIC_ENABLED = booleanPreferencesKey("haptic_enabled")
        val KEY_POPUP_ENABLED = booleanPreferencesKey("key_popup_enabled")
        val CASE_INSENSITIVE_SHORTCUTS = booleanPreferencesKey("case_insensitive_shortcuts")
        val ACTIVE_LANGUAGE = stringPreferencesKey("active_language")
        val AUTO_TYPING_SPEED_MS = intPreferencesKey("auto_typing_speed_ms")
        val FAST_PASTE_ENABLED = booleanPreferencesKey("fast_paste_enabled")
        val FAST_PASTE_MIN_REPEAT = intPreferencesKey("fast_paste_min_repeat")
        val AUTO_SEND_AFTER_PASTE = booleanPreferencesKey("auto_send_after_paste")
        val LIVE_SIMULATION_ENABLED = booleanPreferencesKey("live_simulation_enabled")
        val SECRET_COMMAND_PHRASE = stringPreferencesKey("secret_command_phrase")
    }

    val settingsFlow: Flow<KeyboardSettings> = context.settingsDataStore.data.map { prefs ->
        mapPreferences(prefs).also { cachedSettings = it }
    }

    suspend fun loadOnce(): KeyboardSettings {
        val prefs = context.settingsDataStore.data.first()
        return mapPreferences(prefs).also { cachedSettings = it }
    }

    suspend fun updateSettings(transform: (KeyboardSettings) -> KeyboardSettings) {
        context.settingsDataStore.edit { prefs ->
            val current = mapPreferences(prefs)
            val next = transform(current).sanitized()
            cachedSettings = next
            prefs[Keys.THEME] = next.theme.name
            prefs[Keys.TYPING_SPEED_MS] = next.typingSpeedMs
            prefs[Keys.KEYBOARD_HEIGHT_DP] = next.keyboardHeightDp
            prefs[Keys.KEYBOARD_WIDTH_PERCENT] = next.keyboardWidthPercent
            prefs[Keys.KEY_SIZE_SCALE] = next.keySizeScale
            prefs[Keys.FONT_SIZE_SP] = next.fontSizeSp
            prefs[Keys.LETTER_CLARITY] = next.letterClarity
            prefs[Keys.HAPTIC_ENABLED] = next.hapticEnabled
            prefs[Keys.KEY_POPUP_ENABLED] = next.keyPopupEnabled
            prefs[Keys.CASE_INSENSITIVE_SHORTCUTS] = next.caseInsensitiveShortcuts
            prefs[Keys.ACTIVE_LANGUAGE] = next.activeLanguage.name
            prefs[Keys.AUTO_TYPING_SPEED_MS] = next.autoTypingSpeedMs
            prefs[Keys.FAST_PASTE_ENABLED] = next.fastPasteEnabled
            prefs[Keys.FAST_PASTE_MIN_REPEAT] = next.fastPasteMinRepeatCount
            prefs[Keys.AUTO_SEND_AFTER_PASTE] = next.autoSendAfterPaste
            prefs[Keys.LIVE_SIMULATION_ENABLED] = next.liveSimulationEnabled
            prefs[Keys.SECRET_COMMAND_PHRASE] = next.secretCommandPhrase
        }
    }

    suspend fun resetAppearanceDefaults() {
        updateSettings { current ->
            current.copy(
                keyboardHeightDp = 248,
                keyboardWidthPercent = 100,
                keySizeScale = 1.0f,
                fontSizeSp = 21f,
                letterClarity = 3,
                hapticEnabled = true,
                keyPopupEnabled = true
            )
        }
    }

    private fun mapPreferences(prefs: Preferences): KeyboardSettings {
        val theme = prefs[Keys.THEME]?.let { name ->
            runCatching { KeyboardTheme.valueOf(name) }.getOrNull()
        } ?: KeyboardTheme.DARK

        val language = prefs[Keys.ACTIVE_LANGUAGE]?.let { name ->
            runCatching { KeyboardLanguage.valueOf(name) }.getOrNull()
        } ?: KeyboardLanguage.ARABIC

        return KeyboardSettings(
            theme = theme,
            typingSpeedMs = prefs[Keys.TYPING_SPEED_MS] ?: 25,
            keyboardHeightDp = prefs[Keys.KEYBOARD_HEIGHT_DP] ?: 248,
            keyboardWidthPercent = prefs[Keys.KEYBOARD_WIDTH_PERCENT] ?: 100,
            keySizeScale = prefs[Keys.KEY_SIZE_SCALE] ?: 1.0f,
            fontSizeSp = prefs[Keys.FONT_SIZE_SP] ?: 21f,
            letterClarity = prefs[Keys.LETTER_CLARITY] ?: 3,
            hapticEnabled = prefs[Keys.HAPTIC_ENABLED] ?: true,
            keyPopupEnabled = prefs[Keys.KEY_POPUP_ENABLED] ?: true,
            caseInsensitiveShortcuts = prefs[Keys.CASE_INSENSITIVE_SHORTCUTS] ?: true,
            activeLanguage = language,
            autoTypingSpeedMs = prefs[Keys.AUTO_TYPING_SPEED_MS] ?: 25,
            fastPasteEnabled = prefs[Keys.FAST_PASTE_ENABLED] ?: true,
            fastPasteMinRepeatCount = prefs[Keys.FAST_PASTE_MIN_REPEAT] ?: 10,
            autoSendAfterPaste = prefs[Keys.AUTO_SEND_AFTER_PASTE] ?: false,
            liveSimulationEnabled = prefs[Keys.LIVE_SIMULATION_ENABLED] ?: true,
            secretCommandPhrase = prefs[Keys.SECRET_COMMAND_PHRASE] ?: "Abdo il police"
        ).sanitized()
    }

    private fun KeyboardSettings.sanitized(): KeyboardSettings = copy(
        typingSpeedMs = typingSpeedMs.coerceIn(
            KeyboardSettings.MIN_SPEED_MS,
            KeyboardSettings.MAX_SPEED_MS
        ),
        autoTypingSpeedMs = autoTypingSpeedMs.coerceIn(
            KeyboardSettings.MIN_SPEED_MS,
            KeyboardSettings.MAX_SPEED_MS
        ),
        fastPasteMinRepeatCount = fastPasteMinRepeatCount.coerceIn(
            KeyboardSettings.MIN_PASTE_REPEAT,
            KeyboardSettings.MAX_PASTE_REPEAT
        ),
        keyboardHeightDp = keyboardHeightDp.coerceIn(
            KeyboardSettings.MIN_HEIGHT_DP,
            KeyboardSettings.MAX_HEIGHT_DP
        ),
        keyboardWidthPercent = keyboardWidthPercent.coerceIn(
            KeyboardSettings.MIN_WIDTH_PERCENT,
            KeyboardSettings.MAX_WIDTH_PERCENT
        ),
        keySizeScale = keySizeScale.coerceIn(
            KeyboardSettings.MIN_KEY_SCALE,
            KeyboardSettings.MAX_KEY_SCALE
        ),
        fontSizeSp = fontSizeSp.coerceIn(
            KeyboardSettings.MIN_FONT_SP,
            KeyboardSettings.MAX_FONT_SP
        ),
        letterClarity = letterClarity.coerceIn(1, 3),
        secretCommandPhrase = secretCommandPhrase.trim().ifBlank { "Abdo il police" }
    )
}
