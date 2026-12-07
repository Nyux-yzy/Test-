package com.example.shizuku

import android.os.SystemClock
import android.view.InputDevice
import android.view.InputEvent
import android.view.MotionEvent
import com.example.BuildConfig
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.system.exitProcess

class ZayonPrivilegedService : IZayonPrivilegedService.Stub() {

    private val packageRegex = Regex("^[a-zA-Z0-9._]+$")
    private var recordingProcess: Process? = null
    private var recordingOutputPath: String? = null

    override fun destroy() {
        stopRecordingInternal()
        exitProcess(0)
    }

    override fun applyTouchSensitivity(
        sensiX: Float,
        sensiY: Float,
        touchBoost: Boolean
    ): String {
        val clampedX = Math.max(0.5f, Math.min(20.0f, sensiX))
        val clampedY = Math.max(0.5f, Math.min(20.0f, sensiY))
        val (pointerSpeed, outSpeed) = applyTouchBoostInternal(
            sensiX = clampedX,
            sensiY = clampedY,
            touchBoost = touchBoost,
            downscaleCompensation = 0
        )

        val xFmt = String.format(Locale.US, "%.2f", clampedX)
        val yFmt = String.format(Locale.US, "%.2f", clampedY)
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
            sensiEnabled = true,
            acceleration = true,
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
        if (!sensiEnabled) {
            resetTouchSensitivity()
            return "Sensi desativada • Toque nativo 1.00x"
        }
        val clampedX = Math.max(0.5f, Math.min(20.0f, sensiX))
        val clampedY = Math.max(0.5f, Math.min(20.0f, sensiY))
        val safeDrag = Math.max(1.0f, Math.min(5.0f, dragIntensity))
        val effectiveY = if (dragEnabled) {
            Math.max(0.5f, Math.min(20.0f, clampedY * (1.0f + (safeDrag - 1.0f) * 0.55f)))
        } else {
            clampedY
        }

        val (pointerSpeed, outSpeed) = applyTouchBoostInternal(
            sensiX = clampedX,
            sensiY = effectiveY,
            touchBoost = touchBoost || dragEnabled,
            downscaleCompensation = if (dragEnabled && safeDrag >= 1.85f) 1 else 0,
            acceleration = acceleration
        )

        if (dragEnabled) {
            val dragTapTimeout = (64f / (1f + (safeDrag - 1.0f) * 0.65f)).roundToInt().coerceIn(8, 64)
            execCommand(listOf("settings", "put", "system", "tap_timeout", dragTapTimeout.toString()))
            execCommand(listOf("setprop", "view.scroll_friction", "0"))
        }

        val xFmt = String.format(Locale.US, "%.2f", clampedX)
        val yFmt = String.format(Locale.US, "%.2f", clampedY)
        val accelTag = if (acceleration) "Acel. ON" else "1:1 Raw"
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
            return "SHELL:$out"
        }

        // Optional initial stabilization hold at touch-down point so shot #1 registers before climb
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

        // Smooth ease-out-cubic climb so crosshair raises fast cleanly onto head level without snapping past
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

        // Hold steadily at apex so weapon burst fires accurately at head level before release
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
        val safePct = stablePercent.coerceIn(0, 100)
        val frac = safePct / 100f
        return if (enabled && safePct > 0) {
            val slop = (4f + frac * 6f).roundToInt().coerceIn(4, 10)
            val minDur = (4f + frac * 8f).roundToInt().coerceIn(4, 12)
            execCommand(listOf("settings", "put", "system", "touch_slop", slop.toString()))
            execCommand(listOf("setprop", "view.touch_slop", slop.toString()))
            execCommand(listOf("setprop", "debug.input.touch_resampling", "1"))
            execCommand(listOf("setprop", "ro.min_pointer_dur", minDur.toString()))
            "Stable Aim ${safePct}% ativo (slop=$slop)"
        } else {
            execCommand(listOf("settings", "put", "system", "touch_slop", "4"))
            execCommand(listOf("setprop", "view.touch_slop", "4"))
            execCommand(listOf("setprop", "ro.min_pointer_dur", "4"))
            "Stable Aim desativado"
        }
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
                size = 1f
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
            0,
            0,
            InputDevice.SOURCE_TOUCHSCREEN,
            0
        )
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
            }.getOrDefault(false)
            if (ok) return true
        }
        return false
    }

    override fun resetTouchSensitivity(): String {
        val outSpeed = execCommand(listOf("settings", "put", "system", "pointer_speed", "0"))
        execCommand(listOf("settings", "put", "system", "tap_timeout", "100"))
        execCommand(listOf("settings", "put", "system", "long_press_timeout", "400"))
        execCommand(listOf("settings", "put", "secure", "long_press_timeout", "400"))
        execCommand(listOf("settings", "delete", "system", "touch_slop"))
        execCommand(listOf("settings", "put", "secure", "touch_sensitivity_mode", "0"))
        execCommand(listOf("settings", "put", "system", "touch_sensitivity", "0"))
        execCommand(listOf("settings", "put", "system", "glove_mode", "0"))
        execCommand(listOf("setprop", "windowsmgr.max_events_per_sec", "120"))
        execCommand(listOf("setprop", "debug.input.touch_resampling", "1"))
        execCommand(listOf("setprop", "ro.min_pointer_dur", "8"))
        execCommand(listOf("setprop", "touch.pressure.scale", "1.0"))
        execCommand(listOf("setprop", "touch.size.scale", "1.0"))
        return "Sensi restaurada ao padrão (Ponteiro 0 • $outSpeed)"
    }

    override fun applyReducedGraphics(
        packageName: String?,
        downscaleFactor: Float,
        performanceMode: Boolean
    ): String {
        val safeScale = downscaleFactor.coerceIn(0.50f, 1.0f)
        val pkg = resolveTargetPackage(packageName)
            ?: return "Abra um jogo ou selecione-o no Espaço (resolução da tela intacta)."

        val modeArg = if (performanceMode) "performance" else "standard"
        val modeCode = if (performanceMode) 2 else 1
        val scaleArg = if (safeScale >= 0.99f) "disable" else String.format(Locale.US, "%.2f", safeScale)

        val modeRes = execCommand(listOf("cmd", "game", "mode", modeArg, pkg))
        val downRes = execCommand(listOf("cmd", "game", "downscale", scaleArg, pkg))

        if (safeScale >= 0.99f) {
            execCommand(listOf("cmd", "device_config", "delete", "game_overlay", pkg))
        } else {
            execCommand(
                listOf(
                    "cmd",
                    "device_config",
                    "put",
                    "game_overlay",
                    pkg,
                    "mode=$modeCode,downscaleFactor=$scaleArg,useAngle=true,fps=120,loadingBoost=5000"
                )
            )
            applyTouchBoostInternal(sensiX = 2.5f, sensiY = 3.0f, touchBoost = true, downscaleCompensation = 2)
        }

        val pct = (safeScale * 100f).roundToInt()
        val label = if (safeScale >= 0.99f) "100% Nativo" else "${pct}% Leve"
        return "Gráfico $label em $pkg ($modeRes / $downRes)"
    }

    override fun resetReducedGraphics(packageName: String?): String {
        val pkg = resolveTargetPackage(packageName)
            ?: return "Nenhum jogo ativo selecionado (tela global não foi alterada)."

        val r1 = execCommand(listOf("cmd", "game", "downscale", "disable", pkg))
        val r2 = execCommand(listOf("cmd", "game", "mode", "standard", pkg))
        execCommand(listOf("cmd", "device_config", "delete", "game_overlay", pkg))
        execCommand(listOf("settings", "delete", "global", "angle_gl_driver_selection_pkgs"))
        execCommand(listOf("settings", "delete", "global", "angle_gl_driver_selection_values"))
        execCommand(listOf("settings", "delete", "global", "game_driver_opt_in_apps"))
        execCommand(listOf("settings", "delete", "global", "updatable_driver_production_opt_in_apps"))
        execCommand(listOf("setprop", "debug.egl.lod_bias", "0"))
        execCommand(listOf("setprop", "persist.vendor.qti.debug.lod_bias", "0"))
        execCommand(listOf("setprop", "debug.hwui.renderer", "skiagl"))
        execCommand(listOf("setprop", "debug.egl.force_msaa", "0"))
        execCommand(listOf("setprop", "debug.egl.samples", "0"))
        execCommand(listOf("setprop", "debug.hwui.disable_vsync", "false"))
        execCommand(listOf("setprop", "debug.egl.swapinterval", "1"))
        execCommand(listOf("setprop", "vendor.debug.egl.swapinterval", "1"))
        execCommand(listOf("setprop", "debug.sf.latch_unsignaled", "0"))
        execCommand(listOf("service", "call", "SurfaceFlinger", "1022", "f", "1.00"))
        execCommand(listOf("settings", "put", "system", "display_color_mode", "0"))
        return "Gráficos e GPU restaurados em $pkg ($r1 / $r2)"
    }

    override fun getGameGraphicsStatus(packageName: String?): String {
        val pkg = resolveTargetPackage(packageName) ?: return "Nenhum jogo ativo"
        return execCommand(listOf("cmd", "device_config", "get", "game_overlay", pkg))
    }

    override fun getForegroundPackage(): String {
        return detectForegroundPackage().orEmpty()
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
        val requestedScale = downscaleFactor.coerceIn(0.35f, 1.0f)
        val pkg = resolveTargetPackage(packageName)
            ?: return "Selecione um jogo no Espaço ou abra o jogo antes de aplicar."

        val modeArg = if (performanceMode) "performance" else "standard"
        val modeCode = if (performanceMode) 2 else 1
        val modeRes = execCommand(listOf("cmd", "game", "mode", modeArg, pkg))

        if (requestedScale >= 0.99f && !forceGpu) {
            val downRes = execCommand(listOf("cmd", "game", "downscale", "disable", pkg))
            execCommand(listOf("cmd", "device_config", "delete", "game_overlay", pkg))
            execCommand(listOf("settings", "delete", "global", "angle_gl_driver_selection_pkgs"))
            execCommand(listOf("settings", "delete", "global", "angle_gl_driver_selection_values"))
            execCommand(listOf("setprop", "debug.egl.force_msaa", "0"))
            execCommand(listOf("setprop", "debug.egl.lod_bias", "0"))
            execCommand(listOf("setprop", "persist.vendor.qti.debug.lod_bias", "0"))
            return "Escala gráfica original solicitada em $pkg. Sensibilidade X/Y do perfil preservada (não alterada). ($downRes)"
        }

        if (forceGpu) {
            applyGpuForcePipeline(pkg = pkg, scaleFactor = requestedScale, crispPixels = crispPixels)
        }

        val crispTag = if (crispPixels) "Pixels Nítidos" else "Suave"
        val stepTag = if (steppedDistance) " • Degraus" else ""
        val gpuTag = if (forceGpu) "GPU ANGLE/Vulkan + " else ""

        return if (preserveSensiAndHud) {
            execCommand(listOf("cmd", "game", "downscale", "disable", pkg))
            val anglePart = if (forceGpu) ",useAngle=true" else ""
            execCommand(
                listOf(
                    "cmd",
                    "device_config",
                    "put",
                    "game_overlay",
                    pkg,
                    "mode=$modeCode$anglePart,fps=120,loadingBoost=5000"
                )
            )
            execCommand(listOf("cmd", "game", "set", "--mode", modeCode.toString(), "--fps", "120", pkg))
            "${gpuTag}Textura ($crispTag$stepTag); escala nativa solicitada em $pkg. Sensibilidade X/Y do perfil preservada (não alterada). ($modeRes)"
        } else {
            val safeScale = requestedScale.coerceAtLeast(0.55f)
            val scaleArg = String.format(Locale.US, "%.2f", safeScale)
            val downRes = execCommand(listOf("cmd", "game", "downscale", scaleArg, pkg))
            val anglePart = if (forceGpu) ",useAngle=true" else ""
            execCommand(
                listOf(
                    "cmd",
                    "device_config",
                    "put",
                    "game_overlay",
                    pkg,
                    "mode=$modeCode,downscaleFactor=$scaleArg$anglePart,fps=120,loadingBoost=5000"
                )
            )
            val appliedPct = (safeScale * 100f).roundToInt()
            "${gpuTag}$appliedPct% ($crispTag) solicitado para $pkg. Sensibilidade X/Y do perfil preservada (não alterada). HUD e imagem também podem ser redimensionados; reinicie o jogo. ($modeRes / $downRes)"
        }
    }

    override fun forceGpuGraphics(
        packageName: String?,
        lodScale: Float,
        forceAngleVulkan: Boolean,
        performanceMode: Boolean
    ): String {
        val pkg = resolveTargetPackage(packageName)
            ?: return "Selecione um jogo no Espaço ou abra o jogo para forçar a GPU."

        val modeCode = if (performanceMode) 2 else 1
        execCommand(listOf("cmd", "game", "mode", if (performanceMode) "performance" else "standard", pkg))
        applyGpuForcePipeline(pkg = pkg, scaleFactor = lodScale.coerceIn(0.35f, 1.0f), crispPixels = true)

        val angleFlag = if (forceAngleVulkan) "true" else "false"
        execCommand(
            listOf(
                "cmd",
                "device_config",
                "put",
                "game_overlay",
                pkg,
                "mode=$modeCode,useAngle=$angleFlag,fps=120,loadingBoost=5000"
            )
        )
        execCommand(listOf("cmd", "game", "set", "--mode", modeCode.toString(), "--fps", "120", pkg))

        return "GPU forçada (ANGLE/Vulkan + Driver de Jogo + SkiaVK + MSAA Off) em $pkg"
    }

    private fun applyGpuForcePipeline(
        pkg: String,
        scaleFactor: Float,
        crispPixels: Boolean
    ) {
        execCommand(listOf("settings", "put", "global", "game_driver_opt_in_apps", pkg))
        execCommand(listOf("settings", "put", "global", "updatable_driver_production_opt_in_apps", pkg))
        execCommand(listOf("settings", "put", "global", "angle_gl_driver_selection_pkgs", pkg))
        execCommand(listOf("settings", "put", "global", "angle_gl_driver_selection_values", "angle"))

        val lodBias = when {
            scaleFactor <= 0.40f -> "4.0"
            scaleFactor <= 0.55f -> "3.0"
            scaleFactor <= 0.70f -> "2.0"
            scaleFactor <= 0.85f -> "1.0"
            else -> "0.5"
        }
        execCommand(listOf("setprop", "debug.hwui.renderer", "skiavk"))
        execCommand(listOf("setprop", "debug.egl.hw", "1"))
        execCommand(listOf("setprop", "debug.sf.hw", "1"))
        execCommand(listOf("setprop", "debug.egl.force_msaa", "0"))
        execCommand(listOf("setprop", "debug.performance.tuning", "1"))
        execCommand(listOf("setprop", "debug.hwui.disable_vsync", "true"))
        execCommand(listOf("setprop", "debug.sf.latch_unsignaled", "1"))
        execCommand(listOf("setprop", "debug.gr.numframebuffers", "2"))
        execCommand(listOf("setprop", "debug.egl.swapinterval", "0"))
        execCommand(listOf("setprop", "vendor.debug.egl.swapinterval", "0"))
        execCommand(listOf("setprop", "debug.egl.lod_bias", lodBias))
        execCommand(listOf("setprop", "persist.vendor.qti.debug.lod_bias", lodBias))
        if (crispPixels) {
            execCommand(listOf("setprop", "debug.hwui.filter_test_overhead", "false"))
        }
    }

    private fun applyTouchBoostInternal(
        sensiX: Float,
        sensiY: Float,
        touchBoost: Boolean,
        downscaleCompensation: Int,
        acceleration: Boolean = true
    ): Pair<Int, String> {
        val clampedX = Math.max(0.5f, Math.min(20.0f, sensiX))
        val clampedY = Math.max(0.5f, Math.min(20.0f, sensiY))
        val peak = maxOf(clampedX, clampedY)
        val avg = (clampedX + clampedY) / 2f
        val weighted = avg * 0.45f + peak * 0.55f

        val basePointerSpeed = when {
            weighted < 1.0f -> ((weighted - 1.0f) * 14f).roundToInt().coerceIn(-7, -1)
            weighted <= 1.15f -> 1
            weighted <= 1.45f -> 2
            weighted <= 1.85f -> 3
            weighted <= 2.35f -> 4
            weighted <= 3.00f -> 5
            weighted <= 4.00f -> 6
            else -> 7
        }
        val pointerSpeed = (basePointerSpeed + downscaleCompensation).coerceIn(-7, 7)

        val outSpeed = execCommand(
            listOf("settings", "put", "system", "pointer_speed", pointerSpeed.toString())
        )
        execCommand(listOf("setprop", "debug.input.touch_resampling", if (acceleration) "1" else "0"))

        if (weighted < 1.0f) {
            // Low-sensi micro-control tuning
            val slowTap = (100f + (1.0f - weighted) * 80f).roundToInt().coerceIn(100, 145)
            val slop = (8f + (1.0f - weighted) * 16f).roundToInt().coerceIn(8, 18)
            execCommand(listOf("settings", "put", "system", "tap_timeout", slowTap.toString()))
            execCommand(listOf("settings", "put", "system", "touch_slop", slop.toString()))
            execCommand(listOf("settings", "put", "secure", "touch_sensitivity_mode", "0"))
            execCommand(listOf("settings", "put", "system", "touch_sensitivity", "0"))
            execCommand(listOf("settings", "put", "system", "glove_mode", "0"))
            execCommand(listOf("setprop", "windowsmgr.max_events_per_sec", "90"))
            execCommand(listOf("setprop", "ro.min_pointer_dur", "12"))
            execCommand(listOf("setprop", "touch.pressure.scale", "0.75"))
            execCommand(listOf("setprop", "touch.size.scale", "0.85"))
        } else if (touchBoost || weighted >= 1.35f) {
            val factor = 1f + (weighted - 1.0f).coerceAtLeast(0f) * 0.65f
            val tapTimeoutMs = (72f / factor).roundToInt().coerceIn(8, 72)
            val longPressMs = (220f / (1f + (clampedX - 1.0f).coerceAtLeast(0f) * 0.25f))
                .roundToInt().coerceIn(75, 240)
            val multiPressMs = (160f / factor).roundToInt().coerceIn(75, 180)
            val touchSlop = (6f / (1f + (weighted - 1.0f).coerceAtLeast(0f) * 0.45f))
                .roundToInt().coerceIn(1, 6)

            execCommand(listOf("settings", "put", "system", "tap_timeout", tapTimeoutMs.toString()))
            execCommand(listOf("settings", "put", "system", "touch_slop", touchSlop.toString()))
            execCommand(listOf("setprop", "view.touch_slop", touchSlop.toString()))
            execCommand(listOf("settings", "put", "system", "long_press_timeout", longPressMs.toString()))
            execCommand(listOf("settings", "put", "secure", "long_press_timeout", longPressMs.toString()))
            execCommand(listOf("settings", "put", "secure", "multi_press_timeout", multiPressMs.toString()))
            execCommand(listOf("settings", "put", "system", "touch_exploration_enabled", "0"))
            execCommand(listOf("settings", "put", "secure", "touch_sensitivity_mode", "1"))
            execCommand(listOf("settings", "put", "system", "touch_sensitivity", "1"))
            execCommand(listOf("settings", "put", "system", "glove_mode", "1"))

            if (weighted >= 3.0f) {
                execCommand(listOf("settings", "put", "system", "pointer_speed", "7"))
                execCommand(listOf("setprop", "windowsmgr.max_events_per_sec", "300"))
                execCommand(listOf("setprop", "ro.min_pointer_dur", "1"))
                execCommand(listOf("setprop", "touch.pressure.scale", "0.15"))
                execCommand(listOf("setprop", "touch.size.scale", "1.75"))
                execCommand(listOf("setprop", "view.scroll_friction", "0"))
                execCommand(listOf("settings", "put", "global", "window_animation_scale", "0.25"))
                execCommand(listOf("settings", "put", "global", "transition_animation_scale", "0.25"))
                execCommand(listOf("settings", "put", "global", "animator_duration_scale", "0.25"))
            } else {
                execCommand(listOf("setprop", "windowsmgr.max_events_per_sec", "180"))
                execCommand(listOf("setprop", "ro.min_pointer_dur", "4"))
                execCommand(listOf("setprop", "touch.pressure.scale", "0.35"))
                execCommand(listOf("touch.size.scale".let { "touch.size.scale" }, "1.30").let {
                    listOf("setprop", "touch.size.scale", "1.30")
                })
                execCommand(listOf("settings", "put", "global", "window_animation_scale", "0.5"))
                execCommand(listOf("settings", "put", "global", "transition_animation_scale", "0.5"))
                execCommand(listOf("settings", "put", "global", "animator_duration_scale", "0.5"))
            }
        }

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
            SystemClock.sleep(16)
            injectTouchMotionEvent(now, SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, x, y)
            return "OK"
        }
        val out = execCommand(listOf("input", "tap", x.roundToInt().toString(), y.roundToInt().toString()))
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
        val parent = java.io.File(path).parentFile
        if (parent != null && !parent.exists()) {
            execCommand(listOf("mkdir", "-p", parent.absolutePath))
        }
        return runCatching {
            val proc = ProcessBuilder("screenrecord", "--time-limit", "180", path)
                .redirectErrorStream(true)
                .start()
            recordingProcess = proc
            recordingOutputPath = path
            "REC:$path"
        }.getOrElse { err ->
            "ERRO:${err.message ?: "screenrecord falhou"}"
        }
    }

    override fun stopScreenRecording(): String {
        val path = stopRecordingInternal()
        return if (!path.isNullOrBlank()) "SAVED:$path" else "PARADO"
    }

    private fun stopRecordingInternal(): String? {
        val proc = recordingProcess
        val path = recordingOutputPath
        recordingProcess = null
        recordingOutputPath = null
        if (proc != null) {
            runCatching {
                execCommand(listOf("pkill", "-2", "-f", "screenrecord"))
            }
            SystemClock.sleep(350)
            runCatching { proc.destroy() }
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
        val pkg = resolveTargetPackage(packageName) ?: return "Selecione um jogo"
        val safeScale = downscaleFactor.coerceIn(0.40f, 1.0f)
        val scaleArg = if (safeScale >= 0.99f) "disable" else String.format(Locale.US, "%.2f", safeScale)
        val modeArg = when (gameModeCode) {
            2 -> "performance"
            3 -> "battery"
            else -> "standard"
        }
        val normalizedDriver = (driverMode ?: "DEFAULT").uppercase(Locale.US)
        val useAngleFlag = if (normalizedDriver == "ANGLE_VULKAN") ",useAngle=true" else ""
        val fpsArg = if (fpsLimit <= 0) "" else ",fps=$fpsLimit"
        val dsArg = if (safeScale >= 0.99f) "" else ",downscaleFactor=$scaleArg"

        execCommand(listOf("cmd", "game", "mode", modeArg, pkg))
        execCommand(listOf("cmd", "game", "downscale", scaleArg, pkg))
        if (fpsLimit > 0) {
            execCommand(listOf("cmd", "game", "set", "--mode", gameModeCode.toString(), "--fps", fpsLimit.toString(), pkg))
        }
        execCommand(
            listOf(
                "cmd",
                "device_config",
                "put",
                "game_overlay",
                pkg,
                "mode=$gameModeCode$dsArg$fpsArg$useAngleFlag,loadingBoost=5000"
            )
        )

        when (normalizedDriver) {
            "ANGLE_VULKAN" -> {
                execCommand(listOf("settings", "put", "global", "game_driver_opt_in_apps", pkg))
                execCommand(listOf("settings", "put", "global", "updatable_driver_production_opt_in_apps", pkg))
                execCommand(listOf("settings", "put", "global", "angle_gl_driver_selection_pkgs", pkg))
                execCommand(listOf("settings", "put", "global", "angle_gl_driver_selection_values", "angle"))
                execCommand(listOf("setprop", "debug.hwui.renderer", "skiavk"))
            }
            "GAME_DRIVER" -> {
                execCommand(listOf("settings", "put", "global", "game_driver_opt_in_apps", pkg))
                execCommand(listOf("settings", "put", "global", "updatable_driver_production_opt_in_apps", pkg))
                execCommand(listOf("settings", "delete", "global", "angle_gl_driver_selection_pkgs"))
                execCommand(listOf("settings", "delete", "global", "angle_gl_driver_selection_values"))
                execCommand(listOf("setprop", "debug.hwui.renderer", "skiagl"))
            }
            "SKIAVK" -> {
                execCommand(listOf("settings", "delete", "global", "angle_gl_driver_selection_pkgs"))
                execCommand(listOf("settings", "delete", "global", "angle_gl_driver_selection_values"))
                execCommand(listOf("setprop", "debug.hwui.renderer", "skiavk"))
            }
            else -> {
                execCommand(listOf("settings", "delete", "global", "angle_gl_driver_selection_pkgs"))
                execCommand(listOf("settings", "delete", "global", "angle_gl_driver_selection_values"))
                execCommand(listOf("settings", "delete", "global", "game_driver_opt_in_apps"))
                execCommand(listOf("settings", "delete", "global", "updatable_driver_production_opt_in_apps"))
                execCommand(listOf("setprop", "debug.hwui.renderer", "skiagl"))
            }
        }

        val lodStr = String.format(Locale.US, "%.1f", textureLodBias.coerceIn(-2.0f, 4.0f))
        execCommand(listOf("setprop", "debug.egl.lod_bias", lodStr))
        execCommand(listOf("setprop", "persist.vendor.qti.debug.lod_bias", lodStr))
        execCommand(listOf("setprop", "debug.egl.force_msaa", if (msaa4x) "1" else "0"))
        execCommand(listOf("setprop", "debug.egl.samples", if (msaa4x) "4" else "0"))
        execCommand(listOf("setprop", "debug.hwui.disable_vsync", if (disableVsync) "true" else "false"))
        execCommand(listOf("setprop", "debug.egl.swapinterval", if (disableVsync) "0" else "1"))
        execCommand(listOf("setprop", "vendor.debug.egl.swapinterval", if (disableVsync) "0" else "1"))
        execCommand(listOf("setprop", "debug.sf.latch_unsignaled", if (disableVsync) "1" else "0"))
        execCommand(listOf("setprop", "debug.performance.tuning", if (gameModeCode == 2) "1" else "0"))

        val sat = String.format(Locale.US, "%.2f", colorSaturation.coerceIn(0.5f, 2.0f))
        execCommand(listOf("service", "call", "SurfaceFlinger", "1022", "f", sat))
        val modeVal = when (colorMode?.uppercase(Locale.US)) {
            "VIVID" -> "1"
            "HIGH_CONTRAST" -> "2"
            else -> "0"
        }
        execCommand(listOf("settings", "put", "system", "display_color_mode", modeVal))
        val scaleLabel = if (safeScale >= 0.99f) "100%" else "${(safeScale * 100).roundToInt()}%"
        return "Gráficos aplicados em $pkg ($modeArg • $scaleLabel • LOD $lodStr • $normalizedDriver)"
    }

    private fun resolveTargetPackage(packageName: String?): String? {
        val requested = packageName?.trim().orEmpty()
        if (requested.isNotBlank() && packageRegex.matches(requested)) {
            return requested
        }
        return detectForegroundPackage()
    }

    private fun detectForegroundPackage(): String? {
        val dumpsys = execCommand(listOf("dumpsys", "activity", "activities"))
        val patterns = listOf(
            Regex("mResumedActivity:.* ([a-zA-Z0-9._]+)/"),
            Regex("mFocusedActivity:.* ([a-zA-Z0-9._]+)/"),
            Regex("topResumedActivity=.* ([a-zA-Z0-9._]+)/")
        )
        for (pattern in patterns) {
            val match = pattern.find(dumpsys)?.groupValues?.getOrNull(1)
            if (!match.isNullOrBlank() && packageRegex.matches(match) && match != BuildConfig.APPLICATION_ID) {
                return match
            }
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
