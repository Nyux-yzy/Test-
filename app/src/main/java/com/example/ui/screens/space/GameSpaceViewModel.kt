package com.example.ui.screens.space

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.GameRepository
import com.example.data.local.PreferencesRepository
import com.example.data.model.DeviceTelemetry
import com.example.data.model.GameProfile
import com.example.data.model.InstalledAppInfo
import com.example.data.model.PerformanceMode
import com.example.engine.DeviceTelemetryEngine
import com.example.engine.InstalledAppsScanner
import com.example.engine.NetworkPingEngine
import com.example.overlay.FloatingOverlayBus
import com.example.shizuku.ShizukuBridge
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class GameSpaceUiState(
    val telemetry: DeviceTelemetry = DeviceTelemetry(),
    val pinnedGames: List<GameProfile> = emptyList(),
    val installedApps: List<InstalledAppInfo> = emptyList(),
    val isScanningApps: Boolean = false,
    val isBoosting: Boolean = false,
    val lastBoostSummary: String? = null,
    val selectedProfileForEdit: GameProfile? = null,
    val isAddAppSheetOpen: Boolean = false,
    val launchFeedbackMessage: String? = null,
    val isConsoleMode: Boolean = true
)

class GameSpaceViewModel(
    private val gameRepository: GameRepository,
    private val preferencesRepository: PreferencesRepository,
    private val telemetryEngine: DeviceTelemetryEngine,
    private val appsScanner: InstalledAppsScanner,
    private val pingEngine: NetworkPingEngine
) : ViewModel() {

    private val _telemetry = MutableStateFlow(telemetryEngine.snapshot())
    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    private val _isScanning = MutableStateFlow(true)
    private val _isBoosting = MutableStateFlow(false)
    private val _lastBoostSummary = MutableStateFlow<String?>(null)
    private val _selectedProfile = MutableStateFlow<GameProfile?>(null)
    private val _isAddSheetOpen = MutableStateFlow(false)
    private val _launchFeedback = MutableStateFlow<String?>(null)

    private val lastPingMs = MutableStateFlow<Int?>(null)

    val uiState: StateFlow<GameSpaceUiState> = combine(
        combine(
            _telemetry,
            gameRepository.pinnedGames,
            _installedApps,
            _isScanning,
            _isBoosting
        ) { telemetry, pinned, installed, scanning, boosting ->
            listOf(telemetry, pinned, installed, scanning, boosting)
        },
        combine(
            _lastBoostSummary,
            _selectedProfile,
            _isAddSheetOpen,
            _launchFeedback,
            preferencesRepository.consoleLayoutMode
        ) { boostSummary, selected, addOpen, feedback, consoleMode ->
            listOf(boostSummary, selected, addOpen, feedback, consoleMode)
        }
    ) { left, right ->
        @Suppress("UNCHECKED_CAST")
        GameSpaceUiState(
            telemetry = left[0] as DeviceTelemetry,
            pinnedGames = left[1] as List<GameProfile>,
            installedApps = left[2] as List<InstalledAppInfo>,
            isScanningApps = left[3] as Boolean,
            isBoosting = left[4] as Boolean,
            lastBoostSummary = right[0] as String?,
            selectedProfileForEdit = right[1] as GameProfile?,
            isAddAppSheetOpen = right[2] as Boolean,
            launchFeedbackMessage = right[3] as String?,
            isConsoleMode = right[4] as Boolean
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = GameSpaceUiState()
    )

    init {
        startTelemetryLoop()
        refreshInstalledApps()
        measureInitialPing()
    }

    private fun startTelemetryLoop() {
        viewModelScope.launch {
            while (true) {
                _telemetry.value = telemetryEngine.snapshot(lastPingMs.value)
                delay(2000L)
            }
        }
    }

    private fun measureInitialPing() {
        viewModelScope.launch {
            val sample = pingEngine.measureLatency()
            lastPingMs.value = sample.latencyMs
            _telemetry.value = telemetryEngine.snapshot(sample.latencyMs)
        }
    }

    fun refreshInstalledApps() {
        viewModelScope.launch {
            _isScanning.value = true
            val apps = appsScanner.scanLaunchableApps()
            _installedApps.value = apps
            gameRepository.syncDetectedGames(apps)
            _isScanning.value = false
        }
    }

    fun runBoost() {
        if (_isBoosting.value) return
        viewModelScope.launch {
            _isBoosting.value = true
            delay(650L)
            val freedMb = telemetryEngine.reclaimAppMemoryMb()
            val pingSample = pingEngine.measureLatency()
            lastPingMs.value = pingSample.latencyMs
            preferencesRepository.recordBoost()

            val snap = telemetryEngine.snapshot(pingSample.latencyMs)
            _telemetry.value = snap

            val pingTxt = pingSample.latencyMs?.let { "Ping ${it} ms" } ?: "Rede offline"
            _lastBoostSummary.value = if (freedMb > 0) {
                "Sistema otimizado: +$freedMb MB livres • $pingTxt • ${snap.displayRefreshRateHz} Hz"
            } else {
                "Sistema pronto: ${snap.ramAvailableMb} MB livres • $pingTxt • ${snap.displayRefreshRateHz} Hz"
            }
            _isBoosting.value = false
        }
    }

    fun openAddAppSheet() {
        _isAddSheetOpen.value = true
        if (_installedApps.value.isEmpty()) {
            refreshInstalledApps()
        }
    }

    fun closeAddAppSheet() {
        _isAddSheetOpen.value = false
    }

    fun pinApp(app: InstalledAppInfo) {
        viewModelScope.launch {
            gameRepository.pinApp(app)
        }
    }

    fun unpinGame(packageName: String) {
        viewModelScope.launch {
            gameRepository.unpinGame(packageName)
            if (_selectedProfile.value?.packageName == packageName) {
                _selectedProfile.value = null
            }
        }
    }

    fun openProfileEditor(profile: GameProfile) {
        _selectedProfile.value = profile
    }

    fun closeProfileEditor() {
        _selectedProfile.value = null
    }

    fun toggleConsoleMode(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setConsoleLayoutMode(enabled)
        }
    }

    fun quickSetMode(profile: GameProfile, mode: PerformanceMode) {
        val updated = profile.copy(
            performanceMode = mode.name,
            targetFps = when (mode) {
                PerformanceMode.ECO -> 60
                PerformanceMode.BALANCED -> 90
                PerformanceMode.TURBO -> 120
            }
        )
        saveProfile(updated)
    }

    fun saveProfile(profile: GameProfile) {
        viewModelScope.launch {
            gameRepository.saveProfile(profile)
            preferencesRepository.setSensiXY(profile.sensiX, profile.sensiY)
            FloatingOverlayBus.update {
                it.copy(
                    sensiX = profile.sensiX,
                    sensiY = profile.sensiY,
                    performanceMode = profile.modeEnum.label,
                    focusModeEnabled = profile.focusModeEnabled
                )
            }
            _selectedProfile.value = null
        }
    }

    fun launchGame(profile: GameProfile) {
        viewModelScope.launch {
            gameRepository.recordLaunch(profile.packageName)
            preferencesRepository.setSensiXY(profile.sensiX, profile.sensiY)
            val scaleFactor = profile.resolutionScale / 100f
            val overlayCur = FloatingOverlayBus.state.value
            val shizukuReady = ShizukuBridge.status.value.isReady
            if (shizukuReady) {
                ShizukuBridge.applyTexturaLeve(
                    packageName = profile.packageName,
                    scaleFactor = scaleFactor,
                    crispPixels = overlayCur.texturaCrispPixels,
                    steppedDistance = overlayCur.texturaSteppedDistance,
                    performanceMode = profile.performanceMode != "ECO",
                    sensiX = profile.sensiX,
                    sensiY = profile.sensiY,
                    touchBoost = overlayCur.touchBoostEnabled,
                    preserveSensiAndHud = overlayCur.texturaPreserveSensiAndHud,
                    forceGpu = overlayCur.texturaForceGpu
                )
            }
            FloatingOverlayBus.update {
                it.copy(
                    sensiX = profile.sensiX,
                    sensiY = profile.sensiY,
                    activeGamePackage = profile.packageName,
                    reducedGraphicsScale = scaleFactor,
                    performanceMode = profile.modeEnum.label,
                    focusModeEnabled = profile.focusModeEnabled
                )
            }
            val launched = appsScanner.launchPackage(profile.packageName)
            _launchFeedback.value = if (launched) {
                val shizukuSuffix = if (shizukuReady) " • Shizuku-Next ON" else ""
                "Perfil ${profile.modeEnum.label} (${profile.targetFps} FPS • X:${String.format("%.2f", profile.sensiX)} Y:${String.format("%.2f", profile.sensiY)}$shizukuSuffix) aplicado."
            } else {
                "Não foi possível abrir ${profile.appName} neste dispositivo."
            }
        }
    }

    fun clearLaunchFeedback() {
        _launchFeedback.value = null
    }
}
