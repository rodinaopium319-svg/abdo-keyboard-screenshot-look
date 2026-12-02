package com.example.data

enum class KeyboardTheme {
    DARK,
    LIGHT
}

enum class KeyboardLanguage {
    ARABIC,
    ENGLISH
}

data class KeyboardSettings(
    val theme: KeyboardTheme = KeyboardTheme.DARK,
    val typingSpeedMs: Int = 25,
    val keyboardHeightDp: Int = 248,
    val keyboardWidthPercent: Int = 100,
    val keySizeScale: Float = 1.0f,
    val fontSizeSp: Float = 21f,
    val letterClarity: Int = 3, // 1 = Light, 2 = Medium, 3 = Crisp Bold
    val hapticEnabled: Boolean = true,
    val keyPopupEnabled: Boolean = true,
    val caseInsensitiveShortcuts: Boolean = true,
    val activeLanguage: KeyboardLanguage = KeyboardLanguage.ARABIC,
    val autoTypingSpeedMs: Int = 25,
    val fastPasteEnabled: Boolean = true,
    val fastPasteMinRepeatCount: Int = 10,
    val autoSendAfterPaste: Boolean = false,
    val liveSimulationEnabled: Boolean = true,
    val secretCommandPhrase: String = "Abdo il police"
) {
    companion object {
        val SPEED_PRESETS_MS = listOf(20, 25, 30, 40, 50, 100)
        val PASTE_THRESHOLD_PRESETS = listOf(10, 20, 30)
        const val MIN_SPEED_MS = 1
        const val MAX_SPEED_MS = 2000
        const val MIN_PASTE_REPEAT = 2
        const val MAX_PASTE_REPEAT = 500
        const val MIN_HEIGHT_DP = 190
        const val MAX_HEIGHT_DP = 340
        const val MIN_WIDTH_PERCENT = 75
        const val MAX_WIDTH_PERCENT = 100
        const val MIN_KEY_SCALE = 0.80f
        const val MAX_KEY_SCALE = 1.15f
        const val MIN_FONT_SP = 14f
        const val MAX_FONT_SP = 28f
    }
}
