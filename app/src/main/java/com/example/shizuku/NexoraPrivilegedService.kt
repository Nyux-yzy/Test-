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

    // Unified touch calibration state so Drag, Stable Aim, and Sensi never clobber each other
    @Volatile private var curSensiX: Float = 1.25f
    @Volatile private var curSensiY: Float = 1.45f
    @Volatile private var curSensiEnabled: Boolean = true
    @Volatile private var curAcceleration: Boolean = true
    @Volatile private var curDragEnabled: Boolean = false
    @Volatile private var curDragIntensity: Float = 1.0f
    @Volatile private var curTouchBoost: Boolean = true
    @Volatile private var curStableEnabled: Boolean = false
    @Volatile private var curStablePercent: Int = 0
    @Volatile private var curCurveMode: Int = 0
    @Volatile private var curCurveMidX: Float = 1.25f
    @Volatile private var curCurveMidY: Float = 1.45f
    @Volatile private var curCurveSmoothing: Int = 15
    @Volatile private var curCurveDeadzonePx: Float = 0.0f
    @Volatile private var cachedTouchDeviceId: Int = -1
    @Volatile private var lastAppliedCalibrationKey: String = ""
    @Volatile private var lastAppliedPointerSpeed: Int = 0
    @Volatile private var lastAppliedSpeedOut: String = "OK"

    override fun destroy() {
        stopRecordingInternal()
        exitProcess(0)
    }

    override fun applyTouchSensitivity(
        sensiX: Float,
        sensiY: Float,
        touchBoost: Boolean
    ): String {
        curSensiX = sensiX.coerceIn(0.5f, 5.0f)
        curSensiY = sensiY.coerceIn(0.5f, 5.0f)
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
        curSensiX = sensiX.coerceIn(0.5f, 5.0f)
        curSensiY = sensiY.coerceIn(0.5f, 5.0f)
        curSensiEnabled = sensiEnabled
        curAcceleration = acceleration
        curDragEnabled = dragEnabled
        curDragIntensity = dragIntensity.coerceIn(1.0f, 5.0f)
        curTouchBoost = touchBoost

        if (!curSensiEnabled && !curDragEnabled && !curStableEnabled) {
            resetTouchSensitivity()
            return "Sensi desativada • Toque nativo 1.00x"
        }

        val (pointerSpeed, outSpeed) = applyUnifiedTouchCalibration()

        val xFmt = String.format(Locale.US, "%.2f", curSensiX)
        val yFmt = String.format(Locale.US, "%.2f", curSensiY)
        val accelTag = if (curAcceleration) "Acel. ON" else "1:1 Raw"
        val dragTag = if (curDragEnabled) " • Drag ON" else ""
        val stableTag = if (curStableEnabled && curStablePercent > 0) " • Stable ${curStablePercent}%" else ""
        return "Sensi X:${xFmt}x Y:${yFmt}x • Ponteiro $pointerSpeed/7 • $accelTag$dragTag$stableTag ($outSpeed)"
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

    override fun setStableAimTuning(enabled: Boolean, stablePercent: Int): String {
        curStableEnabled = enabled
        curStablePercent = stablePercent.coerceIn(0, 100)
        if (!curStableEnabled && !curSensiEnabled && !curDragEnabled) {
            lastAppliedCalibrationKey = ""
            execCommand(listOf("settings", "put", "system", "touch_slop", "4"))
            execCommand(listOf("setprop", "view.touch_slop", "4"))
            execCommand(listOf("setprop", "debug.input.touch_resampling", "1"))
            execCommand(listOf("cmd", "device_config", "put", "input_native_boot", "deep_press_enabled", "true"))
            return "Stable Aim desativado"
        }
        applyUnifiedTouchCalibration()
        return if (curStableEnabled && curStablePercent > 0) {
            "Stable Aim ${curStablePercent}% ativo"
        } else {
            "Stable Aim desativado"
        }
    }

    override fun updateNativeTouchMotor(
        screenW: Int,
        screenH: Int,
        rotation: Int,
        dragEnabled: Boolean,
        dragPercent: Int,
        dragCxPx: Float,
        dragCyPx: Float,
        dragRadiusPx: Float,
        stableEnabled: Boolean,
        stablePercent: Int,
        stableDelayMs: Int,
        stableCxPx: Float,
        stableCyPx: Float,
        stableRadiusPx: Float,
        focusEnabled: Boolean,
        focusCxPx: Float,
        focusCyPx: Float,
        focusRadiusPx: Float,
        touchAreaMode: Int,
        sensiEnabled: Boolean,
        sensiAccel: Boolean,
        sensiX: Float,
        sensiY: Float
    ): String {
        curSensiX = sensiX.coerceIn(0.5f, 5.0f)
        curSensiY = sensiY.coerceIn(0.5f, 5.0f)
        curSensiEnabled = sensiEnabled
        curAcceleration = sensiAccel
        curDragEnabled = dragEnabled
        curDragIntensity = 1.0f + (dragPercent.coerceIn(0, 100) / 100f) * 2.0f
        curStableEnabled = stableEnabled
        curStablePercent = stablePercent.coerceIn(0, 100)

        return NexoraTouchMotorBridge.startOrUpdateMotor(
            screenW = screenW,
            screenH = screenH,
            rotation = rotation,
            dragEnabled = dragEnabled,
            dragPercent = dragPercent,
            dragCxPx = dragCxPx,
            dragCyPx = dragCyPx,
            dragRadiusPx = dragRadiusPx,
            stableEnabled = stableEnabled,
            stablePercent = stablePercent,
            stableDelayMs = stableDelayMs,
            stableCxPx = stableCxPx,
            stableCyPx = stableCyPx,
            stableRadiusPx = stableRadiusPx,
            focusEnabled = focusEnabled,
            focusCxPx = focusCxPx,
            focusCyPx = focusCyPx,
            focusRadiusPx = focusRadiusPx,
            touchAreaMode = touchAreaMode,
            sensiEnabled = sensiEnabled,
            sensiAccel = sensiAccel,
            sensiX = curSensiX,
            sensiY = curSensiY
        )
    }

    override fun updateSensitivityCurve(
        curveMode: Int,
        midX: Float,
        midY: Float,
        smoothing: Int,
        deadzonePx: Float
    ): String {
        curCurveMode = curveMode.coerceIn(0, 3)
        curCurveMidX = midX.coerceIn(0.5f, 5.0f)
        curCurveMidY = midY.coerceIn(0.5f, 5.0f)
        curCurveSmoothing = smoothing.coerceIn(0, 100)
        curCurveDeadzonePx = deadzonePx.coerceIn(0f, 4f)

        return NexoraTouchMotorBridge.updateSensitivityCurve(
            curveMode = curCurveMode,
            midX = curCurveMidX,
            midY = curCurveMidY,
            smoothing = curCurveSmoothing,
            deadzonePx = curCurveDeadzonePx
        )
    }

    override fun stopNativeTouchMotor(): String {
        return NexoraTouchMotorBridge.stopMotor()
    }

    override fun getNativeTouchMotorStatus(): String {
        return NexoraTouchMotorBridge.getStatus()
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
        curSensiX = 1.0f
        curSensiY = 1.0f
        curSensiEnabled = false
        curAcceleration = true
        curDragEnabled = false
        curDragIntensity = 1.0f
        curTouchBoost = false
        curStableEnabled = false
        curStablePercent = 0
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

    override fun applyReducedGraphics(
        packageName: String?,
        downscaleFactor: Float,
        performanceMode: Boolean
    ): String {
        val pkg = resolveTargetPackage(packageName).orEmpty()
        val safeScale = downscaleFactor.coerceIn(0.30f, 1.0f)
        val preset = when {
            safeScale <= 0.45f -> "ULTRA_BAIXO"
            safeScale <= 0.76f -> "ULTRA_BAIXO"
            safeScale < 0.99f -> "BAIXO"
            else -> "EQUILIBRADO"
        }
        return NexoraGraphicsMotorBridge.applyOrUpdateGraphicsMotor(
            packageName = pkg,
            presetKey = preset,
            fpsLimit = 0,
            downscaleFactor = safeScale,
            gameModeCode = if (performanceMode) 2 else 1,
            msaa4x = false,
            colorSaturation = 1.0f,
            colorMode = "NATURAL",
            textureLodBias = if (safeScale <= 0.55f) 3.0f else if (safeScale <= 0.80f) 1.5f else 0.0f,
            driverMode = "DEFAULT",
            disableVsync = false,
            crispPixels = true,
            steppedDistance = false,
            forceGpu = safeScale < 0.99f,
            preserveSensiAndHud = true
        )
    }

    override fun resetReducedGraphics(packageName: String?): String {
        val pkg = resolveTargetPackage(packageName).orEmpty()
        val stopped = NexoraGraphicsMotorBridge.stopGraphicsMotor(true)
        if (pkg.isBlank()) {
            return "Motor Gráfico restaurado ($stopped)"
        }
        val r1 = execCommand(listOf("cmd", "game", "downscale", "disable", pkg))
        val r2 = execCommand(listOf("cmd", "game", "mode", "standard", pkg))
        return "Motor Gráfico restaurado em $pkg ($stopped / $r1 / $r2)"
    }

    override fun getGameGraphicsStatus(packageName: String?): String {
        val pkg = resolveTargetPackage(packageName).orEmpty()
        val nativeStatus = NexoraGraphicsMotorBridge.getStatus()
        return if (pkg.isBlank()) nativeStatus else "$nativeStatus | pkg=$pkg"
    }

    override fun getForegroundPackage(): String {
        return detectRawForegroundPackage().orEmpty()
    }

    override fun applyTexturaLeve(
        packageName: String?,
        downscaleFactor: Float,
        crispPixels: Boolean,
        steppedDistance: Boolean,
        performanceMode: Boolean,
        sensiX: Float,
        sensiY: Float,
        touchBoost: Boolean,
        preserveSensiAndHud: Boolean,
        forceGpu: Boolean
    ): String {
        val pkg = resolveTargetPackage(packageName).orEmpty()
        val safeScale = downscaleFactor.coerceIn(0.30f, 1.0f)
        val derivedLod = when {
            safeScale <= 0.45f -> 4.0f
            safeScale <= 0.60f -> 3.0f
            safeScale <= 0.76f -> 2.0f
            safeScale <= 0.88f -> 1.0f
            else -> 0.0f
        }
        val preset = when {
            safeScale <= 0.76f -> "ULTRA_BAIXO"
            safeScale < 0.99f -> "BAIXO"
            else -> "EQUILIBRADO"
        }
        return NexoraGraphicsMotorBridge.applyOrUpdateGraphicsMotor(
            packageName = pkg,
            presetKey = preset,
            fpsLimit = 0,
            downscaleFactor = safeScale,
            gameModeCode = if (performanceMode) 2 else 1,
            msaa4x = false,
            colorSaturation = 1.0f,
            colorMode = "NATURAL",
            textureLodBias = derivedLod,
            driverMode = if (forceGpu) "ANGLE_VULKAN" else "DEFAULT",
            disableVsync = false,
            crispPixels = crispPixels,
            steppedDistance = steppedDistance,
            forceGpu = forceGpu,
            preserveSensiAndHud = preserveSensiAndHud
        )
    }

    override fun forceGpuGraphics(
        packageName: String?,
        lodScale: Float,
        forceAngleVulkan: Boolean,
        performanceMode: Boolean
    ): String {
        val pkg = resolveTargetPackage(packageName).orEmpty()
        val safeScale = lodScale.coerceIn(0.30f, 1.0f)
        val lodBias = when {
            safeScale <= 0.45f -> 4.0f
            safeScale <= 0.60f -> 3.0f
            safeScale <= 0.76f -> 2.0f
            safeScale <= 0.88f -> 1.0f
            else -> 0.0f
        }
        return NexoraGraphicsMotorBridge.applyOrUpdateGraphicsMotor(
            packageName = pkg,
            presetKey = if (safeScale < 0.99f) "BAIXO" else "ALTO",
            fpsLimit = 0,
            downscaleFactor = safeScale,
            gameModeCode = if (performanceMode) 2 else 1,
            msaa4x = false,
            colorSaturation = 1.0f,
            colorMode = "NATURAL",
            textureLodBias = lodBias,
            driverMode = if (forceAngleVulkan) "ANGLE_VULKAN" else "GAME_DRIVER",
            disableVsync = false,
            crispPixels = true,
            steppedDistance = false,
            forceGpu = true,
            preserveSensiAndHud = true
        )
    }

    

    private fun applyUnifiedTouchCalibration(
        downscaleCompensation: Int = 0
    ): Pair<Int, String> {
        val nativeRunning = NexoraTouchMotorBridge.isRunning()
        val calKey = "$nativeRunning:$curSensiEnabled:$curSensiX:$curSensiY:$curCurveMidX:$curCurveMidY:" +
            "$curAcceleration:$curDragEnabled:$curDragIntensity:$curTouchBoost:" +
            "$curStableEnabled:$curStablePercent:$downscaleCompensation"
        if (calKey == lastAppliedCalibrationKey) {
            return lastAppliedPointerSpeed to lastAppliedSpeedOut
        }

        val stableFrac = if (curStableEnabled) (curStablePercent.coerceIn(0, 100) / 100f) else 0f

        // Stable Aim disables linear touch resampling extrapolation when >=35% to eliminate aim jitter/overshoot
        val resamplingVal = when {
            curStableEnabled && curStablePercent >= 35 -> "0"
            curAcceleration || curDragEnabled -> "1"
            else -> "0"
        }
        execCommand(listOf("setprop", "debug.input.touch_resampling", resamplingVal))

        if (curStableEnabled && curStablePercent > 0) {
            execCommand(listOf("cmd", "device_config", "put", "input_native_boot", "deep_press_enabled", "false"))
        } else {
            execCommand(listOf("cmd", "device_config", "put", "input_native_boot", "deep_press_enabled", "true"))
        }

        // Always keep pressure and size scales neutral so touchscreens do not misclassify fingers
        execCommand(listOf("setprop", "touch.pressure.scale", "1.0"))
        execCommand(listOf("setprop", "touch.size.scale", "1.0"))

        if (nativeRunning) {
            // Native kernel-level uinput motor handles all Sensi X/Y, curve, Drag, and Stable Aim math.
            // Keep system pointer_speed at neutral 0 and safe touch thresholds to avoid double scaling or broken taps.
            val outSpeed = execCommand(listOf("settings", "put", "system", "pointer_speed", "0"))
            execCommand(listOf("settings", "put", "system", "touch_slop", "6"))
            execCommand(listOf("setprop", "view.touch_slop", "6"))
            execCommand(listOf("settings", "put", "system", "tap_timeout", "64"))
            execCommand(listOf("setprop", "windowsmgr.max_events_per_sec", "240"))
            lastAppliedCalibrationKey = calKey
            lastAppliedPointerSpeed = 0
            lastAppliedSpeedOut = outSpeed
            return 0 to outSpeed
        }

        val baseX = if (curSensiEnabled) curSensiX.coerceIn(0.5f, 5.0f) else 1.0f
        val baseY = if (curSensiEnabled) curSensiY.coerceIn(0.5f, 5.0f) else 1.0f
        val midAvg = ((curCurveMidX + curCurveMidY) * 0.5f).coerceIn(0.5f, 5.0f)
        val dragMult = if (curDragEnabled) {
            1.0f + ((curDragIntensity - 1.0f).coerceIn(0f, 4f) * 0.35f)
        } else {
            1.0f
        }
        val effectiveY = (baseY * dragMult).coerceIn(0.5f, 5.0f)

        val peak = maxOf(baseX, effectiveY)
        val avg = (baseX + effectiveY) / 2f
        val curveBlend = if (curSensiEnabled) midAvg * 0.25f + avg * 0.35f + peak * 0.40f else avg * 0.45f + peak * 0.55f
        val weighted = curveBlend.coerceIn(0.5f, 5.0f)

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
        val pointerSpeed = (basePointerSpeed + downscaleCompensation).coerceIn(-7, 7)

        val outSpeed = execCommand(
            listOf("settings", "put", "system", "pointer_speed", pointerSpeed.toString())
        )

        val coordinatedSlop = when {
            curStableEnabled && stableFrac > 0f -> (5f + stableFrac * 4f).roundToInt().coerceIn(4, 9)
            weighted < 1.0f -> (8f + (1.0f - weighted) * 8f).roundToInt().coerceIn(8, 14)
            else -> (8f / (1f + (weighted - 1.0f).coerceAtLeast(0f) * 0.25f)).roundToInt().coerceIn(4, 8)
        }
        execCommand(listOf("settings", "put", "system", "touch_slop", coordinatedSlop.toString()))
        execCommand(listOf("setprop", "view.touch_slop", coordinatedSlop.toString()))

        if (weighted < 1.0f && !curDragEnabled && !curTouchBoost) {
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

    override fun getDisplayOverrideStatus(): String {
        val sizeOut = execCommand(listOf("wm", "size"))
        val densityOut = execCommand(listOf("wm", "density"))
        return "size=$sizeOut ; density=$densityOut"
    }

    override fun applyResolutionAndDensity(
        widthPx: Int,
        heightPx: Int,
        densityDpi: Int
    ): String {
        val safeW = widthPx.coerceIn(480, 4096)
        val safeH = heightPx.coerceIn(480, 4096)
        val safeDpi = densityDpi.coerceIn(160, 800)
        val sizeRes = execCommand(listOf("wm", "size", "${safeW}x${safeH}"))
        val densityRes = execCommand(listOf("wm", "density", safeDpi.toString()))
        return "Resolução ${safeW}×${safeH} • ${safeDpi} DPI aplicada ($sizeRes / $densityRes)"
    }

    override fun resetResolutionAndDensity(): String {
        val sizeRes = execCommand(listOf("wm", "size", "reset"))
        val densityRes = execCommand(listOf("wm", "density", "reset"))
        return "Resolução e DPI restaurados ao nativo ($sizeRes / $densityRes)"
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

    override fun applyGraphicsConsole(
        packageName: String?,
        fpsLimit: Int,
        downscaleFactor: Float,
        gameModeCode: Int,
        msaa4x: Boolean,
        colorSaturation: Float,
        colorMode: String?
    ): String {
        return applyFullGraphicsProfile(
            packageName = packageName,
            fpsLimit = fpsLimit,
            downscaleFactor = downscaleFactor,
            gameModeCode = gameModeCode,
            msaa4x = msaa4x,
            colorSaturation = colorSaturation,
            colorMode = colorMode,
            textureLodBias = 0.0f,
            driverMode = "DEFAULT",
            disableVsync = false
        )
    }

    override fun applyFullGraphicsProfile(
        packageName: String?,
        fpsLimit: Int,
        downscaleFactor: Float,
        gameModeCode: Int,
        msaa4x: Boolean,
        colorSaturation: Float,
        colorMode: String?,
        textureLodBias: Float,
        driverMode: String?,
        disableVsync: Boolean
    ): String {
        val pkg = resolveTargetPackage(packageName).orEmpty()
        val drv = driverMode?.takeIf { it.isNotBlank() } ?: "DEFAULT"
        val cMode = colorMode?.takeIf { it.isNotBlank() } ?: "NATURAL"
        return NexoraGraphicsMotorBridge.applyOrUpdateGraphicsMotor(
            packageName = pkg,
            presetKey = if (downscaleFactor < 0.78f) "ULTRA_BAIXO" else if (downscaleFactor < 0.99f) "BAIXO" else "EQUILIBRADO",
            fpsLimit = fpsLimit,
            downscaleFactor = downscaleFactor.coerceIn(0.30f, 1.0f),
            gameModeCode = gameModeCode.coerceIn(1, 3),
            msaa4x = msaa4x,
            colorSaturation = colorSaturation.coerceIn(0.5f, 2.0f),
            colorMode = cMode,
            textureLodBias = textureLodBias.coerceIn(-2.0f, 4.0f),
            driverMode = drv,
            disableVsync = disableVsync,
            crispPixels = true,
            steppedDistance = false,
            forceGpu = drv != "DEFAULT",
            preserveSensiAndHud = true
        )
    }

    override fun updateNativeGraphicsMotor(
        packageName: String?,
        presetKey: String?,
        fpsLimit: Int,
        downscaleFactor: Float,
        gameModeCode: Int,
        msaa4x: Boolean,
        colorSaturation: Float,
        colorMode: String?,
        textureLodBias: Float,
        driverMode: String?,
        disableVsync: Boolean,
        crispPixels: Boolean,
        steppedDistance: Boolean,
        forceGpu: Boolean,
        preserveSensiAndHud: Boolean
    ): String {
        val pkg = resolveTargetPackage(packageName).orEmpty()
        return NexoraGraphicsMotorBridge.applyOrUpdateGraphicsMotor(
            packageName = pkg,
            presetKey = presetKey?.takeIf { it.isNotBlank() } ?: "EQUILIBRADO",
            fpsLimit = fpsLimit,
            downscaleFactor = downscaleFactor.coerceIn(0.30f, 1.0f),
            gameModeCode = gameModeCode.coerceIn(1, 3),
            msaa4x = msaa4x,
            colorSaturation = colorSaturation.coerceIn(0.5f, 2.0f),
            colorMode = colorMode?.takeIf { it.isNotBlank() } ?: "NATURAL",
            textureLodBias = textureLodBias.coerceIn(-2.0f, 4.0f),
            driverMode = driverMode?.takeIf { it.isNotBlank() } ?: "DEFAULT",
            disableVsync = disableVsync,
            crispPixels = crispPixels,
            steppedDistance = steppedDistance,
            forceGpu = forceGpu,
            preserveSensiAndHud = preserveSensiAndHud
        )
    }

    override fun stopNativeGraphicsMotor(restoreSystem: Boolean): String {
        return NexoraGraphicsMotorBridge.stopGraphicsMotor(restoreSystem)
    }

    override fun getNativeGraphicsMotorStatus(): String {
        return NexoraGraphicsMotorBridge.getStatus()
    }

    override fun inspectNativeGpuHardware(): String {
        return NexoraGraphicsMotorBridge.inspectGpuHardware()
    }

    private fun resolveTargetPackage(packageName: String?): String? {
        val requested = packageName?.trim().orEmpty()
        if (requested.isNotBlank() && packageRegex.matches(requested)) {
            return requested
        }
        return detectForegroundPackage()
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
