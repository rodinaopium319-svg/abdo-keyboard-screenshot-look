package com.example.autotyper

import com.example.data.KeyboardLanguage
import com.example.ime.KeyAction
import com.example.ime.KeyboardLayouts
import com.example.ime.KeyboardPage

data class SimulatedKeyTarget(
    val language: KeyboardLanguage,
    val page: KeyboardPage,
    val matchLabel: String?,
    val isSpace: Boolean = false,
    val isEnter: Boolean = false
)

interface KeyboardSimulationSink {
    fun onSimulateKey(target: SimulatedKeyTarget, durationMs: Long)
    fun onSimulatePasteEffect(durationMs: Long)
    fun onClearSimulation()
}

object KeyboardSimulationController {

    private val arabicNormalizedMap = mapOf(
        "أ" to "ا",
        "إ" to "ا",
        "آ" to "ا",
        "ٱ" to "ا",
        "ئ" to "ء",
        "لأ" to "لا",
        "لإ" to "لا",
        "لآ" to "لا",
        "گ" to "ك"
    )

    private val arabicIndicDigits = mapOf(
        "٠" to "0",
        "١" to "1",
        "٢" to "2",
        "٣" to "3",
        "٤" to "4",
        "٥" to "5",
        "٦" to "6",
        "٧" to "7",
        "٨" to "8",
        "٩" to "9"
    )

    private val symbols1Set: Set<String> by lazy {
        KeyboardLayouts.buildRows(KeyboardLanguage.ENGLISH, KeyboardPage.SYMBOLS_1, com.example.ime.ShiftState.OFF, "return")
            .flatten()
            .mapNotNull { (it.action as? KeyAction.CharKey)?.output }
            .toSet() + setOf("؛", "؟", "،")
    }

    private val symbols2Set: Set<String> by lazy {
        KeyboardLayouts.buildRows(KeyboardLanguage.ENGLISH, KeyboardPage.SYMBOLS_2, com.example.ime.ShiftState.OFF, "return")
            .flatten()
            .mapNotNull { (it.action as? KeyAction.CharKey)?.output }
            .toSet()
    }

    private val arabicLettersSet: Set<String> by lazy {
        KeyboardLayouts.buildRows(KeyboardLanguage.ARABIC, KeyboardPage.LETTERS, com.example.ime.ShiftState.OFF, "إدخال")
            .flatten()
            .mapNotNull { (it.action as? KeyAction.CharKey)?.output }
            .toSet()
    }

    /**
     * Resolves any emitted script unit into the exact keycap target on the iPhone keyboard layout.
     * Returns null for non-keycap units (e.g. emojis or Arabic diacritics), which gently trigger
     * a neutral spacebar pulse rather than a fake unrelated key press.
     */
    fun resolveTarget(
        unit: String,
        preferredLanguage: KeyboardLanguage
    ): SimulatedKeyTarget? {
        if (unit.isEmpty()) return null

        if (unit == " " || unit == "\t") {
            return SimulatedKeyTarget(
                language = preferredLanguage,
                page = KeyboardPage.LETTERS,
                matchLabel = null,
                isSpace = true
            )
        }

        if (unit == "\n" || unit == "\r") {
            return SimulatedKeyTarget(
                language = preferredLanguage,
                page = KeyboardPage.LETTERS,
                matchLabel = null,
                isEnter = true
            )
        }

        val mappedArabic = arabicNormalizedMap[unit] ?: unit
        if (mappedArabic in arabicLettersSet) {
            return SimulatedKeyTarget(
                language = KeyboardLanguage.ARABIC,
                page = KeyboardPage.LETTERS,
                matchLabel = mappedArabic
            )
        }

        val ch = unit[0]
        if (unit.length == 1 && ch in 'A'..'Z' || unit.length == 1 && ch in 'a'..'z') {
            return SimulatedKeyTarget(
                language = KeyboardLanguage.ENGLISH,
                page = KeyboardPage.LETTERS,
                matchLabel = unit.lowercase()
            )
        }

        val digitOrPunct = arabicIndicDigits[unit] ?: unit
        if (digitOrPunct in symbols1Set) {
            return SimulatedKeyTarget(
                language = preferredLanguage,
                page = KeyboardPage.SYMBOLS_1,
                matchLabel = digitOrPunct
            )
        }

        if (digitOrPunct in symbols2Set) {
            return SimulatedKeyTarget(
                language = preferredLanguage,
                page = KeyboardPage.SYMBOLS_2,
                matchLabel = digitOrPunct
            )
        }

        return null
    }

    fun computeHighlightDurationMs(typingIntervalMs: Long): Long {
        return (typingIntervalMs * 0.72f).toLong().coerceIn(16L, 95L)
    }
}
