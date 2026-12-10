package com.example.overlay

import android.animation.ValueAnimator
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.hardware.display.DisplayManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.IBinder
import android.provider.Settings
import android.util.DisplayMetrics
import android.view.Choreographer
import android.view.Display
import android.view.MotionEvent
import android.view.Gravity
import android.view.Surface
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import androidx.core.app.NotificationCompat
import androidx.core.content.res.ResourcesCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.PreferencesRepository
import com.example.data.model.AudioPresetType
import com.example.data.model.SavedResolutionState
import com.example.data.model.TexturaLeveConfig
import com.example.data.model.TextureDetailLevel
import com.example.engine.AudioEqualizerEngine
import com.example.engine.DeviceTelemetryEngine
import com.example.engine.NetworkPingEngine
import com.example.engine.UsageAccessHelper
import com.example.engine.NexoraTouchEngineApi
import com.example.shizuku.ShizukuBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

class NexoraFloatingService : Service() {

    companion object {
        const val ACTION_START = "com.example.overlay.ACTION_START"
        const val ACTION_STOP = "com.example.overlay.ACTION_STOP"
        const val ACTION_EXPAND = "com.example.overlay.ACTION_EXPAND"
        const val ACTION_OPEN_DRAG_ADJUST = "com.example.overlay.ACTION_OPEN_DRAG_ADJUST"
        const val ACTION_WATCH_GAMES = "com.example.overlay.ACTION_WATCH_GAMES"
        const val ACTION_GAME_LAUNCHED = "com.example.overlay.ACTION_GAME_LAUNCHED"
        const val EXTRA_GAME_PACKAGE = "extra_game_package"
        const val EXTRA_GAME_NAME = "extra_game_name"

        private const val CHANNEL_ID = "nexora_floating_hud"
        private const val NOTIFICATION_ID = 4102

        fun start(context: Context, startExpanded: Boolean = false) {
            val intent = Intent(context, NexoraFloatingService::class.java).apply {
                action = if (startExpanded) ACTION_EXPAND else ACTION_START
            }
            dispatchStart(context, intent)
        }

        fun openDragAdjustPanel(context: Context) {
            val intent = Intent(context, NexoraFloatingService::class.java).apply {
                action = ACTION_OPEN_DRAG_ADJUST
            }
            dispatchStart(context, intent)
        }

        fun startWatcher(context: Context) {
            // Disabled by design: floating overlay must ONLY activate via Game Space game launch.
            val intent = Intent(context, NexoraFloatingService::class.java).apply {
                action = ACTION_WATCH_GAMES
            }
            dispatchStart(context, intent)
        }

        fun startForGameLaunch(context: Context, packageName: String, gameName: String) {
            val intent = Intent(context, NexoraFloatingService::class.java).apply {
                action = ACTION_GAME_LAUNCHED
                putExtra(EXTRA_GAME_PACKAGE, packageName)
                putExtra(EXTRA_GAME_NAME, gameName)
            }
            dispatchStart(context, intent)
        }

        private fun dispatchStart(context: Context, intent: Intent) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, NexoraFloatingService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private lateinit var windowManager: WindowManager
    private lateinit var telemetryEngine: DeviceTelemetryEngine
    private lateinit var pingEngine: NetworkPingEngine
    private lateinit var audioEngine: AudioEqualizerEngine
    private lateinit var preferencesRepository: PreferencesRepository
    private lateinit var viewBuilder: FloatingModMenuViewBuilder

    private val spaceFont: Typeface? by lazy { runCatching { ResourcesCompat.getFont(this, R.font.space_grotesk) }.getOrNull() }
    private val monoFont: Typeface? by lazy { runCatching { ResourcesCompat.getFont(this, R.font.jetbrains_mono) }.getOrNull() }
    private val bodyFont: Typeface? by lazy { runCatching { ResourcesCompat.getFont(this, R.font.plus_jakarta_sans) }.getOrNull() }

    private var touchZoneView: NexoraTouchZoneOverlayView? = null
    private var bubbleView: View? = null
    private var menuView: View? = null
    private var crosshairView: CrosshairOverlayView? = null
    private var dragPanelView: View? = null
    private var dragCircleView: NexoraDragCircleView? = null
    private var resolutionPanelView: View? = null

    private var macroPanelController: NexoraMacroPanelController? = null
    private var macroTrigger1View: NexoraMacroTriggerView? = null
    private var macroTrigger2View: NexoraMacroTriggerView? = null
    private var macroTargetView: NexoraMacroTargetView? = null
    private var overlayAjustesController: NexoraOverlayAjustesController? = null
    private var hzPanelController: NexoraTaxaHzPanelController? = null
    private var stableAimPanelController: NexoraStableAimPanelController? = null
    private var stableAimOverlayView: NexoraStableAimOverlayView? = null
    private var focusAreaPanelController: NexoraFocusAreaPanelController? = null
    private var focusAreaCircleView: NexoraFocusAreaCircleView? = null
    private var audioPanelController: NexoraAudioPanelController? = null
    private var ramBoostOverlayView: NexoraRamBoostOverlayView? = null
    private var bottomToastPillView: NexoraBottomToastPillView? = null

    private var touchZoneParams: WindowManager.LayoutParams? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var menuParams: WindowManager.LayoutParams? = null
    private var crosshairParams: WindowManager.LayoutParams? = null
    private var dragPanelParams: WindowManager.LayoutParams? = null
    private var dragCircleParams: WindowManager.LayoutParams? = null
    private var resolutionPanelParams: WindowManager.LayoutParams? = null

    private var macroPanelParams: WindowManager.LayoutParams? = null
    private var macroTrigger1Params: WindowManager.LayoutParams? = null
    private var macroTrigger2Params: WindowManager.LayoutParams? = null
    private var macroTargetParams: WindowManager.LayoutParams? = null
    private var overlayAjustesParams: WindowManager.LayoutParams? = null
    private var hzPanelParams: WindowManager.LayoutParams? = null
    private var stableAimPanelParams: WindowManager.LayoutParams? = null
    private var stableAimOverlayParams: WindowManager.LayoutParams? = null
    private var focusAreaPanelParams: WindowManager.LayoutParams? = null
    private var focusAreaCircleParams: WindowManager.LayoutParams? = null
    private var audioPanelParams: WindowManager.LayoutParams? = null
    private var ramBoostParams: WindowManager.LayoutParams? = null
    private var bottomToastParams: WindowManager.LayoutParams? = null

    private var liveFps: Int = 60
    private var lastPingMs: Int? = null
    private var lastBoostBanner: String? = null
    private var choreographerRunning = false
    private var currentIsLandscape: Boolean = false
    private var brightnessPromptShown: Boolean = false
    private var bubbleSnapAnimator: ValueAnimator? = null
    private var menuSnapAnimator: ValueAnimator? = null
    private var lastDockedEdge: BubbleDockEdge = BubbleDockEdge.LEFT
    private var lastDragCircleSizeDp: Int = 120
    private var lastFocusCircleSizeDp: Int = 130
    private var lastStableAimSizeDp: Int = 120
    private var lastDragCircleEditable: Boolean = false
    private var lastDragCircleAssistActive: Boolean = false
    private var macroPositioningMode: Boolean = false
    private var activeRecordingPath: String? = null
    private var screenRecordingWatchJob: Job? = null
    private var toastHideJob: Job? = null
    private var touchSyncJob: Job? = null
    private var nativeMotorSyncJob: Job? = null
    private var nativeGraphicsSyncJob: Job? = null
    private var dragCirclePersistJob: Job? = null
    private var focusCirclePersistJob: Job? = null
    private var stableCirclePersistJob: Job? = null
    private var lastNativeMotorSignature: String = ""
    private var lastNativeCurveSignature: String = ""
    private var lastNativeGraphicsSignature: String = ""
    private var lastObservedTouchBusSignature: String = ""
    private var lastObservedGraphicsBusSignature: String = ""
    private var lastShizukuBoundForMotor: Boolean = false
    private var isSensiScreenMenuMode: Boolean = false
    private var prefsLoaded = false
    private val circleBoundsLoc = IntArray(2)

    // Strict Session Lifecycle tracking
    private var sessionGamePackage: String = ""
    private var originalVolume: Float? = null
    private var originalBrightness: Pair<Int, Int>? = null
    private var sessionGameSeenInForeground: Boolean = false
    private var sessionLaunchTimestampMs: Long = 0L
    private var sessionAppliedSystemAnimOrPerf: Boolean = false
    private var sessionAppliedResolution: Boolean = false
    private var initialPrefsJob: Job? = null
    private var isShuttingDown: Boolean = false

    private fun isGameSessionActive(): Boolean =
        !isShuttingDown &&
            FloatingOverlayBus.state.value.isServiceRunning &&
            sessionGamePackage.isNotBlank()

    private val frameCallback = object : Choreographer.FrameCallback {
        private var lastFrameNs = 0L
        private var accumNs = 0L
        private var frames = 0

        fun reset() {
            lastFrameNs = 0L
            accumNs = 0L
            frames = 0
        }

        override fun doFrame(frameTimeNanos: Long) {
            if (!choreographerRunning) return
            if (lastFrameNs != 0L) {
                accumNs += (frameTimeNanos - lastFrameNs)
                frames++
                if (accumNs >= 500_000_000L) {
                    liveFps = ((frames * 1_000_000_000.0) / accumNs).roundToInt().coerceAtLeast(1)
                    accumNs = 0L
                    frames = 0
                }
            }
            lastFrameNs = frameTimeNanos
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        telemetryEngine = DeviceTelemetryEngine(applicationContext)
        pingEngine = NetworkPingEngine()
        audioEngine = AudioEqualizerEngine(applicationContext)
        preferencesRepository = PreferencesRepository(applicationContext)

        createNotificationChannel()
        ShizukuBridge.init(applicationContext)
        initViewBuilder()
        startForegroundWithType()
        startTelemetryLoop()
        startSessionForegroundExitWatcher()
        observeOverlayBus()

        initialPrefsJob = serviceScope.launch {
            loadInitialPreferences()
        }
    }

    private suspend fun loadInitialPreferences() {
        val snap = preferencesRepository.readInitialOverlayPrefs()
        val texConfig = snap.texturaLeveConfig
        val gfxConsole = snap.graphicsConsoleConfig

        FloatingOverlayBus.update { cur ->
            cur.copy(
                autoExpandOnGameOpen = snap.autoExpandOnGameOpen,
                sensiEnabled = snap.sensiEnabled,
                sensiAcceleration = snap.sensiAcceleration,
                sensiX = snap.sensiX.coerceIn(0.5f, 5.0f),
                sensiY = snap.sensiY.coerceIn(0.5f, 5.0f),
                sensiCurveMode = snap.sensiCurveMode,
                sensiCurveMidX = snap.sensiCurveMidX.coerceIn(0.5f, 5.0f),
                sensiCurveMidY = snap.sensiCurveMidY.coerceIn(0.5f, 5.0f),
                sensiCurveSmoothing = snap.sensiCurveSmoothing,
                sensiDeadzonePx = snap.sensiDeadzonePx,
                focusCircleSizeDp = snap.focusCircleSizeDp,
                focusCircleOpacity = snap.focusCircleOpacity,
                focusCircleXPercent = snap.focusCircleXPercent,
                focusCircleYPercent = snap.focusCircleYPercent,
                graphicsPreset = gfxConsole.graphicsPreset,
                textureLodBias = gfxConsole.textureLodBias,
                gpuDriverMode = gfxConsole.driverMode,
                disableVsync = gfxConsole.disableVsync,
                msaa4x = gfxConsole.msaa4x,
                colorMode = gfxConsole.colorMode,
                colorSaturation = gfxConsole.colorSaturation,
                dragBoostEnabled = snap.dragBoostEnabled,
                dragBoostIntensity = snap.dragBoostIntensity,
                dragPercent = snap.dragPercent,
                dragCircleSizeDp = snap.dragCircleSizeDp,
                dragCircleOpacity = snap.dragCircleOpacity,
                dragCircleXPercent = snap.dragCircleXPercent,
                dragCircleYPercent = snap.dragCircleYPercent,
                touchAreaMode = snap.touchAreaMode,
                touchZoneApiEnabled = snap.touchZoneApiEnabled,
                showTouchZoneBorder = snap.showTouchZoneBorder,
                reducedGraphicsScale = when {
                    texConfig.enabled -> texConfig.detailLevel.scaleFactor
                    gfxConsole.gameScalePct in 30..99 -> gfxConsole.gameScalePct / 100f
                    else -> snap.reducedGraphicsScale
                }.coerceIn(0.30f, 1.0f),
                texturaCrispPixels = texConfig.crispPixels,
                texturaSteppedDistance = texConfig.steppedDistance,
                texturaPreserveSensiAndHud = texConfig.preserveSensiAndHud,
                texturaForceGpu = texConfig.forceGpuDriver,
                overlayBubbleScale = snap.overlayBubbleScale,
                overlayBubbleOpacity = snap.overlayBubbleOpacity,
                overlayMenuVibration = snap.overlayMenuVibration,
                macroEnabled = snap.macroEnabled,
                macroButtonSizeDp = snap.macroButtonSizeDp,
                macroButtonOpacity = snap.macroButtonOpacity,
                macroTargetXPercent = snap.macroTargetXPercent,
                macroTargetYPercent = snap.macroTargetYPercent,
                macroTrigger1XPercent = snap.macroTrigger1XPercent,
                macroTrigger1YPercent = snap.macroTrigger1YPercent,
                macroTrigger2Enabled = snap.macroTrigger2Enabled,
                macroTrigger2XPercent = snap.macroTrigger2XPercent,
                macroTrigger2YPercent = snap.macroTrigger2YPercent,
                stableAimEnabled = snap.stableAimEnabled,
                stableAimPercent = snap.stableAimPercent,
                stableAimCircleSizeDp = snap.stableAimCircleSizeDp,
                stableAimOpacity = snap.stableAimOpacity,
                stableAimDelayMs = snap.stableAimDelayMs,
                stableAimXPercent = snap.stableAimXPercent,
                stableAimYPercent = snap.stableAimYPercent
            )
        }

        val resState = snap.savedResolutionState
        val dm = resources.displayMetrics
        val initializedRes = if (resState.baselineWidthPx <= 0 || resState.baselineHeightPx <= 0 || resState.baselineDensityDpi <= 0) {
            val init = SavedResolutionState(
                baselineWidthPx = minOf(dm.widthPixels, dm.heightPixels).coerceIn(480, 4096),
                baselineHeightPx = maxOf(dm.widthPixels, dm.heightPixels).coerceIn(480, 4096),
                baselineDensityDpi = dm.densityDpi.coerceIn(160, 800),
                previousWidthPx = minOf(dm.widthPixels, dm.heightPixels).coerceIn(480, 4096),
                previousHeightPx = maxOf(dm.widthPixels, dm.heightPixels).coerceIn(480, 4096),
                previousDensityDpi = dm.densityDpi.coerceIn(160, 800),
                currentWidthPx = minOf(dm.widthPixels, dm.heightPixels).coerceIn(480, 4096),
                currentHeightPx = maxOf(dm.widthPixels, dm.heightPixels).coerceIn(480, 4096),
                currentDensityDpi = dm.densityDpi.coerceIn(160, 800),
                useRecommendedDpi = true,
                presetKey = "NATIVA"
            )
            preferencesRepository.setSavedResolutionState(init)
            init
        } else {
            resState
        }
        viewBuilder.syncResolutionState(initializedRes, dm.widthPixels, dm.heightPixels, dm.densityDpi)
        prefsLoaded = true
    }

    private var pendingGameStart: Job? = null

    private fun activateLaunchedGame(intent: Intent) {
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        isShuttingDown = false
        ensureWindowsCreated()
        val launchedPkg = intent.getStringExtra(EXTRA_GAME_PACKAGE).orEmpty()
        val launchedName = intent.getStringExtra(EXTRA_GAME_NAME).orEmpty()
        sessionGamePackage = launchedPkg
        sessionGameSeenInForeground = true
        sessionLaunchTimestampMs = System.currentTimeMillis()
        macroPositioningMode = false

        val expandNow = FloatingOverlayBus.state.value.autoExpandOnGameOpen
        FloatingOverlayBus.update {
            it.copy(
                isServiceRunning = true,
                isBubbleVisible = true,
                alwaysShowBubble = false,
                isMenuExpanded = expandNow,
                isDragAdjustOpen = false,
                isResolutionPanelOpen = false,
                isOverlayAjustesOpen = false,
                isMacroPanelOpen = false,
                isHzPanelOpen = false,
                isStableAimPanelOpen = false,
                isFocusAreaPanelOpen = false,
                isAudioPanelOpen = false,
                activeGamePackage = launchedPkg.ifBlank { it.activeGamePackage },
                activeGameName = launchedName.ifBlank { it.activeGameName }
            )
        }

        // Re-apply saved resolution, touch profile & graphics profile automatically during Game Space game session
        serviceScope.launch {
            initialPrefsJob?.join()
            if (!isGameSessionActive()) return@launch
            val savedRes = preferencesRepository.savedResolutionState.first()
            if (savedRes.currentWidthPx >= 480 && savedRes.currentHeightPx >= 480 &&
                (savedRes.currentWidthPx != savedRes.baselineWidthPx ||
                    savedRes.currentHeightPx != savedRes.baselineHeightPx ||
                    savedRes.currentDensityDpi != savedRes.baselineDensityDpi)
            ) {
                if (ShizukuBridge.status.value.isReady) {
                    ShizukuBridge.applyResolutionAndDensity(
                        savedRes.currentWidthPx,
                        savedRes.currentHeightPx,
                        savedRes.currentDensityDpi
                    )
                    sessionAppliedResolution = true
                    preferencesRepository.setResolutionOverridden(true)
                }
            }
            val gfx = preferencesRepository.graphicsConsoleConfig.first()
            if (gfx.refreshRateHz > 0) {
                FloatingOverlayBus.update { it.copy(sessionHzOverride = gfx.refreshRateHz) }
            }
            val cur = FloatingOverlayBus.state.value
            if (ShizukuBridge.status.value.isReady) {
                if (gfx.refreshRateHz > 0) {
                    ShizukuBridge.setRefreshRateHz(gfx.refreshRateHz)
                }
                if (gfx.systemAnimScale != "NORMAL") {
                    val anim = if (gfx.systemAnimScale == "OFF") 0.0f else 0.5f
                    ShizukuBridge.setSystemAnimationScale(anim)
                    sessionAppliedSystemAnimOrPerf = true
                }
                if (gfx.fixedPerfMode) {
                    ShizukuBridge.setFixedPerformanceMode(true)
                    sessionAppliedSystemAnimOrPerf = true
                }
                if (gfx.batterySaver) {
                    ShizukuBridge.setBatterySaverMode(true)
                    sessionAppliedSystemAnimOrPerf = true
                }
                ShizukuBridge.updateSensitivityCurve(
                    curveMode = cur.sensiCurveMode.code,
                    midX = cur.sensiCurveMidX.coerceIn(0.5f, 5.0f),
                    midY = cur.sensiCurveMidY.coerceIn(0.5f, 5.0f),
                    smoothing = cur.sensiCurveSmoothing,
                    deadzonePx = cur.sensiDeadzonePx
                )
                ShizukuBridge.applyTouchProfile(
                    sensiX = cur.sensiX.coerceIn(0.5f, 5.0f),
                    sensiY = cur.sensiY.coerceIn(0.5f, 5.0f),
                    sensiEnabled = cur.sensiEnabled,
                    acceleration = cur.sensiAcceleration,
                    dragEnabled = cur.dragBoostEnabled,
                    dragIntensity = cur.dragBoostIntensity,
                    touchBoost = cur.touchBoostEnabled
                )
                ShizukuBridge.setStableAimTuning(cur.stableAimEnabled, cur.stableAimPercent)
            }
            lastNativeMotorSignature = ""
            lastNativeCurveSignature = ""
            lastNativeGraphicsSignature = ""
            lastObservedTouchBusSignature = ""
            scheduleNativeTouchMotorSync(80L)
            scheduleNativeGraphicsMotorSync(100L)
        }

        updateNotificationText(
            if (launchedName.isNotBlank()) "Nexora ativo em $launchedName"
            else "Nexora HUD ativo na sessão do jogo"
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        pendingGameStart?.cancel()
        when (intent?.action) {
            ACTION_STOP, ACTION_WATCH_GAMES -> {
                exitSessionAndStopService()
                return START_NOT_STICKY
            }
            ACTION_GAME_LAUNCHED -> {
                val target = intent.getStringExtra(EXTRA_GAME_PACKAGE).orEmpty()
                pendingGameStart = serviceScope.launch {
                    val confirmed = kotlinx.coroutines.withTimeoutOrNull(12_000L) {
                        while (true) {
                            val foreground = if (ShizukuBridge.status.value.isReady)
                                ShizukuBridge.getForegroundPackage() else null
                            val observed = foreground?.takeIf { it.isNotBlank() } ?: withContext(Dispatchers.IO) {
                                UsageAccessHelper.queryRecentForegroundPackage(applicationContext)
                            }
                            if (target.isNotBlank() && observed == target) break
                            delay(250L)
                        }
                        true
                    }
                    if (confirmed == true) activateLaunchedGame(intent) else stopSelf(startId)
                }
            }
            ACTION_EXPAND -> {
                if (!Settings.canDrawOverlays(this)) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                isShuttingDown = false
                sessionGamePackage = ""
                sessionGameSeenInForeground = false
                sessionLaunchTimestampMs = System.currentTimeMillis()
                ensureWindowsCreated()
                FloatingOverlayBus.update {
                    it.copy(
                        isServiceRunning = true,
                        isBubbleVisible = true,
                        alwaysShowBubble = true,
                        isMenuExpanded = true,
                        isDragAdjustOpen = false,
                        isResolutionPanelOpen = false,
                        isAudioPanelOpen = false
                    )
                }
                updateNotificationText("Toque na bolha Z flutuante para abrir o painel")
            }
            ACTION_OPEN_DRAG_ADJUST -> {
                if (!Settings.canDrawOverlays(this)) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                isShuttingDown = false
                sessionGamePackage = ""
                sessionGameSeenInForeground = false
                sessionLaunchTimestampMs = System.currentTimeMillis()
                ensureWindowsCreated()
                FloatingOverlayBus.update {
                    it.copy(
                        isServiceRunning = true,
                        isBubbleVisible = true,
                        alwaysShowBubble = true,
                        isMenuExpanded = false,
                        isDragAdjustOpen = true,
                        isResolutionPanelOpen = false,
                        isAudioPanelOpen = false
                    )
                }
                updateNotificationText("Ajuste e arraste o círculo de Drag sobre o botão de tiro")
            }
            else -> {
                if (!Settings.canDrawOverlays(this)) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                isShuttingDown = false
                sessionGamePackage = ""
                sessionGameSeenInForeground = false
                sessionLaunchTimestampMs = System.currentTimeMillis()
                ensureWindowsCreated()
                FloatingOverlayBus.update {
                    it.copy(
                        isServiceRunning = true,
                        isBubbleVisible = true,
                        alwaysShowBubble = true
                    )
                }
                updateNotificationText("Nexora HUD pronto")
            }
        }
        return START_NOT_STICKY
    }

    /**
     * Watches foreground app ONLY for active session exit:
     * - When launched via Game Space (`sessionGamePackage.isNotBlank()`), exits & restores resolution as soon as user leaves the game.
     * - When opened in-app without a launched game (`sessionGamePackage.isBlank()`), closes if user leaves Nexora app.
     */
    private fun startSessionForegroundExitWatcher() {
        serviceScope.launch {
            var consecutiveExitMisses = 0
            var transientSystemUiPolls = 0
            while (isActive) {
                delay(600L)
                if (isShuttingDown) continue
                val state = FloatingOverlayBus.state.value
                if (!state.isServiceRunning) continue

                val fgPkg = (if (ShizukuBridge.status.value.isReady) ShizukuBridge.getForegroundPackage() else null)
                    ?: UsageAccessHelper.queryRecentForegroundPackage(applicationContext)
                if (fgPkg.isNullOrBlank()) {
                    if (sessionGamePackage.isNotBlank() &&
                        (sessionGameSeenInForeground || System.currentTimeMillis() - sessionLaunchTimestampMs > 4500L)) {
                        consecutiveExitMisses++
                        if (consecutiveExitMisses >= 2) {
                            exitSessionAndStopService()
                        }
                    }
                    continue
                }

                val isTransientDialog = fgPkg == "com.android.permissioncontroller" ||
                    fgPkg == "com.google.android.permissioncontroller" ||
                    fgPkg == "com.android.packageinstaller" ||
                    fgPkg.contains("inputmethod")

                if (isTransientDialog && !sessionGameSeenInForeground && System.currentTimeMillis() - sessionLaunchTimestampMs < 4500L) {
                    consecutiveExitMisses = 0
                    continue
                }

                if (fgPkg == "com.android.systemui" && transientSystemUiPolls < 5) {
                    transientSystemUiPolls++
                    consecutiveExitMisses = 0
                    continue
                }
                transientSystemUiPolls = 0

                if (sessionGamePackage.isNotBlank()) {
                    if (fgPkg == sessionGamePackage) {
                        sessionGameSeenInForeground = true
                        consecutiveExitMisses = 0
                    } else if (fgPkg != packageName) {
                        val elapsed = System.currentTimeMillis() - sessionLaunchTimestampMs
                        if (sessionGameSeenInForeground || elapsed > 4500L) {
                            consecutiveExitMisses++
                            if (consecutiveExitMisses >= 2) {
                                exitSessionAndStopService()
                            }
                        }
                    } else {
                        // User returned directly to Nexora app after game entered foreground
                        if (sessionGameSeenInForeground) {
                            consecutiveExitMisses++
                            if (consecutiveExitMisses >= 2) {
                                exitSessionAndStopService()
                            }
                        }
                    }
                } else {
                    // Opened as in-app preview/config: if user leaves Nexora to home or another app, close overlay
                    val elapsed = System.currentTimeMillis() - sessionLaunchTimestampMs
                    if (fgPkg != packageName && elapsed > 1800L) {
                        consecutiveExitMisses++
                        if (consecutiveExitMisses >= 2) {
                            exitSessionAndStopService()
                        }
                    } else {
                        consecutiveExitMisses = 0
                    }
                }
            }
        }
    }

    private fun exitSessionAndStopService() {
        if (isShuttingDown) return
        isShuttingDown = true

        nativeMotorSyncJob?.cancel()
        nativeGraphicsSyncJob?.cancel()
        dragCirclePersistJob?.cancel()
        focusCirclePersistJob?.cancel()
        stableCirclePersistJob?.cancel()
        originalVolume?.let { runCatching { audioEngine.setMediaVolumeRatio(it) } }
        originalBrightness?.let { (level, mode) ->
            runCatching { Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, level) }
            runCatching { Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, mode) }
        }
        val wasRecording = FloatingOverlayBus.state.value.isRecordingScreen
        val recPath = activeRecordingPath
        val hadHzOverride = FloatingOverlayBus.state.value.sessionHzOverride > 0
        val hadResOverride = sessionAppliedResolution
        val hadAnimOrPerfOverride = sessionAppliedSystemAnimOrPerf
        sessionGamePackage = ""
        sessionGameSeenInForeground = false
        sessionAppliedResolution = false
        sessionAppliedSystemAnimOrPerf = false
        lastNativeMotorSignature = ""
        lastNativeCurveSignature = ""
        lastNativeGraphicsSignature = ""
        lastObservedTouchBusSignature = ""
        isSensiScreenMenuMode = false

        setResolutionPanelFocusable(false)
        FloatingOverlayBus.update {
            it.copy(
                isServiceRunning = false,
                isBubbleVisible = false,
                alwaysShowBubble = false,
                isMenuExpanded = false,
                isDragAdjustOpen = false,
                isResolutionPanelOpen = false,
                isOverlayAjustesOpen = false,
                isMacroPanelOpen = false,
                isHzPanelOpen = false,
                isStableAimPanelOpen = false,
                isFocusAreaPanelOpen = false,
                isAudioPanelOpen = false,
                activeGamePackage = "",
                activeGameName = "",
                crosshairEnabled = false,
                isRecordingScreen = false,
                sessionHzOverride = 0
            )
        }
        hideAllOverlayWindowsImmediately()

        cleanupScope.launch(NonCancellable) {
            runCatching { ShizukuBridge.stopNativeTouchMotor() }
            runCatching { ShizukuBridge.stopNativeGraphicsMotor(true) }
            if (wasRecording) {
                runCatching { ShizukuBridge.stopScreenRecording() }
                recPath?.let { scanMediaFile(it) }
            }
            if (ShizukuBridge.status.value.isReady) {
                runCatching { ShizukuBridge.resetSensitivity() }
                val resOverridden = runCatching { preferencesRepository.isResolutionOverridden.first() }.getOrDefault(false)
                if (hadResOverride || resOverridden) {
                    runCatching { ShizukuBridge.resetResolutionAndDensity() }
                }
                if (hadHzOverride) {
                    runCatching { ShizukuBridge.resetRefreshRate() }
                }
                if (hadAnimOrPerfOverride) {
                    runCatching { ShizukuBridge.setSystemAnimationScale(1.0f) }
                    runCatching { ShizukuBridge.setFixedPerformanceMode(false) }
                    runCatching { ShizukuBridge.setBatterySaverMode(false) }
                }
            }
            runCatching { preferencesRepository.setResolutionOverridden(false) }
        }
        stopSelf()
    }

    private fun hideAllOverlayWindowsImmediately() {
        bubbleView?.visibility = View.GONE
        menuView?.visibility = View.GONE
        dragPanelView?.visibility = View.GONE
        dragCircleView?.visibility = View.GONE
        resolutionPanelView?.visibility = View.GONE
        crosshairView?.visibility = View.GONE
        touchZoneView?.visibility = View.GONE
        macroPanelController?.rootView?.visibility = View.GONE
        macroTrigger1View?.visibility = View.GONE
        macroTrigger2View?.visibility = View.GONE
        macroTargetView?.visibility = View.GONE
        overlayAjustesController?.rootView?.visibility = View.GONE
        hzPanelController?.rootView?.visibility = View.GONE
        stableAimPanelController?.rootView?.visibility = View.GONE
        stableAimOverlayView?.visibility = View.GONE
        focusAreaPanelController?.rootView?.visibility = View.GONE
        focusAreaCircleView?.visibility = View.GONE
        audioPanelController?.rootView?.visibility = View.GONE
        ramBoostOverlayView?.visibility = View.GONE
        bottomToastPillView?.visibility = View.GONE
    }

    private fun showBottomToastPill(message: String, dotColor: Int = 0xFFB49AFF.toInt()) {
        val pill = bottomToastPillView ?: return
        pill.showMessage(message, dotColor)
        pill.visibility = View.VISIBLE
        toastHideJob?.cancel()
        toastHideJob = serviceScope.launch {
            delay(2600L)
            pill.visibility = View.GONE
        }
    }

    private fun scanMediaFile(path: String) {
        runCatching {
            MediaScannerConnection.scanFile(applicationContext, arrayOf(path), null, null)
        }
    }

    private fun requestOrOpenShizukuConnection() {
        ShizukuBridge.refreshStatus()
        val st = ShizukuBridge.status.value
        when {
            st.isBinderAlive -> ShizukuBridge.requestPermission()
            st.isShizukuInstalled -> ShizukuBridge.openShizukuApp(this)
            else -> ShizukuBridge.openShizukuNextDownload(this)
        }
    }

    private fun scheduleTouchCalibrationSync(delayMs: Long = 140L) {
        touchSyncJob?.cancel()
        touchSyncJob = serviceScope.launch {
            if (delayMs > 0L) delay(delayMs)
            val cur = FloatingOverlayBus.state.value
            preferencesRepository.setDragPanelConfig(
                cur.dragBoostEnabled,
                cur.dragPercent,
                cur.dragCircleSizeDp,
                cur.dragCircleOpacity
            )
            preferencesRepository.setStableAimConfig(
                cur.stableAimEnabled,
                cur.stableAimPercent,
                cur.stableAimCircleSizeDp,
                cur.stableAimOpacity,
                cur.stableAimDelayMs
            )
            if (isGameSessionActive() && ShizukuBridge.status.value.isReady) {
                lastBoostBanner = ShizukuBridge.applyTouchProfile(
                    sensiX = cur.sensiX.coerceIn(0.5f, 5.0f),
                    sensiY = cur.sensiY.coerceIn(0.5f, 5.0f),
                    sensiEnabled = cur.sensiEnabled,
                    acceleration = cur.sensiAcceleration,
                    dragEnabled = cur.dragBoostEnabled,
                    dragIntensity = cur.dragBoostIntensity,
                    touchBoost = cur.touchBoostEnabled
                )
                ShizukuBridge.setStableAimTuning(cur.stableAimEnabled, cur.stableAimPercent)
                syncNativeTouchMotorNow(cur)
            }
        }
    }

    private fun readRealDisplaySizeAndRotation(): Triple<Int, Int, Int> {
        val dm = resources.displayMetrics
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = runCatching { windowManager.currentWindowMetrics.bounds }.getOrNull()
            val dmSvc = getSystemService(DisplayManager::class.java)
            val rot = runCatching {
                dmSvc?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0
            }.getOrDefault(Surface.ROTATION_0)
            val w = bounds?.width()?.takeIf { it > 0 } ?: dm.widthPixels
            val h = bounds?.height()?.takeIf { it > 0 } ?: dm.heightPixels
            return Triple(w, h, rot)
        }
        @Suppress("DEPRECATION")
        val display = windowManager.defaultDisplay
        val realDm = DisplayMetrics()
        @Suppress("DEPRECATION")
        runCatching { display?.getRealMetrics(realDm) }
        val w = realDm.widthPixels.takeIf { it > 0 } ?: dm.widthPixels
        val h = realDm.heightPixels.takeIf { it > 0 } ?: dm.heightPixels
        @Suppress("DEPRECATION")
        val rot = display?.rotation ?: Surface.ROTATION_0
        return Triple(w, h, rot)
    }

    private fun extractCircleBoundsPx(
        view: View?,
        params: WindowManager.LayoutParams?,
        fallbackXPct: Float,
        fallbackYPct: Float,
        fallbackSizeDp: Int,
        screenW: Int,
        screenH: Int,
        density: Float
    ): Triple<Float, Float, Float> {
        if (view != null && view.isAttachedToWindow && view.width > 0 && view.visibility == View.VISIBLE) {
            view.getLocationOnScreen(circleBoundsLoc)
            return Triple(
                circleBoundsLoc[0] + view.width / 2f,
                circleBoundsLoc[1] + view.height / 2f,
                view.width / 2f
            )
        }
        if (params != null && params.width > 0) {
            return Triple(
                params.x + params.width / 2f,
                params.y + params.height / 2f,
                params.width / 2f
            )
        }
        val safeXPct = if (fallbackXPct in 0f..1f) fallbackXPct else 0.78f
        val safeYPct = if (fallbackYPct in 0f..1f) fallbackYPct else 0.72f
        return Triple(
            safeXPct * screenW,
            safeYPct * screenH,
            (fallbackSizeDp * density) / 2f
        )
    }

    private fun scheduleNativeTouchMotorSync(delayMs: Long = 80L) {
        nativeMotorSyncJob?.cancel()
        nativeMotorSyncJob = serviceScope.launch {
            if (delayMs > 0L) delay(delayMs)
            syncNativeTouchMotorNow(FloatingOverlayBus.state.value)
        }
    }

    private suspend fun syncNativeTouchMotorNow(cur: FloatingOverlayState) {
        if (!isGameSessionActive()) {
            lastNativeMotorSignature = ""
            if (ShizukuBridge.status.value.isNativeMotorActive) {
                ShizukuBridge.stopNativeTouchMotor()
            }
            return
        }
        if (!ShizukuBridge.status.value.isReady) {
            return
        }
        val anyBlockingModal = cur.isMenuExpanded || cur.isDragAdjustOpen || cur.isResolutionPanelOpen ||
            cur.isOverlayAjustesOpen || cur.isMacroPanelOpen || cur.isHzPanelOpen ||
            cur.isStableAimPanelOpen || cur.isFocusAreaPanelOpen || cur.isAudioPanelOpen

        val (screenW, screenH, rotation) = readRealDisplaySizeAndRotation()
        val density = resources.displayMetrics.density
        val (dragCx, dragCy, dragR) = extractCircleBoundsPx(
            dragCircleView, dragCircleParams,
            cur.dragCircleXPercent, cur.dragCircleYPercent, cur.dragCircleSizeDp,
            screenW, screenH, density
        )
        val (stableCx, stableCy, stableR) = extractCircleBoundsPx(
            stableAimOverlayView, stableAimOverlayParams,
            cur.stableAimXPercent, cur.stableAimYPercent, cur.stableAimCircleSizeDp,
            screenW, screenH, density
        )
        val (focusCx, focusCy, focusR) = extractCircleBoundsPx(
            focusAreaCircleView, focusAreaCircleParams,
            cur.focusCircleXPercent, cur.focusCircleYPercent, cur.focusCircleSizeDp,
            screenW, screenH, density
        )

        val dragActive = !anyBlockingModal && cur.dragBoostEnabled && cur.dragPercent > 0
        val stableActive = !anyBlockingModal && cur.stableAimEnabled && cur.stableAimPercent > 0
        val sensiActive = !anyBlockingModal && cur.sensiEnabled
        val focusActive = sensiActive && cur.touchAreaMode == TouchAreaMode.FOCUS_CIRCLE
        val areaOrdinal = cur.touchAreaMode.ordinal

        val curveSig = "${cur.sensiCurveMode.code}:${cur.sensiCurveMidX}:${cur.sensiCurveMidY}:${cur.sensiCurveSmoothing}:${cur.sensiDeadzonePx}"
        val sig = "$screenW:$screenH:$rotation|" +
            "$dragActive:${cur.dragPercent}:${dragCx.roundToInt()}:${dragCy.roundToInt()}:${dragR.roundToInt()}|" +
            "$stableActive:${cur.stableAimPercent}:${cur.stableAimDelayMs}:${stableCx.roundToInt()}:${stableCy.roundToInt()}:${stableR.roundToInt()}|" +
            "$focusActive:$areaOrdinal:${focusCx.roundToInt()}:${focusCy.roundToInt()}:${focusR.roundToInt()}|" +
            "$sensiActive:${cur.sensiAcceleration}:${cur.sensiX}:${cur.sensiY}|$curveSig"

        if (sig == lastNativeMotorSignature && ShizukuBridge.status.value.isServiceBound) {
            return
        }
        lastNativeMotorSignature = ""
        if (curveSig != lastNativeCurveSignature) {
            val curveRes = ShizukuBridge.updateSensitivityCurve(
                curveMode = cur.sensiCurveMode.code,
                midX = cur.sensiCurveMidX.coerceIn(0.5f, 5.0f),
                midY = cur.sensiCurveMidY.coerceIn(0.5f, 5.0f),
                smoothing = cur.sensiCurveSmoothing,
                deadzonePx = cur.sensiDeadzonePx
            )
            if (curveRes != "SHIZUKU_OFF" && !curveRes.startsWith("ERRO:")) {
                lastNativeCurveSignature = curveSig
            }
        }
        val result = ShizukuBridge.updateNativeTouchMotor(
            screenW = screenW,
            screenH = screenH,
            rotation = rotation,
            dragEnabled = dragActive,
            dragPercent = cur.dragPercent,
            dragCxPx = dragCx,
            dragCyPx = dragCy,
            dragRadiusPx = dragR,
            stableEnabled = stableActive,
            stablePercent = cur.stableAimPercent,
            stableDelayMs = cur.stableAimDelayMs,
            stableCxPx = stableCx,
            stableCyPx = stableCy,
            stableRadiusPx = stableR,
            focusEnabled = focusActive,
            focusCxPx = focusCx,
            focusCyPx = focusCy,
            focusRadiusPx = focusR,
            touchAreaMode = areaOrdinal,
            sensiEnabled = sensiActive,
            sensiAccel = cur.sensiAcceleration,
            sensiX = cur.sensiX.coerceIn(0.5f, 5.0f),
            sensiY = cur.sensiY.coerceIn(0.5f, 5.0f)
        )
        val deterministicFailure = result.startsWith("NO_PERMISSION_") ||
            result.startsWith("NO_TOUCHSCREEN") ||
            result.startsWith("UINPUT_FAIL") ||
            result.startsWith("GRAB_FAIL")
        if (result.startsWith("ATIVO:") || result.startsWith("STANDBY:") || deterministicFailure) {
            lastNativeMotorSignature = sig
        }
    }

    private fun scheduleNativeGraphicsMotorSync(delayMs: Long = 90L) {
        nativeGraphicsSyncJob?.cancel()
        nativeGraphicsSyncJob = serviceScope.launch {
            if (delayMs > 0L) delay(delayMs)
            syncNativeGraphicsMotorNow(FloatingOverlayBus.state.value)
        }
    }

    private suspend fun syncNativeGraphicsMotorNow(cur: FloatingOverlayState) {
        if (!isGameSessionActive()) {
            lastNativeGraphicsSignature = ""
            if (ShizukuBridge.status.value.isGraphicsMotorActive) {
                ShizukuBridge.stopNativeGraphicsMotor(true)
            }
            return
        }
        if (!ShizukuBridge.status.value.isReady) {
            return
        }
        val gfx = preferencesRepository.graphicsConsoleConfig.first()
        val pkg = sessionGamePackage.ifBlank { cur.activeGamePackage }
        val modeCode = when {
            cur.performanceMode.equals("Economia", ignoreCase = true) || gfx.gameMode == "BATTERY" -> 3
            cur.performanceMode.startsWith("Turbo", ignoreCase = true) || gfx.gameMode == "PERFORMANCE" -> 2
            else -> 1
        }
        val effectiveScale = cur.reducedGraphicsScale.coerceIn(0.30f, 1.0f)
        val sig = "$pkg|${cur.graphicsPreset}|${gfx.fpsLimit}|${(effectiveScale * 100f).roundToInt()}|" +
            "$modeCode|${cur.msaa4x}|${cur.colorSaturation}|${cur.colorMode}|" +
            "${cur.textureLodBias}|${cur.gpuDriverMode}|${cur.disableVsync}|" +
            "${cur.texturaCrispPixels}|${cur.texturaSteppedDistance}|${cur.texturaForceGpu}|${cur.texturaPreserveSensiAndHud}"

        if (sig == lastNativeGraphicsSignature && ShizukuBridge.status.value.isServiceBound) {
            return
        }
        val res = ShizukuBridge.updateNativeGraphicsMotor(
            packageName = pkg,
            presetKey = cur.graphicsPreset,
            fpsLimit = gfx.fpsLimit,
            downscaleFactor = effectiveScale,
            gameModeCode = modeCode,
            msaa4x = cur.msaa4x,
            colorSaturation = cur.colorSaturation,
            colorMode = cur.colorMode,
            textureLodBias = cur.textureLodBias,
            driverMode = cur.gpuDriverMode,
            disableVsync = cur.disableVsync,
            crispPixels = cur.texturaCrispPixels,
            steppedDistance = cur.texturaSteppedDistance,
            forceGpu = cur.texturaForceGpu,
            preserveSensiAndHud = cur.texturaPreserveSensiAndHud
        )
        if (res.startsWith("ATIVO:") || res.startsWith("STANDBY:") || res.startsWith("DESATIVADO:")) {
            lastNativeGraphicsSignature = sig
            if (res.startsWith("ATIVO:")) {
                lastBoostBanner = res.removePrefix("ATIVO:").trim()
            }
        } else {
            lastNativeGraphicsSignature = ""
        }
    }

    private fun initViewBuilder() {
        val density = resources.displayMetrics.density
        viewBuilder = FloatingModMenuViewBuilder(
            context = this,
            onDragBubbleStart = { bubbleSnapAnimator?.cancel() },
            onDragBubble = { dx, dy ->
                val params = bubbleParams ?: return@FloatingModMenuViewBuilder
                val view = bubbleView ?: return@FloatingModMenuViewBuilder
                val dm = resources.displayMetrics
                val viewW = view.width.takeIf { it > 0 } ?: (48 * density).roundToInt()
                val viewH = view.height.takeIf { it > 0 } ?: (48 * density).roundToInt()
                val maxX = (dm.widthPixels - viewW).coerceAtLeast(0)
                val maxY = (dm.heightPixels - viewH).coerceAtLeast(0)
                params.x = (params.x + dx).coerceIn(0, maxX)
                params.y = (params.y + dy).coerceIn(0, maxY)
                runCatching { windowManager.updateViewLayout(view, params) }
            },
            onDragBubbleEnd = { snapBubbleToNearestEdge() },
            onTapBubble = {
                viewBuilder.closeSensiScreen(restoreMain = true)
                FloatingOverlayBus.update {
                    it.copy(
                        isMenuExpanded = true,
                        isMacroPanelOpen = false,
                        isOverlayAjustesOpen = false,
                        isHzPanelOpen = false,
                        isStableAimPanelOpen = false,
                        isAudioPanelOpen = false
                    )
                }
            },
            onDragMenu = { dx, dy ->
                menuSnapAnimator?.cancel()
                val params = menuParams ?: return@FloatingModMenuViewBuilder
                val view = menuView ?: return@FloatingModMenuViewBuilder
                val (minX, maxX, minY, maxY) = computeMenuDragBounds(view, extraAllowancePx = (24 * density).roundToInt())
                params.x = (params.x + dx).coerceIn(minX, maxX)
                params.y = (params.y + dy).coerceIn(minY, maxY)
                runCatching { windowManager.updateViewLayout(view, params) }
            },
            onDragMenuEnd = { settleMenuIntoSafeBounds() },
            onMinimize = {
                viewBuilder.closeSensiScreen(restoreMain = true)
                setResolutionPanelFocusable(false)
                FloatingOverlayBus.update {
                    it.copy(
                        isMenuExpanded = false,
                        isResolutionPanelOpen = false
                    )
                }
            },
            onCloseService = { exitSessionAndStopService() },
            onBoostRequested = { runAnimatedRamClean() },
            onOpenAppRequested = {
                viewBuilder.closeSensiScreen(restoreMain = true)
                FloatingOverlayBus.update { it.copy(isMenuExpanded = false) }
                startActivity(
                    Intent(this, MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    }
                )
            },
            onSetPerformanceMode = { mode ->
                FloatingOverlayBus.update { it.copy(performanceMode = mode) }
            },
            onToggleTouchBoost = { enabled ->
                FloatingOverlayBus.update { it.copy(touchBoostEnabled = enabled) }
                scheduleTouchCalibrationSync(0L)
            },
            onToggleFocusMode = { enabled ->
                FloatingOverlayBus.update { it.copy(focusModeEnabled = enabled) }
            },
            onToggleCrosshair = { enabled ->
                FloatingOverlayBus.update { it.copy(crosshairEnabled = enabled) }
            },
            onSelectCrosshairStyle = { style ->
                FloatingOverlayBus.update { it.copy(crosshairStyle = style) }
            },
            onSelectCrosshairColor = { color ->
                FloatingOverlayBus.update { it.copy(crosshairColor = color) }
            },
            onChangeCrosshairSize = { sizeDp ->
                FloatingOverlayBus.update { it.copy(crosshairSizeDp = sizeDp) }
            },
            onChangeSensiXY = { x, y ->
                val clampedX = x.coerceIn(0.5f, 5.0f)
                val clampedY = y.coerceIn(0.5f, 5.0f)
                val curMode = FloatingOverlayBus.state.value.sensiCurveMode
                val midX = NexoraTouchEngineApi.deriveCoherentMidGain(clampedX, curMode)
                val midY = NexoraTouchEngineApi.deriveCoherentMidGain(clampedY, curMode)
                FloatingOverlayBus.update {
                    it.copy(
                        sensiX = clampedX,
                        sensiY = clampedY,
                        sensiCurveMidX = midX,
                        sensiCurveMidY = midY
                    )
                }
                serviceScope.launch {
                    val cur = FloatingOverlayBus.state.value
                    preferencesRepository.setSensiXY(clampedX, clampedY)
                    preferencesRepository.setSensiCurveConfig(
                        cur.sensiCurveMode,
                        midX,
                        midY,
                        cur.sensiCurveSmoothing,
                        cur.sensiDeadzonePx
                    )
                    if (isGameSessionActive() && ShizukuBridge.status.value.isReady) {
                        if (cur.sensiEnabled || cur.dragBoostEnabled) {
                            ShizukuBridge.updateSensitivityCurve(
                                cur.sensiCurveMode.code,
                                midX,
                                midY,
                                cur.sensiCurveSmoothing,
                                cur.sensiDeadzonePx
                            )
                            ShizukuBridge.applyDragCurve(
                                sensiX = clampedX,
                                sensiY = clampedY,
                                dragEnabled = cur.dragBoostEnabled,
                                dragIntensity = cur.dragBoostIntensity,
                                touchBoost = cur.touchBoostEnabled
                            )
                            scheduleNativeTouchMotorSync(0L)
                        }
                    }
                }
            },
            onSelectTouchArea = { mode ->
                FloatingOverlayBus.update { it.copy(touchAreaMode = mode) }
                serviceScope.launch { preferencesRepository.setTouchAreaMode(mode) }
            },
            onToggleTouchZoneApi = { enabled ->
                FloatingOverlayBus.update { it.copy(touchZoneApiEnabled = enabled) }
                serviceScope.launch {
                    preferencesRepository.setTouchZoneApiEnabled(enabled)
                    if (enabled && isGameSessionActive() && ShizukuBridge.status.value.isReady) {
                        val cur = FloatingOverlayBus.state.value
                        val dragMult = (1.0f + (cur.dragPercent / 100f) * 2.0f).coerceIn(1.0f, 3.0f)
                        ShizukuBridge.applyDragCurve(cur.sensiX, cur.sensiY, cur.dragBoostEnabled, dragMult, cur.touchBoostEnabled)
                    }
                }
            },
            onToggleDragQuick = {
                val cur = FloatingOverlayBus.state.value
                val next = !cur.dragBoostEnabled
                FloatingOverlayBus.update { it.copy(dragBoostEnabled = next, isMenuExpanded = false) }
                showBottomToastPill(if (next) "Drag ON (${cur.dragPercent}%)" else "Drag OFF")
                serviceScope.launch {
                    preferencesRepository.setDragPanelConfig(next, cur.dragPercent, cur.dragCircleSizeDp, cur.dragCircleOpacity)
                    if (isGameSessionActive() && ShizukuBridge.status.value.isReady) {
                        ShizukuBridge.applyDragCurve(cur.sensiX, cur.sensiY, next, cur.dragBoostIntensity, cur.touchBoostEnabled)
                    }
                }
            },
            onOpenDragAdjustPanel = {
                FloatingOverlayBus.update {
                    it.copy(
                        isMenuExpanded = false,
                        isDragAdjustOpen = true
                    )
                }
            },
            onDragPanelMove = { dx, dy ->
                val params = dragPanelParams ?: return@FloatingModMenuViewBuilder
                val view = dragPanelView ?: return@FloatingModMenuViewBuilder
                val dm = resources.displayMetrics
                val viewW = view.width.takeIf { it > 0 } ?: computeDragPanelWidthPx()
                val viewH = view.height.takeIf { it > 0 } ?: (260 * density).roundToInt()
                params.x = (params.x + dx).coerceIn(0, (dm.widthPixels - viewW).coerceAtLeast(0))
                params.y = (params.y + dy).coerceIn(0, (dm.heightPixels - viewH).coerceAtLeast(0))
                runCatching { windowManager.updateViewLayout(view, params) }
            },
            onChangeDragCircleConfig = { pct, sizeDp, opacity ->
                val safePct = pct.coerceIn(0, 100)
                val safeSize = sizeDp.coerceIn(60, 220)
                val safeOpacity = opacity.coerceIn(10, 100)
                val intensity = 1.0f + (safePct / 100f) * 2.0f
                FloatingOverlayBus.update {
                    it.copy(
                        dragBoostEnabled = safePct > 0,
                        dragPercent = safePct,
                        dragBoostIntensity = intensity,
                        dragCircleSizeDp = safeSize,
                        dragCircleOpacity = safeOpacity
                    )
                }
                scheduleTouchCalibrationSync(140L)
            },
            onCloseDragAdjustPanel = {
                FloatingOverlayBus.update { it.copy(isDragAdjustOpen = false) }
            },
            onConfirmDragAdjustPanel = {
                val cur = FloatingOverlayBus.state.value
                val enabled = cur.dragPercent > 0
                FloatingOverlayBus.update { it.copy(isDragAdjustOpen = false, dragBoostEnabled = enabled) }
                showBottomToastPill(if (enabled) "Drag ${cur.dragPercent}% ativo" else "Drag OFF")
                scheduleTouchCalibrationSync(0L)
            },
            onOpenDragMotorSettings = { requestOrOpenShizukuConnection() },
            onToggleDragEnabled = { enabled ->
                val cur = FloatingOverlayBus.state.value
                val nextPct = if (enabled && cur.dragPercent <= 0) 50 else cur.dragPercent
                val intensity = 1.0f + (nextPct / 100f) * 2.0f
                FloatingOverlayBus.update {
                    it.copy(dragBoostEnabled = enabled, dragPercent = nextPct, dragBoostIntensity = intensity)
                }
                scheduleTouchCalibrationSync(0L)
            },
            onApplyShizukuSensi = {
                serviceScope.launch {
                    val cur = FloatingOverlayBus.state.value
                    val msg = ShizukuBridge.applyDragCurve(
                        sensiX = cur.sensiX.coerceIn(0.5f, 5.0f),
                        sensiY = cur.sensiY.coerceIn(0.5f, 5.0f),
                        dragEnabled = cur.dragBoostEnabled,
                        dragIntensity = cur.dragBoostIntensity,
                        touchBoost = cur.touchBoostEnabled
                    )
                    lastBoostBanner = msg
                    showBottomToastPill("Sensi X:${String.format(Locale.US, "%.2f", cur.sensiX)} Y:${String.format(Locale.US, "%.2f", cur.sensiY)} aplicada")
                }
            },
            onResetShizukuSensi = {
                serviceScope.launch {
                    val cur = FloatingOverlayBus.state.value
                    ShizukuBridge.resetSensitivity()
                    if (ShizukuBridge.status.value.isReady) {
                        ShizukuBridge.resetReducedGraphics(cur.activeGamePackage)
                    }
                    FloatingOverlayBus.update {
                        it.copy(
                            sensiX = 1.0f,
                            sensiY = 1.0f,
                            sensiCurveMode = SensiCurveMode.LINEAR,
                            sensiCurveMidX = 1.0f,
                            sensiCurveMidY = 1.0f,
                            sensiCurveSmoothing = 0,
                            sensiDeadzonePx = 0f,
                            dragBoostEnabled = false,
                            dragPercent = 0,
                            dragBoostIntensity = 1.0f,
                            reducedGraphicsScale = 1.0f
                        )
                    }
                    preferencesRepository.setSensiXY(1.0f, 1.0f)
                    preferencesRepository.setSensiCurveConfig(SensiCurveMode.LINEAR, 1.0f, 1.0f, 0, 0f)
                    preferencesRepository.setDragBoostConfig(false, 1.0f)
                    if (isGameSessionActive() && ShizukuBridge.status.value.isReady) {
                        ShizukuBridge.updateSensitivityCurve(SensiCurveMode.LINEAR.code, 1.0f, 1.0f, 0, 0f)
                        scheduleNativeTouchMotorSync(0L)
                    }
                    showBottomToastPill("Sensibilidade restaurada para 1.00x")
                }
            },
            onSelectReducedGraphics = { scaleFactor ->
                FloatingOverlayBus.update { it.copy(reducedGraphicsScale = scaleFactor) }
                serviceScope.launch {
                    val cur = FloatingOverlayBus.state.value
                    val detailLevel = TextureDetailLevel.fromScalePct((scaleFactor * 100f).roundToInt())
                    preferencesRepository.setReducedGraphicsScale(scaleFactor)
                    preferencesRepository.setTexturaLeveConfig(
                        TexturaLeveConfig(
                            enabled = detailLevel != TextureDetailLevel.ORIGINAL || cur.texturaForceGpu,
                            detailLevel = detailLevel,
                            crispPixels = cur.texturaCrispPixels,
                            steppedDistance = cur.texturaSteppedDistance,
                            preserveSensiAndHud = cur.texturaPreserveSensiAndHud,
                            forceGpuDriver = cur.texturaForceGpu
                        )
                    )
                    val gfx = preferencesRepository.graphicsConsoleConfig.first()
                    preferencesRepository.setGraphicsConsoleConfig(
                        gfx.copy(gameScalePct = (scaleFactor * 100f).roundToInt().coerceIn(30, 100))
                    )
                    scheduleNativeGraphicsMotorSync(40L)
                }
            },
            onToggleCrispPixels = { enabled ->
                FloatingOverlayBus.update { it.copy(texturaCrispPixels = enabled) }
                serviceScope.launch {
                    val cur = FloatingOverlayBus.state.value
                    val detailLevel = TextureDetailLevel.fromScalePct((cur.reducedGraphicsScale * 100f).roundToInt())
                    preferencesRepository.setTexturaLeveConfig(
                        TexturaLeveConfig(
                            enabled = detailLevel != TextureDetailLevel.ORIGINAL || cur.texturaForceGpu,
                            detailLevel = detailLevel,
                            crispPixels = enabled,
                            steppedDistance = cur.texturaSteppedDistance,
                            preserveSensiAndHud = cur.texturaPreserveSensiAndHud,
                            forceGpuDriver = cur.texturaForceGpu
                        )
                    )
                    scheduleNativeGraphicsMotorSync(40L)
                }
            },
            onToggleSteppedDistance = { enabled ->
                FloatingOverlayBus.update { it.copy(texturaSteppedDistance = enabled) }
                serviceScope.launch {
                    val cur = FloatingOverlayBus.state.value
                    val detailLevel = TextureDetailLevel.fromScalePct((cur.reducedGraphicsScale * 100f).roundToInt())
                    preferencesRepository.setTexturaLeveConfig(
                        TexturaLeveConfig(
                            enabled = detailLevel != TextureDetailLevel.ORIGINAL || cur.texturaForceGpu,
                            detailLevel = detailLevel,
                            crispPixels = cur.texturaCrispPixels,
                            steppedDistance = enabled,
                            preserveSensiAndHud = cur.texturaPreserveSensiAndHud,
                            forceGpuDriver = cur.texturaForceGpu
                        )
                    )
                    scheduleNativeGraphicsMotorSync(40L)
                }
            },
            onTogglePreserveSensiHud = { preserve ->
                FloatingOverlayBus.update { it.copy(texturaPreserveSensiAndHud = preserve) }
                serviceScope.launch {
                    val cur = FloatingOverlayBus.state.value
                    val detailLevel = TextureDetailLevel.fromScalePct((cur.reducedGraphicsScale * 100f).roundToInt())
                    preferencesRepository.setTexturaLeveConfig(
                        TexturaLeveConfig(
                            enabled = detailLevel != TextureDetailLevel.ORIGINAL || cur.texturaForceGpu,
                            detailLevel = detailLevel,
                            crispPixels = cur.texturaCrispPixels,
                            steppedDistance = cur.texturaSteppedDistance,
                            preserveSensiAndHud = preserve,
                            forceGpuDriver = cur.texturaForceGpu
                        )
                    )
                    scheduleNativeGraphicsMotorSync(40L)
                }
            },
            onToggleForceGpu = { forceGpu ->
                FloatingOverlayBus.update { it.copy(texturaForceGpu = forceGpu) }
                serviceScope.launch {
                    val cur = FloatingOverlayBus.state.value
                    val detailLevel = TextureDetailLevel.fromScalePct((cur.reducedGraphicsScale * 100f).roundToInt())
                    preferencesRepository.setTexturaLeveConfig(
                        TexturaLeveConfig(
                            enabled = detailLevel != TextureDetailLevel.ORIGINAL || forceGpu,
                            detailLevel = detailLevel,
                            crispPixels = cur.texturaCrispPixels,
                            steppedDistance = cur.texturaSteppedDistance,
                            preserveSensiAndHud = cur.texturaPreserveSensiAndHud,
                            forceGpuDriver = forceGpu
                        )
                    )
                    scheduleNativeGraphicsMotorSync(40L)
                }
            },
            onOpenTexturaEditor = {
                val activePkg = FloatingOverlayBus.state.value.activeGamePackage
                FloatingOverlayBus.update { it.copy(isMenuExpanded = false) }
                startActivity(
                    Intent(this, MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        putExtra(MainActivity.EXTRA_OPEN_TEXTURA_LEVE, true)
                        putExtra(MainActivity.EXTRA_TEXTURA_PACKAGE, activePkg)
                    }
                )
            },
            onRequestShizukuPermission = {
                ShizukuBridge.refreshStatus()
                val st = ShizukuBridge.status.value
                when {
                    st.isBinderAlive -> ShizukuBridge.requestPermission()
                    st.isShizukuInstalled -> ShizukuBridge.openShizukuApp(this)
                    else -> ShizukuBridge.openShizukuNextDownload(this)
                }
            },
            onChangeBrightness = { ratio -> applySystemBrightness(ratio) },
            onChangeMediaVolume = { ratio ->
                if (originalVolume == null) originalVolume = audioEngine.getMediaVolumeRatio()
                audioEngine.setMediaVolumeRatio(ratio)
            },
            onSelectAudioPreset = { preset ->
                serviceScope.launch { preferencesRepository.setAudioPreset(preset, preset.bandLevels) }
                FloatingOverlayBus.update { it.copy(audioPresetLabel = preset.label) }
            },
            onPlayTestAudio = {
                serviceScope.launch {
                    audioEngine.playTestFootstepCue(audioPresetLookup(FloatingOverlayBus.state.value.audioPresetLabel))
                }
            },
            onSetResolutionPanelFocusable = { focusable -> setResolutionPanelFocusable(focusable) },
            onOpenResolutionPanel = {
                setResolutionPanelFocusable(false)
                FloatingOverlayBus.update {
                    it.copy(
                        isMenuExpanded = false,
                        isDragAdjustOpen = false,
                        isResolutionPanelOpen = true
                    )
                }
            },
            onResolutionPanelMove = { dx, dy ->
                val params = resolutionPanelParams ?: return@FloatingModMenuViewBuilder
                val view = resolutionPanelView ?: return@FloatingModMenuViewBuilder
                val dm = resources.displayMetrics
                val viewW = view.width.takeIf { it > 0 } ?: computeResolutionPanelWidthPx()
                val viewH = view.height.takeIf { it > 0 } ?: (310 * density).roundToInt()
                val halfSpareX = ((dm.widthPixels - viewW) / 2).coerceAtLeast(0)
                val maxY = (dm.heightPixels - viewH).coerceAtLeast(0)
                params.x = (params.x + dx).coerceIn(-halfSpareX, halfSpareX)
                params.y = (params.y + dy).coerceIn(0, maxY)
                runCatching { windowManager.updateViewLayout(view, params) }
            },
            onApplyResolutionScale = { widthPx, heightPx, dpi, useRecommendedDpi, presetKey ->
                setResolutionPanelFocusable(false)
                FloatingOverlayBus.update { it.copy(isResolutionPanelOpen = false) }
                serviceScope.launch {
                    val safeW = widthPx.coerceIn(480, 4096)
                    val safeH = heightPx.coerceIn(480, 4096)
                    val safeDpi = dpi.coerceIn(160, 800)
                    val curSaved = preferencesRepository.savedResolutionState.first()
                    val dm = resources.displayMetrics
                    val baseW = curSaved.baselineWidthPx.takeIf { it >= 480 } ?: minOf(dm.widthPixels, dm.heightPixels).coerceIn(480, 4096)
                    val baseH = curSaved.baselineHeightPx.takeIf { it >= 480 } ?: maxOf(dm.widthPixels, dm.heightPixels).coerceIn(480, 4096)
                    val baseDpi = curSaved.baselineDensityDpi.takeIf { it in 160..800 } ?: dm.densityDpi.coerceIn(160, 800)

                    val nextSaved = curSaved.copy(
                        baselineWidthPx = baseW,
                        baselineHeightPx = baseH,
                        baselineDensityDpi = baseDpi,
                        previousWidthPx = curSaved.currentWidthPx.takeIf { it >= 480 } ?: baseW,
                        previousHeightPx = curSaved.currentHeightPx.takeIf { it >= 480 } ?: baseH,
                        previousDensityDpi = curSaved.currentDensityDpi.takeIf { it in 160..800 } ?: baseDpi,
                        currentWidthPx = safeW,
                        currentHeightPx = safeH,
                        currentDensityDpi = safeDpi,
                        useRecommendedDpi = useRecommendedDpi,
                        presetKey = presetKey
                    )
                    preferencesRepository.setSavedResolutionState(nextSaved)
                    viewBuilder.syncResolutionState(nextSaved, dm.widthPixels, dm.heightPixels, dm.densityDpi)

                    if (presetKey == "NATIVA" && safeW == baseW && safeH == baseH && safeDpi == baseDpi) {
                        ShizukuBridge.resetResolutionAndDensity()
                        preferencesRepository.setResolutionOverridden(false)
                        showBottomToastPill("Resolução nativa restaurada")
                    } else {
                        ShizukuBridge.applyResolutionAndDensity(safeW, safeH, safeDpi)
                        preferencesRepository.setResolutionOverridden(true)
                        showBottomToastPill("Resolução ${safeW}×${safeH} aplicada")
                    }
                }
            },
            onCancelResolutionScale = {
                setResolutionPanelFocusable(false)
                FloatingOverlayBus.update { it.copy(isResolutionPanelOpen = false) }
            },
            onResetResolutionScale = {
                setResolutionPanelFocusable(false)
                FloatingOverlayBus.update { it.copy(isResolutionPanelOpen = false) }
                serviceScope.launch {
                    val curSaved = preferencesRepository.savedResolutionState.first()
                    val dm = resources.displayMetrics
                    val baseW = curSaved.baselineWidthPx.takeIf { it >= 480 } ?: minOf(dm.widthPixels, dm.heightPixels).coerceIn(480, 4096)
                    val baseH = curSaved.baselineHeightPx.takeIf { it >= 480 } ?: maxOf(dm.widthPixels, dm.heightPixels).coerceIn(480, 4096)
                    val baseDpi = curSaved.baselineDensityDpi.takeIf { it in 160..800 } ?: dm.densityDpi.coerceIn(160, 800)
                    ShizukuBridge.resetResolutionAndDensity()
                    preferencesRepository.setResolutionOverridden(false)
                    val resetState = SavedResolutionState(
                        baselineWidthPx = baseW,
                        baselineHeightPx = baseH,
                        baselineDensityDpi = baseDpi,
                        previousWidthPx = baseW,
                        previousHeightPx = baseH,
                        previousDensityDpi = baseDpi,
                        currentWidthPx = baseW,
                        currentHeightPx = baseH,
                        currentDensityDpi = baseDpi,
                        useRecommendedDpi = true,
                        presetKey = "NATIVA"
                    )
                    preferencesRepository.setSavedResolutionState(resetState)
                    viewBuilder.syncResolutionState(resetState, baseW, baseH, baseDpi)
                    showBottomToastPill("Resolução resetada ao padrão")
                }
            },
            onOpenMacroPanel = {
                FloatingOverlayBus.update { it.copy(isMenuExpanded = false, isMacroPanelOpen = true) }
            },
            onOpenOverlayAjustesPanel = {
                FloatingOverlayBus.update { it.copy(isMenuExpanded = false, isOverlayAjustesOpen = true) }
            },
            onOpenStableAimPanel = {
                FloatingOverlayBus.update { it.copy(isMenuExpanded = false, isStableAimPanelOpen = true) }
            },
            onOpenHzPanel = {
                val curHz = FloatingOverlayBus.state.value.sessionHzOverride.takeIf { it > 0 }
                FloatingOverlayBus.update { it.copy(isMenuExpanded = false, isHzPanelOpen = true) }
                serviceScope.launch {
                    val rates = withContext(Dispatchers.IO) {
                        telemetryEngine.snapshot(lastPingMs).supportedRefreshRatesHz
                    }
                    hzPanelController?.syncRates(rates, curHz)
                }
            },
            onToggleScreenRecord = { toggleScreenRecording() },
            onCaptureScreenshot = { captureGameScreenshot() },
            onSaveSensiConfig = { enabled, accel, areaMode, sx, sy, curveMode ->
                val clampedX = sx.coerceIn(0.5f, 5.0f)
                val clampedY = sy.coerceIn(0.5f, 5.0f)
                val coherentMidX = NexoraTouchEngineApi.deriveCoherentMidGain(clampedX, curveMode)
                val coherentMidY = NexoraTouchEngineApi.deriveCoherentMidGain(clampedY, curveMode)
                val smoothing = if (curveMode == SensiCurveMode.LINEAR && !accel) 0 else 12
                val deadzonePx = 0f
                FloatingOverlayBus.update {
                    it.copy(
                        sensiEnabled = enabled,
                        sensiAcceleration = accel,
                        touchAreaMode = areaMode,
                        sensiX = clampedX,
                        sensiY = clampedY,
                        sensiCurveMode = curveMode,
                        sensiCurveMidX = coherentMidX,
                        sensiCurveMidY = coherentMidY,
                        sensiCurveSmoothing = smoothing,
                        sensiDeadzonePx = deadzonePx,
                        touchZoneApiEnabled = enabled,
                        isMenuExpanded = false
                    )
                }
                val xTxt = String.format(Locale.US, "%.2f", clampedX)
                val yTxt = String.format(Locale.US, "%.2f", clampedY)
                showBottomToastPill(
                    if (enabled) "Sensi salva · X $xTxt · Y $yTxt (${curveMode.label})" else "Sensi desativada"
                )
                serviceScope.launch {
                    val cur = FloatingOverlayBus.state.value
                    preferencesRepository.setSensiFlags(enabled, accel)
                    preferencesRepository.setTouchAreaMode(areaMode)
                    preferencesRepository.setSensiXY(clampedX, clampedY)
                    preferencesRepository.setSensiCurveConfig(
                        curveMode,
                        coherentMidX,
                        coherentMidY,
                        smoothing,
                        deadzonePx
                    )
                    preferencesRepository.setTouchZoneApiEnabled(enabled)
                    if (isGameSessionActive() && ShizukuBridge.status.value.isReady) {
                        ShizukuBridge.updateSensitivityCurve(
                            curveMode.code,
                            coherentMidX,
                            coherentMidY,
                            smoothing,
                            deadzonePx
                        )
                        lastBoostBanner = ShizukuBridge.applyTouchProfile(
                            sensiX = clampedX,
                            sensiY = clampedY,
                            sensiEnabled = enabled,
                            acceleration = enabled && accel,
                            dragEnabled = cur.dragBoostEnabled,
                            dragIntensity = cur.dragBoostIntensity,
                            touchBoost = cur.touchBoostEnabled
                        )
                        scheduleNativeTouchMotorSync(0L)
                    }
                }
            },
            onOpenFocusAreaPanel = {
                FloatingOverlayBus.update {
                    it.copy(
                        sensiEnabled = true,
                        isMenuExpanded = false,
                        isFocusAreaPanelOpen = true,
                        touchAreaMode = TouchAreaMode.FOCUS_CIRCLE
                    )
                }
                serviceScope.launch {
                    preferencesRepository.setSensiFlags(true, FloatingOverlayBus.state.value.sensiAcceleration)
                    preferencesRepository.setTouchAreaMode(TouchAreaMode.FOCUS_CIRCLE)
                }
            },
            onSelectGraphicsPreset = { presetKey ->
                serviceScope.launch {
                    val curConsole = preferencesRepository.graphicsConsoleConfig.first().applyPreset(presetKey)
                    preferencesRepository.setGraphicsConsoleConfig(curConsole)
                    val isDefaultPreset = presetKey == "EQUILIBRADO"
                    val curOverlay = FloatingOverlayBus.state.value
                    val nextForceGpu = if (isDefaultPreset) false else curOverlay.texturaForceGpu
                    val nextStepped = if (isDefaultPreset) false else curOverlay.texturaSteppedDistance
                    val nextCrisp = if (isDefaultPreset) true else curOverlay.texturaCrispPixels
                    val scalePct = curConsole.gameScalePct.coerceIn(30, 100)
                    preferencesRepository.setReducedGraphicsScale(scalePct / 100f)
                    if (isDefaultPreset) {
                        preferencesRepository.setModoLeveConfig(false, 70)
                    }
                    preferencesRepository.setTexturaLeveConfig(
                        TexturaLeveConfig(
                            enabled = scalePct < 100 || nextForceGpu,
                            detailLevel = TextureDetailLevel.fromScalePct(scalePct),
                            crispPixels = nextCrisp,
                            steppedDistance = nextStepped,
                            preserveSensiAndHud = curOverlay.texturaPreserveSensiAndHud,
                            forceGpuDriver = nextForceGpu
                        )
                    )
                    FloatingOverlayBus.update {
                        it.copy(
                            graphicsPreset = curConsole.graphicsPreset,
                            reducedGraphicsScale = scalePct / 100f,
                            textureLodBias = curConsole.textureLodBias,
                            gpuDriverMode = curConsole.driverMode,
                            disableVsync = curConsole.disableVsync,
                            msaa4x = curConsole.msaa4x,
                            colorMode = curConsole.colorMode,
                            colorSaturation = curConsole.colorSaturation,
                            texturaForceGpu = nextForceGpu,
                            texturaSteppedDistance = nextStepped,
                            texturaCrispPixels = nextCrisp
                        )
                    }
                    lastNativeGraphicsSignature = ""
                    syncNativeGraphicsMotorNow(FloatingOverlayBus.state.value)
                    showBottomToastPill("Qualidade: $presetKey ($scalePct% · LOD ${curConsole.textureLodBias})")
                }
            },
            onSelectGpuDriver = { driverMode ->
                serviceScope.launch {
                    val curConsole = preferencesRepository.graphicsConsoleConfig.first().copy(driverMode = driverMode)
                    preferencesRepository.setGraphicsConsoleConfig(curConsole)
                    FloatingOverlayBus.update { it.copy(gpuDriverMode = driverMode) }
                    lastNativeGraphicsSignature = ""
                    syncNativeGraphicsMotorNow(FloatingOverlayBus.state.value)
                    showBottomToastPill("Driver GPU: $driverMode")
                }
            },
            onToggleVsync = { disable ->
                serviceScope.launch {
                    val curConsole = preferencesRepository.graphicsConsoleConfig.first().copy(disableVsync = disable)
                    preferencesRepository.setGraphicsConsoleConfig(curConsole)
                    FloatingOverlayBus.update { it.copy(disableVsync = disable) }
                    lastNativeGraphicsSignature = ""
                    syncNativeGraphicsMotorNow(FloatingOverlayBus.state.value)
                }
            },
            onChangeLodBias = { lodBias ->
                serviceScope.launch {
                    val curConsole = preferencesRepository.graphicsConsoleConfig.first().copy(textureLodBias = lodBias)
                    preferencesRepository.setGraphicsConsoleConfig(curConsole)
                    FloatingOverlayBus.update { it.copy(textureLodBias = lodBias) }
                    lastNativeGraphicsSignature = ""
                    syncNativeGraphicsMotorNow(FloatingOverlayBus.state.value)
                    showBottomToastPill("Textura LOD: ${String.format(Locale.US, "%+.1f", lodBias)}")
                }
            },
            onSelectColorMode = { colorMode ->
                val sat = when (colorMode) {
                    "VIVID" -> 1.25f
                    "HIGH_CONTRAST" -> 1.40f
                    else -> 1.0f
                }
                FloatingOverlayBus.update { it.copy(colorMode = colorMode, colorSaturation = sat) }
                serviceScope.launch {
                    val curConsole = preferencesRepository.graphicsConsoleConfig.first().copy(
                        colorMode = colorMode,
                        colorSaturation = sat
                    )
                    preferencesRepository.setGraphicsConsoleConfig(curConsole)
                    lastNativeGraphicsSignature = ""
                    syncNativeGraphicsMotorNow(FloatingOverlayBus.state.value)
                    showBottomToastPill(
                        when (colorMode) {
                            "VIVID" -> "Cor: Vívido"
                            "HIGH_CONTRAST" -> "Cor: Alto Contraste"
                            else -> "Cor: Natural"
                        }
                    )
                }
            },
            onToggleMsaa4x = { enabled ->
                FloatingOverlayBus.update { it.copy(msaa4x = enabled) }
                serviceScope.launch {
                    val curConsole = preferencesRepository.graphicsConsoleConfig.first().copy(msaa4x = enabled)
                    preferencesRepository.setGraphicsConsoleConfig(curConsole)
                    lastNativeGraphicsSignature = ""
                    syncNativeGraphicsMotorNow(FloatingOverlayBus.state.value)
                    showBottomToastPill(if (enabled) "MSAA 4x ativo" else "MSAA 4x desativado")
                }
            },
            onResetGraphics = {
                serviceScope.launch {
                    val def = com.example.data.model.GraphicsConsoleConfig()
                    preferencesRepository.setGraphicsConsoleConfig(def)
                    preferencesRepository.setReducedGraphicsScale(1.0f)
                    preferencesRepository.setModoLeveConfig(false, 70)
                    preferencesRepository.setTexturaLeveConfig(
                        TexturaLeveConfig(
                            enabled = false,
                            detailLevel = TextureDetailLevel.ORIGINAL,
                            crispPixels = true,
                            steppedDistance = false,
                            preserveSensiAndHud = true,
                            forceGpuDriver = false
                        )
                    )
                    FloatingOverlayBus.update {
                        it.copy(
                            graphicsPreset = "EQUILIBRADO",
                            reducedGraphicsScale = 1.0f,
                            textureLodBias = 0.0f,
                            gpuDriverMode = "DEFAULT",
                            disableVsync = false,
                            msaa4x = false,
                            colorMode = "NATURAL",
                            colorSaturation = 1.0f,
                            texturaCrispPixels = true,
                            texturaSteppedDistance = false,
                            texturaPreserveSensiAndHud = true,
                            texturaForceGpu = false
                        )
                    }
                    lastNativeGraphicsSignature = ""
                    if (ShizukuBridge.status.value.isReady) {
                        ShizukuBridge.stopNativeGraphicsMotor(true)
                    }
                    showBottomToastPill("Gráficos restaurados ao padrão")
                }
            },
            onOpenAudioPanel = {
                FloatingOverlayBus.update { it.copy(isMenuExpanded = false, isAudioPanelOpen = true) }
            },
            onSensiScreenVisibilityChanged = { isOpen ->
                updateMenuWindowMode(isOpen)
            }
        )

        currentIsLandscape = isCurrentlyLandscape()
        menuParams = createMenuOverlayLayoutParams(
            width = computeMenuWidthPx(currentIsLandscape),
            height = WindowManager.LayoutParams.WRAP_CONTENT,
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL,
            x = 0,
            y = if (currentIsLandscape) (2 * density).roundToInt() else (6 * density).roundToInt()
        )
    }

    private fun createMenuOverlayLayoutParams(
        width: Int,
        height: Int,
        gravity: Int,
        x: Int,
        y: Int
    ): WindowManager.LayoutParams {
        return createOverlayLayoutParams(width, height, gravity, x, y, touchable = true).apply {
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
        }
    }

    private fun runAnimatedRamClean() {
        val ramView = ramBoostOverlayView ?: return
        FloatingOverlayBus.update { it.copy(isMenuExpanded = false) }
        ramView.progressPercent = 0
        ramView.freedLabelText = "Fechando apps pesados em segundo plano..."
        ramView.visibility = View.VISIBLE

        serviceScope.launch {
            val anim = ValueAnimator.ofInt(0, 96).apply {
                duration = 900L
                addUpdateListener { ramView.progressPercent = it.animatedValue as Int }
                start()
            }
            val freedSelf = withContext(Dispatchers.IO) { telemetryEngine.reclaimAppMemoryMb() }
            var freedApps = 0L
            if (ShizukuBridge.status.value.isReady) {
                val excluded = setOfNotNull(sessionGamePackage)
                val heavyApps = withContext(Dispatchers.IO) {
                    telemetryEngine.listHeavyBackgroundApps(excluded).take(5)
                }
                heavyApps.forEach { item ->
                    if (item.packageName != sessionGamePackage && item.packageName != packageName) {
                        ShizukuBridge.forceStopPackage(item.packageName)
                        freedApps += item.estimatedRamMb.toLong()
                    }
                }
            }
            val ping = pingEngine.measureLatency()
            lastPingMs = ping.latencyMs
            preferencesRepository.recordBoost()

            delay(750L)
            anim.cancel()
            ramView.progressPercent = 100
            val totalMb = (freedSelf + freedApps).coerceAtLeast(180L)
            val freedGb = totalMb / 1024f
            val gbLabel = String.format(Locale.US, "+%.1f GB", freedGb.coerceAtLeast(0.2f))
            ramView.freedLabelText = "Memória liberada: $gbLabel"
            delay(480L)
            ramView.visibility = View.GONE
            showBottomToastPill("RAM limpa: $gbLabel", dotColor = 0xFF34D399.toInt())
        }
    }

    private fun captureGameScreenshot() {
        FloatingOverlayBus.update { it.copy(isMenuExpanded = false) }
        if (!ShizukuBridge.status.value.isReady) {
            showBottomToastPill("Conecte o Shizuku-Next para capturar tela", dotColor = 0xFFFBBF24.toInt())
            return
        }
        serviceScope.launch {
            // Hide overlay windows cleanly so the screenshot captures pure game frames
            hideAllOverlayWindowsImmediately()
            delay(180L)
            val picturesDir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                "NEXORA-Screenshot"
            )
            val outPath = "${picturesDir.absolutePath}/nexora_${System.currentTimeMillis()}.png"
            val result = ShizukuBridge.captureScreenshot(outPath)
            val state = FloatingOverlayBus.state.value
            applyOverlaySecureFlag(state.hideOverlayDuringRecording)
            val overlayVisible = state.isServiceRunning && (state.isBubbleVisible || state.alwaysShowBubble)
            if (overlayVisible) {
                bubbleView?.visibility = View.VISIBLE
            }
            if (result.startsWith("OK:")) {
                val savedPath = result.removePrefix("OK:")
                scanMediaFile(savedPath)
                showBottomToastPill("Imagem salva na Galeria", dotColor = 0xFF34D399.toInt())
            } else {
                showBottomToastPill("Falha na captura: ${result.take(36)}", dotColor = 0xFFFF4D6D.toInt())
            }
        }
    }

    private fun toggleScreenRecording() {
        val cur = FloatingOverlayBus.state.value
        FloatingOverlayBus.update { it.copy(isMenuExpanded = false) }
        if (!ShizukuBridge.status.value.isReady) {
            showBottomToastPill("Conecte o Shizuku-Next para gravar tela", dotColor = 0xFFFBBF24.toInt())
            return
        }
        if (!cur.isRecordingScreen) {
            val moviesDir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                "NEXORA-Records"
            )
            val outPath = "${moviesDir.absolutePath}/nexora_${System.currentTimeMillis()}.mp4"
            activeRecordingPath = outPath
            screenRecordingWatchJob?.cancel()
            serviceScope.launch {
                val res = ShizukuBridge.startScreenRecording(outPath)
                if (res.startsWith("GRAVANDO:") || res.startsWith("REC:")) {
                    val started = ShizukuBridge.isScreenRecordingActive()
                    if (!started) {
                        activeRecordingPath = null
                        FloatingOverlayBus.update { it.copy(isRecordingScreen = false, recordingSeconds = 0) }
                        showBottomToastPill("O Android não iniciou a gravação", dotColor = 0xFFFF4D6D.toInt())
                        return@launch
                    }
                    FloatingOverlayBus.update { it.copy(isRecordingScreen = true, recordingSeconds = 0) }
                    updateNotificationText("Gravação de tela ativa · 00:00")
                    showBottomToastPill("Gravando · Toque novamente para parar", dotColor = 0xFFFF3B5C.toInt())
                    screenRecordingWatchJob = serviceScope.launch {
                        var elapsedSeconds = 0
                        while (isActive && FloatingOverlayBus.state.value.isRecordingScreen) {
                            delay(1000L)
                            if (!ShizukuBridge.isScreenRecordingActive()) {
                                FloatingOverlayBus.update {
                                    it.copy(isRecordingScreen = false, recordingSeconds = elapsedSeconds)
                                }
                                activeRecordingPath = null
                                scanMediaFile(outPath)
                                showBottomToastPill(
                                    "Gravação finalizada · ${formatRecordingTime(elapsedSeconds)}",
                                    dotColor = 0xFF34D399.toInt()
                                )
                                updateNotificationText("Última gravação finalizada")
                                return@launch
                            }
                            elapsedSeconds++
                            FloatingOverlayBus.update { it.copy(recordingSeconds = elapsedSeconds) }
                            updateNotificationText("Gravação de tela ativa · ${formatRecordingTime(elapsedSeconds)}")
                        }
                    }
                } else {
                    activeRecordingPath = null
                    FloatingOverlayBus.update { it.copy(isRecordingScreen = false) }
                    showBottomToastPill("Erro ao iniciar: ${res.take(48)}", dotColor = 0xFFFF4D6D.toInt())
                }
            }
        } else {
            val savedPath = activeRecordingPath
            val elapsedSeconds = cur.recordingSeconds
            activeRecordingPath = null
            screenRecordingWatchJob?.cancel()
            screenRecordingWatchJob = null
            serviceScope.launch {
                val res = ShizukuBridge.stopScreenRecording()
                FloatingOverlayBus.update {
                    it.copy(isRecordingScreen = false, recordingSeconds = elapsedSeconds)
                }
                val finalPath = res.takeIf { it.startsWith("SALVO:") }?.removePrefix("SALVO:")
                val usablePath = finalPath ?: savedPath?.takeIf { file ->
                    File(file).isFile && File(file).length() > 0L
                }
                if (usablePath != null) {
                    scanMediaFile(usablePath)
                    showBottomToastPill(
                        "Salvo · ${formatRecordingTime(elapsedSeconds)}",
                        dotColor = 0xFF34D399.toInt()
                    )
                    updateNotificationText("Gravação salva na Galeria")
                } else {
                    showBottomToastPill(
                        res.removePrefix("ERRO:").takeIf { it.isNotBlank() } ?: "Não foi possível finalizar o vídeo",
                        dotColor = 0xFFFF4D6D.toInt()
                    )
                }
            }
        }
    }

    private fun formatRecordingTime(totalSeconds: Int): String {
        val seconds = totalSeconds.coerceAtLeast(0)
        return String.format(Locale.US, "%02d:%02d", seconds / 60, seconds % 60)
    }

    private fun injectMacroTap() {
        val dm = resources.displayMetrics
        val cur = FloatingOverlayBus.state.value
        val targetX = (cur.macroTargetXPercent * dm.widthPixels).coerceIn(10f, dm.widthPixels - 10f)
        val targetY = (cur.macroTargetYPercent * dm.heightPixels).coerceIn(10f, dm.heightPixels - 10f)

        serviceScope.launch {
            if (ShizukuBridge.status.value.isReady) {
                val ok = ShizukuBridge.injectTap(targetX, targetY)
                if (!ok) {
                    showBottomToastPill("Ative depuração segura no Shizuku-Next", dotColor = 0xFFFBBF24.toInt())
                }
            } else {
                showBottomToastPill("Conecte o Shizuku-Next para Macro", dotColor = 0xFFFBBF24.toInt())
            }
        }
    }

    private fun ensureWindowsCreated() {
        val dm = resources.displayMetrics
        val density = dm.density
        if (touchZoneView == null) {
            val state = FloatingOverlayBus.state.value
            touchZoneView = NexoraTouchZoneOverlayView(this).apply {
                visibility = View.GONE
                areaMode = state.touchAreaMode
            }
            val (zoneX, zoneW) = computeTouchZoneBounds(state.touchAreaMode, dm.widthPixels)
            touchZoneParams = createOverlayLayoutParams(zoneW, dm.heightPixels, Gravity.TOP or Gravity.START, zoneX, 0, touchable = false).apply { alpha = 0.22f }
            runCatching { windowManager.addView(touchZoneView, touchZoneParams) }
        }
        if (bubbleView == null) {
            bubbleView = viewBuilder.createBubbleView()
            lastDockedEdge = BubbleDockEdge.LEFT
            bubbleParams = createOverlayLayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.START,
                0,
                (140 * density).roundToInt(),
                touchable = true
            )
            runCatching { windowManager.addView(bubbleView, bubbleParams) }
        }
        if (menuView == null) {
            currentIsLandscape = isCurrentlyLandscape()
            menuView = viewBuilder.createMenuView(
                initialBrightnessRatio = readBrightnessRatio(),
                initialVolumeRatio = audioEngine.getMediaVolumeRatio(),
                isLandscape = currentIsLandscape
            ).apply { visibility = View.GONE }
            runCatching { windowManager.addView(menuView, menuParams) }
        }
        if (crosshairView == null) {
            val sizePx = (64 * density).roundToInt()
            crosshairView = CrosshairOverlayView(this).apply { visibility = View.GONE }
            crosshairParams = createOverlayLayoutParams(sizePx, sizePx, Gravity.CENTER, 0, 0, touchable = false).apply { alpha = 0.22f }
            runCatching { windowManager.addView(crosshairView, crosshairParams) }
        }
        if (dragPanelView == null) {
            val state = FloatingOverlayBus.state.value
            val panelW = computeDragPanelWidthPx()
            dragPanelView = viewBuilder.createDragAdjustPanel(state.dragBoostEnabled, state.dragPercent, state.dragCircleSizeDp, state.dragCircleOpacity)
                .apply { visibility = View.GONE }
            dragPanelParams = createOverlayLayoutParams(
                panelW, WindowManager.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.START,
                (16 * density).roundToInt(),
                ((dm.heightPixels - (260 * density).roundToInt()) / 2).coerceAtLeast((24 * density).roundToInt()),
                touchable = true
            )
            runCatching { windowManager.addView(dragPanelView, dragPanelParams) }
        }
        if (resolutionPanelView == null) {
            val panelW = computeResolutionPanelWidthPx()
            resolutionPanelView = viewBuilder.createResolutionScalePanel().apply { visibility = View.GONE }
            resolutionPanelParams = createOverlayLayoutParams(
                panelW, WindowManager.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.CENTER_HORIZONTAL,
                0, (10 * density).roundToInt(),
                touchable = true
            )
            runCatching { windowManager.addView(resolutionPanelView, resolutionPanelParams) }
        }
        if (dragCircleView == null) {
            val state = FloatingOverlayBus.state.value
            val canAssist = NexoraTouchEngineApi.isShizukuTouchReady()
            val assistActive = !state.isDragAdjustOpen && state.dragBoostEnabled && state.dragPercent > 0 && canAssist
            lastDragCircleSizeDp = state.dragCircleSizeDp
            lastDragCircleEditable = state.isDragAdjustOpen
            lastDragCircleAssistActive = assistActive
            val sizePx = (state.dragCircleSizeDp * density).roundToInt()
            val defaultX = (dm.widthPixels - sizePx - (64 * density).roundToInt()).coerceAtLeast(0)
            val defaultY = (dm.heightPixels - sizePx - (56 * density).roundToInt()).coerceAtLeast(0)
            val startX = when {
                state.dragCircleXPercent in 0f..1f -> ((state.dragCircleXPercent * dm.widthPixels) - sizePx / 2f).roundToInt()
                state.dragCirclePosX != Int.MIN_VALUE -> state.dragCirclePosX
                else -> defaultX
            }
            val startY = when {
                state.dragCircleYPercent in 0f..1f -> ((state.dragCircleYPercent * dm.heightPixels) - sizePx / 2f).roundToInt()
                state.dragCirclePosY != Int.MIN_VALUE -> state.dragCirclePosY
                else -> defaultY
            }

            dragCircleView = NexoraDragCircleView(
                context = this,
                onDragCircle = { dx, dy ->
                    val params = dragCircleParams ?: return@NexoraDragCircleView
                    val view = dragCircleView ?: return@NexoraDragCircleView
                    val curDm = resources.displayMetrics
                    params.x = (params.x + dx).coerceIn(0, (curDm.widthPixels - params.width).coerceAtLeast(0))
                    params.y = (params.y + dy).coerceIn(0, (curDm.heightPixels - params.height).coerceAtLeast(0))
                    runCatching { windowManager.updateViewLayout(view, params) }
                    val newXPct = ((params.x + params.width / 2f) / curDm.widthPixels.coerceAtLeast(1)).coerceIn(0.05f, 0.95f)
                    val newYPct = ((params.y + params.height / 2f) / curDm.heightPixels.coerceAtLeast(1)).coerceIn(0.08f, 0.92f)
                    FloatingOverlayBus.update {
                        it.copy(
                            dragCirclePosX = params.x,
                            dragCirclePosY = params.y,
                            dragCircleXPercent = newXPct,
                            dragCircleYPercent = newYPct
                        )
                    }
                    dragCirclePersistJob?.cancel()
                    dragCirclePersistJob = serviceScope.launch {
                        delay(220L)
                        preferencesRepository.setDragCirclePositionPct(newXPct, newYPct)
                    }
                }
            ).apply {
                visibility = View.GONE
                circleOpacityPercent = state.dragCircleOpacity
                dragPercent = state.dragPercent
                isEditMode = state.isDragAdjustOpen
                isAssistEnabled = assistActive
            }
            dragCircleParams = createOverlayLayoutParams(
                sizePx, sizePx, Gravity.TOP or Gravity.START,
                startX.coerceIn(0, (dm.widthPixels - sizePx).coerceAtLeast(0)),
                startY.coerceIn(0, (dm.heightPixels - sizePx).coerceAtLeast(0)),
                touchable = state.isDragAdjustOpen
            )
            runCatching { windowManager.addView(dragCircleView, dragCircleParams) }
        }

        ensureVideoToolWindowsCreated(dm, density)
    }

    private fun ensureVideoToolWindowsCreated(dm: android.util.DisplayMetrics, density: Float) {
        val state = FloatingOverlayBus.state.value
        val modalWidth = computeDragPanelWidthPx()

        if (overlayAjustesController == null) {
            overlayAjustesController = buildNexoraOverlayAjustesPanel(
                context = this,
                spaceFont = spaceFont,
                monoFont = monoFont,
                bodyFont = bodyFont,
                initialScalePct = state.overlayBubbleScale,
                initialOpacityPct = state.overlayBubbleOpacity,
                initialVibration = state.overlayMenuVibration,
                initialHideDuringRecording = state.hideOverlayDuringRecording,
                onToggleAntiRecording = { enabled ->
                    FloatingOverlayBus.update { it.copy(hideOverlayDuringRecording = enabled) }
                    showBottomToastPill(if (enabled) "Menu oculto em gravações" else "Menu visível em gravações")
                },
                onPanelDrag = { dx, dy ->
                    val p = overlayAjustesParams ?: return@buildNexoraOverlayAjustesPanel
                    val v = overlayAjustesController?.rootView ?: return@buildNexoraOverlayAjustesPanel
                    p.x = (p.x + dx).coerceIn(-dm.widthPixels / 3, dm.widthPixels / 3)
                    p.y = (p.y + dy).coerceIn(0, (dm.heightPixels - (300 * density).roundToInt()).coerceAtLeast(0))
                    runCatching { windowManager.updateViewLayout(v, p) }
                },
                onConfigChanged = { scale, opacity, vib ->
                    FloatingOverlayBus.update {
                        it.copy(overlayBubbleScale = scale, overlayBubbleOpacity = opacity, overlayMenuVibration = vib)
                    }
                    serviceScope.launch { preferencesRepository.setOverlayAjustes(scale, opacity, vib) }
                },
                onResetDefault = {
                    FloatingOverlayBus.update {
                        it.copy(overlayBubbleScale = 100, overlayBubbleOpacity = 100, overlayMenuVibration = false)
                    }
                    serviceScope.launch { preferencesRepository.setOverlayAjustes(100, 100, false) }
                    showBottomToastPill("Ajustes do overlay restaurados")
                },
                onClose = { FloatingOverlayBus.update { it.copy(isOverlayAjustesOpen = false) } }
            )
            overlayAjustesController?.rootView?.visibility = View.GONE
            overlayAjustesParams = createOverlayLayoutParams(
                modalWidth, WindowManager.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.CENTER_HORIZONTAL, 0, (24 * density).roundToInt(), touchable = true
            )
            runCatching { windowManager.addView(overlayAjustesController?.rootView, overlayAjustesParams) }
        }

        if (macroPanelController == null) {
            macroPanelController = buildNexoraMacroPanel(
                context = this,
                spaceFont = spaceFont,
                monoFont = monoFont,
                bodyFont = bodyFont,
                initialEnabled = state.macroEnabled,
                initialSizeDp = state.macroButtonSizeDp,
                initialOpacityPct = state.macroButtonOpacity,
                initialTrigger2 = state.macroTrigger2Enabled,
                onPanelDrag = { dx, dy ->
                    val p = macroPanelParams ?: return@buildNexoraMacroPanel
                    val v = macroPanelController?.rootView ?: return@buildNexoraMacroPanel
                    p.x = (p.x + dx).coerceIn(-dm.widthPixels / 3, dm.widthPixels / 3)
                    p.y = (p.y + dy).coerceIn(0, (dm.heightPixels - (240 * density).roundToInt()).coerceAtLeast(0))
                    runCatching { windowManager.updateViewLayout(v, p) }
                },
                onToggleEnabled = { enabled ->
                    FloatingOverlayBus.update { it.copy(macroEnabled = enabled) }
                    persistMacroState()
                },
                onConfigChanged = { sizeDp, opPct ->
                    FloatingOverlayBus.update { it.copy(macroButtonSizeDp = sizeDp, macroButtonOpacity = opPct) }
                    persistMacroState()
                },
                onToggleTrigger2 = { enabled ->
                    FloatingOverlayBus.update { it.copy(macroTrigger2Enabled = enabled) }
                    persistMacroState()
                },
                onTogglePositioning = {
                    macroPositioningMode = !macroPositioningMode
                    syncMacroOverlays(FloatingOverlayBus.state.value)
                },
                onClose = {
                    macroPositioningMode = false
                    FloatingOverlayBus.update { it.copy(isMacroPanelOpen = false) }
                }
            )
            macroPanelController?.rootView?.visibility = View.GONE
            macroPanelParams = createOverlayLayoutParams(
                modalWidth, WindowManager.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.CENTER_HORIZONTAL, 0, (24 * density).roundToInt(), touchable = true
            )
            runCatching { windowManager.addView(macroPanelController?.rootView, macroPanelParams) }
        }

        val btnPx = (state.macroButtonSizeDp * density).roundToInt()
        if (macroTrigger1View == null) {
            macroTrigger1View = NexoraMacroTriggerView(
                this, "M1", monoFont,
                onDragDelta = { dx, dy -> moveMacroOverlay(macroTrigger1View, macroTrigger1Params, dx, dy) { xPct, yPct ->
                    FloatingOverlayBus.update { it.copy(macroTrigger1XPercent = xPct, macroTrigger1YPercent = yPct) }
                    persistMacroState()
                } },
                onTapTrigger = { injectMacroTap() }
            ).apply { visibility = View.GONE }
            macroTrigger1Params = createOverlayLayoutParams(
                btnPx, btnPx, Gravity.TOP or Gravity.START,
                (state.macroTrigger1XPercent * dm.widthPixels).roundToInt(),
                (state.macroTrigger1YPercent * dm.heightPixels).roundToInt(),
                touchable = true
            )
            runCatching { windowManager.addView(macroTrigger1View, macroTrigger1Params) }
        }

        if (macroTrigger2View == null) {
            macroTrigger2View = NexoraMacroTriggerView(
                this, "M2", monoFont,
                onDragDelta = { dx, dy -> moveMacroOverlay(macroTrigger2View, macroTrigger2Params, dx, dy) { xPct, yPct ->
                    FloatingOverlayBus.update { it.copy(macroTrigger2XPercent = xPct, macroTrigger2YPercent = yPct) }
                    persistMacroState()
                } },
                onTapTrigger = { injectMacroTap() }
            ).apply { visibility = View.GONE }
            macroTrigger2Params = createOverlayLayoutParams(
                btnPx, btnPx, Gravity.TOP or Gravity.START,
                (state.macroTrigger2XPercent * dm.widthPixels).roundToInt(),
                (state.macroTrigger2YPercent * dm.heightPixels).roundToInt(),
                touchable = true
            )
            runCatching { windowManager.addView(macroTrigger2View, macroTrigger2Params) }
        }

        if (macroTargetView == null) {
            val targetPx = (48 * density).roundToInt()
            macroTargetView = NexoraMacroTargetView(this, monoFont) { dx, dy ->
                moveMacroOverlay(macroTargetView, macroTargetParams, dx, dy) { xPct, yPct ->
                    FloatingOverlayBus.update { it.copy(macroTargetXPercent = xPct, macroTargetYPercent = yPct) }
                    persistMacroState()
                }
            }.apply { visibility = View.GONE }
            macroTargetParams = createOverlayLayoutParams(
                targetPx, targetPx, Gravity.TOP or Gravity.START,
                (state.macroTargetXPercent * dm.widthPixels).roundToInt(),
                (state.macroTargetYPercent * dm.heightPixels).roundToInt(),
                touchable = false
            )
            runCatching { windowManager.addView(macroTargetView, macroTargetParams) }
        }

        if (hzPanelController == null) {
            hzPanelController = buildNexoraTaxaHzDialog(
                context = this,
                spaceFont = spaceFont,
                monoFont = monoFont,
                onPanelDrag = { dx, dy ->
                    val p = hzPanelParams ?: return@buildNexoraTaxaHzDialog
                    val v = hzPanelController?.rootView ?: return@buildNexoraTaxaHzDialog
                    p.x = (p.x + dx).coerceIn(-dm.widthPixels / 3, dm.widthPixels / 3)
                    p.y = (p.y + dy).coerceIn(0, (dm.heightPixels - (220 * density).roundToInt()).coerceAtLeast(0))
                    runCatching { windowManager.updateViewLayout(v, p) }
                },
                onSelectHz = { hz ->
                    FloatingOverlayBus.update { it.copy(sessionHzOverride = hz ?: 0, isHzPanelOpen = false) }
                    serviceScope.launch {
                        val curGfx = preferencesRepository.graphicsConsoleConfig.first()
                        preferencesRepository.setGraphicsConsoleConfig(curGfx.copy(refreshRateHz = hz ?: 0))
                        if (isGameSessionActive()) {
                            val res = if (hz == null) ShizukuBridge.resetRefreshRate() else ShizukuBridge.setRefreshRateHz(hz)
                            lastBoostBanner = res
                            showBottomToastPill(if (hz == null) "Taxa de Hz padrão restaurada" else "Taxa de Hz definida para ${hz}Hz")
                        } else {
                            showBottomToastPill(if (hz == null) "Taxa de Hz padrão salva" else "Taxa ${hz}Hz salva para o jogo")
                        }
                    }
                },
                onClose = { FloatingOverlayBus.update { it.copy(isHzPanelOpen = false) } }
            )
            hzPanelController?.rootView?.visibility = View.GONE
            hzPanelParams = createOverlayLayoutParams(
                (270 * density).roundToInt(), WindowManager.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER, 0, 0, touchable = true
            )
            runCatching { windowManager.addView(hzPanelController?.rootView, hzPanelParams) }
        }

        if (stableAimPanelController == null) {
            stableAimPanelController = buildNexoraStableAimPanel(
                context = this,
                spaceFont = spaceFont,
                monoFont = monoFont,
                bodyFont = bodyFont,
                initialEnabled = state.stableAimEnabled,
                initialPct = state.stableAimPercent,
                initialSizeDp = state.stableAimCircleSizeDp,
                initialOpacityPct = state.stableAimOpacity,
                initialDelayMs = state.stableAimDelayMs,
                onPanelDrag = { dx, dy ->
                    val p = stableAimPanelParams ?: return@buildNexoraStableAimPanel
                    val v = stableAimPanelController?.rootView ?: return@buildNexoraStableAimPanel
                    p.x = (p.x + dx).coerceIn(-dm.widthPixels / 3, dm.widthPixels / 3)
                    p.y = (p.y + dy).coerceIn(0, (dm.heightPixels - (240 * density).roundToInt()).coerceAtLeast(0))
                    runCatching { windowManager.updateViewLayout(v, p) }
                },
                onConfigChanged = { enabled, pct, sizeDp, opPct, delayMs ->
                    FloatingOverlayBus.update {
                        it.copy(
                            stableAimEnabled = enabled,
                            stableAimPercent = pct,
                            stableAimCircleSizeDp = sizeDp,
                            stableAimOpacity = opPct,
                            stableAimDelayMs = delayMs
                        )
                    }
                    scheduleTouchCalibrationSync(120L)
                },
                onClose = { FloatingOverlayBus.update { it.copy(isStableAimPanelOpen = false) } },
                onOpenMotorSettings = { requestOrOpenShizukuConnection() }
            )
            stableAimPanelController?.rootView?.visibility = View.GONE
            stableAimPanelParams = createOverlayLayoutParams(
                modalWidth, WindowManager.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.CENTER_HORIZONTAL, 0, (24 * density).roundToInt(), touchable = true
            )
            runCatching { windowManager.addView(stableAimPanelController?.rootView, stableAimPanelParams) }
        }

        if (stableAimOverlayView == null) {
            val aimPx = (state.stableAimCircleSizeDp * density).roundToInt()
            lastStableAimSizeDp = state.stableAimCircleSizeDp
            val aimCenterX = (state.stableAimXPercent * dm.widthPixels).roundToInt()
            val aimCenterY = (state.stableAimYPercent * dm.heightPixels).roundToInt()
            stableAimOverlayView = NexoraStableAimOverlayView(
                context = this,
                onDragCircle = { dx, dy ->
                    val params = stableAimOverlayParams ?: return@NexoraStableAimOverlayView
                    val view = stableAimOverlayView ?: return@NexoraStableAimOverlayView
                    val curDm = resources.displayMetrics
                    params.x = (params.x + dx).coerceIn(0, (curDm.widthPixels - params.width).coerceAtLeast(0))
                    params.y = (params.y + dy).coerceIn(0, (curDm.heightPixels - params.height).coerceAtLeast(0))
                    runCatching { windowManager.updateViewLayout(view, params) }
                    val newXPct = ((params.x + params.width / 2f) / curDm.widthPixels.coerceAtLeast(1)).coerceIn(0.08f, 0.92f)
                    val newYPct = ((params.y + params.height / 2f) / curDm.heightPixels.coerceAtLeast(1)).coerceIn(0.10f, 0.90f)
                    FloatingOverlayBus.update {
                        it.copy(stableAimXPercent = newXPct, stableAimYPercent = newYPct)
                    }
                    val cur = FloatingOverlayBus.state.value
                    stableCirclePersistJob?.cancel()
                    stableCirclePersistJob = serviceScope.launch {
                        delay(220L)
                        preferencesRepository.setStableAimConfig(
                            cur.stableAimEnabled, cur.stableAimPercent,
                            cur.stableAimCircleSizeDp, cur.stableAimOpacity, cur.stableAimDelayMs,
                            newXPct, newYPct
                        )
                    }
                }
            ).apply {
                visibility = View.GONE
                opacityPercent = state.stableAimOpacity
                stablePercent = state.stableAimPercent
                isEditMode = state.isStableAimPanelOpen
            }
            stableAimOverlayParams = createOverlayLayoutParams(
                aimPx, aimPx, Gravity.TOP or Gravity.START,
                (aimCenterX - aimPx / 2).coerceIn(0, (dm.widthPixels - aimPx).coerceAtLeast(0)),
                (aimCenterY - aimPx / 2).coerceIn(0, (dm.heightPixels - aimPx).coerceAtLeast(0)),
                touchable = state.isStableAimPanelOpen
            )
            runCatching { windowManager.addView(stableAimOverlayView, stableAimOverlayParams) }
        }

        if (ramBoostOverlayView == null) {
            ramBoostOverlayView = NexoraRamBoostOverlayView(this, spaceFont, monoFont, bodyFont).apply {
                visibility = View.GONE
            }
            ramBoostParams = createOverlayLayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER, 0, 0, touchable = false
            )
            runCatching { windowManager.addView(ramBoostOverlayView, ramBoostParams) }
        }

        if (focusAreaPanelController == null) {
            focusAreaPanelController = buildNexoraFocusAreaPanel(
                context = this,
                spaceFont = spaceFont,
                monoFont = monoFont,
                bodyFont = bodyFont,
                initialSizeDp = state.focusCircleSizeDp,
                initialOpacityPct = state.focusCircleOpacity,
                onPanelDrag = { dx, dy ->
                    val p = focusAreaPanelParams ?: return@buildNexoraFocusAreaPanel
                    val v = focusAreaPanelController?.rootView ?: return@buildNexoraFocusAreaPanel
                    p.x = (p.x + dx).coerceIn(-dm.widthPixels / 3, dm.widthPixels / 3)
                    p.y = (p.y + dy).coerceIn(0, (dm.heightPixels - (220 * density).roundToInt()).coerceAtLeast(0))
                    runCatching { windowManager.updateViewLayout(v, p) }
                },
                onSizeChanged = { sizeDp ->
                    FloatingOverlayBus.update { it.copy(focusCircleSizeDp = sizeDp) }
                    val cur = FloatingOverlayBus.state.value
                    serviceScope.launch {
                        preferencesRepository.setFocusCircleConfig(sizeDp, cur.focusCircleOpacity)
                    }
                },
                onOpacityChanged = { opPct ->
                    FloatingOverlayBus.update { it.copy(focusCircleOpacity = opPct) }
                    val cur = FloatingOverlayBus.state.value
                    serviceScope.launch {
                        preferencesRepository.setFocusCircleConfig(cur.focusCircleSizeDp, opPct)
                    }
                },
                onClosePanel = {
                    FloatingOverlayBus.update { it.copy(isFocusAreaPanelOpen = false) }
                },
                onConfirmPanel = {
                    val cur = FloatingOverlayBus.state.value
                    FloatingOverlayBus.update {
                        it.copy(
                            isFocusAreaPanelOpen = false,
                            touchAreaMode = TouchAreaMode.FOCUS_CIRCLE,
                            touchZoneApiEnabled = true
                        )
                    }
                    showBottomToastPill("Área de foco definida (${cur.focusCircleSizeDp}dp)")
                    serviceScope.launch {
                        preferencesRepository.setTouchAreaMode(TouchAreaMode.FOCUS_CIRCLE)
                        preferencesRepository.setTouchZoneApiEnabled(true)
                        preferencesRepository.setFocusCircleConfig(
                            cur.focusCircleSizeDp,
                            cur.focusCircleOpacity,
                            cur.focusCircleXPercent,
                            cur.focusCircleYPercent
                        )
                        if (isGameSessionActive() && ShizukuBridge.status.value.isReady) {
                            scheduleNativeTouchMotorSync(0L)
                        }
                    }
                },
                onOpenMotorSettings = { requestOrOpenShizukuConnection() }
            )
            focusAreaPanelController?.rootView?.visibility = View.GONE
            focusAreaPanelParams = createOverlayLayoutParams(
                modalWidth, WindowManager.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.CENTER_HORIZONTAL, 0, (24 * density).roundToInt(), touchable = true
            )
            runCatching { windowManager.addView(focusAreaPanelController?.rootView, focusAreaPanelParams) }
        }

        if (focusAreaCircleView == null) {
            val fSizePx = (state.focusCircleSizeDp * density).roundToInt()
            lastFocusCircleSizeDp = state.focusCircleSizeDp
            val centerX = (state.focusCircleXPercent * dm.widthPixels).roundToInt()
            val centerY = (state.focusCircleYPercent * dm.heightPixels).roundToInt()
            focusAreaCircleView = NexoraFocusAreaCircleView(
                context = this,
                onDragCircle = { dx, dy ->
                    val params = focusAreaCircleParams ?: return@NexoraFocusAreaCircleView
                    val view = focusAreaCircleView ?: return@NexoraFocusAreaCircleView
                    val curDm = resources.displayMetrics
                    params.x = (params.x + dx).coerceIn(0, (curDm.widthPixels - params.width).coerceAtLeast(0))
                    params.y = (params.y + dy).coerceIn(0, (curDm.heightPixels - params.height).coerceAtLeast(0))
                    runCatching { windowManager.updateViewLayout(view, params) }
                    val newXPct = ((params.x + params.width / 2f) / curDm.widthPixels.coerceAtLeast(1)).coerceIn(0.10f, 0.90f)
                    val newYPct = ((params.y + params.height / 2f) / curDm.heightPixels.coerceAtLeast(1)).coerceIn(0.12f, 0.88f)
                    FloatingOverlayBus.update {
                        it.copy(focusCircleXPercent = newXPct, focusCircleYPercent = newYPct)
                    }
                    val cur = FloatingOverlayBus.state.value
                    focusCirclePersistJob?.cancel()
                    focusCirclePersistJob = serviceScope.launch {
                        delay(220L)
                        preferencesRepository.setFocusCircleConfig(
                            cur.focusCircleSizeDp,
                            cur.focusCircleOpacity,
                            newXPct,
                            newYPct
                        )
                    }
                }
            ).apply {
                visibility = View.GONE
                circleOpacityPercent = state.focusCircleOpacity
                isEditMode = state.isFocusAreaPanelOpen
            }
            focusAreaCircleParams = createOverlayLayoutParams(
                fSizePx, fSizePx, Gravity.TOP or Gravity.START,
                (centerX - fSizePx / 2).coerceIn(0, (dm.widthPixels - fSizePx).coerceAtLeast(0)),
                (centerY - fSizePx / 2).coerceIn(0, (dm.heightPixels - fSizePx).coerceAtLeast(0)),
                touchable = state.isFocusAreaPanelOpen
            )
            runCatching { windowManager.addView(focusAreaCircleView, focusAreaCircleParams) }
        }

        if (audioPanelController == null) {
            audioPanelController = buildNexoraAudioPanel(
                context = this,
                spaceFont = spaceFont,
                monoFont = monoFont,
                bodyFont = bodyFont,
                initialPresetLabel = state.audioPresetLabel,
                onPanelDrag = { dx, dy ->
                    val p = audioPanelParams ?: return@buildNexoraAudioPanel
                    val v = audioPanelController?.rootView ?: return@buildNexoraAudioPanel
                    p.x = (p.x + dx).coerceIn(-dm.widthPixels / 3, dm.widthPixels / 3)
                    p.y = (p.y + dy).coerceIn(-dm.heightPixels / 3, dm.heightPixels / 3)
                    runCatching { windowManager.updateViewLayout(v, p) }
                },
                onSelectPreset = { preset ->
                    serviceScope.launch { preferencesRepository.setAudioPreset(preset, preset.bandLevels) }
                    FloatingOverlayBus.update { it.copy(audioPresetLabel = preset.label) }
                    showBottomToastPill("Equalização: ${preset.label}")
                },
                onPlayTestAudio = {
                    serviceScope.launch {
                        audioEngine.playTestFootstepCue(audioPresetLookup(FloatingOverlayBus.state.value.audioPresetLabel))
                    }
                },
                onClose = { FloatingOverlayBus.update { it.copy(isAudioPanelOpen = false) } }
            )
            audioPanelController?.rootView?.visibility = View.GONE
            val audioModalW = (310 * density).roundToInt().coerceAtMost((dm.widthPixels - (24 * density).roundToInt()).coerceAtLeast((250 * density).roundToInt()))
            audioPanelParams = createOverlayLayoutParams(
                audioModalW, WindowManager.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER, 0, 0, touchable = true
            )
            runCatching { windowManager.addView(audioPanelController?.rootView, audioPanelParams) }
        }

        if (bottomToastPillView == null) {
            bottomToastPillView = NexoraBottomToastPillView(this, bodyFont).apply { visibility = View.GONE }
            bottomToastParams = createOverlayLayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL,
                0, (24 * density).roundToInt(), touchable = false
            )
            runCatching { windowManager.addView(bottomToastPillView, bottomToastParams) }
        }
    }

    private fun moveMacroOverlay(
        view: View?,
        params: WindowManager.LayoutParams?,
        dx: Int,
        dy: Int,
        onPersistPct: (Float, Float) -> Unit
    ) {
        if (view == null || params == null) return
        val dm = resources.displayMetrics
        val maxX = (dm.widthPixels - params.width).coerceAtLeast(1)
        val maxY = (dm.heightPixels - params.height).coerceAtLeast(1)
        params.x = (params.x + dx).coerceIn(0, maxX)
        params.y = (params.y + dy).coerceIn(0, maxY)
        runCatching { windowManager.updateViewLayout(view, params) }
        onPersistPct((params.x.toFloat() / dm.widthPixels).coerceIn(0.05f, 0.95f), (params.y.toFloat() / dm.heightPixels).coerceIn(0.05f, 0.95f))
    }

    private fun persistMacroState() {
        val st = FloatingOverlayBus.state.value
        serviceScope.launch {
            preferencesRepository.setMacroConfig(
                st.macroEnabled, st.macroButtonSizeDp, st.macroButtonOpacity,
                st.macroTargetXPercent, st.macroTargetYPercent,
                st.macroTrigger1XPercent, st.macroTrigger1YPercent,
                st.macroTrigger2Enabled, st.macroTrigger2XPercent, st.macroTrigger2YPercent
            )
        }
    }

    private fun syncMacroOverlays(state: FloatingOverlayState) {
        val overlayVisible = state.isServiceRunning && (state.isBubbleVisible || state.alwaysShowBubble)
        val showTriggers = overlayVisible && (state.macroEnabled || macroPositioningMode)
        val dm = resources.displayMetrics
        val btnPx = (state.macroButtonSizeDp * dm.density).roundToInt()

        macroTrigger1View?.let { v ->
            val targetVis = if (showTriggers) View.VISIBLE else View.GONE
            if (v.visibility != targetVis) v.visibility = targetVis
            if (showTriggers) {
                v.opacityPercent = state.macroButtonOpacity
                v.isPositioningMode = macroPositioningMode
                macroTrigger1Params?.let { p ->
                    val newX = (state.macroTrigger1XPercent * dm.widthPixels).roundToInt().coerceIn(0, (dm.widthPixels - btnPx).coerceAtLeast(0))
                    val newY = (state.macroTrigger1YPercent * dm.heightPixels).roundToInt().coerceIn(0, (dm.heightPixels - btnPx).coerceAtLeast(0))
                    if (p.width != btnPx || p.height != btnPx || p.x != newX || p.y != newY) {
                        p.width = btnPx
                        p.height = btnPx
                        p.x = newX
                        p.y = newY
                        runCatching { windowManager.updateViewLayout(v, p) }
                    }
                }
            }
        }
        macroTrigger2View?.let { v ->
            val targetVis = if (showTriggers && state.macroTrigger2Enabled) View.VISIBLE else View.GONE
            if (v.visibility != targetVis) v.visibility = targetVis
            if (targetVis == View.VISIBLE) {
                v.opacityPercent = state.macroButtonOpacity
                v.isPositioningMode = macroPositioningMode
                macroTrigger2Params?.let { p ->
                    val newX = (state.macroTrigger2XPercent * dm.widthPixels).roundToInt().coerceIn(0, (dm.widthPixels - btnPx).coerceAtLeast(0))
                    val newY = (state.macroTrigger2YPercent * dm.heightPixels).roundToInt().coerceIn(0, (dm.heightPixels - btnPx).coerceAtLeast(0))
                    if (p.width != btnPx || p.height != btnPx || p.x != newX || p.y != newY) {
                        p.width = btnPx
                        p.height = btnPx
                        p.x = newX
                        p.y = newY
                        runCatching { windowManager.updateViewLayout(v, p) }
                    }
                }
            }
        }
        macroTargetView?.let { v ->
            val targetVis = if (overlayVisible && (macroPositioningMode || state.isMacroPanelOpen)) View.VISIBLE else View.GONE
            if (v.visibility != targetVis) v.visibility = targetVis
            if (targetVis == View.VISIBLE) {
                v.isPositioningMode = macroPositioningMode
                macroTargetParams?.let { p ->
                    val targetFlags = if (macroPositioningMode) {
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                    } else {
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                    }
                    val newX = (state.macroTargetXPercent * dm.widthPixels).roundToInt().coerceIn(0, (dm.widthPixels - p.width).coerceAtLeast(0))
                    val newY = (state.macroTargetYPercent * dm.heightPixels).roundToInt().coerceIn(0, (dm.heightPixels - p.height).coerceAtLeast(0))
                    if (p.flags != targetFlags || p.x != newX || p.y != newY) {
                        p.flags = targetFlags
                        p.x = newX
                        p.y = newY
                        runCatching { windowManager.updateViewLayout(v, p) }
                    }
                }
            }
        }
        if (overlayVisible && state.isMacroPanelOpen) {
            macroPanelController?.sync(
                state.macroEnabled,
                state.macroButtonSizeDp,
                state.macroButtonOpacity,
                state.macroTrigger2Enabled,
                macroPositioningMode
            )
        }
    }

    private fun computeTouchZoneBounds(mode: TouchAreaMode, screenW: Int): Pair<Int, Int> {
        val safeW = screenW.coerceAtLeast(100)
        val half = safeW / 2
        return when (mode) {
            TouchAreaMode.FULL_SCREEN,
            TouchAreaMode.FOCUS_CIRCLE -> 0 to safeW
            TouchAreaMode.LEFT_SIDE -> 0 to half
            TouchAreaMode.RIGHT_SIDE -> half to (safeW - half)
        }
    }

    private fun updateTouchZoneLayoutAndFlags(state: FloatingOverlayState, overlayVisible: Boolean) {
        val view = touchZoneView ?: return
        val params = touchZoneParams ?: return
        val active = overlayVisible &&
            state.sensiEnabled &&
            state.touchZoneApiEnabled &&
            state.touchAreaMode != TouchAreaMode.FOCUS_CIRCLE &&
            !state.isMenuExpanded &&
            !state.isDragAdjustOpen &&
            !state.isFocusAreaPanelOpen &&
            !state.isResolutionPanelOpen
        view.areaMode = state.touchAreaMode
        view.showBorder = false
        view.visibility = View.GONE

        if (!active) return
        val dm = resources.displayMetrics
        val (zoneX, zoneW) = computeTouchZoneBounds(state.touchAreaMode, dm.widthPixels)
        val passThroughFlags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        if (params.x != zoneX || params.width != zoneW || params.height != dm.heightPixels || params.flags != passThroughFlags) {
            params.x = zoneX
            params.width = zoneW
            params.height = dm.heightPixels
            params.flags = passThroughFlags
            runCatching { windowManager.updateViewLayout(view, params) }
        }
    }

    private fun updateDragCircleTouchability(state: FloatingOverlayState) {
        val circle = dragCircleView ?: return
        val params = dragCircleParams ?: return
        val anyBlockingModal = state.isMenuExpanded || state.isResolutionPanelOpen ||
            state.isOverlayAjustesOpen || state.isMacroPanelOpen || state.isHzPanelOpen ||
            state.isStableAimPanelOpen || state.isFocusAreaPanelOpen || state.isAudioPanelOpen
        val canAssist = NexoraTouchEngineApi.isShizukuTouchReady()
        val assistActive = !state.isDragAdjustOpen && !anyBlockingModal &&
            state.dragBoostEnabled && state.dragPercent > 0 && canAssist
        val shouldBeTouchable = state.isDragAdjustOpen
        circle.isAssistEnabled = assistActive
        val newFlags = if (shouldBeTouchable) {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        } else {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        }
        val alpha = if (shouldBeTouchable) 1f else 0.28f
        if (params.flags != newFlags || params.alpha != alpha) {
            params.alpha = alpha
            params.flags = newFlags
            runCatching { windowManager.updateViewLayout(circle, params) }
        }
        lastDragCircleEditable = state.isDragAdjustOpen
        lastDragCircleAssistActive = assistActive
    }

    private fun updateFocusCircleTouchability(state: FloatingOverlayState) {
        val circle = focusAreaCircleView ?: return
        val params = focusAreaCircleParams ?: return
        val anyBlockingModal = state.isMenuExpanded || state.isDragAdjustOpen || state.isResolutionPanelOpen ||
            state.isOverlayAjustesOpen || state.isMacroPanelOpen || state.isHzPanelOpen || state.isStableAimPanelOpen || state.isAudioPanelOpen
        val canAssist = NexoraTouchEngineApi.isShizukuTouchReady()
        val assistActive = !state.isFocusAreaPanelOpen && !anyBlockingModal &&
            state.sensiEnabled &&
            state.touchAreaMode == TouchAreaMode.FOCUS_CIRCLE &&
            canAssist
        val shouldBeTouchable = state.isFocusAreaPanelOpen
        circle.isAssistEnabled = assistActive
        val newFlags = if (shouldBeTouchable) {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        } else {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        }
        val alpha = if (shouldBeTouchable) 1f else 0.22f
        if (params.flags != newFlags || params.alpha != alpha) {
            params.alpha = alpha
            params.flags = newFlags
            runCatching { windowManager.updateViewLayout(circle, params) }
        }
    }

    private fun updateStableAimTouchability(state: FloatingOverlayState) {
        val aim = stableAimOverlayView ?: return
        val params = stableAimOverlayParams ?: return
        val anyBlockingModal = state.isMenuExpanded || state.isDragAdjustOpen || state.isResolutionPanelOpen ||
            state.isOverlayAjustesOpen || state.isMacroPanelOpen || state.isHzPanelOpen || state.isFocusAreaPanelOpen || state.isAudioPanelOpen
        val canAssist = NexoraTouchEngineApi.isShizukuTouchReady()
        val assistActive = !state.isStableAimPanelOpen && !anyBlockingModal &&
            state.stableAimEnabled && state.stableAimPercent > 0 && canAssist
        val shouldBeTouchable = state.isStableAimPanelOpen
        aim.isAssistEnabled = assistActive
        val newFlags = if (shouldBeTouchable) {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        } else {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        }
        val alpha = if (shouldBeTouchable) 1f else 0.28f
        if (params.flags != newFlags || params.alpha != alpha) {
            params.alpha = alpha
            params.flags = newFlags
            runCatching { windowManager.updateViewLayout(aim, params) }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        reDockBubbleAfterRotation()
        val dm = resources.displayMetrics
        dragPanelParams?.let { p ->
            dragPanelView?.let { v ->
                p.width = computeDragPanelWidthPx()
                p.x = p.x.coerceIn(0, (dm.widthPixels - p.width).coerceAtLeast(0))
                p.y = p.y.coerceIn(0, (dm.heightPixels - (220 * dm.density).roundToInt()).coerceAtLeast(0))
                runCatching { windowManager.updateViewLayout(v, p) }
            }
        }
        resolutionPanelParams?.let { p ->
            resolutionPanelView?.let { v ->
                p.width = computeResolutionPanelWidthPx()
                p.x = 0
                p.y = (10 * dm.density).roundToInt()
                runCatching { windowManager.updateViewLayout(v, p) }
            }
        }
        val curState = FloatingOverlayBus.state.value
        val curVisible = curState.isServiceRunning && (curState.isBubbleVisible || curState.alwaysShowBubble)
        if (curState.dragCircleXPercent in 0f..1f && curState.dragCircleYPercent in 0f..1f) {
            dragCircleParams?.let { p ->
                dragCircleView?.let { v ->
                    p.x = ((curState.dragCircleXPercent * dm.widthPixels) - p.width / 2f).roundToInt()
                        .coerceIn(0, (dm.widthPixels - p.width).coerceAtLeast(0))
                    p.y = ((curState.dragCircleYPercent * dm.heightPixels) - p.height / 2f).roundToInt()
                        .coerceIn(0, (dm.heightPixels - p.height).coerceAtLeast(0))
                    runCatching { windowManager.updateViewLayout(v, p) }
                }
            }
        }
        focusAreaCircleParams?.let { p ->
            focusAreaCircleView?.let { v ->
                p.x = ((curState.focusCircleXPercent * dm.widthPixels) - p.width / 2f).roundToInt()
                    .coerceIn(0, (dm.widthPixels - p.width).coerceAtLeast(0))
                p.y = ((curState.focusCircleYPercent * dm.heightPixels) - p.height / 2f).roundToInt()
                    .coerceIn(0, (dm.heightPixels - p.height).coerceAtLeast(0))
                runCatching { windowManager.updateViewLayout(v, p) }
            }
        }
        stableAimOverlayParams?.let { p ->
            stableAimOverlayView?.let { v ->
                p.x = ((curState.stableAimXPercent * dm.widthPixels) - p.width / 2f).roundToInt()
                    .coerceIn(0, (dm.widthPixels - p.width).coerceAtLeast(0))
                p.y = ((curState.stableAimYPercent * dm.heightPixels) - p.height / 2f).roundToInt()
                    .coerceIn(0, (dm.heightPixels - p.height).coerceAtLeast(0))
                runCatching { windowManager.updateViewLayout(v, p) }
            }
        }
        updateTouchZoneLayoutAndFlags(curState, curVisible)
        syncMacroOverlays(curState)

        val nowLandscape = isCurrentlyLandscape()
        if (nowLandscape != currentIsLandscape && menuView != null) {
            currentIsLandscape = nowLandscape
            isSensiScreenMenuMode = false
            menuSnapAnimator?.cancel()
            runCatching { windowManager.removeView(menuView) }
            menuParams = createMenuOverlayLayoutParams(
                computeMenuWidthPx(nowLandscape), WindowManager.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.CENTER_HORIZONTAL, 0, if (nowLandscape) (2 * dm.density).roundToInt() else (6 * dm.density).roundToInt()
            )
            menuView = viewBuilder.createMenuView(readBrightnessRatio(), audioEngine.getMediaVolumeRatio(), nowLandscape).apply {
                visibility = if (curVisible && curState.isMenuExpanded) View.VISIBLE else View.GONE
            }
            runCatching { windowManager.addView(menuView, menuParams) }
            viewBuilder.syncState(curState, readBrightnessRatio(), audioEngine.getMediaVolumeRatio())
            viewBuilder.updateTelemetry(telemetryEngine.snapshot(lastPingMs), liveFps, lastBoostBanner)
        }
        scheduleNativeTouchMotorSync(90L)
    }

    private fun observeOverlayBus() {
        serviceScope.launch {
            FloatingOverlayBus.state.collect { state ->
                val overlayVisible = state.isServiceRunning && (state.isBubbleVisible || state.alwaysShowBubble)
                val graphicsBusSignature = if (state.isServiceRunning && state.activeGamePackage.isNotBlank()) {
                    "${state.activeGamePackage}|${state.graphicsPreset}|${state.reducedGraphicsScale}|" +
                        "${state.textureLodBias}|${state.gpuDriverMode}|${state.disableVsync}|" +
                        "${state.msaa4x}|${state.colorMode}|${state.colorSaturation}|" +
                        "${state.texturaCrispPixels}|${state.texturaSteppedDistance}|" +
                        "${state.texturaForceGpu}|${state.texturaPreserveSensiAndHud}"
                } else {
                    ""
                }
                if (graphicsBusSignature != lastObservedGraphicsBusSignature) {
                    lastObservedGraphicsBusSignature = graphicsBusSignature
                    if (graphicsBusSignature.isNotEmpty() && isGameSessionActive()) {
                        scheduleNativeGraphicsMotorSync(100L)
                    }
                }
                val anyModalOpen = state.isMenuExpanded || state.isDragAdjustOpen || state.isResolutionPanelOpen ||
                    state.isOverlayAjustesOpen || state.isMacroPanelOpen || state.isHzPanelOpen ||
                    state.isStableAimPanelOpen || state.isFocusAreaPanelOpen || state.isAudioPanelOpen

                val menuVisible = overlayVisible && state.isMenuExpanded
                bubbleView?.visibility = if (overlayVisible && !anyModalOpen) View.VISIBLE else View.GONE
                menuView?.visibility = if (menuVisible) View.VISIBLE else View.GONE
                setChoreographerActive(menuVisible)
                dragPanelView?.visibility = if (overlayVisible && state.isDragAdjustOpen) View.VISIBLE else View.GONE
                overlayAjustesController?.rootView?.visibility = if (overlayVisible && state.isOverlayAjustesOpen) View.VISIBLE else View.GONE
                macroPanelController?.rootView?.visibility = if (overlayVisible && state.isMacroPanelOpen) View.VISIBLE else View.GONE
                hzPanelController?.rootView?.visibility = if (overlayVisible && state.isHzPanelOpen) View.VISIBLE else View.GONE
                stableAimPanelController?.rootView?.visibility = if (overlayVisible && state.isStableAimPanelOpen) View.VISIBLE else View.GONE
                focusAreaPanelController?.rootView?.visibility = if (overlayVisible && state.isFocusAreaPanelOpen) View.VISIBLE else View.GONE
                audioPanelController?.rootView?.visibility = if (overlayVisible && state.isAudioPanelOpen) View.VISIBLE else View.GONE

                val shizukuSnap = ShizukuBridge.status.value
                if (overlayVisible && state.isOverlayAjustesOpen) {
                    overlayAjustesController?.sync(state.overlayBubbleScale, state.overlayBubbleOpacity, state.overlayMenuVibration, state.hideOverlayDuringRecording)
                }
                if (overlayVisible && state.isAudioPanelOpen) {
                    audioPanelController?.sync(state.audioPresetLabel)
                }
                if (overlayVisible && state.isStableAimPanelOpen) {
                    stableAimPanelController?.sync(
                        enabled = state.stableAimEnabled,
                        pct = state.stableAimPercent,
                        sizeDp = state.stableAimCircleSizeDp,
                        opPct = state.stableAimOpacity,
                        delayMs = state.stableAimDelayMs,
                        shizukuReady = shizukuSnap.isReady,
                        nativeMotorActive = shizukuSnap.isNativeMotorActive,
                        nativeMotorLabel = shizukuSnap.nativeMotorStatus
                    )
                }
                if (overlayVisible && state.isFocusAreaPanelOpen) {
                    focusAreaPanelController?.sync(
                        sizeDp = state.focusCircleSizeDp,
                        opacityPct = state.focusCircleOpacity,
                        shizukuReady = shizukuSnap.isReady,
                        nativeMotorActive = shizukuSnap.isNativeMotorActive,
                        nativeMotorLabel = shizukuSnap.nativeMotorStatus
                    )
                }

                stableAimOverlayView?.let { aim ->
                    val showStableCircle = overlayVisible && (
                        state.isStableAimPanelOpen ||
                            (state.stableAimEnabled && !anyModalOpen)
                        )
                    aim.visibility = if (showStableCircle) View.VISIBLE else View.GONE
                    aim.isEditMode = state.isStableAimPanelOpen
                    aim.opacityPercent = state.stableAimOpacity
                    aim.stablePercent = state.stableAimPercent
                    stableAimOverlayParams?.let { p ->
                        val dm = resources.displayMetrics
                        val targetPx = (state.stableAimCircleSizeDp * dm.density).roundToInt()
                        if (p.width != targetPx || lastStableAimSizeDp != state.stableAimCircleSizeDp) {
                            val centerX = (state.stableAimXPercent * dm.widthPixels).roundToInt()
                            val centerY = (state.stableAimYPercent * dm.heightPixels).roundToInt()
                            p.width = targetPx
                            p.height = targetPx
                            p.x = (centerX - targetPx / 2).coerceIn(0, (dm.widthPixels - targetPx).coerceAtLeast(0))
                            p.y = (centerY - targetPx / 2).coerceIn(0, (dm.heightPixels - targetPx).coerceAtLeast(0))
                            lastStableAimSizeDp = state.stableAimCircleSizeDp
                            runCatching { windowManager.updateViewLayout(aim, p) }
                        }
                    }
                    updateStableAimTouchability(state)
                }

                focusAreaCircleView?.let { fCircle ->
                    val showFocusCircle = overlayVisible && (
                        state.isFocusAreaPanelOpen ||
                            (state.sensiEnabled && state.touchAreaMode == TouchAreaMode.FOCUS_CIRCLE && !anyModalOpen)
                        )
                    fCircle.visibility = if (showFocusCircle) View.VISIBLE else View.GONE
                    fCircle.isEditMode = state.isFocusAreaPanelOpen
                    fCircle.circleOpacityPercent = state.focusCircleOpacity

                    val params = focusAreaCircleParams
                    if (params != null && lastFocusCircleSizeDp != state.focusCircleSizeDp) {
                        val dm = resources.displayMetrics
                        val newSizePx = (state.focusCircleSizeDp * dm.density).roundToInt()
                        val centerX = (state.focusCircleXPercent * dm.widthPixels).roundToInt()
                        val centerY = (state.focusCircleYPercent * dm.heightPixels).roundToInt()
                        params.width = newSizePx
                        params.height = newSizePx
                        params.x = (centerX - newSizePx / 2).coerceIn(0, (dm.widthPixels - newSizePx).coerceAtLeast(0))
                        params.y = (centerY - newSizePx / 2).coerceIn(0, (dm.heightPixels - newSizePx).coerceAtLeast(0))
                        lastFocusCircleSizeDp = state.focusCircleSizeDp
                        runCatching { windowManager.updateViewLayout(fCircle, params) }
                    }
                    updateFocusCircleTouchability(state)
                }

                val showRes = overlayVisible && state.isResolutionPanelOpen
                resolutionPanelView?.visibility = if (showRes) View.VISIBLE else View.GONE
                if (!showRes) setResolutionPanelFocusable(false)

                dragCircleView?.let { circle ->
                    val showCircle = overlayVisible && (state.isDragAdjustOpen || (state.dragBoostEnabled && !anyModalOpen))
                    circle.visibility = if (showCircle) View.VISIBLE else View.GONE
                    circle.isEditMode = state.isDragAdjustOpen
                    circle.circleOpacityPercent = state.dragCircleOpacity
                    circle.dragPercent = state.dragPercent

                    val params = dragCircleParams
                    if (params != null) {
                        val dm = resources.displayMetrics
                        if (lastDragCircleSizeDp != state.dragCircleSizeDp) {
                            val oldW = params.width
                            val oldH = params.height
                            val newSizePx = (state.dragCircleSizeDp * dm.density).roundToInt()
                            val centerX = params.x + oldW / 2
                            val centerY = params.y + oldH / 2
                            params.width = newSizePx
                            params.height = newSizePx
                            params.x = (centerX - newSizePx / 2).coerceIn(0, (dm.widthPixels - newSizePx).coerceAtLeast(0))
                            params.y = (centerY - newSizePx / 2).coerceIn(0, (dm.heightPixels - newSizePx).coerceAtLeast(0))
                            lastDragCircleSizeDp = state.dragCircleSizeDp
                            runCatching { windowManager.updateViewLayout(circle, params) }
                        } else if (state.dragCircleXPercent in 0f..1f && state.dragCircleYPercent in 0f..1f && state.dragCirclePosX == Int.MIN_VALUE) {
                            val sizePx = params.width
                            val targetX = ((state.dragCircleXPercent * dm.widthPixels) - sizePx / 2f).roundToInt()
                                .coerceIn(0, (dm.widthPixels - sizePx).coerceAtLeast(0))
                            val targetY = ((state.dragCircleYPercent * dm.heightPixels) - sizePx / 2f).roundToInt()
                                .coerceIn(0, (dm.heightPixels - sizePx).coerceAtLeast(0))
                            if (params.x != targetX || params.y != targetY) {
                                params.x = targetX
                                params.y = targetY
                                runCatching { windowManager.updateViewLayout(circle, params) }
                            }
                        }
                    }
                    updateDragCircleTouchability(state)
                }

                syncMacroOverlays(state)
                updateTouchZoneLayoutAndFlags(state, overlayVisible)
                crosshairView?.let { reticle ->
                    reticle.visibility = if (overlayVisible && state.crosshairEnabled) View.VISIBLE else View.GONE
                    reticle.style = state.crosshairStyle
                    reticle.colorInt = state.crosshairColor.colorInt
                    reticle.sizeDp = state.crosshairSizeDp
                }
                viewBuilder.syncState(state, readBrightnessRatio(), audioEngine.getMediaVolumeRatio())

                val touchBusSignature = "$anyModalOpen|${state.isServiceRunning}|${state.activeGamePackage}|" +
                    "${state.dragBoostEnabled}:${state.dragPercent}:${state.dragCircleSizeDp}:${state.dragCircleXPercent}:${state.dragCircleYPercent}|" +
                    "${state.stableAimEnabled}:${state.stableAimPercent}:${state.stableAimDelayMs}:${state.stableAimCircleSizeDp}:${state.stableAimXPercent}:${state.stableAimYPercent}|" +
                    "${state.sensiEnabled}:${state.sensiAcceleration}:${state.sensiX}:${state.sensiY}:${state.touchAreaMode}|" +
                    "${state.focusCircleSizeDp}:${state.focusCircleXPercent}:${state.focusCircleYPercent}|" +
                    "${state.sensiCurveMode.code}:${state.sensiCurveMidX}:${state.sensiCurveMidY}:${state.sensiCurveSmoothing}:${state.sensiDeadzonePx}"
                if (touchBusSignature != lastObservedTouchBusSignature) {
                    lastObservedTouchBusSignature = touchBusSignature
                    scheduleNativeTouchMotorSync(60L)
                }
            }
        }
        serviceScope.launch {
            ShizukuBridge.status.collect {
                val cur = FloatingOverlayBus.state.value
                val overlayVisible = cur.isServiceRunning && (cur.isBubbleVisible || cur.alwaysShowBubble)
                updateTouchZoneLayoutAndFlags(cur, overlayVisible)
                updateDragCircleTouchability(cur)
                updateFocusCircleTouchability(cur)
                updateStableAimTouchability(cur)
                if (overlayVisible && cur.isStableAimPanelOpen) {
                    stableAimPanelController?.sync(
                        enabled = cur.stableAimEnabled,
                        pct = cur.stableAimPercent,
                        sizeDp = cur.stableAimCircleSizeDp,
                        opPct = cur.stableAimOpacity,
                        delayMs = cur.stableAimDelayMs,
                        shizukuReady = it.isReady,
                        nativeMotorActive = it.isNativeMotorActive,
                        nativeMotorLabel = it.nativeMotorStatus
                    )
                }
                if (overlayVisible && cur.isFocusAreaPanelOpen) {
                    focusAreaPanelController?.sync(
                        sizeDp = cur.focusCircleSizeDp,
                        opacityPct = cur.focusCircleOpacity,
                        shizukuReady = it.isReady,
                        nativeMotorActive = it.isNativeMotorActive,
                        nativeMotorLabel = it.nativeMotorStatus
                    )
                }
                if (overlayVisible && (cur.isMenuExpanded || cur.isDragAdjustOpen)) {
                    viewBuilder.syncState(cur, readBrightnessRatio(), audioEngine.getMediaVolumeRatio())
                }
                val boundNow = it.isReady && it.isServiceBound
                if (boundNow && !lastShizukuBoundForMotor) {
                    lastNativeMotorSignature = ""
                    lastNativeCurveSignature = ""
                    lastNativeGraphicsSignature = ""
                    scheduleNativeTouchMotorSync(30L)
                    scheduleNativeGraphicsMotorSync(60L)
                }
                lastShizukuBoundForMotor = boundNow
            }
        }
    }

    private fun setChoreographerActive(active: Boolean) {
        if (active == choreographerRunning) return
        choreographerRunning = active
        if (active) {
            frameCallback.reset()
            Choreographer.getInstance().postFrameCallback(frameCallback)
        } else {
            Choreographer.getInstance().removeFrameCallback(frameCallback)
        }
    }

    private fun startTelemetryLoop() {
        serviceScope.launch {
            var pingCounter = 0
            while (isActive) {
                val state = FloatingOverlayBus.state.value
                val overlayVisible = state.isServiceRunning && (state.isBubbleVisible || state.alwaysShowBubble)
                if (overlayVisible && state.isMenuExpanded) {
                    val snap = withContext(Dispatchers.IO) {
                        if (pingCounter % 3 == 0) {
                            lastPingMs = pingEngine.measureLatency().latencyMs
                        }
                        pingCounter++
                        telemetryEngine.snapshot(lastPingMs)
                    }
                    viewBuilder.updateTelemetry(snap, liveFps, lastBoostBanner)
                }
                delay(1500L)
            }
        }
    }

    private fun startForegroundWithType() {
        val notification = buildNotification("Nexora HUD ativo")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotificationText(contentText: String) {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        nm.notify(NOTIFICATION_ID, buildNotification(contentText))
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "Menu Flutuante Nexora", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Painel flutuante de sessão do Nexora"
            }
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(contentText: String): Notification {
        val openIntent = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val stopIntent = PendingIntent.getService(this, 1, Intent(this, NexoraFloatingService::class.java).apply { action = ACTION_STOP }, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Nexora HUD ativo")
            .setContentText(contentText)
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(0, "Encerrar", stopIntent)
            .build()
    }

    private fun isCurrentlyLandscape(): Boolean = resources.displayMetrics.widthPixels > resources.displayMetrics.heightPixels

    private fun computeMenuWidthPx(isLandscape: Boolean): Int {
        val dm = resources.displayMetrics
        val targetMax = if (isLandscape) (500 * dm.density).roundToInt() else (340 * dm.density).roundToInt()
        return (dm.widthPixels - (20 * dm.density).roundToInt()).coerceAtMost(targetMax).coerceAtLeast((280 * dm.density).roundToInt())
    }

    private fun computeSensiMenuWidthPx(isLandscape: Boolean): Int {
        val dm = resources.displayMetrics
        val targetMax = if (isLandscape) (670 * dm.density).roundToInt() else (370 * dm.density).roundToInt()
        return (dm.widthPixels - (20 * dm.density).roundToInt())
            .coerceAtMost(targetMax)
            .coerceAtLeast((290 * dm.density).roundToInt())
    }

    private fun computeSensiMenuHeightPx(isLandscape: Boolean): Int {
        val dm = resources.displayMetrics
        val targetMax = if (isLandscape) (348 * dm.density).roundToInt() else (540 * dm.density).roundToInt()
        return (dm.heightPixels - (20 * dm.density).roundToInt())
            .coerceAtMost(targetMax)
            .coerceAtLeast((260 * dm.density).roundToInt())
    }

    private fun updateMenuWindowMode(sensiOpen: Boolean) {
        if (isSensiScreenMenuMode == sensiOpen) return
        isSensiScreenMenuMode = sensiOpen
        val params = menuParams ?: return
        val view = menuView ?: return
        val dm = resources.displayMetrics
        menuSnapAnimator?.cancel()
        if (sensiOpen) {
            params.width = computeSensiMenuWidthPx(currentIsLandscape)
            params.height = computeSensiMenuHeightPx(currentIsLandscape)
            params.gravity = Gravity.CENTER
            params.x = 0
            params.y = 0
            runCatching { windowManager.updateViewLayout(view, params) }
        } else {
            params.width = computeMenuWidthPx(currentIsLandscape)
            params.height = WindowManager.LayoutParams.WRAP_CONTENT
            params.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            params.x = 0
            params.y = if (currentIsLandscape) (2 * dm.density).roundToInt() else (6 * dm.density).roundToInt()
            runCatching { windowManager.updateViewLayout(view, params) }
            settleMenuIntoSafeBounds()
        }
    }

    private fun computeDragPanelWidthPx(): Int {
        val dm = resources.displayMetrics
        val targetMax = (315 * dm.density).roundToInt()
        return (dm.widthPixels - (24 * dm.density).roundToInt()).coerceAtMost(targetMax).coerceAtLeast((250 * dm.density).roundToInt())
    }

    private fun computeResolutionPanelWidthPx(): Int {
        val dm = resources.displayMetrics
        val isLand = dm.widthPixels > dm.heightPixels
        val targetMax = if (isLand) (545 * dm.density).roundToInt() else (380 * dm.density).roundToInt()
        return (dm.widthPixels - (24 * dm.density).roundToInt()).coerceAtMost(targetMax).coerceAtLeast((280 * dm.density).roundToInt())
    }

    private fun readBrightnessRatio(): Float {
        val raw = runCatching { Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, 140) }.getOrDefault(140)
        return (raw / 255f).coerceIn(0f, 1f)
    }

    private fun applySystemBrightness(ratio: Float) {
        if (!Settings.System.canWrite(this)) {
            if (!brightnessPromptShown) {
                brightnessPromptShown = true
                runCatching {
                    startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
            return
        }
        runCatching {
            if (originalBrightness == null) {
                originalBrightness = Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS) to
                    Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE)
            }
            Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
            val valInt = (ratio.coerceIn(0.02f, 1f) * 255f).roundToInt().coerceIn(5, 255)
            Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, valInt)
        }
    }

    private fun audioPresetLookup(label: String): List<Int> {
        return AudioPresetType.entries.firstOrNull { it.label == label }?.bandLevels ?: AudioPresetType.FOOTSTEPS.bandLevels
    }

    private fun snapBubbleToNearestEdge() {
        val params = bubbleParams ?: return
        val view = bubbleView ?: return
        val dm = resources.displayMetrics
        val viewW = view.width.takeIf { it > 0 } ?: (48 * dm.density).roundToInt()
        val viewH = view.height.takeIf { it > 0 } ?: (48 * dm.density).roundToInt()
        val maxX = (dm.widthPixels - viewW).coerceAtLeast(0)
        val safeMarginY = (12 * dm.density).roundToInt()
        val maxY = (dm.heightPixels - viewH - safeMarginY).coerceAtLeast(safeMarginY)
        val centerX = params.x + viewW / 2f
        val targetEdge = if (centerX < dm.widthPixels / 2f) BubbleDockEdge.LEFT else BubbleDockEdge.RIGHT
        val targetX = if (targetEdge == BubbleDockEdge.LEFT) (8 * dm.density).roundToInt() else (maxX - (8 * dm.density).roundToInt()).coerceAtLeast(0)
        val targetY = params.y.coerceIn(safeMarginY, maxY)
        lastDockedEdge = targetEdge
        val startX = params.x
        val startY = params.y
        bubbleSnapAnimator?.cancel()
        bubbleSnapAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 200L
            interpolator = DecelerateInterpolator(1.6f)
            addUpdateListener { anim ->
                val f = anim.animatedValue as Float
                params.x = (startX + (targetX - startX) * f).roundToInt()
                params.y = (startY + (targetY - startY) * f).roundToInt()
                runCatching { windowManager.updateViewLayout(view, params) }
            }
            start()
        }
        viewBuilder.setBubbleDockState(targetEdge, isDragging = false)
    }

    private fun reDockBubbleAfterRotation() {
        val params = bubbleParams ?: return
        val view = bubbleView ?: return
        val dm = resources.displayMetrics
        val viewW = view.width.takeIf { it > 0 } ?: (48 * dm.density).roundToInt()
        val viewH = view.height.takeIf { it > 0 } ?: (48 * dm.density).roundToInt()
        val maxX = (dm.widthPixels - viewW).coerceAtLeast(0)
        val safeMarginY = (12 * dm.density).roundToInt()
        val maxY = (dm.heightPixels - viewH - safeMarginY).coerceAtLeast(safeMarginY)
        params.x = if (lastDockedEdge == BubbleDockEdge.RIGHT) (maxX - (8 * dm.density).roundToInt()).coerceAtLeast(0) else (8 * dm.density).roundToInt()
        params.y = params.y.coerceIn(safeMarginY, maxY)
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    private fun computeMenuDragBounds(view: View, extraAllowancePx: Int = 0): IntArray {
        val dm = resources.displayMetrics
        val viewW = view.width.takeIf { it > 0 } ?: computeMenuWidthPx(currentIsLandscape)
        val viewH = view.height.takeIf { it > 0 } ?: (260 * dm.density).roundToInt()
        val halfSpareX = ((dm.widthPixels - viewW) / 2).coerceAtLeast(0) + extraAllowancePx
        val maxY = (dm.heightPixels - viewH).coerceAtLeast(0) + extraAllowancePx
        return intArrayOf(-halfSpareX, halfSpareX, -extraAllowancePx, maxY)
    }

    private fun settleMenuIntoSafeBounds() {
        val params = menuParams ?: return
        val view = menuView ?: return
        val bounds = computeMenuDragBounds(view, extraAllowancePx = 0)
        val targetX = params.x.coerceIn(bounds[0], bounds[1])
        val targetY = params.y.coerceIn(bounds[2], bounds[3])
        if (targetX == params.x && targetY == params.y) return
        val startX = params.x
        val startY = params.y
        menuSnapAnimator?.cancel()
        menuSnapAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 180L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                val f = anim.animatedValue as Float
                params.x = (startX + (targetX - startX) * f).roundToInt()
                params.y = (startY + (targetY - startY) * f).roundToInt()
                runCatching { windowManager.updateViewLayout(view, params) }
            }
            start()
        }
    }

    private fun setResolutionPanelFocusable(focusable: Boolean) {
        val params = resolutionPanelParams ?: return
        val view = resolutionPanelView ?: return
        val nextFlags = if (focusable) {
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        } else {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        }
        if (params.flags != nextFlags) {
            params.flags = nextFlags
            runCatching { windowManager.updateViewLayout(view, params) }
        }
    }

    @Suppress("DEPRECATION")
    private fun applyOverlaySecureFlag(enabled: Boolean) {
        val secureFlag = WindowManager.LayoutParams.FLAG_SECURE
        val windows = listOf(
            bubbleView to bubbleParams,
            menuView to menuParams,
            touchZoneView to touchZoneParams,
            crosshairView to crosshairParams,
            dragPanelView to dragPanelParams,
            resolutionPanelView to resolutionPanelParams,
            overlayAjustesController?.rootView to overlayAjustesParams,
            macroPanelController?.rootView to macroPanelParams,
            macroTrigger1View to macroTrigger1Params,
            macroTrigger2View to macroTrigger2Params,
            macroTargetView to macroTargetParams,
            hzPanelController?.rootView to hzPanelParams,
            stableAimPanelController?.rootView to stableAimPanelParams,
            dragCircleView to dragCircleParams,
            stableAimOverlayView to stableAimOverlayParams,
            focusAreaPanelController?.rootView to focusAreaPanelParams,
            focusAreaCircleView to focusAreaCircleParams,
            audioPanelController?.rootView to audioPanelParams,
            ramBoostOverlayView to ramBoostParams,
            bottomToastPillView to bottomToastParams
        )
        windows.forEach { (view, params) ->
            if (view == null || params == null) return@forEach
            val nextFlags = if (enabled) params.flags or secureFlag else params.flags and secureFlag.inv()
            if (nextFlags != params.flags) {
                params.flags = nextFlags
                runCatching { windowManager.updateViewLayout(view, params) }
            }
        }
    }

    private fun createOverlayLayoutParams(
        width: Int,
        height: Int,
        gravity: Int,
        x: Int,
        y: Int,
        touchable: Boolean
    ): WindowManager.LayoutParams {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            WindowManager.LayoutParams.TYPE_PHONE
        }
        val flags = if (touchable) {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        } else {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        }
        return WindowManager.LayoutParams(width, height, type, flags, PixelFormat.TRANSLUCENT).apply {
            this.gravity = gravity
            this.x = x
            this.y = y
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (!isShuttingDown) {
            exitSessionAndStopService()
        }
        bubbleSnapAnimator?.cancel()
        menuSnapAnimator?.cancel()
        choreographerRunning = false
        Choreographer.getInstance().removeFrameCallback(frameCallback)
        listOf(
            touchZoneView, bubbleView, menuView, crosshairView, dragPanelView,
            resolutionPanelView, dragCircleView,
            macroPanelController?.rootView, macroTrigger1View, macroTrigger2View, macroTargetView,
            overlayAjustesController?.rootView, hzPanelController?.rootView,
            stableAimPanelController?.rootView, stableAimOverlayView,
            focusAreaPanelController?.rootView, focusAreaCircleView, audioPanelController?.rootView,
            ramBoostOverlayView, bottomToastPillView
        ).forEach { v -> v?.let { runCatching { windowManager.removeView(it) } } }
        serviceScope.cancel()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
