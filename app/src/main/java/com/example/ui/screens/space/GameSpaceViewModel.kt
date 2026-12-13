package com.example.ui.screens.space

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.GameRepository
import com.example.data.local.PreferencesRepository
import com.example.data.model.BackgroundAppMemoryItem
import com.example.data.model.DeviceTelemetry
import com.example.data.model.GameProfile
import com.example.data.model.GameSystemConfig
import com.example.data.model.InstalledAppInfo
import com.example.data.model.PerformanceMode
import com.example.engine.DeviceTelemetryEngine
import com.example.engine.InstalledAppsScanner
import com.example.engine.NetworkPingEngine
import com.example.overlay.FloatingOverlayBus
import com.example.shizuku.ShizukuBridge
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    val isConsoleMode: Boolean = true,
    val cpuHistory: List<Int> = emptyList(),
    val gpuHistory: List<Int> = emptyList(),
    val ramHistory: List<Int> = emptyList(),
    val tempHistory: List<Float> = emptyList(),
    val heavyBackgroundApps: List<BackgroundAppMemoryItem> = emptyList(),
    val systemConfig: GameSystemConfig = GameSystemConfig(),
)

class GameSpaceViewModel(
    private val gameRepository: GameRepository,
    private val preferencesRepository: PreferencesRepository,
    private val telemetryEngine: DeviceTelemetryEngine,
    private val appsScanner: InstalledAppsScanner,
    private val pingEngine: NetworkPingEngine
) : ViewModel() {

    private val initialTelemetry = DeviceTelemetry()
    private val _telemetry = MutableStateFlow(initialTelemetry)
    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    private val _isScanning = MutableStateFlow(false)
    private var installedAppsLoaded = false
    private var installedAppsScan: Job? = null
    private val _isBoosting = MutableStateFlow(false)
    private val _lastBoostSummary = MutableStateFlow<String?>(null)
    private val _selectedProfile = MutableStateFlow<GameProfile?>(null)
    private val _isAddSheetOpen = MutableStateFlow(false)
    private val _launchFeedback = MutableStateFlow<String?>(null)

    private val _cpuHistory = MutableStateFlow(List(24) { initialTelemetry.cpuLoadPercent })
    private val _gpuHistory = MutableStateFlow(List(24) { initialTelemetry.gpuLoadPercent })
    private val _ramHistory = MutableStateFlow(List(24) { initialTelemetry.ramUsagePercent })
    private val _tempHistory = MutableStateFlow(List(16) { initialTelemetry.batteryTempCelsius })
    private val _heavyApps = MutableStateFlow<List<BackgroundAppMemoryItem>>(emptyList())

    private val lastPingMs = MutableStateFlow<Int?>(null)

    val pinnedGames: StateFlow<List<GameProfile>> = gameRepository.pinnedGames.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val baseFlow = combine(
        _telemetry,
        pinnedGames,
        _installedApps,
        _isScanning,
        _isBoosting
    ) { telemetry, pinned, installed, scanning, boosting ->
        listOf(telemetry, pinned, installed, scanning, boosting)
    }

    private val midFlow = combine(
        _lastBoostSummary,
        _selectedProfile,
        _isAddSheetOpen,
        _launchFeedback,
        preferencesRepository.consoleLayoutMode
    ) { boostSummary, selected, addOpen, feedback, consoleMode ->
        listOf(boostSummary, selected, addOpen, feedback, consoleMode)
    }

    private val extraFlow = combine(
        _cpuHistory,
        _gpuHistory,
        _ramHistory,
        _tempHistory,
        _heavyApps
    ) { cpuH, gpuH, ramH, tempH, heavy ->
        listOf(cpuH, gpuH, ramH, tempH, heavy)
    }

    val uiState: StateFlow<GameSpaceUiState> = combine(
        baseFlow,
        midFlow,
        extraFlow,
        preferencesRepository.gameSystemConfig
    ) { left, right, extra, systemConfig ->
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
            isConsoleMode = right[4] as Boolean,
            cpuHistory = extra[0] as List<Int>,
            gpuHistory = extra[1] as List<Int>,
            ramHistory = extra[2] as List<Int>,
            tempHistory = extra[3] as List<Float>,
            heavyBackgroundApps = extra[4] as List<BackgroundAppMemoryItem>,
            systemConfig = systemConfig
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = GameSpaceUiState(telemetry = initialTelemetry)
    )

    private val detectedGamesScan = viewModelScope.launch {
        try {
            gameRepository.syncDetectedGames(appsScanner.scanLaunchableApps(gamesOnly = true))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("GameSpaceViewModel", "Falha ao detectar jogos", e)
        }
    }

    init {
        startTelemetryLoop()
        measureInitialPing()
        refreshHeavyBackgroundApps()
    }

    private fun startTelemetryLoop() {
        viewModelScope.launch {
            var tick = 0
            while (true) {
                val snap = withContext(Dispatchers.IO) { telemetryEngine.snapshot(lastPingMs.value) }
                _telemetry.value = snap
                _cpuHistory.value = (_cpuHistory.value + snap.cpuLoadPercent).takeLast(60)
                _gpuHistory.value = (_gpuHistory.value + snap.gpuLoadPercent).takeLast(60)
                _ramHistory.value = (_ramHistory.value + snap.ramUsagePercent).takeLast(60)
                _tempHistory.value = (_tempHistory.value + snap.batteryTempCelsius).takeLast(32)
                tick++
                if (tick % 6 == 0) {
                    refreshHeavyBackgroundApps()
                }
                delay(1500L)
            }
        }
    }

    private fun measureInitialPing() {
        viewModelScope.launch {
            val sample = pingEngine.measureLatency()
            lastPingMs.value = sample.latencyMs
            _telemetry.value = withContext(Dispatchers.IO) { telemetryEngine.snapshot(sample.latencyMs) }
        }
    }

    fun refreshHeavyBackgroundApps() {
        viewModelScope.launch {
            val pinnedPkgs = gameRepository.pinnedGames.first().map { it.packageName }.toSet()
            val list = withContext(Dispatchers.IO) {
                telemetryEngine.listHeavyBackgroundApps(pinnedPkgs)
            }
            _heavyApps.value = list
        }
    }

    fun stopBackgroundApp(packageName: String) {
        viewModelScope.launch {
            if (ShizukuBridge.status.value.isReady) {
                ShizukuBridge.forceStopPackage(packageName)
            } else {
                withContext(Dispatchers.IO) { telemetryEngine.killBackgroundPackage(packageName) }
            }
            _heavyApps.value = _heavyApps.value.filterNot { it.packageName == packageName }
            _telemetry.value = withContext(Dispatchers.IO) { telemetryEngine.snapshot(lastPingMs.value) }
        }
    }

    fun refreshInstalledApps() {
        if (installedAppsScan?.isActive == true) return
        installedAppsScan = viewModelScope.launch {
            _isScanning.value = true
            try {
                detectedGamesScan.join()
                val apps = appsScanner.scanLaunchableApps()
                gameRepository.syncDetectedGames(apps)
                _installedApps.value = apps
                installedAppsLoaded = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("GameSpaceViewModel", "Falha ao carregar apps", e)
                _launchFeedback.value = "Não foi possível carregar os apps."
            } finally {
                _isScanning.value = false
            }
        }
    }

    fun runBoost() {
        if (_isBoosting.value) return
        viewModelScope.launch {
            _isBoosting.value = true
            delay(500L)
            val freedMb = withContext(Dispatchers.IO) { telemetryEngine.reclaimAppMemoryMb() }
            val pingSample = pingEngine.measureLatency()
            lastPingMs.value = pingSample.latencyMs
            preferencesRepository.recordBoost()

            val snap = withContext(Dispatchers.IO) { telemetryEngine.snapshot(pingSample.latencyMs) }
            _telemetry.value = snap

            val pingTxt = pingSample.latencyMs?.let { "Ping ${it} ms" } ?: "Rede offline"
            _lastBoostSummary.value = if (freedMb > 0) {
                "RAM limpa: +${String.format("%.1f", freedMb / 1024f)} GB • $pingTxt"
            } else {
                "RAM otimizada: ${String.format("%.1f", snap.ramAvailableMb / 1024f)} GB livres • $pingTxt"
            }
            _isBoosting.value = false
        }
    }

    fun setBatterySaver(enabled: Boolean) {
        viewModelScope.launch {
            val current = preferencesRepository.gameSystemConfig.first()
            preferencesRepository.setGameSystemConfig(current.copy(batterySaver = enabled))
            if (FloatingOverlayBus.state.value.isServiceRunning && ShizukuBridge.status.value.isReady) {
                ShizukuBridge.setBatterySaverMode(enabled)
            }
        }
    }

    fun setFastChargingBoost(enabled: Boolean) {
        viewModelScope.launch {
            val current = preferencesRepository.gameSystemConfig.first()
            preferencesRepository.setGameSystemConfig(current.copy(fastChargingBoost = enabled))
        }
    }

    fun openAddAppSheet() {
        _isAddSheetOpen.value = true
        if (!installedAppsLoaded) {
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
            FloatingOverlayBus.update {
                it.copy(
                    performanceMode = profile.modeEnum.label,
                    focusModeEnabled = profile.focusModeEnabled
                )
            }
            _selectedProfile.value = null
        }
    }

    private var launchJob: Job? = null

    fun launchGame(
        profile: GameProfile,
        graphicsContext: android.content.Context? = null,
        startFloating: (() -> Boolean)? = null
    ) {
        if (launchJob?.isActive == true) return
        launchJob = viewModelScope.launch {
            val savedPrefs = preferencesRepository.readInitialOverlayPrefs()
            val savedSensiX = savedPrefs.sensiX.coerceIn(0.5f, 20.0f)
            val savedSensiY = savedPrefs.sensiY.coerceIn(0.5f, 20.0f)
            val plan = graphicsContext?.let { GraphicsPlan.read(it, profile.packageName) } ?: GraphicsPlan()
            if (plan.enabled) {
                val result = ShizukuBridge.beginGraphics(profile.packageName, plan)
                if (result != "OK") {
                    _launchFeedback.value = result
                    return@launch
                }
            }
            var floatingStarted = false
            val gameStarted = appsScanner.launchPackage(profile.packageName) {
                floatingStarted = runCatching { startFloating?.invoke() == true }.getOrDefault(false)
            }
            if (!gameStarted) {
                if (plan.enabled) ShizukuBridge.endGraphics(profile.packageName)
                _launchFeedback.value = "Não foi possível abrir ${profile.appName} neste dispositivo."
                return@launch
            }
            if (plan.enabled && graphicsContext != null) plan.copy(enabled = false).save(graphicsContext, profile.packageName)
            if (startFloating != null && !floatingStarted) {
                _launchFeedback.value = "Não foi possível iniciar o floating. Confira a permissão de sobreposição do Nexora."
            }
            gameRepository.recordLaunch(profile.packageName)
            FloatingOverlayBus.update {
                it.copy(
                    sensiX = savedSensiX,
                    sensiY = savedSensiY,
                    sensiEnabled = savedPrefs.sensiEnabled,
                    sensiAcceleration = savedPrefs.sensiAcceleration,
                    sensiCurveMode = savedPrefs.sensiCurveMode,
                    sensiCurveMidX = savedPrefs.sensiCurveMidX,
                    sensiCurveMidY = savedPrefs.sensiCurveMidY,
                    sensiCurveSmoothing = savedPrefs.sensiCurveSmoothing,
                    sensiDeadzonePx = savedPrefs.sensiDeadzonePx,
                    touchAreaMode = savedPrefs.touchAreaMode,
                    activeGamePackage = if (floatingStarted) it.activeGamePackage else profile.packageName,
                    activeGameName = if (floatingStarted) it.activeGameName else profile.appName,
                    performanceMode = profile.modeEnum.label,
                    focusModeEnabled = profile.focusModeEnabled
                )
            }
        }
    }

    fun clearLaunchFeedback() {
        _launchFeedback.value = null
    }
}
