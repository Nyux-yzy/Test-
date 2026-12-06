package com.example.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Choreographer
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.PreferencesRepository
import com.example.engine.AudioEqualizerEngine
import com.example.engine.DeviceTelemetryEngine
import com.example.engine.NetworkPingEngine
import com.example.shizuku.ShizukuBridge
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class ZayonFloatingService : Service() {

    companion object {
        const val ACTION_START = "com.example.overlay.ACTION_START"
        const val ACTION_STOP = "com.example.overlay.ACTION_STOP"
        const val ACTION_EXPAND = "com.example.overlay.ACTION_EXPAND"
        private const val CHANNEL_ID = "zayon_floating_hud"
        private const val NOTIFICATION_ID = 4102

        fun start(context: Context, startExpanded: Boolean = false) {
            val intent = Intent(context, ZayonFloatingService::class.java).apply {
                action = if (startExpanded) ACTION_EXPAND else ACTION_START
            }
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

    private var bubbleView: View? = null
    private var menuView: View? = null
    private var crosshairView: CrosshairOverlayView? = null

    private var bubbleParams: WindowManager.LayoutParams? = null
    private var menuParams: WindowManager.LayoutParams? = null
    private var crosshairParams: WindowManager.LayoutParams? = null

    private var liveFps: Int = 60
    private var lastPingMs: Int? = null
    private var lastBoostBanner: String? = null
    private var choreographerRunning = false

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
        observeOverlayBus()

        serviceScope.launch {
            val savedX = preferencesRepository.sensiX.first()
            val savedY = preferencesRepository.sensiY.first()
            val savedScale = preferencesRepository.reducedGraphicsScale.first()
            val firstPinnedPkg = com.example.data.local.ZayonDatabase
                .getInstance(applicationContext)
                .gameProfileDao()
                .observePinnedGames()
                .first()
                .firstOrNull()
                ?.packageName
                .orEmpty()
            FloatingOverlayBus.update { cur ->
                cur.copy(
                    sensiX = savedX,
                    sensiY = savedY,
                    reducedGraphicsScale = savedScale,
                    activeGamePackage = cur.activeGamePackage.ifBlank { firstPinnedPkg }
                )
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                FloatingOverlayBus.update { it.copy(isServiceRunning = false, isMenuExpanded = false, crosshairEnabled = false) }
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_EXPAND -> {
                if (!Settings.canDrawOverlays(this)) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                ensureWindowsCreated()
                FloatingOverlayBus.update { it.copy(isServiceRunning = true, isMenuExpanded = true) }
            }
            else -> {
                if (!Settings.canDrawOverlays(this)) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                ensureWindowsCreated()
                FloatingOverlayBus.update { it.copy(isServiceRunning = true) }
            }
        }
        return START_STICKY
    }

    private fun startForegroundWithType() {
        val notification = buildNotification()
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

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Menu Flutuante Zayon",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Mantém o painel flutuante e telemetria ativos sobre os jogos"
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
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
            .setContentText("Toque na bolha flutuante para abrir o painel tático")
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(0, "Encerrar", stopIntent)
            .build()
    }

    private fun initViewBuilder() {
        val density = resources.displayMetrics.density
        viewBuilder = FloatingModMenuViewBuilder(
            context = this,
            onDragBubble = { dx, dy ->
                val params = bubbleParams ?: return@FloatingModMenuViewBuilder
                val view = bubbleView ?: return@FloatingModMenuViewBuilder
                params.x += dx
                params.y += dy
                runCatching { windowManager.updateViewLayout(view, params) }
            },
            onTapBubble = {
                FloatingOverlayBus.update { it.copy(isMenuExpanded = true) }
            },
            onDragMenu = { dx, dy ->
                val params = menuParams ?: return@FloatingModMenuViewBuilder
                val view = menuView ?: return@FloatingModMenuViewBuilder
                params.x += dx
                params.y += dy
                runCatching { windowManager.updateViewLayout(view, params) }
            },
            onMinimize = {
                FloatingOverlayBus.update { it.copy(isMenuExpanded = false) }
            },
            onCloseService = {
                FloatingOverlayBus.update {
                    it.copy(isServiceRunning = false, isMenuExpanded = false, crosshairEnabled = false)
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
                val maxSensi = if (ShizukuBridge.status.value.isReady) 5.0f else 3.0f
                val clampedX = x.coerceIn(0.5f, maxSensi)
                val clampedY = y.coerceIn(0.5f, maxSensi)
                FloatingOverlayBus.update { it.copy(sensiX = clampedX, sensiY = clampedY) }
                serviceScope.launch {
                    preferencesRepository.setSensiXY(clampedX, clampedY)
                }
            },
            onApplyShizukuSensi = {
                serviceScope.launch {
                    val cur = FloatingOverlayBus.state.value
                    val msg = ShizukuBridge.applyHighSensitivity(cur.sensiX, cur.sensiY, cur.touchBoostEnabled)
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
                    FloatingOverlayBus.update { it.copy(sensiX = 1.0f, sensiY = 1.0f, reducedGraphicsScale = 1.0f) }
                    preferencesRepository.setSensiXY(1.0f, 1.0f)
                    preferencesRepository.setReducedGraphicsScale(1.0f)
                    lastBoostBanner = msg
                    viewBuilder.updateTelemetry(telemetryEngine.snapshot(lastPingMs), liveFps, lastBoostBanner)
                }
            },
            onSelectReducedGraphics = { scaleFactor ->
                FloatingOverlayBus.update { it.copy(reducedGraphicsScale = scaleFactor) }
                serviceScope.launch {
                    val cur = FloatingOverlayBus.state.value
                    preferencesRepository.setReducedGraphicsScale(scaleFactor)
                    val msg = ShizukuBridge.applyReducedGraphics(
                        packageName = cur.activeGamePackage,
                        scaleFactor = scaleFactor,
                        performanceMode = cur.performanceMode != "Economia"
                    )
                    lastBoostBanner = msg
                    viewBuilder.updateTelemetry(telemetryEngine.snapshot(lastPingMs), liveFps, lastBoostBanner)
                }
            },
            onRequestShizukuPermission = {
                ShizukuBridge.requestPermission()
                val msg = ShizukuBridge.status.value.lastCommandResult ?: "Solicitação Shizuku enviada"
                lastBoostBanner = msg
                viewBuilder.updateTelemetry(telemetryEngine.snapshot(lastPingMs), liveFps, lastBoostBanner)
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
                    val preset = AudioPresetTypeSafeLookup(FloatingOverlayBus.state.value.audioPresetLabel)
                    audioEngine.playTestFootstepCue(preset)
                }
            }
        )
        val widthPx = (304 * density).roundToInt()
        menuParams = createOverlayLayoutParams(
            width = widthPx,
            height = WindowManager.LayoutParams.WRAP_CONTENT,
            gravity = Gravity.CENTER,
            x = 0,
            y = 0,
            touchable = true
        )
    }

    private fun AudioPresetTypeSafeLookup(label: String): List<Int> {
        return com.example.data.model.AudioPresetType.entries
            .firstOrNull { it.label == label }?.bandLevels
            ?: com.example.data.model.AudioPresetType.FOOTSTEPS.bandLevels
    }

    private fun ensureWindowsCreated() {
        val density = resources.displayMetrics.density
        if (bubbleView == null) {
            bubbleView = viewBuilder.createBubbleView()
            bubbleParams = createOverlayLayoutParams(
                width = WindowManager.LayoutParams.WRAP_CONTENT,
                height = WindowManager.LayoutParams.WRAP_CONTENT,
                gravity = Gravity.TOP or Gravity.START,
                x = (16 * density).roundToInt(),
                y = (140 * density).roundToInt(),
                touchable = true
            )
            runCatching { windowManager.addView(bubbleView, bubbleParams) }
        }
        if (menuView == null) {
            menuView = viewBuilder.createMenuView(audioEngine.getMediaVolumeRatio()).apply {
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
    }

    private fun observeOverlayBus() {
        serviceScope.launch {
            FloatingOverlayBus.state.collect { state ->
                bubbleView?.visibility = if (state.isServiceRunning && !state.isMenuExpanded) {
                    View.VISIBLE
                } else {
                    View.GONE
                }
                menuView?.visibility = if (state.isServiceRunning && state.isMenuExpanded) {
                    View.VISIBLE
                } else {
                    View.GONE
                }
                crosshairView?.let { reticle ->
                    reticle.visibility = if (state.isServiceRunning && state.crosshairEnabled) {
                        View.VISIBLE
                    } else {
                        View.GONE
                    }
                    reticle.style = state.crosshairStyle
                    reticle.colorInt = state.crosshairColor.colorInt
                    reticle.sizeDp = state.crosshairSizeDp
                }
                viewBuilder.syncState(state, audioEngine.getMediaVolumeRatio())
            }
        }
        serviceScope.launch {
            ShizukuBridge.status.collect {
                viewBuilder.syncState(FloatingOverlayBus.state.value, audioEngine.getMediaVolumeRatio())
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
                if (pingCounter % 3 == 0) {
                    lastPingMs = pingEngine.measureLatency().latencyMs
                }
                pingCounter++
                val snap = telemetryEngine.snapshot(lastPingMs)
                viewBuilder.updateTelemetry(snap, liveFps, lastBoostBanner)
                delay(1500L)
            }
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
        choreographerRunning = false
        Choreographer.getInstance().removeFrameCallback(frameCallback)
        FloatingOverlayBus.update {
            it.copy(isServiceRunning = false, isMenuExpanded = false, crosshairEnabled = false)
        }
        bubbleView?.let { runCatching { windowManager.removeView(it) } }
        menuView?.let { runCatching { windowManager.removeView(it) } }
        crosshairView?.let { runCatching { windowManager.removeView(it) } }
        serviceScope.cancel()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
