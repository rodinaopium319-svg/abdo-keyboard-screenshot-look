package com.example.autotyper

import com.example.data.KeyboardLanguage
import com.example.engine.TextUnitSplitter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class AutoTypingStatus {
    IDLE,
    RUNNING,
    PAUSED,
    COMPLETED
}

data class AutoTypingRuntimeState(
    val status: AutoTypingStatus = AutoTypingStatus.IDLE,
    val currentUnitIndex: Int = 0,
    val totalUnits: Int = 0,
    val lastEventWasPaste: Boolean = false,
    val connectionLostPaused: Boolean = false
) {
    val progressFraction: Float
        get() = if (totalUnits <= 0) 0f else (currentUnitIndex.toFloat() / totalUnits.toFloat()).coerceIn(0f, 1f)
}

data class AutoTypingRunConfig(
    val speedMs: Long,
    val fastPasteEnabled: Boolean,
    val minRepeatCount: Int,
    val autoSendAfterPaste: Boolean,
    val liveSimulationEnabled: Boolean,
    val preferredLanguage: KeyboardLanguage
)

class AutoTypingEngine(
    private val scope: CoroutineScope,
    private val delayFn: suspend (Long) -> Unit = { ms -> delay(ms) }
) {
    private val _state = MutableStateFlow(AutoTypingRuntimeState())
    val state: StateFlow<AutoTypingRuntimeState> = _state.asStateFlow()

    private var activeJob: Job? = null
    private var currentScript: String = ""
    private var lastConfig: AutoTypingRunConfig? = null

    fun syncScriptMetadata(script: String, savedPausedIndex: Int) {
        if (_state.value.status == AutoTypingStatus.RUNNING) return
        val total = TextUnitSplitter.splitCodePoints(script).size
        val clamped = savedPausedIndex.coerceIn(0, total)
        currentScript = script
        _state.value = _state.value.copy(
            currentUnitIndex = clamped,
            totalUnits = total,
            status = when {
                total == 0 -> AutoTypingStatus.IDLE
                clamped in 1 until total -> AutoTypingStatus.PAUSED
                else -> AutoTypingStatus.IDLE
            },
            connectionLostPaused = false
        )
    }

    fun startFromBeginning(
        script: String,
        target: AutoTypingTarget,
        config: AutoTypingRunConfig,
        simulationSink: KeyboardSimulationSink? = null,
        onPersistPosition: (Int) -> Unit = {},
        onCompleted: () -> Unit = {}
    ) {
        val total = TextUnitSplitter.splitCodePoints(script).size
        if (total == 0) {
            _state.value = AutoTypingRuntimeState(status = AutoTypingStatus.IDLE, currentUnitIndex = 0, totalUnits = 0)
            return
        }
        runFromIndex(
            script = script,
            startIndex = 0,
            totalUnits = total,
            target = target,
            config = config,
            simulationSink = simulationSink,
            onPersistPosition = onPersistPosition,
            onCompleted = onCompleted
        )
    }

    fun resume(
        script: String,
        target: AutoTypingTarget,
        config: AutoTypingRunConfig,
        simulationSink: KeyboardSimulationSink? = null,
        onPersistPosition: (Int) -> Unit = {},
        onCompleted: () -> Unit = {}
    ) {
        val total = TextUnitSplitter.splitCodePoints(script).size
        if (total == 0) return
        val resumeIndex = _state.value.currentUnitIndex.let { idx ->
            if (idx >= total) 0 else idx
        }
        runFromIndex(
            script = script,
            startIndex = resumeIndex,
            totalUnits = total,
            target = target,
            config = config,
            simulationSink = simulationSink,
            onPersistPosition = onPersistPosition,
            onCompleted = onCompleted
        )
    }

    fun pause(
        simulationSink: KeyboardSimulationSink? = null,
        connectionLost: Boolean = false,
        onPersistPosition: (Int) -> Unit = {}
    ) {
        activeJob?.cancel()
        activeJob = null
        simulationSink?.onClearSimulation()

        val cur = _state.value
        val nextStatus = if (cur.totalUnits > 0 && cur.currentUnitIndex < cur.totalUnits) {
            AutoTypingStatus.PAUSED
        } else if (cur.totalUnits > 0 && cur.currentUnitIndex >= cur.totalUnits) {
            AutoTypingStatus.COMPLETED
        } else {
            AutoTypingStatus.IDLE
        }

        _state.value = cur.copy(
            status = nextStatus,
            connectionLostPaused = connectionLost
        )
        onPersistPosition(cur.currentUnitIndex)
    }

    fun restart(
        script: String,
        simulationSink: KeyboardSimulationSink? = null,
        onPersistPosition: (Int) -> Unit = {}
    ) {
        activeJob?.cancel()
        activeJob = null
        simulationSink?.onClearSimulation()
        val total = TextUnitSplitter.splitCodePoints(script).size
        currentScript = script
        _state.value = AutoTypingRuntimeState(
            status = AutoTypingStatus.IDLE,
            currentUnitIndex = 0,
            totalUnits = total,
            lastEventWasPaste = false,
            connectionLostPaused = false
        )
        onPersistPosition(0)
    }

    private fun runFromIndex(
        script: String,
        startIndex: Int,
        totalUnits: Int,
        target: AutoTypingTarget,
        config: AutoTypingRunConfig,
        simulationSink: KeyboardSimulationSink?,
        onPersistPosition: (Int) -> Unit,
        onCompleted: () -> Unit
    ) {
        activeJob?.cancel()
        currentScript = script
        lastConfig = config

        if (!target.isReady()) {
            _state.value = AutoTypingRuntimeState(
                status = if (startIndex > 0) AutoTypingStatus.PAUSED else AutoTypingStatus.IDLE,
                currentUnitIndex = startIndex,
                totalUnits = totalUnits,
                connectionLostPaused = true
            )
            onPersistPosition(startIndex)
            return
        }

        val segments = RepeatedTextDetector.segmentScript(
            script = script,
            fastPasteEnabled = config.fastPasteEnabled,
            minRepeatCount = config.minRepeatCount,
            startUnitIndex = startIndex
        )

        if (segments.isEmpty()) {
            _state.value = AutoTypingRuntimeState(
                status = AutoTypingStatus.COMPLETED,
                currentUnitIndex = totalUnits,
                totalUnits = totalUnits
            )
            onPersistPosition(0)
            onCompleted()
            return
        }

        val safeInterval = config.speedMs.coerceAtLeast(1L)
        _state.value = AutoTypingRuntimeState(
            status = AutoTypingStatus.RUNNING,
            currentUnitIndex = startIndex,
            totalUnits = totalUnits,
            lastEventWasPaste = false,
            connectionLostPaused = false
        )

        var activeLanguage = config.preferredLanguage
        var completedNormally = false
        var pendingSentenceText = false

        activeJob = scope.launch {
            try {
                for (segIdx in segments.indices) {
                    if (!isActive) break
                    if (!target.isReady()) {
                        pause(
                            simulationSink = simulationSink,
                            connectionLost = true,
                            onPersistPosition = onPersistPosition
                        )
                        return@launch
                    }

                    val segment = segments[segIdx]
                    when (segment) {
                        is AutoScriptSegment.SingleUnit -> {
                            // Sentence boundary: send the current sentence immediately
                            // instead of typing a raw newline into the input box.
                            val isSentenceBreak = segment.unit == "\n" || segment.unit == "\r"
                            val committed = if (isSentenceBreak) {
                                target.triggerAutoSend()
                            } else {
                                target.commitTextChunk(segment.unit)
                            }
                            pendingSentenceText = !isSentenceBreak
                            if (!committed) {
                                pause(
                                    simulationSink = simulationSink,
                                    connectionLost = true,
                                    onPersistPosition = onPersistPosition
                                )
                                return@launch
                            }

                            val nextPos = segment.startUnitIndex + 1
                            _state.value = _state.value.copy(
                                currentUnitIndex = nextPos,
                                lastEventWasPaste = false
                            )

                            if (config.liveSimulationEnabled && simulationSink != null) {
                                val simTarget = KeyboardSimulationController.resolveTarget(
                                    unit = segment.unit,
                                    preferredLanguage = activeLanguage
                                )
                                if (simTarget != null) {
                                    activeLanguage = simTarget.language
                                    val highlightMs = KeyboardSimulationController.computeHighlightDurationMs(safeInterval)
                                    simulationSink.onSimulateKey(simTarget, highlightMs)
                                }
                            }
                        }

                        is AutoScriptSegment.FastPasteRun -> {
                            val pasted = FastPasteEngine.pasteSegment(
                                target = target,
                                segment = segment,
                                autoSendAfterPaste = config.autoSendAfterPaste
                            )
                            if (!pasted) {
                                pause(
                                    simulationSink = simulationSink,
                                    connectionLost = true,
                                    onPersistPosition = onPersistPosition
                                )
                                return@launch
                            }

                            val nextPos = segment.startUnitIndex + segment.unitCount
                            _state.value = _state.value.copy(
                                currentUnitIndex = nextPos,
                                lastEventWasPaste = true
                            )

                            if (config.liveSimulationEnabled && simulationSink != null) {
                                simulationSink.onSimulatePasteEffect(220L)
                            }
                        }
                    }

                    val hasNext = segIdx < segments.lastIndex
                    if (hasNext && isActive) {
                        delayFn(safeInterval)
                    }
                }

                if (isActive && _state.value.currentUnitIndex >= totalUnits) {
                    if (pendingSentenceText) {
                        target.triggerAutoSend()
                        pendingSentenceText = false
                    }
                    completedNormally = true
                    simulationSink?.onClearSimulation()
                    _state.value = _state.value.copy(
                        status = AutoTypingStatus.COMPLETED,
                        currentUnitIndex = totalUnits,
                        connectionLostPaused = false
                    )
                    onPersistPosition(0)
                    onCompleted()
                }
            } finally {
                if (!completedNormally && _state.value.status == AutoTypingStatus.RUNNING) {
                    simulationSink?.onClearSimulation()
                    onPersistPosition(_state.value.currentUnitIndex)
                }
            }
        }
    }
}
