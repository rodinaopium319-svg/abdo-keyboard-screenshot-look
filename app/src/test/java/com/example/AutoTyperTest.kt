package com.example

import android.content.Context
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.autotyper.AutoScriptSegment
import com.example.autotyper.AutoTypingEngine
import com.example.autotyper.AutoTypingRunConfig
import com.example.autotyper.AutoTypingStatus
import com.example.autotyper.AutoTypingTarget
import com.example.autotyper.KeyboardSimulationController
import com.example.autotyper.KeyboardSimulationSink
import com.example.autotyper.RepeatedTextDetector
import com.example.autotyper.ScriptManager
import com.example.autotyper.SecretCommandDetector
import com.example.autotyper.SimulatedKeyTarget
import com.example.data.KeyboardLanguage
import com.example.ime.AbdoKeyboardView
import com.example.ime.AbdoPoliceImeService
import com.example.ime.KeyboardPage
import com.example.ui.MainViewModel
import com.example.ui.theme.AbdoPoliceTheme
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AutoTyperTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private class RecordingAutoTarget(var ready: Boolean = true) : AutoTypingTarget {
        val commits = mutableListOf<String>()
        var autoSendCalls = 0
        val text: String get() = commits.joinToString("")

        override fun isReady(): Boolean = ready

        override fun commitTextChunk(text: String): Boolean {
            if (!ready) return false
            commits.add(text)
            return true
        }

        override fun triggerAutoSend(): Boolean {
            if (!ready) return false
            autoSendCalls++
            return true
        }
    }

    private class RecordingSimulationSink : KeyboardSimulationSink {
        val simulatedKeys = mutableListOf<SimulatedKeyTarget>()
        var pastePulses = 0
        var clearCount = 0

        override fun onSimulateKey(target: SimulatedKeyTarget, durationMs: Long) {
            simulatedKeys.add(target)
        }

        override fun onSimulatePasteEffect(durationMs: Long) {
            pastePulses++
        }

        override fun onClearSimulation() {
            clearCount++
        }
    }

    @Test
    fun `1_full script types Arabic English emoji newlines and punctuation without loss`() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val recordedDelays = mutableListOf<Long>()
        val engine = AutoTypingEngine(scope) { ms -> recordedDelays.add(ms) }
        val target = RecordingAutoTarget()

        val script = "مرحباً Abdo!\nكيف الحال؟ 😂🔥 123."
        engine.startFromBeginning(
            script = script,
            target = target,
            config = AutoTypingRunConfig(
                speedMs = 25L,
                fastPasteEnabled = false,
                minRepeatCount = 10,
                autoSendAfterPaste = false,
                liveSimulationEnabled = false,
                preferredLanguage = KeyboardLanguage.ARABIC
            )
        )

        assertEquals(AutoTypingStatus.COMPLETED, engine.state.value.status)
        assertEquals(script, target.text)
        assertEquals(engine.state.value.totalUnits, engine.state.value.currentUnitIndex)
        assertTrue(recordedDelays.all { it == 25L })
        scope.cancel()
    }

    @Test
    fun `2_pause and resume preserves exact unit position without repeating or skipping`() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        var stepCount = 0
        val gate = CompletableDeferred<Unit>()
        val engine = AutoTypingEngine(scope) {
            stepCount++
            if (stepCount == 4) {
                gate.await()
            }
        }
        val target = RecordingAutoTarget()
        val script = "Abdo-12345"
        val config = AutoTypingRunConfig(
            speedMs = 20L,
            fastPasteEnabled = false,
            minRepeatCount = 10,
            autoSendAfterPaste = false,
            liveSimulationEnabled = false,
            preferredLanguage = KeyboardLanguage.ENGLISH
        )

        var persistedPos = -1
        engine.startFromBeginning(
            script = script,
            target = target,
            config = config,
            onPersistPosition = { pos -> persistedPos = pos }
        )

        assertEquals(AutoTypingStatus.RUNNING, engine.state.value.status)
        assertEquals("Abdo", target.text)
        assertEquals(4, engine.state.value.currentUnitIndex)

        engine.pause(onPersistPosition = { pos -> persistedPos = pos })
        assertEquals(AutoTypingStatus.PAUSED, engine.state.value.status)
        assertEquals(4, persistedPos)

        // Resume with no gate blocking remaining characters
        gate.complete(Unit)
        engine.resume(script = script, target = target, config = config)

        assertEquals(AutoTypingStatus.COMPLETED, engine.state.value.status)
        assertEquals(script, target.text)
        scope.cancel()
    }

    @Test
    fun `3_speed settings 20ms and 50ms apply exact inter-character intervals`() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val delays = mutableListOf<Long>()
        val engine = AutoTypingEngine(scope) { ms -> delays.add(ms) }
        val target = RecordingAutoTarget()

        engine.startFromBeginning(
            script = "ABCD",
            target = target,
            config = AutoTypingRunConfig(
                speedMs = 20L,
                fastPasteEnabled = false,
                minRepeatCount = 10,
                autoSendAfterPaste = false,
                liveSimulationEnabled = false,
                preferredLanguage = KeyboardLanguage.ENGLISH
            )
        )
        assertEquals(listOf(20L, 20L, 20L), delays)

        delays.clear()
        engine.startFromBeginning(
            script = "ABCD",
            target = target,
            config = AutoTypingRunConfig(
                speedMs = 50L,
                fastPasteEnabled = false,
                minRepeatCount = 10,
                autoSendAfterPaste = false,
                liveSimulationEnabled = false,
                preferredLanguage = KeyboardLanguage.ENGLISH
            )
        )
        assertEquals(listOf(50L, 50L, 50L), delays)
        scope.cancel()
    }

    @Test
    fun `4_fast paste inserts long repeated laugh in single commit preserves order and respects autoSend default false`() = runBlocking {
        val laughs = "ه".repeat(38)
        val script = "أهلاً $laughs وبعدها تمام!"

        val segments = RepeatedTextDetector.segmentScript(
            script = script,
            fastPasteEnabled = true,
            minRepeatCount = 10
        )
        val pasteSegments = segments.filterIsInstance<AutoScriptSegment.FastPasteRun>()
        assertEquals(1, pasteSegments.size)
        assertEquals(laughs, pasteSegments[0].text)
        assertEquals(38, pasteSegments[0].unitCount)

        // Short repeat below threshold stays char-by-char
        val shortSegments = RepeatedTextDetector.segmentScript(
            script = "ههههه",
            fastPasteEnabled = true,
            minRepeatCount = 10
        )
        assertTrue(shortSegments.none { it is AutoScriptSegment.FastPasteRun })

        // Execute through AutoTypingEngine
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val engine = AutoTypingEngine(scope) { }
        val target = RecordingAutoTarget()
        val sink = RecordingSimulationSink()

        engine.startFromBeginning(
            script = script,
            target = target,
            config = AutoTypingRunConfig(
                speedMs = 20L,
                fastPasteEnabled = true,
                minRepeatCount = 10,
                autoSendAfterPaste = false,
                liveSimulationEnabled = true,
                preferredLanguage = KeyboardLanguage.ARABIC
            ),
            simulationSink = sink
        )

        assertEquals(AutoTypingStatus.COMPLETED, engine.state.value.status)
        assertEquals(script, target.text)
        assertTrue(target.commits.contains(laughs))
        assertEquals(0, target.autoSendCalls)
        assertEquals(1, sink.pastePulses)

        // Verify opt-in autoSendAfterPaste = true works when explicitly enabled
        val targetWithAutoSend = RecordingAutoTarget()
        engine.startFromBeginning(
            script = laughs,
            target = targetWithAutoSend,
            config = AutoTypingRunConfig(
                speedMs = 20L,
                fastPasteEnabled = true,
                minRepeatCount = 10,
                autoSendAfterPaste = true,
                liveSimulationEnabled = true,
                preferredLanguage = KeyboardLanguage.ARABIC
            ),
            simulationSink = sink
        )
        assertEquals(1, targetWithAutoSend.autoSendCalls)
        assertEquals(laughs, targetWithAutoSend.text)
        scope.cancel()
    }

    @Test
    fun `5_live keyboard simulation resolves keys switches layout pauses and pulses paste`() {
        val arKey = KeyboardSimulationController.resolveTarget("م", KeyboardLanguage.ENGLISH)
        assertNotNull(arKey)
        assertEquals(KeyboardLanguage.ARABIC, arKey!!.language)
        assertEquals(KeyboardPage.LETTERS, arKey.page)
        assertEquals("م", arKey.matchLabel)

        val enKey = KeyboardSimulationController.resolveTarget("A", KeyboardLanguage.ARABIC)
        assertNotNull(enKey)
        assertEquals(KeyboardLanguage.ENGLISH, enKey!!.language)
        assertEquals(KeyboardPage.LETTERS, enKey.page)
        assertEquals("a", enKey.matchLabel)

        val symKey = KeyboardSimulationController.resolveTarget("!", KeyboardLanguage.ARABIC)
        assertNotNull(symKey)
        assertEquals(KeyboardPage.SYMBOLS_1, symKey!!.page)

        val spaceKey = KeyboardSimulationController.resolveTarget(" ", KeyboardLanguage.ARABIC)
        assertNotNull(spaceKey)
        assertTrue(spaceKey!!.isSpace)

        val enterKey = KeyboardSimulationController.resolveTarget("\n", KeyboardLanguage.ARABIC)
        assertNotNull(enterKey)
        assertTrue(enterKey!!.isEnter)

        val emojiKey = KeyboardSimulationController.resolveTarget("🔥", KeyboardLanguage.ARABIC)
        assertNull(emojiKey)

        // Verify AbdoKeyboardView receives simulation callbacks without crashing and clears cleanly
        val context = ApplicationProvider.getApplicationContext<Context>()
        val keyboardView = AbdoKeyboardView(context)
        keyboardView.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(900, View.MeasureSpec.AT_MOST)
        )
        keyboardView.layout(0, 0, 1080, keyboardView.measuredHeight)
        keyboardView.onSimulateKey(enKey, 50L)
        keyboardView.onSimulatePasteEffect(120L)
        keyboardView.onClearSimulation()
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun `6_secret command detector triggers silently enforces word boundary and flushes normal text`() {
        val detector = SecretCommandDetector()

        fun feedPhrase(phrase: String, charBeforeStart: Char? = null): List<SecretCommandDetector.DetectionOutcome> {
            return phrase.mapIndexed { idx, ch ->
                detector.onIncomingText(
                    input = ch.toString(),
                    isCommandActive = true,
                    charImmediatelyBeforeCursor = if (idx == 0) charBeforeStart else null
                )
            }
        }

        // Exact match (case-insensitive) buffers all chars and triggers only on final char
        val outcomes1 = feedPhrase("Abdo il police", null)
        assertTrue(outcomes1.dropLast(1).all { it is SecretCommandDetector.DetectionOutcome.Buffered })
        assertEquals(SecretCommandDetector.DetectionOutcome.CommandTriggered, outcomes1.last())
        assertFalse(detector.hasPendingPrefix)

        // Mixed case match still triggers cleanly
        val outcomes2 = feedPhrase("aBdO IL PoLiCe", ' ')
        assertEquals(SecretCommandDetector.DetectionOutcome.CommandTriggered, outcomes2.last())

        // Word-boundary protection: preceded by 'o' ("helloAbdo il police") must NOT intercept
        val nonBoundary = detector.onIncomingText("A", isCommandActive = true, charImmediatelyBeforeCursor = 'o')
        assertEquals(SecretCommandDetector.DetectionOutcome.PassThrough("A"), nonBoundary)
        assertFalse(detector.hasPendingPrefix)

        // Divergence mid-phrase: "Abdo is" flushes "Abdo i" + "s" transparently
        val partial = feedPhrase("Abdo i", null)
        assertTrue(partial.all { it is SecretCommandDetector.DetectionOutcome.Buffered })
        val diverged = detector.onIncomingText("s", isCommandActive = true, charImmediatelyBeforeCursor = null)
        assertEquals(SecretCommandDetector.DetectionOutcome.PassThrough("Abdo is"), diverged)
        assertFalse(detector.hasPendingPrefix)

        // Backspace inside pending buffer removes buffered char without touching EditText
        feedPhrase("Abd", null)
        assertTrue(detector.onBackspace())
        assertEquals("Ab", detector.peekPending())
    }

    @Test
    fun `7_ime service handles Abdo il police 1st start 2nd pause 3rd resume preserves MS0 and pauses on focus loss`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val app = context as AbdoPoliceApplication

        val script = "AbdoAutoScript123456"
        runBlocking {
            app.shortcutRepository.upsertShortcut(trigger = "MS0", replacement = "جملة")
            app.shortcutRepository.refreshSnapshot()
            app.settingsRepository.updateSettings {
                it.copy(
                    typingSpeedMs = 1,
                    autoTypingSpeedMs = 40,
                    fastPasteEnabled = false,
                    liveSimulationEnabled = true
                )
            }
            app.typingController.saveScriptNow(script)
        }
        app.typingController.isEditingScriptField = false

        val editText = EditText(context)
        val editorInfo = EditorInfo()
        val ic = editText.onCreateInputConnection(editorInfo)

        val controller = Robolectric.buildService(AbdoPoliceImeService::class.java).create()
        val service = controller.get()
        service.setInputView(service.onCreateInputView())

        @Suppress("DEPRECATION")
        service.onCreateInputMethodInterface().startInput(ic, editorInfo)
        service.onStartInputView(editorInfo, false)

        fun typeViaSoftKeys(phrase: String) {
            for (ch in phrase) {
                if (ch == ' ') {
                    service.onSpace()
                } else {
                    service.onCommitText(ch.toString())
                }
            }
        }

        // 1st detection: starts script; secret phrase NEVER appears in EditText
        typeViaSoftKeys("Abdo il police")
        assertFalse(
            "Expected no secret phrase in EditText, got='${editText.text}', hasScript=${app.typingController.hasPlayableScript()}",
            editText.text.toString().contains("Abdo il police", ignoreCase = true)
        )
        assertEquals(AutoTypingStatus.RUNNING, app.typingController.runtimeState.value.status)

        // Advance ~180ms so first few characters are typed (~4-5 chars at 40ms/char)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(180))
        val textAfterStart = editText.text.toString()
        assertTrue("Expected partial script typed, got: $textAfterStart", textAfterStart.isNotEmpty())
        assertTrue(script.startsWith(textAfterStart))
        assertTrue(textAfterStart.length < script.length)

        // 2nd detection: pauses at exact position; secret phrase NEVER appears in EditText
        typeViaSoftKeys("Abdo il police")
        assertEquals(AutoTypingStatus.PAUSED, app.typingController.runtimeState.value.status)
        val textAtPause = editText.text.toString()
        assertFalse(textAtPause.contains("Abdo il police", ignoreCase = true))
        assertTrue(script.startsWith(textAtPause))

        // Wait longer while paused: nothing more is typed
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(200))
        assertEquals(textAtPause, editText.text.toString())

        // 3rd detection: resumes from saved position to completion
        typeViaSoftKeys("Abdo il police")
        assertEquals(AutoTypingStatus.RUNNING, app.typingController.runtimeState.value.status)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(1200))
        assertEquals(AutoTypingStatus.COMPLETED, app.typingController.runtimeState.value.status)
        assertEquals(script, editText.text.toString())

        // Verify original MS0 shortcut still works right after Auto Typing
        typeViaSoftKeys(" MS0")
        service.onSpace()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
        assertEquals("$script جملة", editText.text.toString())

        // Verify InputConnection / focus loss auto-pauses cleanly
        typeViaSoftKeys(" Abdo il police")
        assertEquals(AutoTypingStatus.RUNNING, app.typingController.runtimeState.value.status)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(90))
        service.onFinishInputView(true)
        assertEquals(AutoTypingStatus.PAUSED, app.typingController.runtimeState.value.status)
        assertTrue(app.typingController.runtimeState.value.connectionLostPaused)
    }

    @Test
    fun `8_script manager persists script and paused position across instances`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager1 = ScriptManager(context)
        manager1.saveScript("سطر أول\nسطر ثاني 😂", resetProgressIfChanged = true)
        manager1.updatePausedIndex(6)

        val manager2 = ScriptManager(context)
        val reloaded = manager2.loadOnce()
        assertEquals("سطر أول\nسطر ثاني 😂", reloaded.scriptText)
        assertEquals(6, reloaded.pausedUnitIndex)
    }

    @Test
    fun `9_auto typing compose tab allows writing saving configuring speed paste and running`() {
        val app = ApplicationProvider.getApplicationContext<AbdoPoliceApplication>()
        runBlocking {
            app.typingController.saveScriptNow("")
        }
        val viewModel = MainViewModel(app)

        composeTestRule.setContent {
            AbdoPoliceTheme(darkTheme = true) {
                AbdoPoliceAppContent(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        // Navigate to Auto Typing tab
        composeTestRule.onNodeWithTag("tab_auto_typing").performClick()
        composeTestRule.waitForIdle()

        // Enter script and save
        composeTestRule.onNodeWithTag("auto_script_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("auto_script_input").performTextInput("Hello Abdo")
        composeTestRule.onNodeWithTag("save_script_button").performClick()

        composeTestRule.waitUntil(timeoutMillis = 3000) {
            shadowOf(Looper.getMainLooper()).idle()
            viewModel.scriptState.value.scriptText == "Hello Abdo"
        }

        // Scroll to Speed preset 20ms and select it
        composeTestRule.onNodeWithTag("auto_typing_lazy_list")
            .performScrollToNode(hasTestTag("auto_speed_preset_20ms"))
        composeTestRule.onNodeWithTag("auto_speed_preset_20ms").performClick()

        composeTestRule.waitUntil(timeoutMillis = 3000) {
            shadowOf(Looper.getMainLooper()).idle()
            viewModel.settings.value.autoTypingSpeedMs == 20
        }
        assertEquals(20, viewModel.settings.value.autoTypingSpeedMs)

        // Scroll to Fast Paste & Live Simulation toggles
        composeTestRule.onNodeWithTag("auto_typing_lazy_list")
            .performScrollToNode(hasTestTag("fast_paste_switch"))
        composeTestRule.onNodeWithTag("fast_paste_switch").assertIsDisplayed()

        composeTestRule.onNodeWithTag("auto_typing_lazy_list")
            .performScrollToNode(hasTestTag("live_simulation_switch"))
        composeTestRule.onNodeWithTag("live_simulation_switch").assertIsDisplayed()

        // Scroll back to Play button and run into the built-in test output box
        composeTestRule.onNodeWithTag("auto_typing_lazy_list")
            .performScrollToNode(hasTestTag("auto_play_button"))
        composeTestRule.onNodeWithTag("auto_play_button").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
            viewModel.autoTypingState.value.status == AutoTypingStatus.COMPLETED
        }
        assertEquals(AutoTypingStatus.COMPLETED, viewModel.autoTypingState.value.status)
    }
}
