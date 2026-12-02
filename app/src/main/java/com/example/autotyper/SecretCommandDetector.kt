package com.example.autotyper

/**
 * Stateful, word-boundary-aware detector for the secret control phrase "Abdo il police".
 *
 * Buffers ONLY while the user is actively typing a matching prefix starting from a word
 * boundary when a script exists, so:
 * - "Abdo il police" never enters the target EditText or gets sent to any app.
 * - Normal typing (e.g. "Abdo is here", "helloAbdo il police", or empty script) flushes
 *   immediately or is never intercepted.
 * - No sound, vibration, toast, or visual keyboard jitter is emitted on discovery.
 */
class SecretCommandDetector(
    commandPhrase: String = DEFAULT_COMMAND
) {
    /** Active secret command. Updating it clears any partially typed match. */
    @Volatile
    var commandPhrase: String = commandPhrase
        set(value) {
            val clean = value.trim().ifBlank { DEFAULT_COMMAND }
            field = clean
            lowerCommand = clean.lowercase()
            pendingBuffer.setLength(0)
        }
    companion object {
        const val DEFAULT_COMMAND = "Abdo il police"
    }

    @Volatile
    private var lowerCommand = commandPhrase.trim().ifBlank { DEFAULT_COMMAND }.lowercase()
    private val pendingBuffer = StringBuilder(64)

    sealed interface DetectionOutcome {
        /** Keystroke was buffered as a potential prefix of the secret command; commit nothing yet. */
        data object Buffered : DetectionOutcome

        /** Exact secret command matched; caller must toggle Auto Typing silently and commit nothing. */
        data object CommandTriggered : DetectionOutcome

        /** Input did not match (or diverged from) the command; caller must commit [textToCommit]. */
        data class PassThrough(val textToCommit: String) : DetectionOutcome
    }

    val hasPendingPrefix: Boolean
        get() = pendingBuffer.isNotEmpty()

    fun peekPending(): String = pendingBuffer.toString()

    fun reset(): String {
        if (pendingBuffer.isEmpty()) return ""
        val flushed = pendingBuffer.toString()
        pendingBuffer.setLength(0)
        return flushed
    }

    /**
     * Evaluates the next typed character or multi-char input BEFORE committing it to InputConnection.
     *
     * @param input The incoming character/string from soft or external keyboard.
     * @param isCommandActive True only when an Auto Typing script is configured and the current
     *                        field allows secret command control.
     * @param charImmediatelyBeforeCursor The character immediately preceding the cursor in the
     *                                    target field (null or whitespace indicates a valid word start).
     */
    fun onIncomingText(
        input: String,
        isCommandActive: Boolean,
        charImmediatelyBeforeCursor: Char?
    ): DetectionOutcome {
        if (input.isEmpty()) return DetectionOutcome.PassThrough("")

        if (!isCommandActive) {
            val prefix = reset()
            return DetectionOutcome.PassThrough(prefix + input)
        }

        // Multi-character inputs (e.g., "لا", emoji, or pasted chunks) cannot be incremental command keys
        if (input.length > 1) {
            val prefix = reset()
            return DetectionOutcome.PassThrough(prefix + input)
        }

        val ch = input[0]

        if (pendingBuffer.isEmpty()) {
            // Only start matching at a word boundary (start of field or right after whitespace)
            val atWordBoundary = charImmediatelyBeforeCursor == null || charImmediatelyBeforeCursor.isWhitespace()
            if (atWordBoundary && ch.lowercaseChar() == lowerCommand[0]) {
                pendingBuffer.append(ch)
                return DetectionOutcome.Buffered
            }
            return DetectionOutcome.PassThrough(input)
        }

        val nextIdx = pendingBuffer.length
        if (nextIdx < lowerCommand.length && ch.lowercaseChar() == lowerCommand[nextIdx]) {
            pendingBuffer.append(ch)
            if (pendingBuffer.length == lowerCommand.length) {
                pendingBuffer.setLength(0)
                return DetectionOutcome.CommandTriggered
            }
            return DetectionOutcome.Buffered
        }

        // Diverged from secret command: flush buffered prefix + current input transparently
        val flushed = pendingBuffer.toString() + input
        pendingBuffer.setLength(0)
        return DetectionOutcome.PassThrough(flushed)
    }

    /**
     * Handles Backspace while a prefix might be buffered.
     * @return true if Backspace consumed a buffered char (caller should NOT delete from EditText),
     *         false if buffer was empty (caller should perform normal Backspace on EditText).
     */
    fun onBackspace(): Boolean {
        if (pendingBuffer.isEmpty()) return false
        pendingBuffer.deleteCharAt(pendingBuffer.length - 1)
        return true
    }
}
