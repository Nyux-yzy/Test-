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

    override fun destroy() {
        exitProcess(0)
    }

    override fun applyTouchSensitivity(
        sensiX: Float,
        sensiY: Float,
        touchBoost: Boolean
    ): String {
        val clampedX = Math.max(1.0f, Math.min(5.0f, sensiX))
        val clampedY = Math.max(1.0f, Math.min(5.0f, sensiY))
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
        val clampedX = Math.max(1.0f, Math.min(5.0f, sensiX))
        val clampedY = Math.max(1.0f, Math.min(5.0f, sensiY))
        val safeDrag = Math.max(1.0f, Math.min(3.0f, dragIntensity))
        val effectiveY = if (dragEnabled) {
            Math.max(1.0f, Math.min(5.0f, clampedY * (1.0f + (safeDrag - 1.0f) * 0.45f)))
        } else {
            clampedY
        }

        val (pointerSpeed, outSpeed) = applyTouchBoostInternal(
            sensiX = clampedX,
            sensiY = effectiveY,
            touchBoost = touchBoost || dragEnabled,
            downscaleCompensation = if (dragEnabled && safeDrag >= 1.85f) 1 else 0
        )

        if (dragEnabled) {
            val dragTapTimeout = (64f / (1f + (safeDrag - 1.0f) * 0.65f)).roundToInt().coerceIn(22, 64)
            execCommand(listOf("settings", "put", "system", "tap_timeout", dragTapTimeout.toString()))
            execCommand(listOf("setprop", "debug.input.touch_resampling", "1"))
            execCommand(listOf("setprop", "view.scroll_friction", "0"))
        }

        val xFmt = String.format(Locale.US, "%.2f", clampedX)
        val yFmt = String.format(Locale.US, "%.2f", clampedY)
        val dFmt = String.format(Locale.US, "%.2f", safeDrag)
        return if (dragEnabled) {
            "Drag ${dFmt}x ativo • X:${xFmt}x Y:${yFmt}x • Ponteiro $pointerSpeed/7 ($outSpeed)"
        } else {
            "Drag OFF • Sensi X:${xFmt}x Y:${yFmt}x • Ponteiro $pointerSpeed/7 ($outSpeed)"
        }
    }

    override fun injectDragSwipe(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        durationMs: Int
    ): String {
        val safeDuration = durationMs.coerceIn(70, 420)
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
                    safeDuration.toString()
                )
            )
            return "SHELL:$out"
        }

        val steps = 14
        val moveDuration = (safeDuration * 0.85f).roundToInt().coerceAtLeast(56)
        val stepDelayMs = (moveDuration / steps).coerceAtLeast(4).toLong()
        for (i in 1..steps) {
            SystemClock.sleep(stepDelayMs)
            val t = i.toFloat() / steps.toFloat()
            // Ease-out curve lifts the crosshair quickly on shot start and stabilizes at head level
            val eased = 1f - (1f - t) * (1f - t)
            val curX = startX + (endX - startX) * t
            val curY = startY + (endY - startY) * eased
            injectTouchMotionEvent(downTime, SystemClock.uptimeMillis(), MotionEvent.ACTION_MOVE, curX, curY)
        }
        val holdMs = (safeDuration - moveDuration).coerceIn(10, 45).toLong()
        SystemClock.sleep(holdMs)
        injectTouchMotionEvent(downTime, SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, endX, endY)
        return "OK"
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

        // Preserve the game's own camera/aim sensitivity: this graphics path must
        // never write pointer_speed, touch timeouts, or the game's X/Y profile values.
        // sensiX, sensiY and touchBoost remain in the Binder signature for compatibility.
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

        // 2. Force GPU Driver / ANGLE / Vulkan / Adreno pipeline for the target game
        if (forceGpu) {
            applyGpuForcePipeline(pkg = pkg, scaleFactor = requestedScale, crispPixels = crispPixels)
        }

        val crispTag = if (crispPixels) "Pixels Nítidos" else "Suave"
        val stepTag = if (steppedDistance) " • Degraus" else ""
        val gpuTag = if (forceGpu) "GPU ANGLE/Vulkan + " else ""

        return if (preserveSensiAndHud) {
            // Keep window resolution native so HUD stays crisp and touch delta does not drop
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
            // Window downscale affects the complete game image, including HUD.
            // It does not modify individual texture assets or guarantee a texture filter.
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
        // Opt target game into updated GPU Driver & ANGLE Vulkan translation layer
        execCommand(listOf("settings", "put", "global", "game_driver_opt_in_apps", pkg))
        execCommand(listOf("settings", "put", "global", "updatable_driver_production_opt_in_apps", pkg))
        execCommand(listOf("settings", "put", "global", "angle_gl_driver_selection_pkgs", pkg))
        execCommand(listOf("settings", "put", "global", "angle_gl_driver_selection_values", "angle"))

        // Hardware GPU & rendering properties (applied safely via shell/root without touching wm size/density)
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
        downscaleCompensation: Int
    ): Pair<Int, String> {
        val clampedX = Math.max(1.0f, Math.min(5.0f, sensiX))
        val clampedY = Math.max(1.0f, Math.min(5.0f, sensiY))
        val peak = maxOf(clampedX, clampedY)
        val avg = (clampedX + clampedY) / 2f
        val weighted = avg * 0.55f + peak * 0.45f
        val basePointerSpeed = when {
            weighted <= 1.15f -> 1
            weighted <= 1.65f -> 3
            weighted <= 2.15f -> 4
            weighted <= 2.75f -> 5
            weighted <= 3.45f -> 6
            else -> 7
        }
        val pointerSpeed = (basePointerSpeed + downscaleCompensation).coerceIn(1, 7)

        val outSpeed = execCommand(
            listOf("settings", "put", "system", "pointer_speed", pointerSpeed.toString())
        )
        if (touchBoost) {
            val tapTimeoutMs = (80f / (1f + (clampedY - 1.0f) * 0.35f)).roundToInt().coerceIn(28, 80)
            val longPressMs = (240f / (1f + (clampedX - 1.0f) * 0.20f)).roundToInt().coerceIn(140, 240)
            execCommand(listOf("settings", "put", "system", "tap_timeout", tapTimeoutMs.toString()))
            execCommand(listOf("settings", "put", "system", "long_press_timeout", longPressMs.toString()))
            execCommand(listOf("settings", "put", "secure", "long_press_timeout", longPressMs.toString()))
            execCommand(listOf("settings", "put", "secure", "multi_press_timeout", "180"))
            execCommand(listOf("settings", "put", "system", "touch_exploration_enabled", "0"))
            execCommand(listOf("settings", "put", "secure", "touch_sensitivity_mode", "1"))
            execCommand(listOf("settings", "put", "system", "touch_sensitivity", "1"))
            execCommand(listOf("settings", "put", "global", "window_animation_scale", "0.5"))
            execCommand(listOf("settings", "put", "global", "transition_animation_scale", "0.5"))
            execCommand(listOf("settings", "put", "global", "animator_duration_scale", "0.5"))
            execCommand(listOf("setprop", "debug.input.touch_resampling", "1"))
            execCommand(listOf("setprop", "view.scroll_friction", "0"))
        }
        return pointerSpeed to outSpeed
    }

    private fun resolveTargetPackage(requestedPkg: String?): String? {
        val trimmed = requestedPkg?.trim().orEmpty()
        if (trimmed.isNotEmpty() && packageRegex.matches(trimmed) && trimmed != BuildConfig.APPLICATION_ID) {
            return trimmed
        }
        return detectForegroundPackage()
    }

    private fun detectForegroundPackage(): String? {
        val out = execCommand(listOf("cmd", "activity", "get-current-user"))
        val topOut = execCommand(listOf("dumpsys", "window", "displays"))
        val regex = Regex("mCurrentFocus=Window\\{[^}]*\\s([a-zA-Z0-9._]+)/")
        val match = regex.find(topOut)
        val found = match?.groupValues?.getOrNull(1)
        if (!found.isNullOrBlank() &&
            packageRegex.matches(found) &&
            found != BuildConfig.APPLICATION_ID &&
            found != "com.android.systemui" &&
            !found.startsWith("com.android.launcher")
        ) {
            return found
        }
        val actOut = execCommand(listOf("dumpsys", "activity", "activities"))
        val resRegex = Regex("(?:topResumedActivity|mResumedActivity).*?([a-zA-Z0-9._]+)/")
        val actMatch = resRegex.find(actOut)?.groupValues?.getOrNull(1)
        return if (!actMatch.isNullOrBlank() &&
            packageRegex.matches(actMatch) &&
            actMatch != BuildConfig.APPLICATION_ID &&
            actMatch != "com.android.systemui" &&
            !actMatch.startsWith("com.android.launcher") &&
            out.isNotEmpty()
        ) {
            actMatch
        } else {
            null
        }
    }

    override fun getDisplayOverrideStatus(): String {
        val sizeOut = execCommand(listOf("wm", "size"))
        val densityOut = execCommand(listOf("wm", "density"))
        return "$sizeOut | $densityOut"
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
