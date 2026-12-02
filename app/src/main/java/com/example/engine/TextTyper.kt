package com.example.engine

import android.view.inputmethod.InputConnection

interface TextTypingTarget {
    fun getTextBeforeCursor(maxChars: Int): CharSequence?
    fun deleteBeforeCursor(charCount: Int): Boolean
    fun commitUnit(text: String): Boolean
}

class InputConnectionTypingTarget(
    private val inputConnectionProvider: () -> InputConnection?
) : TextTypingTarget {

    override fun getTextBeforeCursor(maxChars: Int): CharSequence? {
        return inputConnectionProvider()?.getTextBeforeCursor(maxChars, 0)
    }

    override fun deleteBeforeCursor(charCount: Int): Boolean {
        if (charCount <= 0) return true
        return inputConnectionProvider()?.deleteSurroundingText(charCount, 0) == true
    }

    override fun commitUnit(text: String): Boolean {
        return inputConnectionProvider()?.commitText(text, 1) == true
    }
}

object TextUnitSplitter {
    /**
     * Splits text into individual Unicode code points so surrogate pairs (e.g., emojis)
     * are emitted atomically while every regular Arabic/Latin character is emitted one by one.
     */
    fun splitCodePoints(text: String): List<String> {
        if (text.isEmpty()) return emptyList()
        val result = ArrayList<String>(text.length)
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            val charCount = Character.charCount(cp)
            result.add(text.substring(i, i + charCount))
            i += charCount
        }
        return result
    }
}
