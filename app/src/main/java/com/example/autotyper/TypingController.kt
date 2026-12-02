package com.example.autotyper

import com.example.data.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Shared process-wide coordinator linking [ScriptManager], [SettingsRepository],
 * [AutoTypingEngine], and the active IME [AutoTypingTarget] + [KeyboardSimulationSink].
 */
class TypingController(
    private val scriptManager: ScriptManager,
    private val settingsRepository: SettingsRepository,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
) {
    private val engine = AutoTypingEngine(scope)

    val runtimeState: StateFlow<AutoTypingRuntimeState> = engine.state
    val scriptFlow: Flow<AutoScriptState> = scriptManager.scriptFlow

    @Volatile
    var isEditingScriptField: Boolean = false

    @Volatile
    private var activeImeTarget: AutoTypingTarget? = null

    @Volatile
    private var fallbackTestTarget: AutoTypingTarget? = null

    @Volatile
    private var simulationSink: KeyboardSimulationSink? = null

    @Volatile
    private var fallbackSimulationSink: KeyboardSimulationSink? = null

    @Volatile
    private var scriptModifiedInSession: Boolean = false

    init {
        scope.launch {
            val loaded = scriptManager.loadOnce()
            if (!scriptModifiedInSession) {
                engine.syncScriptMetadata(loaded.scriptText, loaded.pausedUnitIndex)
            }
        }
    }

    fun attachImeTarget(target: AutoTypingTarget?, sink: KeyboardSimulationSink?) {
        activeImeTarget = target
        simulationSink = sink
    }

    fun detachImeTargetIfMatches(target: AutoTypingTarget?) {
        if (target == null || activeImeTarget === target) {
            if (engine.state.value.status == AutoTypingStatus.RUNNING) {
                pause(connectionLost = true)
            }
            activeImeTarget = null
            simulationSink = null
        }
    }

    fun attachFallbackTestTarget(
        target: AutoTypingTarget?,
        sink: KeyboardSimulationSink? = fallbackSimulationSink
    ) {
        fallbackTestTarget = target
        fallbackSimulationSink = sink
    }

    fun detachFallbackTestTarget(target: AutoTypingTarget? = null) {
        if (target == null || fallbackTestTarget === target) {
            if (activeImeTarget == null && engine.state.value.status == AutoTypingStatus.RUNNING) {
                pause(connectionLost = true)
            }
            fallbackTestTarget = null
            fallbackSimulationSink = null
        }
    }

    fun hasPlayableScript(): Boolean = scriptManager.cachedState.scriptText.isNotEmpty()

    fun currentScriptCached(): AutoScriptState = scriptManager.cachedState

    fun syncScript(text: String) {
        scriptModifiedInSession = true
        scope.launch {
            saveScriptNow(text)
        }
    }

    suspend fun saveScriptNow(text: String) {
        scriptModifiedInSession = true
        scriptManager.saveScript(text, resetProgressIfChanged = true)
        val updated = scriptManager.cachedState
        engine.syncScriptMetadata(updated.scriptText, updated.pausedUnitIndex)
    }

    /**
     * 3-state cycle controlled by the secret phrase "Abdo il police":
     * 1st detection: start typing script from beginning
     * 2nd detection: pause and save exact position
     * 3rd detection: resume from saved position
     */
    fun toggleBySecretCommand(targetOverride: AutoTypingTarget? = null) {
        val current = engine.state.value
        val target = targetOverride ?: activeImeTarget ?: fallbackTestTarget ?: return
        when (current.status) {
            AutoTypingStatus.RUNNING -> pause(connectionLost = false)
            AutoTypingStatus.PAUSED -> resume(targetOverride = target)
            AutoTypingStatus.IDLE, AutoTypingStatus.COMPLETED -> start(targetOverride = target)
        }
    }

    fun start(targetOverride: AutoTypingTarget? = null): Boolean {
        val target = targetOverride ?: activeImeTarget ?: fallbackTestTarget ?: return false
        val script = scriptManager.cachedState.scriptText
        if (script.isEmpty() || !target.isReady()) return false
        val activeSink = resolveSinkForTarget(target, targetOverride)

        engine.startFromBeginning(
            script = script,
            target = target,
            config = buildConfig(),
            simulationSink = activeSink,
            onPersistPosition = { pos -> persistPausedPosition(pos) }
        )
        return true
    }

    fun pause(connectionLost: Boolean = false) {
        val activeSink = simulationSink ?: fallbackSimulationSink
        engine.pause(
            simulationSink = activeSink,
            connectionLost = connectionLost,
            onPersistPosition = { pos -> persistPausedPosition(pos) }
        )
    }

    fun resume(targetOverride: AutoTypingTarget? = null): Boolean {
        val target = targetOverride ?: activeImeTarget ?: fallbackTestTarget ?: return false
        val script = scriptManager.cachedState.scriptText
        if (script.isEmpty() || !target.isReady()) return false
        val activeSink = resolveSinkForTarget(target, targetOverride)

        engine.resume(
            script = script,
            target = target,
            config = buildConfig(),
            simulationSink = activeSink,
            onPersistPosition = { pos -> persistPausedPosition(pos) }
        )
        return true
    }

    fun restart() {
        val script = scriptManager.cachedState.scriptText
        val activeSink = simulationSink ?: fallbackSimulationSink
        engine.restart(
            script = script,
            simulationSink = activeSink,
            onPersistPosition = { pos -> persistPausedPosition(pos) }
        )
    }

    fun onInputLost() {
        if (engine.state.value.status == AutoTypingStatus.RUNNING) {
            pause(connectionLost = true)
        }
    }

    private fun resolveSinkForTarget(
        resolvedTarget: AutoTypingTarget,
        targetOverride: AutoTypingTarget?
    ): KeyboardSimulationSink? {
        return when {
            targetOverride == null && activeImeTarget != null -> simulationSink
            resolvedTarget === activeImeTarget -> simulationSink
            resolvedTarget === fallbackTestTarget -> fallbackSimulationSink
            else -> simulationSink ?: fallbackSimulationSink
        }
    }

    private fun buildConfig(): AutoTypingRunConfig {
        val s = settingsRepository.cachedSettings
        return AutoTypingRunConfig(
            speedMs = s.autoTypingSpeedMs.toLong(),
            fastPasteEnabled = s.fastPasteEnabled,
            minRepeatCount = s.fastPasteMinRepeatCount,
            autoSendAfterPaste = s.autoSendAfterPaste,
            liveSimulationEnabled = s.liveSimulationEnabled,
            preferredLanguage = s.activeLanguage
        )
    }

    private fun persistPausedPosition(pos: Int) {
        scope.launch {
            scriptManager.updatePausedIndex(pos)
        }
    }
}
