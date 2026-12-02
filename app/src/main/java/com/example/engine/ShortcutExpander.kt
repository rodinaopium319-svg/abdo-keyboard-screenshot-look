package com.example.engine

import com.example.data.ShortcutSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class ShortcutExpander(
    private val scope: CoroutineScope,
    private val delayFn: suspend (Long) -> Unit = { ms -> delay(ms) }
) {
    private var activeJob: Job? = null

    val isExpanding: Boolean
        get() = activeJob?.isActive == true

    fun cancelActiveExpansion() {
        activeJob?.cancel()
        activeJob = null
    }

    /**
     * Evaluates whether Space should trigger a shortcut expansion.
     * @return true if a shortcut matched and expansion was started (caller should NOT insert Space),
     *         false otherwise (caller should handle Space normally).
     */
    fun tryExpandOnSpace(
        target: TextTypingTarget,
        snapshot: ShortcutSnapshot,
        caseInsensitive: Boolean,
        intervalMs: Long,
        fallbackBuffer: CharSequence? = null,
        onStateChanged: ((Boolean) -> Unit)? = null
    ): Boolean {
        if (snapshot.maxTriggerLength <= 0) return false

        val lookback = snapshot.maxTriggerLength + 2
        val textBefore = target.getTextBeforeCursor(lookback)
            ?.takeIf { it.isNotEmpty() }
            ?: fallbackBuffer

        val match = ShortcutMatcher.findTrailingMatch(
            textBeforeCursor = textBefore,
            snapshot = snapshot,
            caseInsensitive = caseInsensitive
        ) ?: return false

        cancelActiveExpansion()
        target.deleteBeforeCursor(match.triggerLength)

        val units = TextUnitSplitter.splitCodePoints(match.replacement)
        if (units.isEmpty()) return true

        val safeInterval = intervalMs.coerceAtLeast(1L)
        onStateChanged?.invoke(true)

        activeJob = scope.launch {
            try {
                target.commitUnit(units[0])
                for (i in 1 until units.size) {
                    delayFn(safeInterval)
                    if (!isActive) break
                    val ok = target.commitUnit(units[i])
                    if (!ok) break
                }
            } finally {
                onStateChanged?.invoke(false)
            }
        }
        return true
    }
}
