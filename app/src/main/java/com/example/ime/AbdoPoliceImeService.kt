package com.example.ime

import android.content.Intent
import android.content.ClipboardManager
import android.inputmethodservice.InputMethodService
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnection
import com.example.AbdoPoliceApplication
import com.example.MainActivity
import com.example.autotyper.AutoTypingStatus
import com.example.autotyper.InputConnectionAutoTarget
import com.example.autotyper.SecretCommandDetector
import com.example.autotyper.TypingController
import com.example.data.KeyboardLanguage
import com.example.data.SettingsRepository
import com.example.data.ShortcutRepository
import com.example.engine.InputConnectionTypingTarget
import com.example.engine.ShortcutExpander
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

open class AbdoPoliceImeService : InputMethodService(), AbdoKeyboardView.Listener {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var shortcutRepository: ShortcutRepository
    private lateinit var settingsRepository: SettingsRepository
    private lateinit var shortcutExpander: ShortcutExpander
    private lateinit var typingTarget: InputConnectionTypingTarget
    private lateinit var typingController: TypingController
    private lateinit var autoTypingTarget: InputConnectionAutoTarget

    private val secretCommandDetector = SecretCommandDetector()

    private var keyboardView: AbdoKeyboardView? = null

    /**
     * Lightweight fallback rolling buffer for external USB OTG / Bluetooth keyboards
     * in custom target apps that might return null for getTextBeforeCursor().
     */
    private val hardwareFallbackBuffer = StringBuilder(64)

    override fun onCreate() {
        super.onCreate()
        val app = application as AbdoPoliceApplication
        shortcutRepository = app.shortcutRepository
        settingsRepository = app.settingsRepository
        typingController = app.typingController
        shortcutExpander = ShortcutExpander(serviceScope)
        typingTarget = InputConnectionTypingTarget { currentInputConnection }
        autoTypingTarget = InputConnectionAutoTarget(
            inputConnectionProvider = { currentInputConnection },
            editorInfoProvider = { currentInputEditorInfo }
        )

        // Eagerly load settings and shortcuts into memory and keep them synced
        serviceScope.launch {
            settingsRepository.loadOnce()
            secretCommandDetector.commandPhrase = settingsRepository.cachedSettings.secretCommandPhrase
            keyboardView?.applySettings(settingsRepository.cachedSettings)
        }
        serviceScope.launch {
            settingsRepository.settingsFlow.collect { latest ->
                secretCommandDetector.commandPhrase = latest.secretCommandPhrase
                keyboardView?.applySettings(latest)
            }
        }
        serviceScope.launch {
            shortcutRepository.refreshSnapshot()
            shortcutRepository.allShortcutsFlow.collect {
                // Flow onEach updates shortcutRepository.snapshot automatically
            }
        }
    }

    override fun onCreateInputView(): View {
        val view = AbdoKeyboardView(this).apply {
            listener = this@AbdoPoliceImeService
            applySettings(settingsRepository.cachedSettings)
        }
        keyboardView = view
        typingController.attachImeTarget(autoTypingTarget, view)
        return view
    }

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        hardwareFallbackBuffer.clear()
        secretCommandDetector.reset()
        shortcutExpander.cancelActiveExpansion()
        keyboardView?.setMacroRunning(false)
        typingController.attachImeTarget(autoTypingTarget, keyboardView)
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        val view = keyboardView ?: return
        view.applySettings(settingsRepository.cachedSettings)
        typingController.attachImeTarget(autoTypingTarget, view)
        updateEnterKeyStyle(info)
        updateAutoCapitalization()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        flushPendingSecretPrefix()
        shortcutExpander.cancelActiveExpansion()
        keyboardView?.setMacroRunning(false)
        keyboardView?.onClearSimulation()
        typingController.onInputLost()
    }

    override fun onFinishInput() {
        super.onFinishInput()
        hardwareFallbackBuffer.clear()
        secretCommandDetector.reset()
        shortcutExpander.cancelActiveExpansion()
        typingController.detachImeTargetIfMatches(autoTypingTarget)
    }

    override fun onDestroy() {
        super.onDestroy()
        typingController.detachImeTargetIfMatches(autoTypingTarget)
        shortcutExpander.cancelActiveExpansion()
        serviceScope.cancel()
    }

    // ---- Soft Keyboard Callbacks ----

    override fun onCommitText(text: String) {
        shortcutExpander.cancelActiveExpansion()
        if (typingController.runtimeState.value.status == AutoTypingStatus.RUNNING) {
            typingController.pause(connectionLost = false)
        }

        val ic = currentInputConnection ?: return
        when (val outcome = secretCommandDetector.onIncomingText(
            input = text,
            isCommandActive = isSecretCommandContextActive(),
            charImmediatelyBeforeCursor = charImmediatelyBeforeCursor(ic)
        )) {
            SecretCommandDetector.DetectionOutcome.Buffered -> {
                return
            }
            SecretCommandDetector.DetectionOutcome.CommandTriggered -> {
                hardwareFallbackBuffer.clear()
                typingController.toggleBySecretCommand(autoTypingTarget)
                return
            }
            is SecretCommandDetector.DetectionOutcome.PassThrough -> {
                if (outcome.textToCommit.isNotEmpty()) {
                    ic.commitText(outcome.textToCommit, 1)
                    appendToFallbackBuffer(outcome.textToCommit)
                }
            }
        }
    }

    override fun onPaste() {
        flushPendingSecretPrefix()
        shortcutExpander.cancelActiveExpansion()
        if (typingController.runtimeState.value.status == AutoTypingStatus.RUNNING) {
            typingController.pause(connectionLost = false)
        }
        val clipboard = getSystemService(CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        val clip = clipboard.primaryClip ?: return
        if (clip.itemCount == 0) return
        val pastedText = clip.getItemAt(0).coerceToText(this)?.toString() ?: return
        if (pastedText.isNotEmpty()) {
            currentInputConnection?.commitText(pastedText, 1)
        }
    }

    /** Inserts the laugh as one atomic InputConnection operation, never character-by-character. */
    override fun onFastCommitText(text: String) {
        flushPendingSecretPrefix()
        shortcutExpander.cancelActiveExpansion()
        if (typingController.runtimeState.value.status == AutoTypingStatus.RUNNING) {
            typingController.pause(connectionLost = false)
        }
        currentInputConnection?.commitText(text, 1)
    }

    override fun onBackspace() {
        if (secretCommandDetector.onBackspace()) {
            return
        }
        if (shortcutExpander.isExpanding) {
            shortcutExpander.cancelActiveExpansion()
            keyboardView?.setMacroRunning(false)
        }
        if (typingController.runtimeState.value.status == AutoTypingStatus.RUNNING) {
            typingController.pause(connectionLost = false)
        }
        val ic = currentInputConnection ?: return
        val selected = ic.getSelectedText(0)
        if (!selected.isNullOrEmpty()) {
            ic.commitText("", 1)
        } else {
            ic.deleteSurroundingText(1, 0)
        }
        if (hardwareFallbackBuffer.isNotEmpty()) {
            hardwareFallbackBuffer.deleteCharAt(hardwareFallbackBuffer.length - 1)
        }
    }

    override fun onSpace() {
        val ic = currentInputConnection
        if (secretCommandDetector.hasPendingPrefix) {
            when (val outcome = secretCommandDetector.onIncomingText(
                input = " ",
                isCommandActive = isSecretCommandContextActive(),
                charImmediatelyBeforeCursor = charImmediatelyBeforeCursor(ic)
            )) {
                SecretCommandDetector.DetectionOutcome.Buffered -> return
                SecretCommandDetector.DetectionOutcome.CommandTriggered -> {
                    hardwareFallbackBuffer.clear()
                    typingController.toggleBySecretCommand(autoTypingTarget)
                    return
                }
                is SecretCommandDetector.DetectionOutcome.PassThrough -> {
                    if (outcome.textToCommit.isNotEmpty()) {
                        ic?.commitText(outcome.textToCommit, 1)
                        hardwareFallbackBuffer.clear()
                        updateAutoCapitalization()
                    }
                    return
                }
            }
        }

        val settings = settingsRepository.cachedSettings
        val expanded = shortcutExpander.tryExpandOnSpace(
            target = typingTarget,
            snapshot = shortcutRepository.snapshot,
            caseInsensitive = settings.caseInsensitiveShortcuts,
            intervalMs = settings.typingSpeedMs.toLong(),
            fallbackBuffer = hardwareFallbackBuffer
        ) { running ->
            keyboardView?.setMacroRunning(running)
        }

        if (expanded) {
            hardwareFallbackBuffer.clear()
            return
        }

        ic?.commitText(" ", 1)
        hardwareFallbackBuffer.clear()
        updateAutoCapitalization()
    }

    override fun onEnter() {
        flushPendingSecretPrefix()
        shortcutExpander.cancelActiveExpansion()
        hardwareFallbackBuffer.clear()
        val ic = currentInputConnection ?: return
        val info = currentInputEditorInfo
        val imeAction = info?.imeOptions?.and(EditorInfo.IME_MASK_ACTION) ?: EditorInfo.IME_ACTION_NONE
        val isMultiLine = info != null &&
            (info.inputType and android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0

        if (!isMultiLine && imeAction != EditorInfo.IME_ACTION_NONE &&
            imeAction != EditorInfo.IME_ACTION_UNSPECIFIED
        ) {
            ic.performEditorAction(imeAction)
        } else {
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
        }
    }

    override fun onLanguageToggle(newLanguage: KeyboardLanguage) {
        serviceScope.launch {
            settingsRepository.updateSettings { it.copy(activeLanguage = newLanguage) }
        }
        updateEnterKeyStyle(currentInputEditorInfo)
    }

    override fun onOpenSettings() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(intent)
    }

    override fun onStopMacro() {
        shortcutExpander.cancelActiveExpansion()
        keyboardView?.setMacroRunning(false)
    }

    // ---- External USB OTG & Bluetooth Hardware Keyboard Support ----

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (event == null) return super.onKeyDown(keyCode, event)

        val hasSystemModifiers = event.isCtrlPressed || event.isAltPressed || event.isMetaPressed

        if (keyCode == KeyEvent.KEYCODE_ESCAPE) {
            if (shortcutExpander.isExpanding) {
                shortcutExpander.cancelActiveExpansion()
                keyboardView?.setMacroRunning(false)
                return true
            }
            if (typingController.runtimeState.value.status == AutoTypingStatus.RUNNING) {
                typingController.pause(connectionLost = false)
                return true
            }
        }

        if (keyCode == KeyEvent.KEYCODE_DEL) {
            if (secretCommandDetector.onBackspace()) {
                return true
            }
            if (shortcutExpander.isExpanding) {
                shortcutExpander.cancelActiveExpansion()
                keyboardView?.setMacroRunning(false)
            }
            if (hardwareFallbackBuffer.isNotEmpty()) {
                hardwareFallbackBuffer.deleteCharAt(hardwareFallbackBuffer.length - 1)
            }
            return super.onKeyDown(keyCode, event)
        }

        if (keyCode == KeyEvent.KEYCODE_SPACE && !hasSystemModifiers && event.repeatCount == 0) {
            val ic = currentInputConnection
            if (secretCommandDetector.hasPendingPrefix) {
                when (val outcome = secretCommandDetector.onIncomingText(
                    input = " ",
                    isCommandActive = isSecretCommandContextActive(),
                    charImmediatelyBeforeCursor = charImmediatelyBeforeCursor(ic)
                )) {
                    SecretCommandDetector.DetectionOutcome.Buffered -> return true
                    SecretCommandDetector.DetectionOutcome.CommandTriggered -> {
                        hardwareFallbackBuffer.clear()
                        typingController.toggleBySecretCommand(autoTypingTarget)
                        return true
                    }
                    is SecretCommandDetector.DetectionOutcome.PassThrough -> {
                        if (outcome.textToCommit.isNotEmpty()) {
                            ic?.commitText(outcome.textToCommit, 1)
                            hardwareFallbackBuffer.clear()
                        }
                        return true
                    }
                }
            }

            val settings = settingsRepository.cachedSettings
            val expanded = shortcutExpander.tryExpandOnSpace(
                target = typingTarget,
                snapshot = shortcutRepository.snapshot,
                caseInsensitive = settings.caseInsensitiveShortcuts,
                intervalMs = settings.typingSpeedMs.toLong(),
                fallbackBuffer = hardwareFallbackBuffer
            ) { running ->
                keyboardView?.setMacroRunning(running)
            }
            hardwareFallbackBuffer.clear()
            if (expanded) {
                return true // Consume hardware Space key so no stray space is inserted
            }
        }

        if (!hasSystemModifiers) {
            val unicode = event.unicodeChar
            if (unicode != 0 && !Character.isISOControl(unicode)) {
                val charStr = String(Character.toChars(unicode))
                val ic = currentInputConnection
                if (isSecretCommandContextActive()) {
                    val hadPrefix = secretCommandDetector.hasPendingPrefix
                    when (val outcome = secretCommandDetector.onIncomingText(
                        input = charStr,
                        isCommandActive = true,
                        charImmediatelyBeforeCursor = charImmediatelyBeforeCursor(ic)
                    )) {
                        SecretCommandDetector.DetectionOutcome.Buffered -> {
                            return true
                        }
                        SecretCommandDetector.DetectionOutcome.CommandTriggered -> {
                            hardwareFallbackBuffer.clear()
                            typingController.toggleBySecretCommand(autoTypingTarget)
                            return true
                        }
                        is SecretCommandDetector.DetectionOutcome.PassThrough -> {
                            if (hadPrefix && outcome.textToCommit.isNotEmpty()) {
                                ic?.commitText(outcome.textToCommit, 1)
                                appendToFallbackBuffer(outcome.textToCommit)
                                return true
                            }
                        }
                    }
                }

                val ch = unicode.toChar()
                if (ch.isWhitespace()) {
                    hardwareFallbackBuffer.clear()
                } else {
                    appendToFallbackBuffer(charStr)
                }
            } else if (keyCode == KeyEvent.KEYCODE_ENTER ||
                keyCode == KeyEvent.KEYCODE_DPAD_LEFT ||
                keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ||
                keyCode == KeyEvent.KEYCODE_DPAD_UP ||
                keyCode == KeyEvent.KEYCODE_DPAD_DOWN
            ) {
                flushPendingSecretPrefix()
                hardwareFallbackBuffer.clear()
            }
        }

        return super.onKeyDown(keyCode, event)
    }

    private fun isSecretCommandContextActive(): Boolean {
        return typingController.hasPlayableScript() && !typingController.isEditingScriptField
    }

    private fun charImmediatelyBeforeCursor(ic: InputConnection?): Char? {
        val before = ic?.getTextBeforeCursor(1, 0)
        if (!before.isNullOrEmpty()) return before[before.length - 1]
        return if (hardwareFallbackBuffer.isNotEmpty()) {
            hardwareFallbackBuffer[hardwareFallbackBuffer.length - 1]
        } else {
            null
        }
    }

    private fun flushPendingSecretPrefix() {
        val leftover = secretCommandDetector.reset()
        if (leftover.isNotEmpty()) {
            currentInputConnection?.commitText(leftover, 1)
            appendToFallbackBuffer(leftover)
        }
    }

    private fun appendToFallbackBuffer(text: String) {
        if (text.any { it.isWhitespace() }) {
            hardwareFallbackBuffer.clear()
            return
        }
        hardwareFallbackBuffer.append(text)
        if (hardwareFallbackBuffer.length > 64) {
            hardwareFallbackBuffer.delete(0, hardwareFallbackBuffer.length - 64)
        }
    }

    private fun updateEnterKeyStyle(info: EditorInfo?) {
        val view = keyboardView ?: return
        val isArabic = settingsRepository.cachedSettings.activeLanguage == KeyboardLanguage.ARABIC
        val action = info?.imeOptions?.and(EditorInfo.IME_MASK_ACTION) ?: EditorInfo.IME_ACTION_NONE
        val isMultiLine = info != null &&
            (info.inputType and android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0

        if (isMultiLine) {
            view.setEnterOptions(if (isArabic) "إدخال" else "return", isAccentAction = false)
            return
        }

        when (action) {
            EditorInfo.IME_ACTION_SEARCH -> view.setEnterOptions(if (isArabic) "بحث" else "search", true)
            EditorInfo.IME_ACTION_SEND -> view.setEnterOptions(if (isArabic) "إرسال" else "send", true)
            EditorInfo.IME_ACTION_GO -> view.setEnterOptions(if (isArabic) "انتقال" else "go", true)
            EditorInfo.IME_ACTION_NEXT -> view.setEnterOptions(if (isArabic) "التالي" else "next", true)
            EditorInfo.IME_ACTION_DONE -> view.setEnterOptions(if (isArabic) "تم" else "done", true)
            else -> view.setEnterOptions(if (isArabic) "إدخال" else "return", false)
        }
    }

    private fun updateAutoCapitalization() {
        if (settingsRepository.cachedSettings.activeLanguage != KeyboardLanguage.ENGLISH) return
        val ic: InputConnection = currentInputConnection ?: return
        val info = currentInputEditorInfo ?: return
        if (info.inputType and android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES == 0) return

        val extracted = ic.getExtractedText(ExtractedTextRequest(), 0)
        val cursorCaps = ic.getCursorCapsMode(info.inputType)
        if (cursorCaps != 0 || extracted?.text.isNullOrEmpty()) {
            keyboardView?.setShiftState(ShiftState.SINGLE)
        }
    }
}
