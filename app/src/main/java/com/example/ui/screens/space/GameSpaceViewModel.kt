package com.example.ui.screens.space

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.GameRepository
import com.example.data.local.PreferencesRepository
import com.example.data.model.BackgroundAppMemoryItem
import com.example.data.model.DeviceTelemetry
import com.example.data.model.GameProfile
import com.example.data.model.GraphicsConsoleConfig
import com.example.data.model.InstalledAppInfo
import com.example.data.model.PerformanceMode
import com.example.engine.DeviceTelemetryEngine
import com.example.engine.InstalledAppsScanner
import com.example.engine.NetworkPingEngine
import com.example.overlay.FloatingOverlayBus
import com.example.shizuku.ShizukuBridge
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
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
    val graphicsConfig: GraphicsConsoleConfig = GraphicsConsoleConfig(),
    val modoLeveEnabled: Boolean = false,
    val modoLeveScalePct: Int = 70,
    val nativeGpuHardware: String = ""
)

data class HomeUiState(
    val pinnedGames: List<GameProfile> = emptyList(),
    val installedApps: List<InstalledAppInfo> = emptyList(),
    val isScanningApps: Boolean = false,
    val isAddAppSheetOpen: Boolean = false,
    val launchFeedbackMessage: String? = null
)

data class HomeMetrics(
    val ramUsagePercent: Int = 0,
    val batteryLevel: Int = 0,
    val storageFreeGb: Float = 0f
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
    private val _nativeGpuHardware = MutableStateFlow("")

    private val lastPingMs = MutableStateFlow<Int?>(null)

    private val baseFlow = combine(
        _telemetry,
        gameRepository.pinnedGames,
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

    private val configFlow = combine(
        preferencesRepository.graphicsConsoleConfig,
        preferencesRepository.modoLeveEnabled,
        preferencesRepository.modoLeveScalePct,
        _nativeGpuHardware
    ) { gfx, leveOn, levePct, gpuHw ->
        listOf(gfx, leveOn, levePct, gpuHw)
    }

    val uiState: StateFlow<GameSpaceUiState> = combine(
        baseFlow,
        midFlow,
        extraFlow,
        configFlow
    ) { left, right, extra, cfg ->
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
            graphicsConfig = cfg[0] as GraphicsConsoleConfig,
            modoLeveEnabled = cfg[1] as Boolean,
            modoLeveScalePct = cfg[2] as Int,
            nativeGpuHardware = cfg[3] as String
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = GameSpaceUiState(telemetry = initialTelemetry)
    )

    val homeUiState = combine(
        gameRepository.pinnedGames,
        _installedApps,
        _isScanning,
        _isAddSheetOpen,
        _launchFeedback
    ) { pinned, installed, scanning, addOpen, feedback ->
        HomeUiState(pinned, installed, scanning, addOpen, feedback)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HomeUiState())

    val homeMetrics = _telemetry.map { telemetry ->
        HomeMetrics(
            ramUsagePercent = telemetry.ramUsagePercent,
            batteryLevel = telemetry.batteryLevel,
            storageFreeGb = telemetry.storageFreeGb
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HomeMetrics())

    init {
        startTelemetryLoop()
        refreshInstalledApps()
        measureInitialPing()
        refreshHeavyBackgroundApps()
        refreshNativeGpuHardware()
    }

    fun refreshNativeGpuHardware() {
        viewModelScope.launch {
            _nativeGpuHardware.value = ShizukuBridge.inspectNativeGpuHardware()
        }
    }

    private fun startTelemetryLoop() {
        viewModelScope.launch {
            var tick = 0
            while (true) {
                val sample = withContext(Dispatchers.IO) { telemetryEngine.snapshot() }
                val snap = sample.copy(lastPingMs = lastPingMs.value)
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
            _telemetry.value = _telemetry.value.copy(lastPingMs = sample.latencyMs)
        }
    }

    fun refreshHeavyBackgroundApps() {
        viewModelScope.launch {
            val pinnedPkgs = uiState.value.pinnedGames.map { it.packageName }.toSet()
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
        if (_isScanning.value) return
        _isScanning.value = true
        viewModelScope.launch {
            try {
                val apps = appsScanner.scanLaunchableApps()
                gameRepository.syncDetectedGames(apps)
                _installedApps.value = apps
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                Log.e("GameSpaceViewModel", "Failed to refresh installed apps", failure)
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

    fun updateGraphicsConfig(config: GraphicsConsoleConfig, targetPackage: String) {
        viewModelScope.launch {
            preferencesRepository.setGraphicsConsoleConfig(config)
            FloatingOverlayBus.update {
                it.copy(
                    graphicsPreset = config.graphicsPreset,
                    textureLodBias = config.textureLodBias,
                    gpuDriverMode = config.driverMode,
                    disableVsync = config.disableVsync,
                    msaa4x = config.msaa4x,
                    colorMode = config.colorMode,
                    colorSaturation = config.colorSaturation,
                    reducedGraphicsScale = config.gameScalePct / 100f,
                    sessionHzOverride = config.refreshRateHz
                )
            }
            val activeOverlay = FloatingOverlayBus.state.value
            val inGameSession = activeOverlay.isServiceRunning && activeOverlay.activeGamePackage.isNotBlank()
            if (inGameSession && ShizukuBridge.status.value.isReady) {
                if (config.refreshRateHz > 0) {
                    ShizukuBridge.setRefreshRateHz(config.refreshRateHz)
                } else {
                    ShizukuBridge.resetRefreshRate()
                }
                val anim = when (config.systemAnimScale) {
                    "FAST" -> 0.5f
                    "OFF" -> 0.0f
                    else -> 1.0f
                }
                ShizukuBridge.setSystemAnimationScale(anim)
                ShizukuBridge.setFixedPerformanceMode(config.fixedPerfMode)
                ShizukuBridge.setBatterySaverMode(config.batterySaver)
                val modeCode = when (config.gameMode) {
                    "STANDARD" -> 1
                    "BATTERY" -> 3
                    else -> 2
                }
                ShizukuBridge.updateNativeGraphicsMotor(
                    packageName = targetPackage,
                    presetKey = config.graphicsPreset,
                    fpsLimit = config.fpsLimit,
                    downscaleFactor = config.gameScalePct / 100f,
                    gameModeCode = modeCode,
                    msaa4x = config.msaa4x,
                    colorSaturation = config.colorSaturation,
                    colorMode = config.colorMode,
                    textureLodBias = config.textureLodBias,
                    driverMode = config.driverMode,
                    disableVsync = config.disableVsync,
                    crispPixels = activeOverlay.texturaCrispPixels,
                    steppedDistance = activeOverlay.texturaSteppedDistance,
                    forceGpu = activeOverlay.texturaForceGpu,
                    preserveSensiAndHud = activeOverlay.texturaPreserveSensiAndHud
                )
            }
        }
    }

    fun applyGraphicsPreset(presetKey: String, targetPackage: String) {
        val next = uiState.value.graphicsConfig.applyPreset(presetKey)
        updateGraphicsConfig(next, targetPackage)
        val label = when (presetKey) {
            "ULTRA_BAIXO" -> "Massinha (Ultra Baixo)"
            "BAIXO" -> "Baixo (Performance)"
            "ALTO" -> "Alto (Nítido)"
            "ULTRA_MAX" -> "Ultra Máximo"
            else -> "Equilibrado"
        }
        _launchFeedback.value = "Motor Gráfico: $label aplicado."
    }

    fun resetGraphicsConfig(targetPackage: String) {
        val def = GraphicsConsoleConfig()
        updateGraphicsConfig(def, targetPackage)
        viewModelScope.launch {
            if (ShizukuBridge.status.value.isReady) {
                ShizukuBridge.stopNativeGraphicsMotor(true)
            }
        }
        _launchFeedback.value = "Gráficos restaurados ao padrão."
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
            FloatingOverlayBus.update {
                it.copy(
                    performanceMode = profile.modeEnum.label,
                    focusModeEnabled = profile.focusModeEnabled
                )
            }
            _selectedProfile.value = null
        }
    }

    fun setModoLeveEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setModoLeveConfig(enabled, 70)
        }
    }

    fun launchGame(profile: GameProfile, startFloating: () -> Boolean = { false }) {
        viewModelScope.launch {
            val savedPrefs = preferencesRepository.readInitialOverlayPrefs()
            val savedSensiX = savedPrefs.sensiX.coerceIn(0.5f, 5.0f)
            val savedSensiY = savedPrefs.sensiY.coerceIn(0.5f, 5.0f)
            val modoLeveOn = preferencesRepository.modoLeveEnabled.first()
            val savedGraphics = savedPrefs.graphicsConsoleConfig
            val gfx = if (modoLeveOn) savedGraphics.applyPreset("ULTRA_BAIXO") else savedGraphics
            val tex = savedPrefs.texturaLeveConfig
            val effectiveScale = when {
                modoLeveOn -> gfx.gameScalePct / 100f
                tex.enabled -> tex.detailLevel.scalePct / 100f
                gfx.gameScalePct in 30..99 -> gfx.gameScalePct / 100f
                else -> 1.0f
            }
            val shizukuReady = ShizukuBridge.status.value.isReady
            if (modoLeveOn && !shizukuReady) {
                _launchFeedback.value = "Ative o Shizuku para usar o Modo Leve 70%."
                return@launch
            }
            if (shizukuReady) {
                val modeCode = when (gfx.gameMode) {
                    "STANDARD" -> 1
                    "BATTERY" -> 3
                    else -> 2
                }
                ShizukuBridge.updateNativeGraphicsMotor(
                    packageName = profile.packageName,
                    presetKey = gfx.graphicsPreset,
                    fpsLimit = gfx.fpsLimit,
                    downscaleFactor = effectiveScale,
                    gameModeCode = modeCode,
                    msaa4x = gfx.msaa4x,
                    colorSaturation = gfx.colorSaturation,
                    colorMode = gfx.colorMode,
                    textureLodBias = gfx.textureLodBias,
                    driverMode = gfx.driverMode,
                    disableVsync = gfx.disableVsync,
                    crispPixels = tex.crispPixels,
                    steppedDistance = tex.steppedDistance,
                    forceGpu = tex.forceGpuDriver,
                    preserveSensiAndHud = tex.preserveSensiAndHud
                )
            }
            if (shizukuReady && gfx.graphicsPreset == "ULTRA_BAIXO" &&
                gfx.driverMode == "ANGLE_VULKAN" && gfx.textureLodBias == 4.0f &&
                effectiveScale == 0.70f
            ) {
                ShizukuBridge.forceStopPackage(profile.packageName)
            }
            if (!appsScanner.launchPackage(profile.packageName)) {
                if (shizukuReady) ShizukuBridge.stopNativeGraphicsMotor(true)
                _launchFeedback.value = "Não foi possível abrir ${profile.appName} neste dispositivo."
                return@launch
            }
            val floatingStarted = runCatching { startFloating() }.getOrDefault(false)
            gameRepository.recordLaunch(profile.packageName)
            if (shizukuReady && !floatingStarted) {
                // No session owner can detect exit and restore device settings.
                ShizukuBridge.stopNativeGraphicsMotor(true)
            }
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
                    reducedGraphicsScale = effectiveScale,
                    graphicsPreset = gfx.graphicsPreset,
                    textureLodBias = gfx.textureLodBias,
                    gpuDriverMode = gfx.driverMode,
                    disableVsync = gfx.disableVsync,
                    msaa4x = gfx.msaa4x,
                    colorMode = gfx.colorMode,
                    colorSaturation = gfx.colorSaturation,
                    texturaCrispPixels = tex.crispPixels,
                    texturaSteppedDistance = tex.steppedDistance,
                    texturaPreserveSensiAndHud = tex.preserveSensiAndHud,
                    texturaForceGpu = tex.forceGpuDriver,
                    performanceMode = profile.modeEnum.label,
                    focusModeEnabled = profile.focusModeEnabled,
                    sessionHzOverride = gfx.refreshRateHz
                )
            }
            _launchFeedback.value = run {
                val shizukuSuffix = if (shizukuReady) " • Shizuku-Next ON" else ""
                "Perfil ${profile.modeEnum.label} (${profile.targetFps} FPS$shizukuSuffix) aplicado."
            }
        }
    }

    fun clearLaunchFeedback() {
        _launchFeedback.value = null
    }
}
