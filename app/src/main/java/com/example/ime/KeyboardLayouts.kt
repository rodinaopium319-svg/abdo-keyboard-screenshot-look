package com.example.ime

import com.example.data.KeyboardLanguage

enum class KeyboardPage {
    LETTERS,
    SYMBOLS_1,
    SYMBOLS_2,
    EMOJI
}

enum class ShiftState {
    OFF,
    SINGLE,
    CAPS_LOCK
}

sealed interface KeyAction {
    data class CharKey(
        val label: String,
        val output: String = label,
        val alternates: List<String> = emptyList()
    ) : KeyAction

    data object Shift : KeyAction
    data object Backspace : KeyAction
    data object Paste : KeyAction
    data object FastLaugh : KeyAction
    data object ToggleSymbols : KeyAction
    data object ToggleMoreSymbols : KeyAction
    data object ToggleLanguage : KeyAction
    data object Space : KeyAction
    data object Enter : KeyAction
}

data class KeySpec(
    val action: KeyAction,
    val label: String,
    val weight: Float = 1f,
    val isModifier: Boolean = false,
    val hint: String = ""
)

object KeyboardLayouts {

    const val LAUGH_INSERT_TEXT = "هههههههههههههههههههههههههههههههههههههههههههههههههه"

    private val arabicAlternates: Map<String, List<String>> = mapOf(
        "ا" to listOf("ا", "أ", "إ", "آ", "ٱ"),
        "ء" to listOf("ء", "ئ", "ؤ"),
        "ه" to listOf("ه", "ة"),
        "ت" to listOf("ت", "ة"),
        "ى" to listOf("ى", "ي"),
        "ي" to listOf("ي", "ى", "ئ"),
        "و" to listOf("و", "ؤ"),
        "لا" to listOf("لا", "لأ", "لإ", "لآ"),
        "ك" to listOf("ك", "گ"),
        "1" to listOf("1", "١"),
        "2" to listOf("2", "٢"),
        "3" to listOf("3", "٣"),
        "4" to listOf("4", "٤"),
        "5" to listOf("5", "٥"),
        "6" to listOf("6", "٦"),
        "7" to listOf("7", "٧"),
        "8" to listOf("8", "٨"),
        "9" to listOf("9", "٩"),
        "0" to listOf("0", "٠"),
        "." to listOf(".", "…", "،", "؛"),
        "-" to listOf("-", "–", "—", "•"),
        "؟" to listOf("؟", "?"),
        "!" to listOf("!", "¡")
    )

    private val englishAlternates: Map<String, List<String>> = mapOf(
        "a" to listOf("a", "à", "á", "â", "ä", "æ", "ã", "å"),
        "e" to listOf("e", "è", "é", "ê", "ë", "ē"),
        "i" to listOf("i", "ì", "í", "î", "ï", "ī"),
        "o" to listOf("o", "ò", "ó", "ô", "ö", "õ", "ø", "œ"),
        "u" to listOf("u", "ù", "ú", "û", "ü", "ū"),
        "c" to listOf("c", "ç", "ć", "č"),
        "n" to listOf("n", "ñ", "ń"),
        "s" to listOf("s", "ß", "ś", "š"),
        "y" to listOf("y", "ÿ"),
        "z" to listOf("z", "ž", "ź", "ż"),
        "." to listOf(".", "…", ",", "!", "?"),
        "-" to listOf("-", "–", "—", "•"),
        "\"" to listOf("\"", "«", "»", "“", "”"),
        "'" to listOf("'", "‘", "’", "`"),
        "$" to listOf("$", "€", "£", "¥", "₹")
    )

    fun buildRows(
        language: KeyboardLanguage,
        page: KeyboardPage,
        shiftState: ShiftState,
        enterLabel: String
    ): List<List<KeySpec>> {
        return when (page) {
            KeyboardPage.LETTERS -> when (language) {
                KeyboardLanguage.ARABIC -> buildArabicLetters(enterLabel)
                KeyboardLanguage.ENGLISH -> buildEnglishLetters(shiftState, enterLabel)
            }
            KeyboardPage.SYMBOLS_1 -> buildSymbols1(language, enterLabel)
            KeyboardPage.SYMBOLS_2 -> buildSymbols2(language, enterLabel)
            KeyboardPage.EMOJI -> buildEmojiPage(language, enterLabel)
        }
    }

    // Small cyan hint symbols shown in the key corner and offered as long-press alternates.
    private val arabicHints: Map<String, String> = mapOf(
        "ض" to "١", "ص" to "٢", "ث" to "٣", "ق" to "٤", "ف" to "٥", "غ" to "٦",
        "ع" to "٧", "ه" to "٨", "خ" to "٩", "ح" to "٠", "ج" to "@",
        "ل" to "لا", "ا" to "أ", "ك" to "گ", "ى" to "ئ"
    )

    private fun arabicLetterKey(label: String): KeySpec {
        val hint = arabicHints[label].orEmpty()
        val base = arabicAlternates[label].orEmpty()
        val alts = when {
            hint.isEmpty() || hint in base -> if (base.isEmpty()) listOf(label) else base
            base.isEmpty() -> listOf(label, hint)
            else -> base + hint
        }
        return charKey(label, alts, hint = hint)
    }

    private fun buildEmojiPage(language: KeyboardLanguage, enterLabel: String): List<List<KeySpec>> {
        val emojiRow = listOf("🤡", "🥺", "🙂", "😒", "😉", "🫶", "😁", "😜", "😂", "❤️").map {
            charKey(it, alternates = emptyList())
        }
        val abcLabel = if (language == KeyboardLanguage.ARABIC) "أ ب ج" else "ABC"
        val bottom = listOf(
            KeySpec(KeyAction.ToggleSymbols, abcLabel, weight = 1.4f, isModifier = true),
            KeySpec(KeyAction.FastLaugh, "ضحكة", weight = 1.2f, isModifier = true),
            KeySpec(KeyAction.Space, "", weight = 3.6f, isModifier = false),
            KeySpec(KeyAction.Backspace, "⌫", weight = 1.2f, isModifier = true),
            KeySpec(KeyAction.Enter, enterLabel, weight = 1.6f, isModifier = true)
        )
        return listOf(emojiRow, bottom)
    }

    private fun buildArabicLetters(enterLabel: String): List<List<KeySpec>> {
        // Key order follows the reference screenshot.
        val row1 = listOf("ض", "ص", "ث", "ق", "ف", "غ", "ع", "ه", "خ", "ح", "ج").map { arabicLetterKey(it) }
        val row2 = listOf("ش", "س", "ي", "ب", "ل", "ا", "ت", "ن", "م", "ك", "ط").map { arabicLetterKey(it) }
        val row3 = buildList {
            listOf("ذ", "ء", "ؤ", "ر", "ى", "ة", "و", "ز", "ظ", "د").forEach { add(arabicLetterKey(it)) }
            add(KeySpec(KeyAction.Backspace, "⌫", weight = 1.1f, isModifier = true))
        }
        val row4 = listOf(
            KeySpec(KeyAction.ToggleSymbols, "123", weight = 1.2f, isModifier = true),
            charKey("،", listOf("،", ",", "؟"), weight = 1.0f),
            KeySpec(KeyAction.Space, "", weight = 4.6f, isModifier = false),
            charKey(".", listOf(".", "؟", "!"), weight = 1.0f, hint = "؟!"),
            KeySpec(KeyAction.Enter, enterLabel, weight = 1.4f, isModifier = true)
        )
        return listOf(row1, row2, row3, row4)
    }

    private fun buildEnglishLetters(shiftState: ShiftState, enterLabel: String): List<List<KeySpec>> {
        val upper = shiftState != ShiftState.OFF
        val row1 = listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p").map { ch ->
            val display = if (upper) ch.uppercase() else ch
            val alts = englishAlternates[ch]?.map { if (upper) it.uppercase() else it }.orEmpty()
            charKey(display, alts)
        }
        val row2 = listOf("a", "s", "d", "f", "g", "h", "j", "k", "l").map { ch ->
            val display = if (upper) ch.uppercase() else ch
            val alts = englishAlternates[ch]?.map { if (upper) it.uppercase() else it }.orEmpty()
            charKey(display, alts)
        }
        val row3 = buildList {
            add(KeySpec(KeyAction.Shift, "⇧", weight = 1.45f, isModifier = true))
            listOf("z", "x", "c", "v", "b", "n", "m").forEach { ch ->
                val display = if (upper) ch.uppercase() else ch
                val alts = englishAlternates[ch]?.map { if (upper) it.uppercase() else it }.orEmpty()
                add(charKey(display, alts, weight = 1f))
            }
            add(KeySpec(KeyAction.Backspace, "⌫", weight = 1.45f, isModifier = true))
        }
        val row4 = listOf(
            KeySpec(KeyAction.ToggleSymbols, "123", weight = 1.35f, isModifier = true),
            KeySpec(KeyAction.ToggleLanguage, "🌐", weight = 1.15f, isModifier = true),
            KeySpec(KeyAction.Space, "space", weight = 4.6f, isModifier = false),
            charKey(".", alternates = emptyList(), weight = 1.0f),
            KeySpec(KeyAction.Enter, enterLabel, weight = 1.9f, isModifier = true)
        )
        return listOf(row1, row2, row3, row4)
    }

    private fun buildSymbols1(language: KeyboardLanguage, enterLabel: String): List<List<KeySpec>> {
        val row1 = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0").map {
            charKey(it, arabicAlternates[it].orEmpty())
        }
        val semi = if (language == KeyboardLanguage.ARABIC) "؛" else ";"
        val qMark = if (language == KeyboardLanguage.ARABIC) "؟" else "?"
        val comma = if (language == KeyboardLanguage.ARABIC) "،" else ","

        val row2 = listOf("-", "/", ":", semi, "(", ")", "$", "&", "@", "\"").map {
            charKey(it, englishAlternates[it] ?: arabicAlternates[it].orEmpty())
        }
        val row3 = listOf(
            KeySpec(KeyAction.ToggleMoreSymbols, "#+=", weight = 1.5f, isModifier = true),
            charKey(".", arabicAlternates["."].orEmpty(), weight = 1.25f),
            charKey(comma, listOf(comma, ",", "،"), weight = 1.25f),
            charKey(qMark, listOf(qMark, "?", "؟"), weight = 1.25f),
            charKey("!", listOf("!", "¡"), weight = 1.25f),
            charKey("'", englishAlternates["'"].orEmpty(), weight = 1.25f),
            KeySpec(KeyAction.Backspace, "⌫", weight = 1.5f, isModifier = true)
        )
        val abcLabel = if (language == KeyboardLanguage.ARABIC) "أ ب ج" else "ABC"
        val spaceLabel = if (language == KeyboardLanguage.ARABIC) "مسافة" else "space"
        val row4 = listOf(
            KeySpec(KeyAction.ToggleSymbols, abcLabel, weight = 1.45f, isModifier = true),
            KeySpec(KeyAction.ToggleLanguage, "🌐", weight = 1.15f, isModifier = true),
            KeySpec(KeyAction.Space, spaceLabel, weight = 4.5f, isModifier = false),
            charKey(".", alternates = emptyList(), weight = 1.0f),
            KeySpec(KeyAction.Enter, enterLabel, weight = 1.9f, isModifier = true)
        )
        return listOf(row1, row2, row3, row4)
    }

    private fun buildSymbols2(language: KeyboardLanguage, enterLabel: String): List<List<KeySpec>> {
        val row1 = listOf("[", "]", "{", "}", "#", "%", "^", "*", "+", "=").map {
            charKey(it)
        }
        val row2 = listOf("_", "\\", "|", "~", "<", ">", "€", "£", "¥", "•").map {
            charKey(it)
        }
        val qMark = if (language == KeyboardLanguage.ARABIC) "؟" else "?"
        val comma = if (language == KeyboardLanguage.ARABIC) "،" else ","
        val row3 = listOf(
            KeySpec(KeyAction.ToggleMoreSymbols, "123", weight = 1.5f, isModifier = true),
            charKey(".", arabicAlternates["."].orEmpty(), weight = 1.25f),
            charKey(comma, listOf(comma, ",", "،"), weight = 1.25f),
            charKey(qMark, listOf(qMark, "?", "؟"), weight = 1.25f),
            charKey("!", listOf("!", "¡"), weight = 1.25f),
            charKey("'", englishAlternates["'"].orEmpty(), weight = 1.25f),
            KeySpec(KeyAction.Backspace, "⌫", weight = 1.5f, isModifier = true)
        )
        val abcLabel = if (language == KeyboardLanguage.ARABIC) "أ ب ج" else "ABC"
        val spaceLabel = if (language == KeyboardLanguage.ARABIC) "مسافة" else "space"
        val row4 = listOf(
            KeySpec(KeyAction.ToggleSymbols, abcLabel, weight = 1.45f, isModifier = true),
            KeySpec(KeyAction.ToggleLanguage, "🌐", weight = 1.15f, isModifier = true),
            KeySpec(KeyAction.Space, spaceLabel, weight = 4.5f, isModifier = false),
            charKey(".", alternates = emptyList(), weight = 1.0f),
            KeySpec(KeyAction.Enter, enterLabel, weight = 1.9f, isModifier = true)
        )
        return listOf(row1, row2, row3, row4)
    }

    private fun charKey(
        label: String,
        alternates: List<String> = emptyList(),
        weight: Float = 1f,
        output: String = label,
        hint: String = ""
    ): KeySpec = KeySpec(
        action = KeyAction.CharKey(label = label, output = output, alternates = alternates),
        label = label,
        weight = weight,
        isModifier = false,
        hint = hint
    )
}
