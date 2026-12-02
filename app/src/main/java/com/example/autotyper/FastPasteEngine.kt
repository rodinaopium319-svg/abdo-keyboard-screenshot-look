package com.example.autotyper

import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection

interface AutoTypingTarget {
    fun isReady(): Boolean
    fun commitTextChunk(text: String): Boolean
    fun triggerAutoSend(): Boolean
}

class InputConnectionAutoTarget(
    private val inputConnectionProvider: () -> InputConnection?,
    private val editorInfoProvider: () -> EditorInfo?
) : AutoTypingTarget {

    override fun isReady(): Boolean = inputConnectionProvider() != null

    override fun commitTextChunk(text: String): Boolean {
        val ic = inputConnectionProvider() ?: return false
        return ic.commitText(text, 1)
    }

    override fun triggerAutoSend(): Boolean {
        val ic = inputConnectionProvider() ?: return false
        val info = editorInfoProvider()
        val action = info?.imeOptions?.and(EditorInfo.IME_MASK_ACTION) ?: EditorInfo.IME_ACTION_NONE
        if (action == EditorInfo.IME_ACTION_SEND ||
            action == EditorInfo.IME_ACTION_GO ||
            action == EditorInfo.IME_ACTION_SEARCH ||
            action == EditorInfo.IME_ACTION_DONE
        ) {
            return ic.performEditorAction(action)
        }
        val down = ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
        val up = ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
        return down && up
    }
}

object FastPasteEngine {

    /**
     * Inserts a repeated-text segment in a single InputConnection commitText call,
     * preserving exact character count and order without splitting into multiple messages.
     */
    fun pasteSegment(
        target: AutoTypingTarget,
        segment: AutoScriptSegment.FastPasteRun,
        autoSendAfterPaste: Boolean
    ): Boolean {
        val ok = target.commitTextChunk(segment.text)
        if (ok && autoSendAfterPaste) {
            target.triggerAutoSend()
        }
        return ok
    }
}
