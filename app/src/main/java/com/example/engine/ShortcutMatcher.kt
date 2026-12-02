package com.example.engine

import com.example.data.ShortcutSnapshot

data class ShortcutMatch(
    val triggerLength: Int,
    val trigger: String,
    val replacement: String
)

object ShortcutMatcher {

    /**
     * Checks whether the token immediately preceding the cursor matches an enabled shortcut.
     * A token is bounded by start-of-text or whitespace so continuing to type (e.g. "MS01")
     * never falsely triggers "MS0".
     */
    fun findTrailingMatch(
        textBeforeCursor: CharSequence?,
        snapshot: ShortcutSnapshot,
        caseInsensitive: Boolean
    ): ShortcutMatch? {
        if (textBeforeCursor.isNullOrEmpty() || snapshot.maxTriggerLength <= 0) return null

        val len = textBeforeCursor.length
        var start = len
        val maxLookback = minOf(len, snapshot.maxTriggerLength + 1)
        var scanned = 0

        while (start > 0 && scanned < maxLookback) {
            val ch = textBeforeCursor[start - 1]
            if (ch.isWhitespace()) {
                break
            }
            start--
            scanned++
        }

        val tokenLen = len - start
        if (tokenLen == 0 || tokenLen > snapshot.maxTriggerLength) return null

        val token = textBeforeCursor.subSequence(start, len).toString()
        val matched = snapshot.exactMap[token]
            ?: if (caseInsensitive) snapshot.lowerCaseMap[token.lowercase()] else null

        return matched?.let {
            ShortcutMatch(
                triggerLength = tokenLen,
                trigger = it.trigger,
                replacement = it.replacement
            )
        }
    }
}
