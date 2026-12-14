package com.example.shizuku

import android.os.SystemClock
import android.view.InputDevice
import android.view.InputEvent
import android.view.MotionEvent
import com.example.BuildConfig
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.system.exitProcess

class NexoraPrivilegedService : INexoraPrivilegedService.Stub() {

    private val packageRegex = Regex("^[a-zA-Z0-9._]+$")
    private var recordingProcess: Process? = null
    private var recordingOutputPath: String? = null

    // State shared by the manual touch calibration entry points
    @Volatile private var curSensiX: Float = 1.25f
    @Volatile private var curSensiY: Float = 1.45f
    @Volatile private var curSensiEnabled: Boolean = true
    @Volatile private var curAcceleration: Boolean = true
    @Volatile private var curTouchBoost: Boolean = true
    @Volatile private var curCurveMode: Int = 0
    @Volatile private var curCurveMidX: Float = 1.25f
    @Volatile private var curCurveMidY: Float = 1.45f
    @Volatile private var curCurveSmoothing: Int = 15
    @Volatile private var curCurveDeadzonePx: Float = 0.0f
    @Volatile private var cachedTouchDeviceId: Int = -1
    @Volatile private var lastAppliedCalibrationKey: String = ""
    @Volatile private var lastAppliedPointerSpeed: Int = 0
    @Volatile private var lastAppliedSpeedOut: String = "OK"

    override fun syncTouchMotor(width: Int, height: Int, rotation: Int, enabled: Boolean, sx: Float, sy: Float, infiniteY: Boolean): String =
        NexoraTouchMotorBridge.sync(width, height, rotation, enabled, sx, sy, infiniteY)

    override fun destroy() {
        synchronized(this) { restoreGraphics() }
        NexoraTouchMotorBridge.stop()
        stopRecordingInternal()
        exitProcess(0)
    }

    override fun applyTouchSensitivity(
        sensiX: Float,
        sensiY: Float,
        touchBoost: Boolean
    ): String {
        curSensiX = sensiX.coerceIn(0.5f, 20.0f)
        curSensiY = sensiY.coerceIn(0.5f, 20.0f)
        curSensiEnabled = true
        curTouchBoost = touchBoost
        val (pointerSpeed, outSpeed) = applyUnifiedTouchCalibration()
        val xFmt = String.format(Locale.US, "%.2f", curSensiX)
        val yFmt = String.format(Locale.US, "%.2f", curSensiY)
        return "Sensi X:${xFmt}x Y:${yFmt}x • Ponteiro $pointerSpeed/7 + Resposta Tátil ($outSpeed)"
    }

    override fun applyDragCurve(
        sensiX: Float,
        sensiY: Float,
        dragEnabled: Boolean,
        dragIntensity: Float,
        touchBoost: Boolean
    ): String {
        return applyTouchProfile(
            sensiX = sensiX,
            sensiY = sensiY,
            sensiEnabled = curSensiEnabled,
            acceleration = curAcceleration,
            dragEnabled = dragEnabled,
            dragIntensity = dragIntensity,
            touchBoost = touchBoost
        )
    }

    override fun applyTouchProfile(
        sensiX: Float,
        sensiY: Float,
        sensiEnabled: Boolean,
        acceleration: Boolean,
        dragEnabled: Boolean,
        dragIntensity: Float,
        touchBoost: Boolean
    ): String {
        curSensiX = sensiX.coerceIn(0.5f, 20.0f)
        curSensiY = sensiY.coerceIn(0.5f, 20.0f)
        curSensiEnabled = sensiEnabled
        curAcceleration = acceleration
        curTouchBoost = touchBoost

        if (!curSensiEnabled) {
            resetTouchSensitivity()
            return "Sensi desativada • Toque nativo 1.00x"
        }

        val (pointerSpeed, outSpeed) = applyUnifiedTouchCalibration()

        val xFmt = String.format(Locale.US, "%.2f", curSensiX)
        val yFmt = String.format(Locale.US, "%.2f", curSensiY)
        val accelTag = if (curAcceleration) "Acel. ON" else "1:1 Raw"
        return "Sensi X:${xFmt}x Y:${yFmt}x • Ponteiro $pointerSpeed/7 • $accelTag ($outSpeed)"
    }

    override fun injectDragSwipe(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        durationMs: Int
    ): String {
        val safeDuration = durationMs.coerceIn(70, 420)
        val moveDur = (safeDuration * 0.78f).roundToInt().coerceIn(55, 280)
        val holdDur = (safeDuration - moveDur).coerceIn(25, 140)
        return injectDragSwipeHold(startX, startY, endX, endY, moveDur, holdDur, 0)
    }

    override fun injectDragSwipeHold(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        moveDurationMs: Int,
        holdDurationMs: Int,
        initialDelayMs: Int
    ): String {
        val safeMove = moveDurationMs.coerceIn(50, 320)
        val safeHold = holdDurationMs.coerceIn(0, 350)
        val safeDelay = initialDelayMs.coerceIn(0, 300)
        val downTime = SystemClock.uptimeMillis()
        val downOk = injectTouchMotionEvent(downTime, downTime, MotionEvent.ACTION_DOWN, startX, startY)
        if (!downOk) {
            val out = execCommand(
                listOf(
                    "input",
                    "swipe",
                    startX.roundToInt().toString(),
                    startY.roundToInt().toString(),
                    endX.roundToInt().toString(),
                    endY.roundToInt().toString(),
                    (safeMove + safeHold).coerceIn(70, 500).toString()
                )
            )
            if (isShellPermissionDenied(out)) return "DENIED:$out"
            return "SHELL:$out"
        }

        if (safeDelay > 0) {
            var remainingDelay = safeDelay
            while (remainingDelay > 0) {
                val chunk = remainingDelay.coerceAtMost(45)
                SystemClock.sleep(chunk.toLong())
                remainingDelay -= chunk
                if (remainingDelay > 0) {
                    injectTouchMotionEvent(downTime, SystemClock.uptimeMillis(), MotionEvent.ACTION_MOVE, startX, startY)
                }
            }
        }

        val steps = 16
        val stepDelayMs = (safeMove / steps).coerceAtLeast(3).toLong()
        for (i in 1..steps) {
            SystemClock.sleep(stepDelayMs)
            val t = i.toFloat() / steps.toFloat()
            val inv = 1f - t
            val easedY = 1f - inv * inv * inv
            val easedX = 1f - inv * inv
            val curX = startX + (endX - startX) * easedX
            val curY = startY + (endY - startY) * easedY
            injectTouchMotionEvent(downTime, SystemClock.uptimeMillis(), MotionEvent.ACTION_MOVE, curX, curY)
        }

        if (safeHold > 0) {
            var remainingHold = safeHold
            while (remainingHold > 0) {
                val chunk = remainingHold.coerceAtMost(40)
                SystemClock.sleep(chunk.toLong())
                remainingHold -= chunk
                injectTouchMotionEvent(downTime, SystemClock.uptimeMillis(), MotionEvent.ACTION_MOVE, endX, endY)
            }
        }

        injectTouchMotionEvent(downTime, SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, endX, endY)
        return "OK"
    }

    override fun setStableAimTuning(enabled: Boolean, stablePercent: Int): String = "DESATIVADO"

    override fun updateSensitivityCurve(
        curveMode: Int,
        midX: Float,
        midY: Float,
        smoothing: Int,
        deadzonePx: Float
    ): String {
        curCurveMode = curveMode.coerceIn(0, 3)
        curCurveMidX = midX.coerceIn(0.5f, 20.0f)
        curCurveMidY = midY.coerceIn(0.5f, 20.0f)
        curCurveSmoothing = smoothing.coerceIn(0, 100)
        curCurveDeadzonePx = deadzonePx.coerceIn(0f, 4f)

        return "OK"
    }

    private fun findTouchscreenDeviceId(): Int {
        if (cachedTouchDeviceId >= 0) return cachedTouchDeviceId
        val found = runCatching {
            val ids = InputDevice.getDeviceIds()
            ids.firstOrNull { id ->
                val dev = InputDevice.getDevice(id)
                dev != null && dev.supportsSource(InputDevice.SOURCE_TOUCHSCREEN)
            } ?: 0
        }.getOrDefault(0)
        cachedTouchDeviceId = found
        return found
    }

    private fun injectTouchMotionEvent(
        downTime: Long,
        eventTime: Long,
        action: Int,
        x: Float,
        y: Float
    ): Boolean {
        val props = arrayOf(
            MotionEvent.PointerProperties().apply {
                id = 0
                toolType = MotionEvent.TOOL_TYPE_FINGER
            }
        )
        val coords = arrayOf(
            MotionEvent.PointerCoords().apply {
                this.x = x
                this.y = y
                pressure = if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) 0f else 1f
                size = 0.5f
            }
        )
        val event = MotionEvent.obtain(
            downTime,
            eventTime,
            action,
            1,
            props,
            coords,
            0,
            0,
            1.0f,
            1.0f,
            findTouchscreenDeviceId(),
            0,
            InputDevice.SOURCE_TOUCHSCREEN,
            0
        )
        runCatching {
            MotionEvent::class.java.getMethod("setDisplayId", Int::class.javaPrimitiveType)
                .invoke(event, 0)
        }
        return try {
            injectInputEventReflect(event)
        } finally {
            event.recycle()
        }
    }

    private fun injectInputEventReflect(event: MotionEvent): Boolean {
        val candidates = listOf(
            "android.hardware.input.InputManagerGlobal",
            "android.hardware.input.InputManager"
        )
        for (clsName in candidates) {
            val ok = runCatching {
                val cls = Class.forName(clsName)
                val instance = cls.getMethod("getInstance").invoke(null) ?: return@runCatching false
                val method = cls.getMethod(
                    "injectInputEvent",
                    InputEvent::class.java,
                    Int::class.javaPrimitiveType
                )
                (method.invoke(instance, event, 0) as? Boolean) ?: true
            }.getOrElse { false }
            if (ok) return true
        }
        return false
    }

    private fun isShellPermissionDenied(output: String): Boolean {
        val lower = output.lowercase(Locale.US)
        return lower.contains("securityexception") ||
            lower.contains("permission denial") ||
            lower.contains("inject_events") ||
            lower.startsWith("erro:")
    }

    override fun resetTouchSensitivity(): String {
        NexoraTouchMotorBridge.stop()
        curSensiX = 1.0f
        curSensiY = 1.0f
        curSensiEnabled = false
        curAcceleration = true
        curTouchBoost = false
        lastAppliedCalibrationKey = ""

        val outSpeed = execCommand(listOf("settings", "put", "system", "pointer_speed", "0"))
        execCommand(listOf("settings", "put", "system", "tap_timeout", "100"))
        execCommand(listOf("settings", "put", "system", "long_press_timeout", "400"))
        execCommand(listOf("settings", "put", "secure", "long_press_timeout", "400"))
        execCommand(listOf("settings", "put", "secure", "multi_press_timeout", "300"))
        execCommand(listOf("settings", "delete", "system", "touch_slop"))
        execCommand(listOf("setprop", "view.touch_slop", "8"))
        execCommand(listOf("settings", "put", "secure", "touch_sensitivity_mode", "0"))
        execCommand(listOf("settings", "put", "system", "touch_sensitivity", "0"))
        execCommand(listOf("settings", "put", "system", "glove_mode", "0"))
        execCommand(listOf("setprop", "windowsmgr.max_events_per_sec", "120"))
        execCommand(listOf("setprop", "debug.input.touch_resampling", "1"))
        execCommand(listOf("cmd", "device_config", "put", "input_native_boot", "deep_press_enabled", "true"))
        execCommand(listOf("setprop", "touch.pressure.scale", "1.0"))
        execCommand(listOf("setprop", "touch.size.scale", "1.0"))
        execCommand(listOf("cmd", "power", "set-fixed-performance-mode-enabled", "false"))
        return "Sensi restaurada ao padrão (Ponteiro 0 • $outSpeed)"
    }

    override fun getForegroundPackage(): String {
        return detectRawForegroundPackage().orEmpty()
    }

    private fun applyUnifiedTouchCalibration(): Pair<Int, String> {
        val calKey = "$curSensiEnabled:$curSensiX:$curSensiY:$curCurveMidX:$curCurveMidY:" +
            "$curAcceleration:$curTouchBoost"
        if (calKey == lastAppliedCalibrationKey) {
            return lastAppliedPointerSpeed to lastAppliedSpeedOut
        }


        execCommand(listOf("setprop", "debug.input.touch_resampling", if (curAcceleration) "1" else "0"))
        execCommand(listOf("cmd", "device_config", "put", "input_native_boot", "deep_press_enabled", "true"))

        // Always keep pressure and size scales neutral so touchscreens do not misclassify fingers
        execCommand(listOf("setprop", "touch.pressure.scale", "1.0"))
        execCommand(listOf("setprop", "touch.size.scale", "1.0"))

        val baseX = if (curSensiEnabled) curSensiX.coerceIn(0.5f, 20.0f) else 1.0f
        val baseY = if (curSensiEnabled) curSensiY.coerceIn(0.5f, 20.0f) else 1.0f
        val midAvg = ((curCurveMidX + curCurveMidY) * 0.5f).coerceIn(0.5f, 20.0f)
        val peak = maxOf(baseX, baseY)
        val avg = (baseX + baseY) / 2f
        val curveBlend = if (curSensiEnabled) midAvg * 0.25f + avg * 0.35f + peak * 0.40f else avg * 0.45f + peak * 0.55f
        val weighted = curveBlend.coerceIn(0.5f, 20.0f)

        val basePointerSpeed = when {
            weighted < 1.0f -> ((weighted - 1.0f) * 10f).roundToInt().coerceIn(-5, -1)
            weighted <= 1.25f -> 1
            weighted <= 1.75f -> 2
            weighted <= 2.35f -> 3
            weighted <= 3.05f -> 4
            weighted <= 3.85f -> 5
            weighted <= 4.55f -> 6
            else -> 7
        }
        val pointerSpeed = basePointerSpeed.coerceIn(-7, 7)

        val outSpeed = execCommand(
            listOf("settings", "put", "system", "pointer_speed", pointerSpeed.toString())
        )

        val coordinatedSlop = when {
            weighted < 1.0f -> (8f + (1.0f - weighted) * 8f).roundToInt().coerceIn(8, 14)
            else -> (8f / (1f + (weighted - 1.0f).coerceAtLeast(0f) * 0.25f)).roundToInt().coerceIn(4, 8)
        }
        execCommand(listOf("settings", "put", "system", "touch_slop", coordinatedSlop.toString()))
        execCommand(listOf("setprop", "view.touch_slop", coordinatedSlop.toString()))

        if (weighted < 1.0f && !curTouchBoost) {
            val slowTap = (100f + (1.0f - weighted) * 50f).roundToInt().coerceIn(100, 140)
            execCommand(listOf("settings", "put", "system", "tap_timeout", slowTap.toString()))
            execCommand(listOf("settings", "put", "secure", "touch_sensitivity_mode", "0"))
            execCommand(listOf("settings", "put", "system", "touch_sensitivity", "0"))
            execCommand(listOf("settings", "put", "system", "glove_mode", "0"))
            execCommand(listOf("setprop", "windowsmgr.max_events_per_sec", "180"))
        } else {
            val tapTimeoutMs = (80f / (1f + (weighted - 1.0f).coerceAtLeast(0f) * 0.20f))
                .roundToInt().coerceIn(48, 80)
            execCommand(listOf("settings", "put", "system", "tap_timeout", tapTimeoutMs.toString()))
            execCommand(listOf("settings", "put", "system", "touch_exploration_enabled", "0"))
            execCommand(listOf("settings", "put", "secure", "touch_sensitivity_mode", "1"))
            execCommand(listOf("settings", "put", "system", "touch_sensitivity", "1"))
            execCommand(listOf("setprop", "windowsmgr.max_events_per_sec", "240"))
        }

        lastAppliedCalibrationKey = calKey
        lastAppliedPointerSpeed = pointerSpeed
        lastAppliedSpeedOut = outSpeed
        return pointerSpeed to outSpeed
    }

    private data class DisplayOverrides(val size: String, val density: String)
    private var originalDisplayOverrides: DisplayOverrides? = null

    private fun readDisplayOverrides(): DisplayOverrides {
        val size = runPixelCommand("wm", "size")
        val density = runPixelCommand("wm", "density")
        check(Regex("Physical size: \\d+x\\d+").containsMatchIn(size)) { "Resolução atual indisponível." }
        check(Regex("Physical density: \\d+").containsMatchIn(density)) { "DPI atual indisponível." }
        return DisplayOverrides(
            Regex("Override size: (\\d+x\\d+)").find(size)?.groupValues?.get(1) ?: "reset",
            Regex("Override density: (\\d+)").find(density)?.groupValues?.get(1) ?: "reset"
        )
    }

    @Synchronized
    override fun applyResolutionAndDensity(widthPx: Int, heightPx: Int, densityDpi: Int): String {
        if (widthPx !in 480..4000 || heightPx !in 480..4000 || densityDpi !in 160..800) {
            return "Resolução ou DPI fora dos limites."
        }
        val previous = runCatching { readDisplayOverrides() }
            .getOrElse { return it.message ?: "Não foi possível ler a configuração atual." }
        if (originalDisplayOverrides == null) originalDisplayOverrides = previous
        return try {
            runPixelCommand("wm", "size", "${widthPx}x$heightPx")
            runPixelCommand("wm", "density", densityDpi.toString())
            "OK"
        } catch (error: Exception) {
            val sizeRestored = runCatching { runPixelCommand("wm", "size", previous.size) }.isSuccess
            val densityRestored = runCatching { runPixelCommand("wm", "density", previous.density) }.isSuccess
            if (sizeRestored && densityRestored) {
                error.message ?: "Não foi possível aplicar a resolução."
            } else {
                "RESTAURAR: A aplicação falhou. Use Restaurar para tentar recuperar a configuração."
            }
        }
    }

    @Synchronized
    override fun resetResolutionAndDensity(): String {
        val previous = originalDisplayOverrides ?: DisplayOverrides("reset", "reset")
        val size = runCatching { runPixelCommand("wm", "size", previous.size) }
        val density = runCatching { runPixelCommand("wm", "density", previous.density) }
        if (size.isFailure || density.isFailure) return "Erro ao restaurar resolução ou DPI."
        originalDisplayOverrides = null
        return "Resolução e DPI restaurados"
    }

    override fun injectTap(x: Float, y: Float): String {
        val now = SystemClock.uptimeMillis()
        val downOk = injectTouchMotionEvent(now, now, MotionEvent.ACTION_DOWN, x, y)
        if (downOk) {
            SystemClock.sleep(45L)
            injectTouchMotionEvent(now, SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, x, y)
            return "OK"
        }
        val out = execCommand(listOf("input", "tap", x.roundToInt().toString(), y.roundToInt().toString()))
        if (isShellPermissionDenied(out)) return "DENIED:$out"
        return "SHELL:$out"
    }

    override fun setRefreshRateHz(hz: Int): String {
        val safeHz = hz.coerceIn(30, 240)
        val f = String.format(Locale.US, "%.1f", safeHz.toFloat())
        val r1 = execCommand(listOf("settings", "put", "system", "peak_refresh_rate", f))
        val r2 = execCommand(listOf("settings", "put", "system", "min_refresh_rate", f))
        return "Taxa ${safeHz}Hz aplicada ($r1 / $r2)"
    }

    override fun resetRefreshRate(): String {
        execCommand(listOf("settings", "delete", "system", "peak_refresh_rate"))
        execCommand(listOf("settings", "delete", "system", "min_refresh_rate"))
        return "Taxa de Hz restaurada ao padrão"
    }

    override fun captureScreenshot(outputPath: String?): String {
        val path = outputPath?.takeIf { it.isNotBlank() } ?: return "Caminho inválido"
        val parent = java.io.File(path).parentFile
        if (parent != null && !parent.exists()) {
            execCommand(listOf("mkdir", "-p", parent.absolutePath))
        }
        val out = execCommand(listOf("screencap", "-p", path))
        return if (java.io.File(path).exists()) "OK:$path" else "ERRO:$out"
    }

    override fun startScreenRecording(outputPath: String?): String {
        val path = outputPath?.takeIf { it.isNotBlank() } ?: return "Caminho inválido"
        stopRecordingInternal()
        val output = java.io.File(path)
        val parent = output.parentFile
        if (parent != null && !parent.exists()) {
            execCommand(listOf("mkdir", "-p", parent.absolutePath))
        }
        runCatching { output.delete() }
        return runCatching {
            // Android's shell screenrecord caps recordings at 180 seconds by default.
            // Passing 0 disables that limit on supported Android builds.
            val proc = ProcessBuilder("screenrecord", "--time-limit", "0", path)
                .redirectErrorStream(true)
                .start()
            recordingProcess = proc
            recordingOutputPath = path
            "GRAVANDO:$path"
        }.getOrElse { err ->
            recordingProcess = null
            recordingOutputPath = null
            "ERRO:${err.message ?: "screenrecord falhou"}"
        }
    }

    override fun isScreenRecordingActive(): Boolean {
        val proc = recordingProcess ?: return false
        val active = runCatching { proc.isAlive }.getOrDefault(false)
        if (!active) {
            recordingProcess = null
            // Keep the path until stopScreenRecording() can confirm whether
            // Android finalized the MP4 after stopping by itself.
        }
        return active
    }

    override fun stopScreenRecording(): String {
        val path = stopRecordingInternal()
        val output = path?.let { java.io.File(it) }
        return if (output?.isFile == true && output.length() > 0L) "SALVO:$path" else "ERRO:arquivo de gravação vazio"
    }

    private fun stopRecordingInternal(): String? {
        val proc = recordingProcess
        val path = recordingOutputPath
        recordingProcess = null
        recordingOutputPath = null
        if (proc != null && runCatching { proc.isAlive }.getOrDefault(false)) {
            runCatching {
                // SIGINT lets screenrecord finalize the MP4 container cleanly.
                if (!path.isNullOrBlank()) {
                    // The output path is unique per session; this avoids terminating
                    // another screenrecord process owned by the user.
                    execCommand(listOf("pkill", "-2", "-f", path))
                }
            }
            runCatching {
                if (!proc.waitFor(4, TimeUnit.SECONDS)) {
                    proc.destroy()
                    proc.waitFor(1, TimeUnit.SECONDS)
                }
            }
        }
        return path
    }

    private class GraphicsSession(val pkg: String) {
        val undo = mutableListOf<() -> Unit>()
        var seen = false
        var misses = 0
        var restoring = false
        val deadline = SystemClock.elapsedRealtime() + 45000L
    }

    private var graphics: GraphicsSession? = null
    private val graphicsTimer = java.util.concurrent.Executors.newSingleThreadScheduledExecutor()
    private var graphicsTask: java.util.concurrent.ScheduledFuture<*>? = null

    private fun restoreGraphics(): String {
        val session = graphics ?: return "OK"
        session.restoring = true
        for (index in session.undo.indices.reversed()) {
            try {
                session.undo[index]()
                session.undo.removeAt(index)
            } catch (e: Exception) {
                android.util.Log.w("NexoraGraphics", "Falha ao restaurar " + session.pkg, e)
            }
        }
        if (session.undo.isNotEmpty()) return "Restauração pendente. Verifique o Shizuku."
        graphicsTask?.cancel(false)
        graphicsTask = null
        graphics = null
        return "OK"
    }

    private fun monitorGraphics(session: GraphicsSession) {
        val foreground = runCatching { detectRawForegroundPackage() }.getOrNull()
        synchronized(this) {
            if (graphics !== session) return
            if (session.restoring) { restoreGraphics(); return }
            if (foreground == session.pkg) {
                session.seen = true
                session.misses = 0
            } else if (session.seen) {
                if (++session.misses >= 2) restoreGraphics()
            } else if (SystemClock.elapsedRealtime() >= session.deadline) restoreGraphics()
        }
    }

    @Synchronized override fun endGraphics(pkg: String?): String =
        if (pkg == graphics?.pkg) restoreGraphics() else "OK"

    override fun applyPixel70(packageName: String?): String = beginGraphics(packageName,3,true,true,70)

    @Synchronized override fun beginGraphics(pkg: String?, detail: Int, sharp: Boolean, steps: Boolean, scale: Int): String {
        if (pkg.isNullOrBlank() || !packageRegex.matches(pkg) || pkg == BuildConfig.APPLICATION_ID ||
            detail !in 0..4 || scale !in 30..100 || scale % 10 != 0) return "Configuração inválida"
        val cleanup = restoreGraphics()
        if (cleanup != "OK") return cleanup
        if (detail == 0 && !sharp && !steps && scale == 100) return "OK"
        val session = GraphicsSession(pkg)
        graphics = session
        graphicsTask = graphicsTimer.scheduleWithFixedDelay({ monitorGraphics(session) }, 1, 1, TimeUnit.SECONDS)
        try {
            if (scale < 100) {
                val modes = runPixelCommand("cmd","game","list-modes",pkg).lowercase(Locale.ROOT)
                val prior = Regex("""current (?:game )?mode:\s*(standard|performance|battery|custom)""")
                    .find(modes)?.groupValues?.get(1) ?: error("Modo Leve indisponível para este jogo")
                val configs = runPixelCommand("cmd","game","list-configs",pkg).lowercase(Locale.ROOT)
                val custom = Regex("""game mode:\s*4\b[^\]]*""").find(configs)?.value
                val oldScale = custom?.let {
                    Regex("""scaling(?: factor)?:\s*(-?[0-9.]+)""").find(it)?.groupValues?.get(1)?.toFloatOrNull()
                        ?: error("Escala anterior desconhecida")
                }
                val oldFps = custom?.let { Regex("""fps:\s*([0-9]+)""").find(it)?.groupValues?.get(1)?.toIntOrNull() }
                fun setScale(value: String) {
                    val args = mutableListOf("cmd","game","set","--downscale",value)
                    if (oldFps != null && oldFps > 0) args.addAll(listOf("--fps",oldFps.toString()))
                    args.add(pkg)
                    runPixelCommand(*args.toTypedArray())
                }
                session.undo.add { runPixelCommand("cmd","game","mode",prior,pkg); Unit }
                session.undo.add { setScale(if (oldScale != null && oldScale > 0f) oldScale.toString() else "disable") }
                setScale((scale / 100f).toString())
                runPixelCommand("cmd","game","mode","custom",pkg)
            }
            if (detail > 0 || sharp || steps) {
                val keys = listOf("angle_gl_driver_selection_pkgs","angle_gl_driver_selection_values","angle_egl_features")
                val before = keys.map { runPixelCommand("settings","get","global",it) }
                val columns = before.map { it.angleEntries().toMutableList() }
                val packages = columns[0]
                check(packages.size == columns[1].size) { "Listas ANGLE desalinhadas" }
                val index = packages.indexOf(pkg).let { if (it < 0) packages.size else it }
                if (index == packages.size) { packages.add(pkg); columns[1].add("angle") }
                columns[1][index] = "angle"
                while (columns[2].size <= index) columns[2].add("")
                columns[2][index] = buildList {
                    if (sharp) add("forceNearestFiltering")
                    if (steps) add("forceNearestMipFiltering")
                    if (detail > 0) add("forceTextureLodOffset" + listOf(0,1,2,4,8)[detail])
                }.joinToString(":")
                keys.forEachIndexed { i,key ->
                    val value = columns[i].joinToString(",")
                    if (before[i] != value) {
                        session.undo.add {
                            if (before[i] == "null") runPixelCommand("settings","delete","global",key)
                            else runPixelCommand("settings","put","global",key,before[i])
                            Unit
                        }
                        runPixelCommand("settings","put","global",key,value)
                    }
                }
            }
            runPixelCommand("am","force-stop",pkg)
            return "OK"
        } catch (e: Exception) {
            val result = restoreGraphics()
            return if (result != "OK") result else "Gráficos: " + e.message
        }
    }

    private fun String.angleEntries(): List<String> =
        if (isEmpty() || this == "null") emptyList() else split(',')

    override fun readSessionTouchSetting(key: String): String =
        runPixelCommand("settings", "get", sessionTouchNamespace(key), key)

    override fun writeSessionTouchSetting(key: String, value: String) {
        val namespace = sessionTouchNamespace(key)
        if (value == "null") {
            runPixelCommand("settings", "delete", namespace, key)
        } else {
            require(value.toFloatOrNull()?.isFinite() == true)
            runPixelCommand("settings", "put", namespace, key, value)
        }
        check(readSessionTouchSetting(key) == value) { "O Android não confirmou $key." }
    }

    private fun sessionTouchNamespace(key: String): String = when (key) {
        "long_press_timeout" -> "secure"
        "pointer_speed" -> "system"
        "window_animation_scale", "transition_animation_scale", "animator_duration_scale" -> "global"
        else -> throw IllegalArgumentException("Ajuste de sessão desconhecido.")
    }

    private fun runPixelCommand(vararg args: String): String {
        val process = ProcessBuilder(*args).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().use { it.readText().trim() }
        check(process.waitFor() == 0) { output.ifBlank { "Falha em ${args.first()}." } }
        return output
    }

    override fun forceStopPackage(packageName: String?): String {
        val pkg = resolveTargetPackage(packageName) ?: return "Pacote inválido"
        if (pkg == BuildConfig.APPLICATION_ID) return "Ignorado"
        val out = execCommand(listOf("am", "force-stop", pkg))
        return "Parado $pkg ($out)"
    }

    override fun setSystemAnimationScale(scale: Float): String {
        val safe = scale.coerceIn(0f, 1.5f)
        val arg = String.format(Locale.US, "%.2f", safe)
        execCommand(listOf("settings", "put", "global", "window_animation_scale", arg))
        execCommand(listOf("settings", "put", "global", "transition_animation_scale", arg))
        execCommand(listOf("settings", "put", "global", "animator_duration_scale", arg))
        return "Animação ${arg}x"
    }

    override fun setFixedPerformanceMode(enabled: Boolean): String {
        val valStr = if (enabled) "1" else "0"
        val out = execCommand(listOf("cmd", "power", "set-fixed-performance-mode-enabled", if (enabled) "true" else "false"))
        execCommand(listOf("setprop", "debug.performance.tuning", valStr))
        return "Desempenho fixo: ${if (enabled) "ON" else "OFF"} ($out)"
    }

    override fun setBatterySaverMode(enabled: Boolean): String {
        val out = execCommand(listOf("cmd", "battery", "set-mode", if (enabled) "1" else "0"))
        val out2 = execCommand(listOf("settings", "put", "global", "low_power", if (enabled) "1" else "0"))
        return "Economia de bateria: ${if (enabled) "ON" else "OFF"} ($out / $out2)"
    }

    private fun resolveTargetPackage(packageName: String?): String? {
        val pkg = packageName?.takeIf { it.isNotBlank() } ?: detectForegroundPackage()
        return pkg?.takeIf { it.matches(Regex("[A-Za-z0-9_.]+")) }
    }

    private fun detectForegroundPackage(): String? {
        val raw = detectRawForegroundPackage()
        if (!raw.isNullOrBlank() && raw != BuildConfig.APPLICATION_ID) {
            return raw
        }
        return null
    }

    private fun detectRawForegroundPackage(): String? {
        val dumpsys = execCommand(listOf("dumpsys", "activity", "activities"))
        val patterns = listOf(
            Regex("topResumedActivity=.* ([a-zA-Z0-9._]+)/"),
            Regex("mResumedActivity:.* ([a-zA-Z0-9._]+)/"),
            Regex("mFocusedActivity:.* ([a-zA-Z0-9._]+)/")
        )
        for (pattern in patterns) {
            val match = pattern.find(dumpsys)?.groupValues?.getOrNull(1)
            if (!match.isNullOrBlank() && packageRegex.matches(match)) {
                return match
            }
        }
        val winOut = execCommand(listOf("dumpsys", "window", "displays"))
        val focusMatch = Regex("mCurrentFocus=Window\\{[^\\s]+ u[0-9]+ ([a-zA-Z0-9._]+)/").find(winOut)
            ?.groupValues?.getOrNull(1)
        if (!focusMatch.isNullOrBlank() && packageRegex.matches(focusMatch)) {
            return focusMatch
        }
        return null
    }

    private fun execCommand(args: List<String>): String {
        return runCatching {
            val process = ProcessBuilder(args)
                .redirectErrorStream(true)
                .start()
            val output = BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
                reader.readText().trim()
            }
            val code = process.waitFor()
            if (output.isNotEmpty()) output else if (code == 0) "OK" else "Código $code"
        }.getOrElse { err ->
            "Erro: ${err.message ?: "falha"}"
        }
    }
}
