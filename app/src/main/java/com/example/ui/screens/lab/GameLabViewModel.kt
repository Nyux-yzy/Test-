package com.example.ui.screens.lab

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.PreferencesRepository
import com.example.engine.NetworkPingEngine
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
    SENSITIVITY_CURVE("Curva de sensibilidade"),
    COMMANDS("Códigos")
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
    val selectedTouchMode: TouchMode = TouchMode.MULTITOUCH,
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
