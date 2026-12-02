package com.example.autotyper

import com.example.engine.TextUnitSplitter

sealed interface AutoScriptSegment {
    val startUnitIndex: Int
    val unitCount: Int

    data class SingleUnit(
        val unit: String,
        override val startUnitIndex: Int
    ) : AutoScriptSegment {
        override val unitCount: Int = 1
    }

    data class FastPasteRun(
        val text: String,
        override val startUnitIndex: Int,
        override val unitCount: Int
    ) : AutoScriptSegment
}

object RepeatedTextDetector {

    /**
     * Tokenizes a script into ordered segments from [startUnitIndex].
     * When [fastPasteEnabled] is true, consecutive identical non-whitespace code points
     * of length >= [minRepeatCount] are grouped into a single [AutoScriptSegment.FastPasteRun]
     * so long laughs (e.g. "هههههههههه...") or repeated symbols are pasted cleanly in one shot.
     */
    fun segmentScript(
        script: String,
        fastPasteEnabled: Boolean,
        minRepeatCount: Int,
        startUnitIndex: Int = 0
    ): List<AutoScriptSegment> {
        val units = TextUnitSplitter.splitCodePoints(script)
        if (units.isEmpty() || startUnitIndex >= units.size) return emptyList()

        val threshold = minRepeatCount.coerceAtLeast(2)
        val result = ArrayList<AutoScriptSegment>(units.size - startUnitIndex)

        var i = startUnitIndex.coerceAtLeast(0)
        while (i < units.size) {
            val current = units[i]
            if (fastPasteEnabled && !isWhitespaceUnit(current)) {
                var runEnd = i + 1
                while (runEnd < units.size && units[runEnd] == current) {
                    runEnd++
                }
                val runLen = runEnd - i
                if (runLen >= threshold) {
                    val combined = buildString(runLen * current.length) {
                        for (k in i until runEnd) append(units[k])
                    }
                    result.add(
                        AutoScriptSegment.FastPasteRun(
                            text = combined,
                            startUnitIndex = i,
                            unitCount = runLen
                        )
                    )
                    i = runEnd
                    continue
                }
            }
            result.add(AutoScriptSegment.SingleUnit(unit = current, startUnitIndex = i))
            i++
        }
        return result
    }

    private fun isWhitespaceUnit(unit: String): Boolean {
        return unit.length == 1 && unit[0].isWhitespace()
    }
}
