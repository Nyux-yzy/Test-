package com.example.ui.screens.lab

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.PreferencesRepository
import com.example.engine.NetworkPingEngine
import com.example.overlay.FloatingOverlayBus
import com.example.overlay.SensiCurveMode
import com.example.overlay.TouchAreaMode
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

enum class LabTab(val title: String) {
    TOUCH("Toque"),
    FPS("FPS & GPU"),
    PING("Rede Ping")
}

enum class TouchMode(val label: String) {
    MULTITOUCH("Multitoque & Hz"),
    DEAD_ZONES("Zonas Mortas"),
    GHOST_TOUCH("Toque Fantasma"),
    DRAG_STABLE("Drag & Stable"),
    SENSITIVITY_CURVE("Motor Gráfico Sensi")
}

enum class StressLevel(val label: String, val particleCount: Int) {
    LIGHT("Leve", 24),
    MEDIUM("Médio", 75),
    EXTREME("Extremo", 180)
}

data class PingHistoryEntry(
    val host: String,
    val latencyMs: Int?
)

data class GameLabUiState(
    val selectedTab: LabTab = LabTab.TOUCH,
    val selectedTouchMode: TouchMode = TouchMode.SENSITIVITY_CURVE,
    val stressLevel: StressLevel = StressLevel.LIGHT,
    val selectedHost: String = "1.1.1.1",
    val selectedPort: Int = 443,
    val isPingingContinuously: Boolean = false,
    val isSinglePingRunning: Boolean = false,
    val pingHistory: List<PingHistoryEntry> = emptyList(),
    val latestPingMs: Int? = null,
    val avgPingMs: Int? = null,
    val minPingMs: Int? = null,
    val maxPingMs: Int? = null,
    val jitterMs: Int? = null,
    val packetLossPct: Int = 0
)

class GameLabViewModel(
    private val pingEngine: NetworkPingEngine,
    private val preferencesRepository: PreferencesRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(GameLabUiState())
    val uiState: StateFlow<GameLabUiState> = _uiState.asStateFlow()

    private var pingJob: Job? = null

    fun selectTab(tab: LabTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun selectTouchMode(mode: TouchMode) {
        _uiState.update { it.copy(selectedTouchMode = mode) }
    }

    fun openSensitivityEngine() {
        _uiState.update {
            it.copy(
                selectedTab = LabTab.TOUCH,
                selectedTouchMode = TouchMode.SENSITIVITY_CURVE
            )
        }
    }

    fun setSensiEnabled(enabled: Boolean) {
        val cur = FloatingOverlayBus.state.value
        FloatingOverlayBus.update { it.copy(sensiEnabled = enabled, touchZoneApiEnabled = enabled) }
        viewModelScope.launch {
            preferencesRepository.setSensiFlags(enabled, cur.sensiAcceleration)
            preferencesRepository.setTouchZoneApiEnabled(enabled)
        }
    }

    fun setSensiAcceleration(accel: Boolean) {
        val cur = FloatingOverlayBus.state.value
        FloatingOverlayBus.update { it.copy(sensiAcceleration = accel) }
        viewModelScope.launch {
            preferencesRepository.setSensiFlags(cur.sensiEnabled, accel)
        }
    }

    fun setTouchAreaMode(mode: TouchAreaMode) {
        FloatingOverlayBus.update { it.copy(touchAreaMode = mode) }
        viewModelScope.launch {
            preferencesRepository.setTouchAreaMode(mode)
        }
    }

    fun setSensiXY(sensiX: Float, sensiY: Float) {
        val sx = sensiX.coerceIn(0.5f, 5.0f)
        val sy = sensiY.coerceIn(0.5f, 5.0f)
        FloatingOverlayBus.update { it.copy(sensiX = sx, sensiY = sy) }
        viewModelScope.launch {
            preferencesRepository.setSensiXY(sx, sy)
        }
    }

    fun updateSensitivityCurve(
        mode: SensiCurveMode? = null,
        midX: Float? = null,
        midY: Float? = null,
        smoothing: Int? = null,
        deadzonePx: Float? = null
    ) {
        val cur = FloatingOverlayBus.state.value
        val nextMode = mode ?: cur.sensiCurveMode
        val nextMidX = (midX ?: cur.sensiCurveMidX).coerceIn(0.5f, 5.0f)
        val nextMidY = (midY ?: cur.sensiCurveMidY).coerceIn(0.5f, 5.0f)
        val nextSmoothing = (smoothing ?: cur.sensiCurveSmoothing).coerceIn(0, 100)
        val nextDeadzone = (deadzonePx ?: cur.sensiDeadzonePx).coerceIn(0.0f, 4.0f)

        FloatingOverlayBus.update {
            it.copy(
                sensiCurveMode = nextMode,
                sensiCurveMidX = nextMidX,
                sensiCurveMidY = nextMidY,
                sensiCurveSmoothing = nextSmoothing,
                sensiDeadzonePx = nextDeadzone
            )
        }
        viewModelScope.launch {
            preferencesRepository.setSensiCurveConfig(
                mode = nextMode,
                midX = nextMidX,
                midY = nextMidY,
                smoothing = nextSmoothing,
                deadzonePx = nextDeadzone
            )
        }
    }

    fun applyCurvePreset(presetKey: String) {
        when (presetKey) {
            "CAPA" -> {
                setSensiXY(2.35f, 3.85f)
                updateSensitivityCurve(
                    mode = SensiCurveMode.EXPONENTIAL,
                    midX = 1.65f,
                    midY = 2.75f,
                    smoothing = 18,
                    deadzonePx = 0.6f
                )
            }
            "PRECISAO" -> {
                setSensiXY(1.45f, 1.75f)
                updateSensitivityCurve(
                    mode = SensiCurveMode.CATMULL_ROM,
                    midX = 0.95f,
                    midY = 1.15f,
                    smoothing = 32,
                    deadzonePx = 1.2f
                )
            }
            else -> {
                setSensiXY(1.50f, 1.85f)
                updateSensitivityCurve(
                    mode = SensiCurveMode.LINEAR,
                    midX = 1.25f,
                    midY = 1.50f,
                    smoothing = 15,
                    deadzonePx = 0.0f
                )
            }
        }
    }

    fun resetSensitivityEngine() {
        setSensiXY(1.0f, 1.0f)
        updateSensitivityCurve(
            mode = SensiCurveMode.LINEAR,
            midX = 1.0f,
            midY = 1.0f,
            smoothing = 0,
            deadzonePx = 0.0f
        )
    }

    fun selectStressLevel(level: StressLevel) {
        _uiState.update { it.copy(stressLevel = level) }
    }

    fun selectPingServer(host: String, port: Int) {
        _uiState.update { it.copy(selectedHost = host, selectedPort = port) }
    }

    fun runSinglePingBurst() {
        if (_uiState.value.isSinglePingRunning || _uiState.value.isPingingContinuously) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSinglePingRunning = true) }
            repeat(4) {
                val sample = pingEngine.measureLatency(
                    host = _uiState.value.selectedHost,
                    port = _uiState.value.selectedPort
                )
                appendPingSample(sample.host, sample.latencyMs)
                delay(280L)
            }
            _uiState.update { it.copy(isSinglePingRunning = false) }
        }
    }

    fun toggleContinuousPing() {
        if (_uiState.value.isPingingContinuously) {
            pingJob?.cancel()
            pingJob = null
            _uiState.update { it.copy(isPingingContinuously = false) }
        } else {
            _uiState.update { it.copy(isPingingContinuously = true) }
            pingJob = viewModelScope.launch {
                while (isActive) {
                    val sample = pingEngine.measureLatency(
                        host = _uiState.value.selectedHost,
                        port = _uiState.value.selectedPort
                    )
                    appendPingSample(sample.host, sample.latencyMs)
                    delay(800L)
                }
            }
        }
    }

    fun clearPingHistory() {
        _uiState.update {
            it.copy(
                pingHistory = emptyList(),
                latestPingMs = null,
                avgPingMs = null,
                minPingMs = null,
                maxPingMs = null,
                jitterMs = null,
                packetLossPct = 0
            )
        }
    }

    private fun appendPingSample(host: String, latencyMs: Int?) {
        _uiState.update { current ->
            val updated = (current.pingHistory + PingHistoryEntry(host, latencyMs)).takeLast(24)
            val valid = updated.mapNotNull { it.latencyMs }
            val avg = if (valid.isNotEmpty()) valid.average().toInt() else null
            val min = valid.minOrNull()
            val max = valid.maxOrNull()
            val jitter = if (valid.size >= 2) {
                valid.zipWithNext { a, b -> abs(a - b) }.average().toInt()
            } else null
            val failedCount = updated.count { it.latencyMs == null }
            val lossPct = if (updated.isNotEmpty()) (failedCount * 100) / updated.size else 0

            current.copy(
                pingHistory = updated,
                latestPingMs = latencyMs,
                avgPingMs = avg,
                minPingMs = min,
                maxPingMs = max,
                jitterMs = jitter,
                packetLossPct = lossPct
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        pingJob?.cancel()
    }
}
