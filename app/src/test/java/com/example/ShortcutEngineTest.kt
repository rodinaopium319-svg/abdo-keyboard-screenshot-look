package com.example

import com.example.data.KeyboardLanguage
import com.example.data.ShortcutEntity
import com.example.data.ShortcutJsonCodec
import com.example.data.ShortcutSnapshot
import com.example.engine.ShortcutExpander
import com.example.engine.ShortcutMatcher
import com.example.engine.TextTypingTarget
import com.example.engine.TextUnitSplitter
import com.example.ime.KeyAction
import com.example.ime.KeyboardLayouts
import com.example.ime.KeyboardPage
import com.example.ime.ShiftState
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShortcutEngineTest {

    private class FakeTypingTarget(initial: String = "") : TextTypingTarget {
        val buffer = StringBuilder(initial)
        val committedUnits = mutableListOf<String>()

        override fun getTextBeforeCursor(maxChars: Int): CharSequence {
            return if (buffer.length <= maxChars) buffer.toString()
            else buffer.substring(buffer.length - maxChars)
        }

        override fun deleteBeforeCursor(charCount: Int): Boolean {
            if (charCount <= 0 || buffer.length < charCount) return false
            buffer.delete(buffer.length - charCount, buffer.length)
            return true
        }

        override fun commitUnit(text: String): Boolean {
            committedUnits.add(text)
            buffer.append(text)
            return true
        }
    }

    @Test
    fun `matcher matches standalone shortcut and ignores continued typing`() {
        val snapshot = ShortcutSnapshot.fromEntities(
            listOf(
                ShortcutEntity(id = 1, trigger = "MS0", replacement = "مرحبًا بكم في AbDo iL PoLiCe")
            )
        )

        val exact = ShortcutMatcher.findTrailingMatch("MS0", snapshot, caseInsensitive = false)
        assertNotNull(exact)
        assertEquals("MS0", exact?.trigger)

        val afterSpace = ShortcutMatcher.findTrailingMatch("السلام عليكم ms0", snapshot, caseInsensitive = true)
        assertNotNull(afterSpace)
        assertEquals(3, afterSpace?.triggerLength)

        // Continuing to type without pressing space must NOT trigger MS0
        assertNull(ShortcutMatcher.findTrailingMatch("MS01", snapshot, caseInsensitive = true))
        assertNull(ShortcutMatcher.findTrailingMatch("MS0abc", snapshot, caseInsensitive = true))
        assertNull(ShortcutMatcher.findTrailingMatch("testMS0", snapshot, caseInsensitive = true))
    }

    @Test
    fun `expander deletes shortcut and types replacement char by char at configured interval`() = runTest {
        val snapshot = ShortcutSnapshot.fromEntities(
            listOf(
                ShortcutEntity(id = 1, trigger = "MS0", replacement = "أهلًا!")
            )
        )
        val target = FakeTypingTarget("MS0")
        val recordedDelays = mutableListOf<Long>()

        val expander = ShortcutExpander(
            scope = this,
            delayFn = { ms -> recordedDelays.add(ms) }
        )

        val triggered = expander.tryExpandOnSpace(
            target = target,
            snapshot = snapshot,
            caseInsensitive = true,
            intervalMs = 25L
        )

        assertTrue(triggered)
        testScheduler.advanceUntilIdle()

        assertEquals("أهلًا!", target.buffer.toString())
        // Must commit each character individually, never all at once
        assertEquals(listOf("أ", "ه", "ل", "ً", "ا", "!"), target.committedUnits)
        // Interval between N characters = N - 1 delays of 25ms
        assertEquals(listOf(25L, 25L, 25L, 25L, 25L), recordedDelays)
    }

    @Test
    fun `expander does not trigger when user continues typing without space`() = runTest {
        val snapshot = ShortcutSnapshot.fromEntities(
            listOf(ShortcutEntity(id = 1, trigger = "MS0", replacement = "Long text"))
        )
        val target = FakeTypingTarget("MS0x")
        val expander = ShortcutExpander(scope = this)

        val triggered = expander.tryExpandOnSpace(
            target = target,
            snapshot = snapshot,
            caseInsensitive = true,
            intervalMs = 20L
        )

        assertFalse(triggered)
        assertEquals("MS0x", target.buffer.toString())
        assertTrue(target.committedUnits.isEmpty())
    }

    @Test
    fun `splitter keeps emoji surrogate pairs intact while splitting regular chars`() {
        val units = TextUnitSplitter.splitCodePoints("A🛡️ب")
        assertEquals(listOf("A", "🛡", "\uFE0F", "ب"), units)
    }

    @Test
    fun `arabic layout includes all 28 Arabic letters`() {
        val rows = KeyboardLayouts.buildRows(
            language = KeyboardLanguage.ARABIC,
            page = KeyboardPage.LETTERS,
            shiftState = ShiftState.OFF,
            enterLabel = "إدخال"
        )
        val outputs = rows.flatten().mapNotNull { (it.action as? KeyAction.CharKey)?.output }.toSet()
        val expectedLetters = listOf(
            "ض", "ص", "ث", "ق", "ف", "غ", "ع", "ه", "خ", "ح", "ج", "د",
            "ش", "س", "ي", "ب", "ل", "ا", "ت", "ن", "م", "ك", "ط",
            "ذ", "ء", "ؤ", "ر", "لا", "ى", "ة", "و", "ز", "ظ"
        )
        expectedLetters.forEach { letter ->
            assertTrue("Missing Arabic key: $letter", letter in outputs)
        }
    }

    @Test
    fun `punctuation key next to Enter inserts laugh text in both Arabic and English`() {
        val expectedText = "هههههههههههههههههههههههههههههههههههههه"
        listOf(
            KeyboardLanguage.ARABIC to KeyboardPage.LETTERS,
            KeyboardLanguage.ENGLISH to KeyboardPage.LETTERS,
            KeyboardLanguage.ARABIC to KeyboardPage.SYMBOLS_1,
            KeyboardLanguage.ENGLISH to KeyboardPage.SYMBOLS_2
        ).forEach { (lang, page) ->
            val row4 = KeyboardLayouts.buildRows(lang, page, ShiftState.OFF, "إرسال").last()
            val commaKey = row4[row4.size - 2]
            val enterKey = row4.last()
            assertEquals(KeyAction.Enter, enterKey.action)
            assertFalse(commaKey.isModifier)
            val action = commaKey.action as KeyAction.CharKey
            assertEquals(expectedText, action.output)
        }
    }
}
