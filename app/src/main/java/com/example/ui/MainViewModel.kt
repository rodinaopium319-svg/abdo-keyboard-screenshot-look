package com.example.ui

import android.app.Application
import android.content.Context
import android.hardware.input.InputManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.AbdoPoliceApplication
import com.example.autotyper.AutoScriptState
import com.example.autotyper.AutoTypingRuntimeState
import com.example.autotyper.AutoTypingTarget
import com.example.autotyper.KeyboardSimulationSink
import com.example.data.KeyboardLanguage
import com.example.data.KeyboardSettings
import com.example.data.KeyboardTheme
import com.example.data.ShortcutEntity
import com.example.util.ImeStatusHelper
import com.example.util.ImeSystemStatus
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class AppTab(val tag: String) {
    HOME("tab_home"),
    SHORTCUTS("tab_shortcuts"),
    AUTO_TYPING("tab_auto_typing"),
    SPEED("tab_speed"),
    DESIGN("tab_design")
}

sealed interface UiEvent {
    data class ShowMessage(val text: String) : UiEvent
    data class CopyJsonToClipboard(val json: String) : UiEvent
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as AbdoPoliceApplication
    private val shortcutRepository = app.shortcutRepository
    private val settingsRepository = app.settingsRepository
    private val scriptManager = app.scriptManager
    private val typingController = app.typingController

    val shortcuts: StateFlow<List<ShortcutEntity>> = shortcutRepository.allShortcutsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val settings: StateFlow<KeyboardSettings> = settingsRepository.settingsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = settingsRepository.cachedSettings
        )

    val scriptState: StateFlow<AutoScriptState> = scriptManager.scriptFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = scriptManager.cachedState
        )

    val autoTypingState: StateFlow<AutoTypingRuntimeState> = typingController.runtimeState

    private val _scriptDraft = MutableStateFlow(scriptManager.cachedState.scriptText)
    val scriptDraft: StateFlow<String> = _scriptDraft.asStateFlow()

    private var scriptDraftDirty = false
    private var autoSaveJob: Job? = null

    private val _imeStatus = MutableStateFlow(ImeStatusHelper.getStatus(application))
    val imeStatus: StateFlow<ImeSystemStatus> = _imeStatus.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _events = Channel<UiEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    private val inputManager = application.getSystemService(Context.INPUT_SERVICE) as? InputManager
    private val inputDeviceListener = object : InputManager.InputDeviceListener {
        override fun onInputDeviceAdded(deviceId: Int) = refreshImeStatus()
        override fun onInputDeviceRemoved(deviceId: Int) = refreshImeStatus()
        override fun onInputDeviceChanged(deviceId: Int) = refreshImeStatus()
    }

    init {
        viewModelScope.launch {
            settingsRepository.loadOnce()
            shortcutRepository.refreshSnapshot()
            val loadedScript = scriptManager.loadOnce()
            if (!scriptDraftDirty) {
                _scriptDraft.value = loadedScript.scriptText
            }
        }
        inputManager?.registerInputDeviceListener(inputDeviceListener, null)
    }

    override fun onCleared() {
        super.onCleared()
        typingController.isEditingScriptField = false
        inputManager?.unregisterInputDeviceListener(inputDeviceListener)
    }

    fun refreshImeStatus() {
        _imeStatus.value = ImeStatusHelper.getStatus(getApplication())
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    // ---- Shortcut CRUD ----

    fun saveShortcut(
        id: Long? = null,
        trigger: String,
        replacement: String,
        isEnabled: Boolean = true
    ) {
        val cleanTrigger = trigger.trim()
        if (cleanTrigger.isEmpty()) {
            sendEvent(UiEvent.ShowMessage("يرجى إدخال رمز الاختصار"))
            return
        }
        if (cleanTrigger.any(Char::isWhitespace)) {
            sendEvent(UiEvent.ShowMessage("لا يمكن أن يحتوي الاختصار على مسافات"))
            return
        }
        if (replacement.isEmpty()) {
            sendEvent(UiEvent.ShowMessage("يرجى إدخال النص البديل"))
            return
        }

        viewModelScope.launch {
            runCatching {
                shortcutRepository.upsertShortcut(
                    id = id,
                    trigger = cleanTrigger,
                    replacement = replacement,
                    isEnabled = isEnabled
                )
            }.onSuccess {
                sendEvent(UiEvent.ShowMessage("تم حفظ الاختصار \"$cleanTrigger\""))
            }.onFailure { err ->
                sendEvent(UiEvent.ShowMessage("تعذر الحفظ: ${err.localizedMessage ?: "خطأ"}"))
            }
        }
    }

    fun toggleShortcutEnabled(id: Long, enabled: Boolean) {
        viewModelScope.launch {
            shortcutRepository.setEnabled(id, enabled)
        }
    }

    fun deleteShortcut(shortcut: ShortcutEntity) {
        viewModelScope.launch {
            shortcutRepository.deleteById(shortcut.id)
            sendEvent(UiEvent.ShowMessage("تم حذف الاختصار \"${shortcut.trigger}\""))
        }
    }

    // ---- JSON Import & Export ----

    suspend fun buildExportJson(): String {
        return shortcutRepository.exportJson()
    }

    fun copyExportJson() {
        viewModelScope.launch {
            val json = shortcutRepository.exportJson()
            _events.send(UiEvent.CopyJsonToClipboard(json))
        }
    }

    fun importJson(rawJson: String, replaceExisting: Boolean) {
        viewModelScope.launch {
            val result = shortcutRepository.importJson(rawJson, replaceExisting)
            result.onSuccess { count ->
                if (count == 0) {
                    sendEvent(UiEvent.ShowMessage("لم يتم العثور على اختصارات صالحة في JSON"))
                } else {
                    sendEvent(UiEvent.ShowMessage("تم استيراد $count اختصار بنجاح"))
                }
            }.onFailure { err ->
                sendEvent(
                    UiEvent.ShowMessage("فشل استيراد JSON: ${err.localizedMessage ?: "صيغة غير صالحة"}")
                )
            }
        }
    }

    // ---- Auto Typing Script & Playback ----

    fun updateScriptDraft(text: String) {
        scriptDraftDirty = true
        _scriptDraft.value = text
        autoSaveJob?.cancel()
        autoSaveJob = viewModelScope.launch {
            delay(350L)
            typingController.saveScriptNow(text)
            scriptDraftDirty = false
        }
    }

    fun saveScriptNow() {
        autoSaveJob?.cancel()
        val text = _scriptDraft.value
        viewModelScope.launch {
            typingController.saveScriptNow(text)
            scriptDraftDirty = false
            sendEvent(UiEvent.ShowMessage("تم حفظ السكربت بنجاح"))
        }
    }

    fun setScriptFieldFocused(focused: Boolean) {
        typingController.isEditingScriptField = focused
    }

    fun attachFallbackTestTarget(target: AutoTypingTarget?, sink: KeyboardSimulationSink?) {
        typingController.attachFallbackTestTarget(target, sink)
    }

    fun detachFallbackTestTarget(target: AutoTypingTarget?) {
        typingController.detachFallbackTestTarget(target)
    }

    fun startAutoTyping() {
        val draft = _scriptDraft.value
        if (draft.isEmpty()) {
            sendEvent(UiEvent.ShowMessage("يرجى كتابة أو لصق السكربت أولاً"))
            return
        }
        viewModelScope.launch {
            autoSaveJob?.cancel()
            if (draft != typingController.currentScriptCached().scriptText) {
                typingController.saveScriptNow(draft)
                scriptDraftDirty = false
            }
            val started = typingController.start()
            if (!started) {
                sendEvent(UiEvent.ShowMessage("تعذر التشغيل: فعّل مربع الاختبار أو اكتب ${settingsRepository.cachedSettings.secretCommandPhrase} داخل أي تطبيق"))
            }
        }
    }

    fun pauseAutoTyping() {
        typingController.pause(connectionLost = false)
    }

    fun resumeAutoTyping() {
        val draft = _scriptDraft.value
        if (draft.isEmpty()) {
            sendEvent(UiEvent.ShowMessage("يرجى كتابة السكربت أولاً"))
            return
        }
        viewModelScope.launch {
            autoSaveJob?.cancel()
            if (draft != typingController.currentScriptCached().scriptText) {
                typingController.saveScriptNow(draft)
                scriptDraftDirty = false
            }
            val resumed = typingController.resume()
            if (!resumed) {
                sendEvent(UiEvent.ShowMessage("تعذر الاستكمال: لا يوجد مربع كتابة نشط"))
            }
        }
    }

    fun restartAutoTyping() {
        val draft = _scriptDraft.value
        viewModelScope.launch {
            autoSaveJob?.cancel()
            if (draft != typingController.currentScriptCached().scriptText) {
                typingController.saveScriptNow(draft)
                scriptDraftDirty = false
            }
            typingController.restart()
        }
    }

    fun setSecretCommandPhrase(phrase: String) {
        val clean = phrase.trim()
        if (clean.isEmpty()) {
            sendEvent(UiEvent.ShowMessage("أدخل كلمة سر صحيحة"))
            return
        }
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(secretCommandPhrase = clean) }
            sendEvent(UiEvent.ShowMessage("تم حفظ كلمة السر"))
        }
    }

    fun setAutoTypingSpeedMs(ms: Int) {
        val clamped = ms.coerceIn(KeyboardSettings.MIN_SPEED_MS, KeyboardSettings.MAX_SPEED_MS)
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(autoTypingSpeedMs = clamped) }
        }
    }

    fun setFastPasteEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(fastPasteEnabled = enabled) }
        }
    }

    fun setFastPasteMinRepeatCount(count: Int) {
        val clamped = count.coerceIn(KeyboardSettings.MIN_PASTE_REPEAT, KeyboardSettings.MAX_PASTE_REPEAT)
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(fastPasteMinRepeatCount = clamped) }
        }
    }

    fun setAutoSendAfterPaste(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(autoSendAfterPaste = enabled) }
        }
    }

    fun setLiveSimulationEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(liveSimulationEnabled = enabled) }
        }
    }

    // ---- Speed & Customization Settings ----

    fun setTypingSpeed(ms: Int) {
        val clamped = ms.coerceIn(KeyboardSettings.MIN_SPEED_MS, KeyboardSettings.MAX_SPEED_MS)
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(typingSpeedMs = clamped) }
        }
    }

    fun setTheme(theme: KeyboardTheme) {
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(theme = theme) }
        }
    }

    fun setKeyboardHeight(heightDp: Int) {
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(keyboardHeightDp = heightDp) }
        }
    }

    fun setKeyboardWidthPercent(percent: Int) {
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(keyboardWidthPercent = percent) }
        }
    }

    fun setKeySizeScale(scale: Float) {
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(keySizeScale = scale) }
        }
    }

    fun setFontSizeSp(sizeSp: Float) {
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(fontSizeSp = sizeSp) }
        }
    }

    fun setLetterClarity(clarity: Int) {
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(letterClarity = clarity) }
        }
    }

    fun setHapticEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(hapticEnabled = enabled) }
        }
    }

    fun setKeyPopupEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(keyPopupEnabled = enabled) }
        }
    }

    fun setCaseInsensitiveShortcuts(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(caseInsensitiveShortcuts = enabled) }
        }
    }

    fun setActiveLanguage(language: KeyboardLanguage) {
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(activeLanguage = language) }
        }
    }

    fun resetAppearanceDefaults() {
        viewModelScope.launch {
            settingsRepository.resetAppearanceDefaults()
            sendEvent(UiEvent.ShowMessage("تمت استعادة الإعدادات الافتراضية للتصميم"))
        }
    }

    private fun sendEvent(event: UiEvent) {
        viewModelScope.launch {
            _events.send(event)
        }
    }
}
