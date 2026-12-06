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
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Choreographer
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.PreferencesRepository
import com.example.data.local.ZayonDatabase
import com.example.data.model.AudioPresetType
import com.example.data.model.GameProfile
import com.example.data.model.SavedResolutionState
import com.example.data.model.TexturaLeveConfig
import com.example.data.model.TextureDetailLevel
import com.example.engine.AudioEqualizerEngine
import com.example.engine.DeviceTelemetryEngine
import com.example.engine.NetworkPingEngine
import com.example.engine.UsageAccessHelper
import com.example.engine.ZayonTouchEngineApi
import com.example.shizuku.ShizukuBridge
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.roundToInt

class ZayonFloatingService : Service() {

    companion object {
        const val ACTION_START = "com.example.overlay.ACTION_START"
        const val ACTION_STOP = "com.example.overlay.ACTION_STOP"
        const val ACTION_EXPAND = "com.example.overlay.ACTION_EXPAND"
        const val ACTION_OPEN_DRAG_ADJUST = "com.example.overlay.ACTION_OPEN_DRAG_ADJUST"
        const val ACTION_WATCH_GAMES = "com.example.overlay.ACTION_WATCH_GAMES"
        const val ACTION_GAME_LAUNCHED = "com.example.overlay.ACTION_GAME_LAUNCHED"
        const val EXTRA_GAME_PACKAGE = "extra_game_package"
        const val EXTRA_GAME_NAME = "extra_game_name"

        private const val CHANNEL_ID = "zayon_floating_hud"
        private const val NOTIFICATION_ID = 4102

        fun start(context: Context, startExpanded: Boolean = false) {
            val intent = Intent(context, ZayonFloatingService::class.java).apply {
                action = if (startExpanded) ACTION_EXPAND else ACTION_START
            }
            dispatchStart(context, intent)
        }

        fun openDragAdjustPanel(context: Context) {
            val intent = Intent(context, ZayonFloatingService::class.java).apply {
                action = ACTION_OPEN_DRAG_ADJUST
            }
            dispatchStart(context, intent)
        }

        fun startWatcher(context: Context) {
            val intent = Intent(context, ZayonFloatingService::class.java).apply {
                action = ACTION_WATCH_GAMES
            }
            dispatchStart(context, intent)
        }

        fun startForGameLaunch(context: Context, packageName: String, gameName: String) {
            val intent = Intent(context, ZayonFloatingService::class.java).apply {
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
            val intent = Intent(context, ZayonFloatingService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var windowManager: WindowManager
    private lateinit var telemetryEngine: DeviceTelemetryEngine
    private lateinit var pingEngine: NetworkPingEngine
    private lateinit var audioEngine: AudioEqualizerEngine
    private lateinit var preferencesRepository: PreferencesRepository
    private lateinit var viewBuilder: FloatingModMenuViewBuilder

    private var touchZoneView: ZayonTouchZoneOverlayView? = null
    private var bubbleView: View? = null
    private var menuView: View? = null
    private var crosshairView: CrosshairOverlayView? = null
    private var dragPanelView: View? = null
    private var dragCircleView: ZayonDragCircleView? = null
    private var resolutionPanelView: View? = null

    private var touchZoneParams: WindowManager.LayoutParams? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var menuParams: WindowManager.LayoutParams? = null
    private var crosshairParams: WindowManager.LayoutParams? = null
    private var dragPanelParams: WindowManager.LayoutParams? = null
    private var dragCircleParams: WindowManager.LayoutParams? = null
    private var resolutionPanelParams: WindowManager.LayoutParams? = null

    private var liveFps: Int = 60
    private var lastPingMs: Int? = null
    private var lastBoostBanner: String? = null
    private var choreographerRunning = false
    private var pinnedGamesByPackage: Map<String, GameProfile> = emptyMap()
    private var lastDetectedGamePackage: String? = null
    private var currentIsLandscape: Boolean = false
    private var brightnessPromptShown: Boolean = false
    private var bubbleSnapAnimator: ValueAnimator? = null
    private var menuSnapAnimator: ValueAnimator? = null
    private var lastDockedEdge: BubbleDockEdge = BubbleDockEdge.LEFT
    private var lastDragCircleSizeDp: Int = 120
    private var lastDragCircleEditable: Boolean = false
    private var lastDragCircleAssistActive: Boolean = false
    private var isInjectingDrag: Boolean = false

    private val frameCallback = object : Choreographer.FrameCallback {
        private var lastFrameNs = 0L
        private var accumNs = 0L
        private var frames = 0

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
        startChoreographer()
        startTelemetryLoop()
        observePinnedGames()
        startForegroundGameWatcher()
        observeOverlayBus()

        serviceScope.launch {
            val savedX = preferencesRepository.sensiX.first()
            val savedY = preferencesRepository.sensiY.first()
            val savedDragEnabled = preferencesRepository.dragBoostEnabled.first()
            val savedDragIntensity = preferencesRepository.dragBoostIntensity.first()
            val savedDragPercent = preferencesRepository.dragPercent.first()
            val savedCircleSizeDp = preferencesRepository.dragCircleSizeDp.first()
            val savedCircleOpacity = preferencesRepository.dragCircleOpacity.first()
            val savedTouchArea = preferencesRepository.touchAreaMode.first()
            val savedTouchZoneApi = preferencesRepository.touchZoneApiEnabled.first()
            val savedTouchZoneBorder = preferencesRepository.showTouchZoneBorder.first()
            val savedScale = preferencesRepository.reducedGraphicsScale.first()
            val texConfig = preferencesRepository.texturaLeveConfig.first()
            val autoMode = preferencesRepository.autoGameSpaceMode.first()
            val autoExpand = preferencesRepository.autoExpandOnGameOpen.first()
            val firstPinned = ZayonDatabase
                .getInstance(applicationContext)
                .gameProfileDao()
                .observePinnedGames()
                .first()
                .firstOrNull()

            FloatingOverlayBus.update { cur ->
                cur.copy(
                    sensiX = savedX,
                    sensiY = savedY,
                    dragBoostEnabled = savedDragEnabled,
                    dragBoostIntensity = savedDragIntensity,
                    dragPercent = savedDragPercent,
                    dragCircleSizeDp = savedCircleSizeDp,
                    dragCircleOpacity = savedCircleOpacity,
                    touchAreaMode = savedTouchArea,
                    touchZoneApiEnabled = savedTouchZoneApi,
                    showTouchZoneBorder = savedTouchZoneBorder,
                    reducedGraphicsScale = savedScale,
                    texturaCrispPixels = texConfig.crispPixels,
                    texturaSteppedDistance = texConfig.steppedDistance,
                    texturaPreserveSensiAndHud = texConfig.preserveSensiAndHud,
                    texturaForceGpu = texConfig.forceGpuDriver,
                    autoGameSpaceMode = autoMode,
                    autoExpandOnGameOpen = autoExpand,
                    activeGamePackage = cur.activeGamePackage.ifBlank { firstPinned?.packageName.orEmpty() },
                    activeGameName = cur.activeGameName.ifBlank { firstPinned?.appName.orEmpty() }
                )
            }
            val resState = preferencesRepository.savedResolutionState.first()
            val dm = resources.displayMetrics
            val initializedRes = if (resState.baselineWidthPx <= 0 || resState.baselineHeightPx <= 0 || resState.baselineDensityDpi <= 0) {
                val init = SavedResolutionState(
                    baselineWidthPx = dm.widthPixels.coerceIn(480, 4096),
                    baselineHeightPx = dm.heightPixels.coerceIn(480, 4096),
                    baselineDensityDpi = dm.densityDpi.coerceIn(160, 800),
                    previousWidthPx = dm.widthPixels.coerceIn(480, 4096),
                    previousHeightPx = dm.heightPixels.coerceIn(480, 4096),
                    previousDensityDpi = dm.densityDpi.coerceIn(160, 800),
                    currentWidthPx = dm.widthPixels.coerceIn(480, 4096),
                    currentHeightPx = dm.heightPixels.coerceIn(480, 4096),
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
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                FloatingOverlayBus.update {
                    it.copy(
                        isServiceRunning = false,
                        isBubbleVisible = false,
                        alwaysShowBubble = false,
                        isMenuExpanded = false,
                        isDragAdjustOpen = false,
                        isResolutionPanelOpen = false,
                        crosshairEnabled = false
                    )
                }
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_WATCH_GAMES -> {
                if (!Settings.canDrawOverlays(this)) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                ensureWindowsCreated()
                FloatingOverlayBus.update {
                    it.copy(
                        isServiceRunning = true,
                        autoGameSpaceMode = true
                    )
                }
                updateNotificationText("Game Space aguardando você abrir um jogo")
            }
            ACTION_GAME_LAUNCHED -> {
                if (!Settings.canDrawOverlays(this)) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                ensureWindowsCreated()
                val launchedPkg = intent.getStringExtra(EXTRA_GAME_PACKAGE).orEmpty()
                val launchedName = intent.getStringExtra(EXTRA_GAME_NAME).orEmpty()
                if (launchedPkg.isNotBlank()) {
                    lastDetectedGamePackage = launchedPkg
                }
                val expandNow = FloatingOverlayBus.state.value.autoExpandOnGameOpen
                FloatingOverlayBus.update {
                    it.copy(
                        isServiceRunning = true,
                        isBubbleVisible = true,
                        isMenuExpanded = expandNow,
                        activeGamePackage = launchedPkg.ifBlank { it.activeGamePackage },
                        activeGameName = launchedName.ifBlank { it.activeGameName }
                    )
                }
                lastBoostBanner = if (launchedName.isNotBlank()) {
                    "Modo Jogo ativo: $launchedName"
                } else {
                    "Modo Jogo ativo"
                }
                updateNotificationText(
                    if (launchedName.isNotBlank()) "Zayon ativo em $launchedName"
                    else "Zayon Mod Menu ativo sobre o jogo"
                )
            }
            ACTION_EXPAND -> {
                if (!Settings.canDrawOverlays(this)) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                ensureWindowsCreated()
                FloatingOverlayBus.update {
                    it.copy(
                        isServiceRunning = true,
                        isBubbleVisible = true,
                        alwaysShowBubble = true,
                        isMenuExpanded = true,
                        isDragAdjustOpen = false,
                        isResolutionPanelOpen = false
                    )
                }
                updateNotificationText("Toque na bolha flutuante para abrir o painel")
            }
            ACTION_OPEN_DRAG_ADJUST -> {
                if (!Settings.canDrawOverlays(this)) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                ensureWindowsCreated()
                FloatingOverlayBus.update {
                    it.copy(
                        isServiceRunning = true,
                        isBubbleVisible = true,
                        alwaysShowBubble = true,
                        isMenuExpanded = false,
                        isDragAdjustOpen = true,
                        isResolutionPanelOpen = false
                    )
                }
                updateNotificationText("Ajuste e arraste o círculo de Drag sobre o botão de tiro")
            }
            else -> {
                if (!Settings.canDrawOverlays(this)) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                ensureWindowsCreated()
                FloatingOverlayBus.update {
                    it.copy(
                        isServiceRunning = true,
                        isBubbleVisible = true,
                        alwaysShowBubble = true
                    )
                }
                updateNotificationText("Toque na bolha flutuante para abrir o painel")
            }
        }
        return START_STICKY
    }

    private fun observePinnedGames() {
        serviceScope.launch {
            ZayonDatabase.getInstance(applicationContext)
                .gameProfileDao()
                .observePinnedGames()
                .collect { games ->
                    pinnedGamesByPackage = games.associateBy { it.packageName }
                }
        }
    }

    private fun startForegroundGameWatcher() {
        serviceScope.launch {
            while (isActive) {
                delay(1200L)
                val state = FloatingOverlayBus.state.value
                if (!state.autoGameSpaceMode || pinnedGamesByPackage.isEmpty()) continue

                val fgPkg = UsageAccessHelper.queryRecentForegroundPackage(applicationContext)
                    ?: if (ShizukuBridge.status.value.isReady) ShizukuBridge.getForegroundPackage() else null

                if (fgPkg.isNullOrBlank()) continue

                val matchedProfile = pinnedGamesByPackage[fgPkg]
                if (matchedProfile != null) {
                    if (lastDetectedGamePackage != fgPkg) {
                        lastDetectedGamePackage = fgPkg
                        val scaleFactor = matchedProfile.resolutionScale / 100f
                        FloatingOverlayBus.update { cur ->
                            cur.copy(
                                isServiceRunning = true,
                                isBubbleVisible = true,
                                isMenuExpanded = cur.autoExpandOnGameOpen,
                                activeGamePackage = matchedProfile.packageName,
                                activeGameName = matchedProfile.appName,
                                sensiX = matchedProfile.sensiX,
                                sensiY = matchedProfile.sensiY,
                                reducedGraphicsScale = scaleFactor,
                                performanceMode = matchedProfile.modeEnum.label,
                                focusModeEnabled = matchedProfile.focusModeEnabled
                            )
                        }
                        lastBoostBanner = "Jogo detectado: ${matchedProfile.appName}"
                        updateNotificationText("Zayon ativo em ${matchedProfile.appName}")
                        if (ShizukuBridge.status.value.isReady) {
                            ShizukuBridge.applyTexturaLeve(
                                packageName = matchedProfile.packageName,
                                scaleFactor = scaleFactor,
                                crispPixels = state.texturaCrispPixels,
                                steppedDistance = state.texturaSteppedDistance,
                                performanceMode = matchedProfile.performanceMode != "ECO",
                                sensiX = matchedProfile.sensiX,
                                sensiY = matchedProfile.sensiY,
                                touchBoost = state.touchBoostEnabled,
                                preserveSensiAndHud = state.texturaPreserveSensiAndHud,
                                forceGpu = state.texturaForceGpu
                            )
                        }
                    }
                } else {
                    val isIgnoredOverlayUi = fgPkg == packageName ||
                        fgPkg == "com.android.systemui" ||
                        fgPkg.contains("permissioncontroller")
                    if (!isIgnoredOverlayUi && lastDetectedGamePackage != null) {
                        lastDetectedGamePackage = null
                        if (!state.alwaysShowBubble) {
                            FloatingOverlayBus.update { cur ->
                                cur.copy(
                                    isBubbleVisible = false,
                                    isMenuExpanded = false,
                                    crosshairEnabled = false
                                )
                            }
                            updateNotificationText("Game Space aguardando você abrir um jogo")
                        }
                    }
                }
            }
        }
    }

    private fun startForegroundWithType() {
        val notification = buildNotification("Zayon Game Space pronto")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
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
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Menu Flutuante Zayon",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Mantém o painel flutuante e detecção automática sobre os jogos"
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(contentText: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, ZayonFloatingService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Zayon Mod Menu ativo")
            .setContentText(contentText)
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(0, "Encerrar", stopIntent)
            .build()
    }

    private fun initViewBuilder() {
        val density = resources.displayMetrics.density
        viewBuilder = FloatingModMenuViewBuilder(
            context = this,
            onDragBubbleStart = {
                bubbleSnapAnimator?.cancel()
            },
            onDragBubble = { dx, dy ->
                val params = bubbleParams ?: return@FloatingModMenuViewBuilder
                val view = bubbleView ?: return@FloatingModMenuViewBuilder
                val dm = resources.displayMetrics
                val viewW = view.width.takeIf { it > 0 } ?: (110 * density).roundToInt()
                val viewH = view.height.takeIf { it > 0 } ?: (42 * density).roundToInt()
                val maxX = (dm.widthPixels - viewW).coerceAtLeast(0)
                val maxY = (dm.heightPixels - viewH).coerceAtLeast(0)
                params.x = (params.x + dx).coerceIn(0, maxX)
                params.y = (params.y + dy).coerceIn(0, maxY)
                runCatching { windowManager.updateViewLayout(view, params) }
            },
            onDragBubbleEnd = {
                snapBubbleToNearestEdge()
            },
            onTapBubble = {
                FloatingOverlayBus.update { it.copy(isMenuExpanded = true) }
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
            onDragMenuEnd = {
                settleMenuIntoSafeBounds()
            },
            onMinimize = {
                setResolutionPanelFocusable(false)
                FloatingOverlayBus.update {
                    it.copy(
                        isMenuExpanded = false,
                        isResolutionPanelOpen = false
                    )
                }
            },
            onCloseService = {
                setResolutionPanelFocusable(false)
                FloatingOverlayBus.update {
                    it.copy(
                        isServiceRunning = false,
                        isBubbleVisible = false,
                        alwaysShowBubble = false,
                        isMenuExpanded = false,
                        isDragAdjustOpen = false,
                        isResolutionPanelOpen = false,
                        crosshairEnabled = false
                    )
                }
                stopSelf()
            },
            onBoostRequested = {
                serviceScope.launch {
                    val freed = telemetryEngine.reclaimAppMemoryMb()
                    val ping = pingEngine.measureLatency()
                    lastPingMs = ping.latencyMs
                    preferencesRepository.recordBoost()
                    val pingTxt = ping.latencyMs?.let { "${it}ms" } ?: "offline"
                    lastBoostBanner = if (freed > 0) {
                        "+${freed} MB livres • Ping $pingTxt"
                    } else {
                        "Otimizado • Ping $pingTxt"
                    }
                    viewBuilder.updateTelemetry(
                        telemetryEngine.snapshot(lastPingMs),
                        liveFps,
                        lastBoostBanner
                    )
                }
            },
            onOpenAppRequested = {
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
                val clampedX = Math.max(1.0f, Math.min(5.0f, x))
                val clampedY = Math.max(1.0f, Math.min(5.0f, y))
                FloatingOverlayBus.update { it.copy(sensiX = clampedX, sensiY = clampedY) }
                serviceScope.launch {
                    preferencesRepository.setSensiXY(clampedX, clampedY)
                }
            },
            onSelectTouchArea = { mode ->
                FloatingOverlayBus.update { it.copy(touchAreaMode = mode) }
                serviceScope.launch {
                    preferencesRepository.setTouchAreaMode(mode)
                }
            },
            onToggleTouchZoneApi = { enabled ->
                FloatingOverlayBus.update { it.copy(touchZoneApiEnabled = enabled) }
                serviceScope.launch {
                    preferencesRepository.setTouchZoneApiEnabled(enabled)
                    if (enabled && ShizukuBridge.status.value.isReady) {
                        val cur = FloatingOverlayBus.state.value
                        val dragMult = Math.max(1.0f, Math.min(3.0f, 1.0f + (cur.dragPercent / 100f) * 2.0f))
                        ShizukuBridge.applyDragCurve(
                            sensiX = cur.sensiX,
                            sensiY = cur.sensiY,
                            dragEnabled = cur.dragBoostEnabled,
                            dragIntensity = dragMult,
                            touchBoost = cur.touchBoostEnabled
                        )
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
                val maxX = (dm.widthPixels - viewW).coerceAtLeast(0)
                val maxY = (dm.heightPixels - viewH).coerceAtLeast(0)
                params.x = (params.x + dx).coerceIn(0, maxX)
                params.y = (params.y + dy).coerceIn(0, maxY)
                runCatching { windowManager.updateViewLayout(view, params) }
            },
            onChangeDragCircleConfig = { pct, sizeDp, opacity ->
                val safePct = pct.coerceIn(0, 100)
                val safeSize = sizeDp.coerceIn(60, 220)
                val safeOpacity = opacity.coerceIn(10, 100)
                val intensity = 1.0f + (safePct / 100f) * 2.0f
                FloatingOverlayBus.update {
                    it.copy(
                        dragPercent = safePct,
                        dragBoostIntensity = intensity,
                        dragCircleSizeDp = safeSize,
                        dragCircleOpacity = safeOpacity
                    )
                }
            },
            onCloseDragAdjustPanel = {
                FloatingOverlayBus.update {
                    it.copy(
                        isDragAdjustOpen = false,
                        dragBoostEnabled = false
                    )
                }
                serviceScope.launch {
                    val cur = FloatingOverlayBus.state.value
                    preferencesRepository.setDragPanelConfig(
                        enabled = false,
                        dragPercent = cur.dragPercent,
                        circleSizeDp = cur.dragCircleSizeDp,
                        circleOpacity = cur.dragCircleOpacity
                    )
                }
            },
            onConfirmDragAdjustPanel = {
                val cur = FloatingOverlayBus.state.value
                val enabled = cur.dragPercent > 0
                FloatingOverlayBus.update {
                    it.copy(
                        isDragAdjustOpen = false,
                        dragBoostEnabled = enabled
                    )
                }
                serviceScope.launch {
                    preferencesRepository.setDragPanelConfig(
                        enabled = enabled,
                        dragPercent = cur.dragPercent,
                        circleSizeDp = cur.dragCircleSizeDp,
                        circleOpacity = cur.dragCircleOpacity
                    )
                    if (ShizukuBridge.status.value.isReady) {
                        val msg = ShizukuBridge.applyDragCurve(
                            sensiX = cur.sensiX,
                            sensiY = cur.sensiY,
                            dragEnabled = enabled,
                            dragIntensity = cur.dragBoostIntensity,
                            touchBoost = cur.touchBoostEnabled
                        )
                        lastBoostBanner = msg
                    } else {
                        lastBoostBanner = "Drag ${cur.dragPercent}% salvo (${cur.dragCircleSizeDp}dp)"
                    }
                    viewBuilder.updateTelemetry(telemetryEngine.snapshot(lastPingMs), liveFps, lastBoostBanner)
                }
            },
            onOpenDragMotorSettings = {
                ZayonDragAccessibilityService.openAccessibilitySettings(this)
            },
            onApplyShizukuSensi = {
                serviceScope.launch {
                    val cur = FloatingOverlayBus.state.value
                    val msg = ShizukuBridge.applyDragCurve(
                        sensiX = cur.sensiX,
                        sensiY = cur.sensiY,
                        dragEnabled = cur.dragBoostEnabled,
                        dragIntensity = cur.dragBoostIntensity,
                        touchBoost = cur.touchBoostEnabled
                    )
                    lastBoostBanner = msg
                    viewBuilder.updateTelemetry(telemetryEngine.snapshot(lastPingMs), liveFps, lastBoostBanner)
                }
            },
            onResetShizukuSensi = {
                serviceScope.launch {
                    val cur = FloatingOverlayBus.state.value
                    val msg = ShizukuBridge.resetSensitivity()
                    if (ShizukuBridge.status.value.isReady) {
                        ShizukuBridge.resetReducedGraphics(cur.activeGamePackage)
                    }
                    FloatingOverlayBus.update {
                        it.copy(
                            sensiX = 1.0f,
                            sensiY = 1.0f,
                            dragBoostEnabled = false,
                            dragPercent = 0,
                            dragBoostIntensity = 1.0f,
                            reducedGraphicsScale = 1.0f,
                            texturaCrispPixels = false,
                            texturaSteppedDistance = false,
                            texturaPreserveSensiAndHud = true,
                            texturaForceGpu = false
                        )
                    }
                    preferencesRepository.setSensiXY(1.0f, 1.0f)
                    preferencesRepository.setDragBoostConfig(false, 1.0f)
                    preferencesRepository.setTexturaLeveConfig(
                        TexturaLeveConfig(
                            enabled = false,
                            detailLevel = TextureDetailLevel.ORIGINAL,
                            crispPixels = false,
                            steppedDistance = false,
                            preserveSensiAndHud = true,
                            forceGpuDriver = false
                        )
                    )
                    lastBoostBanner = msg
                    viewBuilder.updateTelemetry(telemetryEngine.snapshot(lastPingMs), liveFps, lastBoostBanner)
                }
            },
            onSelectReducedGraphics = { scaleFactor ->
                FloatingOverlayBus.update { it.copy(reducedGraphicsScale = scaleFactor) }
                serviceScope.launch {
                    val cur = FloatingOverlayBus.state.value
                    val detailLevel = TextureDetailLevel.fromScalePct((scaleFactor * 100f).roundToInt())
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
                    val msg = ShizukuBridge.applyTexturaLeve(
                        packageName = cur.activeGamePackage,
                        scaleFactor = scaleFactor,
                        crispPixels = cur.texturaCrispPixels,
                        steppedDistance = cur.texturaSteppedDistance,
                        performanceMode = cur.performanceMode != "Economia",
                        sensiX = cur.sensiX,
                        sensiY = cur.sensiY,
                        touchBoost = cur.touchBoostEnabled,
                        preserveSensiAndHud = cur.texturaPreserveSensiAndHud,
                        forceGpu = cur.texturaForceGpu
                    )
                    lastBoostBanner = msg
                    viewBuilder.updateTelemetry(telemetryEngine.snapshot(lastPingMs), liveFps, lastBoostBanner)
                }
            },
            onToggleCrispPixels = { enabled ->
                FloatingOverlayBus.update { it.copy(texturaCrispPixels = enabled) }
                serviceScope.launch {
                    val cur = FloatingOverlayBus.state.value
                    val detailLevel = TextureDetailLevel.fromScalePct((cur.reducedGraphicsScale * 100f).roundToInt())
                    preferencesRepository.setTexturaLeveConfig(
                        TexturaLeveConfig(
                            enabled = detailLevel != TextureDetailLevel.ORIGINAL || enabled || cur.texturaSteppedDistance || cur.texturaForceGpu,
                            detailLevel = detailLevel,
                            crispPixels = enabled,
                            steppedDistance = cur.texturaSteppedDistance,
                            preserveSensiAndHud = cur.texturaPreserveSensiAndHud,
                            forceGpuDriver = cur.texturaForceGpu
                        )
                    )
                    if (ShizukuBridge.status.value.isReady) {
                        val msg = ShizukuBridge.applyTexturaLeve(
                            packageName = cur.activeGamePackage,
                            scaleFactor = cur.reducedGraphicsScale,
                            crispPixels = enabled,
                            steppedDistance = cur.texturaSteppedDistance,
                            performanceMode = cur.performanceMode != "Economia",
                            sensiX = cur.sensiX,
                            sensiY = cur.sensiY,
                            touchBoost = cur.touchBoostEnabled,
                            preserveSensiAndHud = cur.texturaPreserveSensiAndHud,
                            forceGpu = cur.texturaForceGpu
                        )
                        lastBoostBanner = msg
                        viewBuilder.updateTelemetry(telemetryEngine.snapshot(lastPingMs), liveFps, lastBoostBanner)
                    }
                }
            },
            onToggleSteppedDistance = { enabled ->
                FloatingOverlayBus.update { it.copy(texturaSteppedDistance = enabled) }
                serviceScope.launch {
                    val cur = FloatingOverlayBus.state.value
                    val detailLevel = TextureDetailLevel.fromScalePct((cur.reducedGraphicsScale * 100f).roundToInt())
                    preferencesRepository.setTexturaLeveConfig(
                        TexturaLeveConfig(
                            enabled = detailLevel != TextureDetailLevel.ORIGINAL || cur.texturaCrispPixels || enabled || cur.texturaForceGpu,
                            detailLevel = detailLevel,
                            crispPixels = cur.texturaCrispPixels,
                            steppedDistance = enabled,
                            preserveSensiAndHud = cur.texturaPreserveSensiAndHud,
                            forceGpuDriver = cur.texturaForceGpu
                        )
                    )
                    if (ShizukuBridge.status.value.isReady) {
                        val msg = ShizukuBridge.applyTexturaLeve(
                            packageName = cur.activeGamePackage,
                            scaleFactor = cur.reducedGraphicsScale,
                            crispPixels = cur.texturaCrispPixels,
                            steppedDistance = enabled,
                            performanceMode = cur.performanceMode != "Economia",
                            sensiX = cur.sensiX,
                            sensiY = cur.sensiY,
                            touchBoost = cur.touchBoostEnabled,
                            preserveSensiAndHud = cur.texturaPreserveSensiAndHud,
                            forceGpu = cur.texturaForceGpu
                        )
                        lastBoostBanner = msg
                        viewBuilder.updateTelemetry(telemetryEngine.snapshot(lastPingMs), liveFps, lastBoostBanner)
                    }
                }
            },
            onTogglePreserveSensiHud = { preserve ->
                FloatingOverlayBus.update { it.copy(texturaPreserveSensiAndHud = preserve) }
                serviceScope.launch {
                    val cur = FloatingOverlayBus.state.value
                    val detailLevel = TextureDetailLevel.fromScalePct((cur.reducedGraphicsScale * 100f).roundToInt())
                    preferencesRepository.setTexturaLeveConfig(
                        TexturaLeveConfig(
                            enabled = detailLevel != TextureDetailLevel.ORIGINAL || cur.texturaCrispPixels || cur.texturaSteppedDistance || cur.texturaForceGpu,
                            detailLevel = detailLevel,
                            crispPixels = cur.texturaCrispPixels,
                            steppedDistance = cur.texturaSteppedDistance,
                            preserveSensiAndHud = preserve,
                            forceGpuDriver = cur.texturaForceGpu
                        )
                    )
                    if (ShizukuBridge.status.value.isReady) {
                        val msg = ShizukuBridge.applyTexturaLeve(
                            packageName = cur.activeGamePackage,
                            scaleFactor = cur.reducedGraphicsScale,
                            crispPixels = cur.texturaCrispPixels,
                            steppedDistance = cur.texturaSteppedDistance,
                            performanceMode = cur.performanceMode != "Economia",
                            sensiX = cur.sensiX,
                            sensiY = cur.sensiY,
                            touchBoost = cur.touchBoostEnabled,
                            preserveSensiAndHud = preserve,
                            forceGpu = cur.texturaForceGpu
                        )
                        lastBoostBanner = msg
                        viewBuilder.updateTelemetry(telemetryEngine.snapshot(lastPingMs), liveFps, lastBoostBanner)
                    }
                }
            },
            onToggleForceGpu = { forceGpu ->
                FloatingOverlayBus.update { it.copy(texturaForceGpu = forceGpu) }
                serviceScope.launch {
                    val cur = FloatingOverlayBus.state.value
                    val detailLevel = TextureDetailLevel.fromScalePct((cur.reducedGraphicsScale * 100f).roundToInt())
                    preferencesRepository.setTexturaLeveConfig(
                        TexturaLeveConfig(
                            enabled = detailLevel != TextureDetailLevel.ORIGINAL || cur.texturaCrispPixels || cur.texturaSteppedDistance || forceGpu,
                            detailLevel = detailLevel,
                            crispPixels = cur.texturaCrispPixels,
                            steppedDistance = cur.texturaSteppedDistance,
                            preserveSensiAndHud = cur.texturaPreserveSensiAndHud,
                            forceGpuDriver = forceGpu
                        )
                    )
                    if (ShizukuBridge.status.value.isReady) {
                        val msg = ShizukuBridge.applyTexturaLeve(
                            packageName = cur.activeGamePackage,
                            scaleFactor = cur.reducedGraphicsScale,
                            crispPixels = cur.texturaCrispPixels,
                            steppedDistance = cur.texturaSteppedDistance,
                            performanceMode = cur.performanceMode != "Economia",
                            sensiX = cur.sensiX,
                            sensiY = cur.sensiY,
                            touchBoost = cur.touchBoostEnabled,
                            preserveSensiAndHud = cur.texturaPreserveSensiAndHud,
                            forceGpu = forceGpu
                        )
                        lastBoostBanner = msg
                        viewBuilder.updateTelemetry(telemetryEngine.snapshot(lastPingMs), liveFps, lastBoostBanner)
                    }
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
                val msg = ShizukuBridge.status.value.lastCommandResult ?: "Solicitação Shizuku-Next enviada"
                lastBoostBanner = msg
                viewBuilder.updateTelemetry(telemetryEngine.snapshot(lastPingMs), liveFps, lastBoostBanner)
            },
            onChangeBrightness = { ratio ->
                applySystemBrightness(ratio)
            },
            onChangeMediaVolume = { ratio ->
                audioEngine.setMediaVolumeRatio(ratio)
            },
            onSelectAudioPreset = { preset ->
                serviceScope.launch {
                    preferencesRepository.setAudioPreset(preset, preset.bandLevels)
                }
                FloatingOverlayBus.update { it.copy(audioPresetLabel = preset.label) }
            },
            onPlayTestAudio = {
                serviceScope.launch {
                    val preset = audioPresetLookup(FloatingOverlayBus.state.value.audioPresetLabel)
                    audioEngine.playTestFootstepCue(preset)
                }
            },
            onSetResolutionPanelFocusable = { focusable ->
                setResolutionPanelFocusable(focusable)
            },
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
                    val prevW = curSaved.currentWidthPx.takeIf { it >= 480 } ?: baseW
                    val prevH = curSaved.currentHeightPx.takeIf { it >= 480 } ?: baseH
                    val prevDpi = curSaved.currentDensityDpi.takeIf { it in 160..800 } ?: baseDpi

                    val nextSaved = curSaved.copy(
                        baselineWidthPx = baseW,
                        baselineHeightPx = baseH,
                        baselineDensityDpi = baseDpi,
                        previousWidthPx = prevW,
                        previousHeightPx = prevH,
                        previousDensityDpi = prevDpi,
                        currentWidthPx = safeW,
                        currentHeightPx = safeH,
                        currentDensityDpi = safeDpi,
                        useRecommendedDpi = useRecommendedDpi,
                        presetKey = presetKey
                    )
                    preferencesRepository.setSavedResolutionState(nextSaved)
                    viewBuilder.syncResolutionState(nextSaved, dm.widthPixels, dm.heightPixels, dm.densityDpi)

                    val resultMsg = if (presetKey == "NATIVA" && safeW == baseW && safeH == baseH && safeDpi == baseDpi) {
                        ShizukuBridge.resetResolutionAndDensity()
                    } else {
                        ShizukuBridge.applyResolutionAndDensity(safeW, safeH, safeDpi)
                    }
                    lastBoostBanner = resultMsg
                    viewBuilder.updateTelemetry(telemetryEngine.snapshot(lastPingMs), liveFps, lastBoostBanner)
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
                    val resultMsg = ShizukuBridge.resetResolutionAndDensity()
                    val resetState = SavedResolutionState(
                        baselineWidthPx = baseW,
                        baselineHeightPx = baseH,
                        baselineDensityDpi = baseDpi,
                        previousWidthPx = curSaved.currentWidthPx.takeIf { it >= 480 } ?: baseW,
                        previousHeightPx = curSaved.currentHeightPx.takeIf { it >= 480 } ?: baseH,
                        previousDensityDpi = curSaved.currentDensityDpi.takeIf { it in 160..800 } ?: baseDpi,
                        currentWidthPx = baseW,
                        currentHeightPx = baseH,
                        currentDensityDpi = baseDpi,
                        useRecommendedDpi = true,
                        presetKey = "NATIVA"
                    )
                    preferencesRepository.setSavedResolutionState(resetState)
                    viewBuilder.syncResolutionState(resetState, baseW, baseH, baseDpi)
                    lastBoostBanner = resultMsg
                    viewBuilder.updateTelemetry(telemetryEngine.snapshot(lastPingMs), liveFps, lastBoostBanner)
                }
            }
        )
        currentIsLandscape = isCurrentlyLandscape()
        menuParams = createOverlayLayoutParams(
            width = computeMenuWidthPx(currentIsLandscape),
            height = WindowManager.LayoutParams.WRAP_CONTENT,
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL,
            x = 0,
            y = (6 * density).roundToInt(),
            touchable = true
        )
    }

    private fun isCurrentlyLandscape(): Boolean {
        val dm = resources.displayMetrics
        return dm.widthPixels > dm.heightPixels
    }

    private fun computeMenuWidthPx(isLandscape: Boolean): Int {
        val dm = resources.displayMetrics
        val density = dm.density
        val targetMax = if (isLandscape) (560 * density).roundToInt() else (360 * density).roundToInt()
        val margin = (20 * density).roundToInt()
        return (dm.widthPixels - margin).coerceAtMost(targetMax).coerceAtLeast((280 * density).roundToInt())
    }

    private fun readBrightnessRatio(): Float {
        val raw = runCatching {
            Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, 140)
        }.getOrDefault(140)
        return (raw / 255f).coerceIn(0f, 1f)
    }

    private fun applySystemBrightness(ratio: Float) {
        if (!Settings.System.canWrite(this)) {
            if (!brightnessPromptShown) {
                brightnessPromptShown = true
                lastBoostBanner = "Permita alterar configurações para controle de brilho"
                runCatching {
                    val intent = Intent(
                        Settings.ACTION_MANAGE_WRITE_SETTINGS,
                        Uri.parse("package:$packageName")
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(intent)
                }
            }
            return
        }
        runCatching {
            Settings.System.putInt(
                contentResolver,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
            )
            val valInt = (ratio.coerceIn(0.02f, 1f) * 255f).roundToInt().coerceIn(5, 255)
            Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, valInt)
        }
    }

    private fun audioPresetLookup(label: String): List<Int> {
        return AudioPresetType.entries
            .firstOrNull { it.label == label }?.bandLevels
            ?: AudioPresetType.FOOTSTEPS.bandLevels
    }

    private fun snapBubbleToNearestEdge() {
        val params = bubbleParams ?: return
        val view = bubbleView ?: return
        val dm = resources.displayMetrics
        val density = dm.density
        val viewW = view.width.takeIf { it > 0 } ?: (110 * density).roundToInt()
        val viewH = view.height.takeIf { it > 0 } ?: (42 * density).roundToInt()
        val maxX = (dm.widthPixels - viewW).coerceAtLeast(0)
        val safeMarginY = (12 * density).roundToInt()
        val maxY = (dm.heightPixels - viewH - safeMarginY).coerceAtLeast(safeMarginY)

        val centerX = params.x + viewW / 2f
        val topSnapZoneY = (44 * density)
        val isTopCenter = params.y <= topSnapZoneY &&
            centerX >= dm.widthPixels * 0.25f &&
            centerX <= dm.widthPixels * 0.75f

        val targetEdge: BubbleDockEdge
        val targetX: Int
        val targetY: Int
        if (isTopCenter) {
            targetEdge = BubbleDockEdge.TOP
            targetX = ((dm.widthPixels - viewW) / 2).coerceIn(0, maxX)
            targetY = 0
        } else if (centerX < dm.widthPixels / 2f) {
            targetEdge = BubbleDockEdge.LEFT
            targetX = 0
            targetY = params.y.coerceIn(safeMarginY, maxY)
        } else {
            targetEdge = BubbleDockEdge.RIGHT
            targetX = maxX
            targetY = params.y.coerceIn(safeMarginY, maxY)
        }

        lastDockedEdge = targetEdge
        val startX = params.x
        val startY = params.y
        bubbleSnapAnimator?.cancel()
        bubbleSnapAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 220L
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
        val density = dm.density
        val viewW = view.width.takeIf { it > 0 } ?: (110 * density).roundToInt()
        val viewH = view.height.takeIf { it > 0 } ?: (42 * density).roundToInt()
        val maxX = (dm.widthPixels - viewW).coerceAtLeast(0)
        val safeMarginY = (12 * density).roundToInt()
        val maxY = (dm.heightPixels - viewH - safeMarginY).coerceAtLeast(safeMarginY)

        when (lastDockedEdge) {
            BubbleDockEdge.TOP -> {
                params.x = ((dm.widthPixels - viewW) / 2).coerceIn(0, maxX)
                params.y = 0
            }
            BubbleDockEdge.RIGHT -> {
                params.x = maxX
                params.y = params.y.coerceIn(safeMarginY, maxY)
            }
            else -> {
                params.x = 0
                params.y = params.y.coerceIn(safeMarginY, maxY)
            }
        }
        runCatching { windowManager.updateViewLayout(view, params) }
        viewBuilder.setBubbleDockState(lastDockedEdge, isDragging = false)
    }

    private fun computeMenuDragBounds(view: View, extraAllowancePx: Int = 0): IntArray {
        val dm = resources.displayMetrics
        val density = dm.density
        val viewW = view.width.takeIf { it > 0 } ?: computeMenuWidthPx(currentIsLandscape)
        val viewH = view.height.takeIf { it > 0 } ?: (260 * density).roundToInt()
        val halfSpareX = ((dm.widthPixels - viewW) / 2).coerceAtLeast(0) + extraAllowancePx
        val maxY = (dm.heightPixels - viewH).coerceAtLeast(0) + extraAllowancePx
        val minY = -extraAllowancePx
        return intArrayOf(-halfSpareX, halfSpareX, minY, maxY)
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

    private fun computeDragPanelWidthPx(): Int {
        val dm = resources.displayMetrics
        val density = dm.density
        val isLand = dm.widthPixels > dm.heightPixels
        val targetMax = if (isLand) (310 * density).roundToInt() else (320 * density).roundToInt()
        val margin = (24 * density).roundToInt()
        return (dm.widthPixels - margin).coerceAtMost(targetMax).coerceAtLeast((250 * density).roundToInt())
    }

    private fun computeResolutionPanelWidthPx(): Int {
        val dm = resources.displayMetrics
        val density = dm.density
        val isLand = dm.widthPixels > dm.heightPixels
        val targetMax = if (isLand) (545 * density).roundToInt() else (380 * density).roundToInt()
        val margin = (24 * density).roundToInt()
        return (dm.widthPixels - margin).coerceAtMost(targetMax).coerceAtLeast((280 * density).roundToInt())
    }

    private fun ensureWindowsCreated() {
        val dm = resources.displayMetrics
        val density = dm.density
        if (touchZoneView == null) {
            val state = FloatingOverlayBus.state.value
            touchZoneView = ZayonTouchZoneOverlayView(this).apply {
                visibility = View.GONE
                areaMode = state.touchAreaMode
            }
            val (zoneX, zoneW) = computeTouchZoneBounds(state.touchAreaMode, dm.widthPixels)
            touchZoneParams = createOverlayLayoutParams(
                width = zoneW,
                height = dm.heightPixels,
                gravity = Gravity.TOP or Gravity.START,
                x = zoneX,
                y = 0,
                touchable = false
            )
            runCatching { windowManager.addView(touchZoneView, touchZoneParams) }
        }
        if (bubbleView == null) {
            bubbleView = viewBuilder.createBubbleView()
            lastDockedEdge = BubbleDockEdge.LEFT
            bubbleParams = createOverlayLayoutParams(
                width = WindowManager.LayoutParams.WRAP_CONTENT,
                height = WindowManager.LayoutParams.WRAP_CONTENT,
                gravity = Gravity.TOP or Gravity.START,
                x = 0,
                y = (140 * density).roundToInt(),
                touchable = true
            )
            runCatching { windowManager.addView(bubbleView, bubbleParams) }
            viewBuilder.setBubbleDockState(BubbleDockEdge.LEFT, isDragging = false)
        }
        if (menuView == null) {
            currentIsLandscape = isCurrentlyLandscape()
            menuView = viewBuilder.createMenuView(
                initialBrightnessRatio = readBrightnessRatio(),
                initialVolumeRatio = audioEngine.getMediaVolumeRatio(),
                isLandscape = currentIsLandscape
            ).apply {
                visibility = View.GONE
            }
            runCatching { windowManager.addView(menuView, menuParams) }
        }
        if (crosshairView == null) {
            val sizePx = (64 * density).roundToInt()
            crosshairView = CrosshairOverlayView(this).apply {
                visibility = View.GONE
            }
            crosshairParams = createOverlayLayoutParams(
                width = sizePx,
                height = sizePx,
                gravity = Gravity.CENTER,
                x = 0,
                y = 0,
                touchable = false
            )
            runCatching { windowManager.addView(crosshairView, crosshairParams) }
        }
        if (dragPanelView == null) {
            val state = FloatingOverlayBus.state.value
            val panelW = computeDragPanelWidthPx()
            dragPanelView = viewBuilder.createDragAdjustPanel(
                initialDragPercent = state.dragPercent,
                initialSizeDp = state.dragCircleSizeDp,
                initialOpacity = state.dragCircleOpacity
            ).apply {
                visibility = View.GONE
            }
            dragPanelParams = createOverlayLayoutParams(
                width = panelW,
                height = WindowManager.LayoutParams.WRAP_CONTENT,
                gravity = Gravity.TOP or Gravity.START,
                x = (16 * density).roundToInt(),
                y = ((dm.heightPixels - (260 * density).roundToInt()) / 2).coerceAtLeast((24 * density).roundToInt()),
                touchable = true
            )
            runCatching { windowManager.addView(dragPanelView, dragPanelParams) }
        }
        if (resolutionPanelView == null) {
            val panelW = computeResolutionPanelWidthPx()
            resolutionPanelView = viewBuilder.createResolutionScalePanel().apply {
                visibility = View.GONE
            }
            resolutionPanelParams = createOverlayLayoutParams(
                width = panelW,
                height = WindowManager.LayoutParams.WRAP_CONTENT,
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL,
                x = 0,
                y = (10 * density).roundToInt(),
                touchable = true
            )
            runCatching { windowManager.addView(resolutionPanelView, resolutionPanelParams) }
        }
        if (dragCircleView == null) {
            val state = FloatingOverlayBus.state.value
            val canAssist = canInjectDrag()
            val assistActive = !state.isDragAdjustOpen && state.dragBoostEnabled && state.dragPercent > 0 && canAssist
            lastDragCircleSizeDp = state.dragCircleSizeDp
            lastDragCircleEditable = state.isDragAdjustOpen
            lastDragCircleAssistActive = assistActive
            val sizePx = (state.dragCircleSizeDp * density).roundToInt()
            val defaultX = (dm.widthPixels - sizePx - (64 * density).roundToInt()).coerceAtLeast(0)
            val defaultY = (dm.heightPixels - sizePx - (56 * density).roundToInt()).coerceAtLeast(0)
            val startX = if (state.dragCirclePosX == Int.MIN_VALUE) defaultX else state.dragCirclePosX
            val startY = if (state.dragCirclePosY == Int.MIN_VALUE) defaultY else state.dragCirclePosY

            dragCircleView = ZayonDragCircleView(
                context = this,
                onDragCircle = { dx, dy ->
                    val params = dragCircleParams ?: return@ZayonDragCircleView
                    val view = dragCircleView ?: return@ZayonDragCircleView
                    val curDm = resources.displayMetrics
                    val maxX = (curDm.widthPixels - params.width).coerceAtLeast(0)
                    val maxY = (curDm.heightPixels - params.height).coerceAtLeast(0)
                    params.x = (params.x + dx).coerceIn(0, maxX)
                    params.y = (params.y + dy).coerceIn(0, maxY)
                    runCatching { windowManager.updateViewLayout(view, params) }
                    FloatingOverlayBus.update {
                        it.copy(dragCirclePosX = params.x, dragCirclePosY = params.y)
                    }
                },
                onTriggerDragAssist = { startRawX, startRawY, initialDx, initialDy ->
                    handleDragAssistTrigger(startRawX, startRawY, initialDx, initialDy)
                }
            ).apply {
                visibility = View.GONE
                circleOpacityPercent = state.dragCircleOpacity
                dragPercent = state.dragPercent
                isEditMode = state.isDragAdjustOpen
                isAssistEnabled = assistActive
            }
            dragCircleParams = createOverlayLayoutParams(
                width = sizePx,
                height = sizePx,
                gravity = Gravity.TOP or Gravity.START,
                x = startX.coerceIn(0, (dm.widthPixels - sizePx).coerceAtLeast(0)),
                y = startY.coerceIn(0, (dm.heightPixels - sizePx).coerceAtLeast(0)),
                touchable = state.isDragAdjustOpen || assistActive
            )
            runCatching { windowManager.addView(dragCircleView, dragCircleParams) }
        }
    }

    private fun canInjectDrag(): Boolean {
        return ZayonTouchEngineApi.isAnyInjectionApiReady()
    }

    private fun computeTouchZoneBounds(mode: TouchAreaMode, screenW: Int): Pair<Int, Int> {
        val safeW = screenW.coerceAtLeast(100)
        val half = safeW / 2
        return when (mode) {
            TouchAreaMode.FULL_SCREEN -> 0 to safeW
            TouchAreaMode.LEFT_SIDE -> 0 to half
            TouchAreaMode.RIGHT_SIDE -> half to (safeW - half)
        }
    }

    private fun updateTouchZoneLayoutAndFlags(state: FloatingOverlayState, overlayVisible: Boolean) {
        val view = touchZoneView ?: return
        val params = touchZoneParams ?: return
        val active = overlayVisible &&
            state.touchZoneApiEnabled &&
            !state.isMenuExpanded &&
            !state.isDragAdjustOpen &&
            !state.isResolutionPanelOpen
        view.areaMode = state.touchAreaMode
        view.showBorder = state.showTouchZoneBorder
        view.visibility = if (active) View.VISIBLE else View.GONE

        val dm = resources.displayMetrics
        val (zoneX, zoneW) = computeTouchZoneBounds(state.touchAreaMode, dm.widthPixels)
        // Always FLAG_NOT_TOUCHABLE so the area HUD never blocks taps, joystick, or camera drag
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
        val assistActive = !isInjectingDrag &&
            !state.isDragAdjustOpen &&
            state.dragBoostEnabled &&
            state.dragPercent > 0 &&
            canInjectDrag()
        val shouldBeTouchable = !isInjectingDrag && (state.isDragAdjustOpen || assistActive)
        circle.isAssistEnabled = assistActive
        val newFlags = if (shouldBeTouchable) {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        } else {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        }
        if (params.flags != newFlags) {
            params.flags = newFlags
            runCatching { windowManager.updateViewLayout(circle, params) }
        }
        lastDragCircleEditable = state.isDragAdjustOpen
        lastDragCircleAssistActive = assistActive
    }

    private fun setOverlaysTemporarilyUntouchable() {
        dragCircleParams?.let { params ->
            dragCircleView?.let { circle ->
                params.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                runCatching { windowManager.updateViewLayout(circle, params) }
            }
        }
    }

    private fun handleDragAssistTrigger(
        startRawX: Float,
        startRawY: Float,
        initialDx: Float,
        initialDy: Float
    ) {
        if (isInjectingDrag || !canInjectDrag()) return
        val state = FloatingOverlayBus.state.value
        if (state.isDragAdjustOpen || !state.dragBoostEnabled || state.dragPercent <= 0) return

        val dm = resources.displayMetrics
        val density = dm.density
        val isIntentionalDownward = initialDy > 14f * density && initialDy > abs(initialDx) * 1.25f

        val endX: Float
        val endY: Float
        val durationMs: Int
        if (isIntentionalDownward) {
            endX = (startRawX + initialDx).coerceIn(12f, dm.widthPixels - 12f)
            endY = (startRawY + initialDy.coerceAtLeast(18f * density)).coerceIn(12f, dm.heightPixels - 12f)
            durationMs = 110
        } else {
            val pctFraction = (state.dragPercent.coerceIn(1, 100) / 100f)
            val liftDp = 48f + pctFraction * 165f
            val clampedY = Math.max(1.0f, Math.min(5.0f, state.sensiY))
            val sensiFactor = 0.85f + (clampedY - 1.0f) * 0.14f
            val liftPx = liftDp * density * sensiFactor
            val upwardExtra = if (initialDy < 0f) (-initialDy * 0.35f).coerceAtMost(38f * density) else 0f
            endY = (startRawY - liftPx - upwardExtra).coerceIn(16f, (startRawY - 18f * density).coerceAtLeast(16f))
            endX = (startRawX + initialDx * 1.25f).coerceIn(16f, dm.widthPixels - 16f)
            durationMs = (195 - (state.dragPercent * 0.55f).roundToInt()).coerceIn(115, 200)
        }

        isInjectingDrag = true
        setOverlaysTemporarilyUntouchable()

        serviceScope.launch {
            try {
                // Allow SurfaceFlinger / InputDispatcher to commit FLAG_NOT_TOUCHABLE before injecting
                delay(18L)
                val injectedViaShizuku = if (ShizukuBridge.status.value.isReady) {
                    ShizukuBridge.injectDragSwipe(startRawX, startRawY, endX, endY, durationMs)
                } else {
                    false
                }
                if (!injectedViaShizuku && ZayonDragAccessibilityService.isReady()) {
                    val done = CompletableDeferred<Unit>()
                    val accepted = ZayonDragAccessibilityService.dispatchDragSwipe(
                        startX = startRawX,
                        startY = startRawY,
                        endX = endX,
                        endY = endY,
                        durationMs = durationMs.toLong()
                    ) {
                        if (!done.isCompleted) done.complete(Unit)
                    }
                    if (accepted) {
                        withTimeoutOrNull(650L) { done.await() }
                    }
                }
                delay(24L)
            } finally {
                isInjectingDrag = false
                val cur = FloatingOverlayBus.state.value
                val overlayVisible = cur.isServiceRunning && (cur.isBubbleVisible || cur.alwaysShowBubble)
                updateTouchZoneLayoutAndFlags(cur, overlayVisible)
                updateDragCircleTouchability(cur)
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        reDockBubbleAfterRotation()
        val dm = resources.displayMetrics
        dragPanelParams?.let { p ->
            dragPanelView?.let { v ->
                p.width = computeDragPanelWidthPx()
                val maxX = (dm.widthPixels - p.width).coerceAtLeast(0)
                val maxY = (dm.heightPixels - (220 * dm.density).roundToInt()).coerceAtLeast(0)
                p.x = p.x.coerceIn(0, maxX)
                p.y = p.y.coerceIn(0, maxY)
                runCatching { windowManager.updateViewLayout(v, p) }
            }
        }
        dragCircleParams?.let { p ->
            dragCircleView?.let { v ->
                val maxX = (dm.widthPixels - p.width).coerceAtLeast(0)
                val maxY = (dm.heightPixels - p.height).coerceAtLeast(0)
                p.x = p.x.coerceIn(0, maxX)
                p.y = p.y.coerceIn(0, maxY)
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
        updateTouchZoneLayoutAndFlags(curState, curVisible)
        val nowLandscape = isCurrentlyLandscape()
        if (nowLandscape != currentIsLandscape && menuView != null) {
            currentIsLandscape = nowLandscape
            menuSnapAnimator?.cancel()
            runCatching { windowManager.removeView(menuView) }
            menuParams = createOverlayLayoutParams(
                width = computeMenuWidthPx(nowLandscape),
                height = WindowManager.LayoutParams.WRAP_CONTENT,
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL,
                x = 0,
                y = (6 * dm.density).roundToInt(),
                touchable = true
            )
            val state = FloatingOverlayBus.state.value
            val overlayVisible = state.isServiceRunning && (state.isBubbleVisible || state.alwaysShowBubble)
            menuView = viewBuilder.createMenuView(
                initialBrightnessRatio = readBrightnessRatio(),
                initialVolumeRatio = audioEngine.getMediaVolumeRatio(),
                isLandscape = nowLandscape
            ).apply {
                visibility = if (overlayVisible && state.isMenuExpanded) View.VISIBLE else View.GONE
            }
            runCatching { windowManager.addView(menuView, menuParams) }

            if (resolutionPanelView != null) {
                runCatching { windowManager.removeView(resolutionPanelView) }
                resolutionPanelParams = createOverlayLayoutParams(
                    width = computeResolutionPanelWidthPx(),
                    height = WindowManager.LayoutParams.WRAP_CONTENT,
                    gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL,
                    x = 0,
                    y = (10 * dm.density).roundToInt(),
                    touchable = true
                )
                resolutionPanelView = viewBuilder.createResolutionScalePanel().apply {
                    visibility = if (overlayVisible && state.isResolutionPanelOpen) View.VISIBLE else View.GONE
                }
                runCatching { windowManager.addView(resolutionPanelView, resolutionPanelParams) }
            }

            viewBuilder.syncState(state, readBrightnessRatio(), audioEngine.getMediaVolumeRatio())
            viewBuilder.updateTelemetry(telemetryEngine.snapshot(lastPingMs), liveFps, lastBoostBanner)
        }
    }

    private fun observeOverlayBus() {
        serviceScope.launch {
            FloatingOverlayBus.state.collect { state ->
                val overlayVisible = state.isServiceRunning && (state.isBubbleVisible || state.alwaysShowBubble)
                bubbleView?.visibility = if (
                    overlayVisible &&
                    !state.isMenuExpanded &&
                    !state.isDragAdjustOpen &&
                    !state.isResolutionPanelOpen
                ) {
                    View.VISIBLE
                } else {
                    View.GONE
                }
                menuView?.visibility = if (overlayVisible && state.isMenuExpanded) {
                    View.VISIBLE
                } else {
                    View.GONE
                }
                dragPanelView?.visibility = if (overlayVisible && state.isDragAdjustOpen) {
                    View.VISIBLE
                } else {
                    View.GONE
                }
                val showRes = overlayVisible && state.isResolutionPanelOpen
                resolutionPanelView?.visibility = if (showRes) View.VISIBLE else View.GONE
                if (!showRes) {
                    setResolutionPanelFocusable(false)
                }
                dragCircleView?.let { circle ->
                    val showCircle = overlayVisible && (state.isDragAdjustOpen || state.dragBoostEnabled)
                    circle.visibility = if (showCircle) View.VISIBLE else View.GONE
                    circle.isEditMode = state.isDragAdjustOpen
                    circle.circleOpacityPercent = state.dragCircleOpacity
                    circle.dragPercent = state.dragPercent

                    val params = dragCircleParams
                    if (params != null && lastDragCircleSizeDp != state.dragCircleSizeDp) {
                        val oldW = params.width
                        val oldH = params.height
                        val newSizePx = (state.dragCircleSizeDp * resources.displayMetrics.density).roundToInt()
                        val dm = resources.displayMetrics
                        val centerX = params.x + oldW / 2
                        val centerY = params.y + oldH / 2
                        params.width = newSizePx
                        params.height = newSizePx
                        params.x = (centerX - newSizePx / 2).coerceIn(0, (dm.widthPixels - newSizePx).coerceAtLeast(0))
                        params.y = (centerY - newSizePx / 2).coerceIn(0, (dm.heightPixels - newSizePx).coerceAtLeast(0))
                        lastDragCircleSizeDp = state.dragCircleSizeDp
                        runCatching { windowManager.updateViewLayout(circle, params) }
                    }
                    updateDragCircleTouchability(state)
                }
                updateTouchZoneLayoutAndFlags(state, overlayVisible)
                crosshairView?.let { reticle ->
                    reticle.visibility = if (overlayVisible && state.crosshairEnabled) {
                        View.VISIBLE
                    } else {
                        View.GONE
                    }
                    reticle.style = state.crosshairStyle
                    reticle.colorInt = state.crosshairColor.colorInt
                    reticle.sizeDp = state.crosshairSizeDp
                }
                viewBuilder.syncState(state, readBrightnessRatio(), audioEngine.getMediaVolumeRatio())
            }
        }
        serviceScope.launch {
            ShizukuBridge.status.collect {
                val cur = FloatingOverlayBus.state.value
                val overlayVisible = cur.isServiceRunning && (cur.isBubbleVisible || cur.alwaysShowBubble)
                updateTouchZoneLayoutAndFlags(cur, overlayVisible)
                updateDragCircleTouchability(cur)
                viewBuilder.syncState(
                    cur,
                    readBrightnessRatio(),
                    audioEngine.getMediaVolumeRatio()
                )
            }
        }
        serviceScope.launch {
            ZayonDragAccessibilityService.isConnected.collect {
                val cur = FloatingOverlayBus.state.value
                val overlayVisible = cur.isServiceRunning && (cur.isBubbleVisible || cur.alwaysShowBubble)
                updateTouchZoneLayoutAndFlags(cur, overlayVisible)
                updateDragCircleTouchability(cur)
                viewBuilder.syncState(
                    cur,
                    readBrightnessRatio(),
                    audioEngine.getMediaVolumeRatio()
                )
            }
        }
    }

    private fun startChoreographer() {
        choreographerRunning = true
        Choreographer.getInstance().postFrameCallback(frameCallback)
    }

    private fun startTelemetryLoop() {
        serviceScope.launch {
            var pingCounter = 0
            while (isActive) {
                val state = FloatingOverlayBus.state.value
                val overlayVisible = state.isServiceRunning && (state.isBubbleVisible || state.alwaysShowBubble)
                if (overlayVisible) {
                    if (pingCounter % 3 == 0) {
                        lastPingMs = pingEngine.measureLatency().latencyMs
                    }
                    pingCounter++
                    val snap = telemetryEngine.snapshot(lastPingMs)
                    viewBuilder.updateTelemetry(snap, liveFps, lastBoostBanner)
                }
                delay(1500L)
            }
        }
    }

    private fun setResolutionPanelFocusable(focusable: Boolean) {
        val params = resolutionPanelParams ?: return
        val view = resolutionPanelView ?: return
        val nextFlags = if (focusable) {
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        } else {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        }
        if (params.flags != nextFlags) {
            params.flags = nextFlags
            runCatching { windowManager.updateViewLayout(view, params) }
        }
    }

    @Suppress("DEPRECATION")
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
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        } else {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        }
        return WindowManager.LayoutParams(width, height, type, flags, PixelFormat.TRANSLUCENT).apply {
            this.gravity = gravity
            this.x = x
            this.y = y
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        bubbleSnapAnimator?.cancel()
        menuSnapAnimator?.cancel()
        choreographerRunning = false
        Choreographer.getInstance().removeFrameCallback(frameCallback)
        FloatingOverlayBus.update {
            it.copy(
                isServiceRunning = false,
                isBubbleVisible = false,
                alwaysShowBubble = false,
                isMenuExpanded = false,
                isDragAdjustOpen = false,
                isResolutionPanelOpen = false,
                crosshairEnabled = false
            )
        }
        touchZoneView?.let { runCatching { windowManager.removeView(it) } }
        bubbleView?.let { runCatching { windowManager.removeView(it) } }
        menuView?.let { runCatching { windowManager.removeView(it) } }
        crosshairView?.let { runCatching { windowManager.removeView(it) } }
        dragPanelView?.let { runCatching { windowManager.removeView(it) } }
        resolutionPanelView?.let { runCatching { windowManager.removeView(it) } }
        dragCircleView?.let { runCatching { windowManager.removeView(it) } }
        serviceScope.cancel()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
