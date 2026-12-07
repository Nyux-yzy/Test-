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
    private var graphicsSessionPackage: String? = null
    private var graphicsSessionGeneration = 0L
    private var graphicsSessionStartedAt = 0L
    private var graphicsSeen = false
    private var graphicsOutsideSince = 0L

    // The Shizuku service watches even when the floating overlay is not enabled.
    @Synchronized
    override fun beginGraphicsSession(packageName: String?): String {
        val pkg = packageName?.trim().orEmpty()
        if (!packageRegex.matches(pkg) || pkg == BuildConfig.APPLICATION_ID) return "ERRO: jogo inválido"
        graphicsSessionPackage?.let { endGraphicsSession(it) }
        // A process already running may have cached ANGLE settings from an old session.
        execCommand(listOf("am", "force-stop", pkg))
        resetReducedGraphics(pkg)
        graphicsSessionPackage = pkg
        graphicsSessionGeneration++
        val generation = graphicsSessionGeneration
        graphicsSessionStartedAt = SystemClock.elapsedRealtime()
        graphicsSeen = false
        graphicsOutsideSince = 0L
        Thread {
            while (true) {
                try { Thread.sleep(500L) } catch (_: InterruptedException) { break }
                synchronized(this) {
                    if (graphicsSessionGeneration != generation || graphicsSessionPackage != pkg) return@Thread
                    val now = SystemClock.elapsedRealtime()
                    val fg = detectForegroundPackage(includeOwn = true)
                    if (fg == pkg) {
                        graphicsSeen = true
                        graphicsOutsideSince = 0L
                    } else if (!graphicsSeen && now - graphicsSessionStartedAt > 30000L) {
                        endGraphicsSession(pkg)
                        return@Thread
                    } else if (graphicsSeen && !fg.isNullOrBlank() &&
                        !fg.contains("permissioncontroller") && !fg.contains("inputmethod") &&
                        !fg.contains("packageinstaller") && fg != "com.android.systemui") {
                        if (graphicsOutsideSince == 0L) graphicsOutsideSince = now
                        if (now - graphicsOutsideSince >= 1500L) {
                            endGraphicsSession(pkg)
                            return@Thread
                        }
                    } else {
                        graphicsOutsideSince = 0L
                    }
                }
            }
        }.apply { name = "zayon-graphics-session"; isDaemon = true }.start()
        return "OK"
    }

    @Synchronized
    override fun endGraphicsSession(packageName: String?): String {
        val pkg = graphicsSessionPackage ?: return "OK"
        if (packageName != pkg) return "OK"
        graphicsSessionPackage = null
        graphicsSessionGeneration++
        val result = resetReducedGraphics(pkg)
        // Stop the old process so a normal launch does not reuse its loaded driver.
        execCommand(listOf("am", "force-stop", pkg))
        return result
    }

    private fun graphicsSessionAllows(pkg: String): Boolean = graphicsSessionPackage == pkg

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
    @Volatile private var cachedTouchDeviceId: Int = -1

    override fun destroy() {
        graphicsSessionPackage?.let { endGraphicsSession(it) }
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

    @Synchronized
    override fun applyReducedGraphics(
        packageName: String?,
        downscaleFactor: Float,
        performanceMode: Boolean
    ): String {
        val safeScale = downscaleFactor.coerceIn(0.50f, 1.0f)
        val pkg = resolveTargetPackage(packageName)
            ?: return "Abra um jogo ou selecione-o no Espaço (resolução da tela intacta)."
        if (!graphicsSessionAllows(pkg)) return "Perfil salvo. Abra o jogo pelo ZAYON para aplicar os gráficos."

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
            applyUnifiedTouchCalibration(downscaleCompensation = 2)
        }

        val pct = (safeScale * 100f).roundToInt()
        val label = if (safeScale >= 0.99f) "100% Nativo" else "${pct}% Leve"
        return "Gráfico $label em $pkg ($modeRes / $downRes)"
    }

    @Synchronized
    override fun resetReducedGraphics(packageName: String?): String {
        val pkg = resolveTargetPackage(packageName)
            ?: return "Nenhum jogo ativo selecionado (tela global não foi alterada)."

        val r1 = execCommand(listOf("cmd", "game", "downscale", "disable", pkg))
        val r2 = execCommand(listOf("cmd", "game", "mode", "standard", pkg))
        execCommand(listOf("cmd", "device_config", "delete", "game_overlay", pkg))
        clearSessionAngleSettings(pkg)
        for (key in listOf("game_driver_opt_in_apps", "updatable_driver_production_opt_in_apps")) {
            val raw = execCommand(listOf("settings", "get", "global", key))
            if (raw != "null" && raw.split(',').contains(pkg)) {
                val keep = raw.split(',').filter { it != pkg }.joinToString(",")
                if (keep.isBlank()) execCommand(listOf("settings", "delete", "global", key))
                else execCommand(listOf("settings", "put", "global", key, keep))
            }
        }
        if (execCommand(listOf("settings", "get", "global", "gpu_debug_app")) == pkg &&
            execCommand(listOf("settings", "get", "global", "gpu_debug_layer_app")) == BuildConfig.APPLICATION_ID) {
            for (key in listOf("enable_gpu_debug_layers", "gpu_debug_app", "gpu_debug_layers_gles", "gpu_debug_layer_app")) {
                execCommand(listOf("settings", "delete", "global", key))
            }
            execCommand(listOf("setprop", "debug.zayon.burik.mode", "off"))
        }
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

    @Synchronized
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
        if (!graphicsSessionAllows(pkg)) return "Perfil salvo. Abra o jogo pelo ZAYON para aplicar os gráficos."

        // Ultra Burik reuses the existing controls; only the selected game's buffer is resized.
        val ultraBurik = forceGpu && crispPixels && steppedDistance && !preserveSensiAndHud
        val effectiveScale = if (ultraBurik) 0.35f else requestedScale
        val modeArg = if (performanceMode || ultraBurik) "performance" else "standard"
        val modeCode = if (performanceMode || ultraBurik) 2 else 1
        val modeRes = execCommand(listOf("cmd", "game", "mode", modeArg, pkg))

        val burikStatus = configureBurikGlesLayer(pkg, if (forceGpu) {
            if (crispPixels) "RETRO" else "SMOOTH"
        } else "OFF")
        if (burikStatus.startsWith("ERRO:")) return burikStatus

        if (requestedScale >= 0.99f && !forceGpu) {
            val downRes = execCommand(listOf("cmd", "game", "downscale", "disable", pkg))
            execCommand(listOf("cmd", "device_config", "delete", "game_overlay", pkg))
            execCommand(listOf("setprop", "debug.egl.force_msaa", "0"))
            execCommand(listOf("setprop", "debug.egl.lod_bias", "0"))
            execCommand(listOf("setprop", "persist.vendor.qti.debug.lod_bias", "0"))
            return "Escala gráfica original solicitada em $pkg. Sensibilidade X/Y do perfil preservada (não alterada). ($downRes)"
        }

        if (forceGpu) {
            applyGpuForcePipeline(pkg = pkg, scaleFactor = effectiveScale, crispPixels = crispPixels)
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
            "${gpuTag}Textura ($crispTag$stepTag); escala nativa solicitada em $pkg. Sensibilidade X/Y do perfil preservada (não alterada). ($modeRes). $burikStatus"
        } else {
            val safeScale = effectiveScale.coerceIn(0.35f, 1.0f)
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
            val ultraTag = if (ultraBurik) "Ultra Burik • " else ""
            "${ultraTag}${gpuTag}$appliedPct% ($crispTag) solicitado para $pkg. Sensibilidade X/Y do perfil preservada (não alterada). Apenas o buffer do jogo é reduzido; HUD do jogo também pode perder nitidez. Resolução e DPI do celular não são alterados. Reinicie o jogo. ($modeRes / $downRes). $burikStatus"
        }
    }

    @Synchronized
    override fun forceGpuGraphics(
        packageName: String?,
        lodScale: Float,
        forceAngleVulkan: Boolean,
        performanceMode: Boolean
    ): String {
        val pkg = resolveTargetPackage(packageName)
            ?: return "Selecione um jogo no Espaço ou abra o jogo para forçar a GPU."
        if (!graphicsSessionAllows(pkg)) return "Perfil salvo. Abra o jogo pelo ZAYON para aplicar os gráficos."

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

    private fun applyUnifiedTouchCalibration(
        downscaleCompensation: Int = 0
    ): Pair<Int, String> {
        val baseX = if (curSensiEnabled) curSensiX.coerceIn(0.5f, 20.0f) else 1.0f
        val baseY = if (curSensiEnabled) curSensiY.coerceIn(0.5f, 20.0f) else 1.0f
        val dragMult = if (curDragEnabled) {
            1.0f + ((curDragIntensity - 1.0f).coerceIn(0f, 4f) * 0.45f)
        } else {
            1.0f
        }
        val effectiveY = (baseY * dragMult).coerceIn(0.5f, 20.0f)

        val peak = maxOf(baseX, effectiveY)
        val avg = (baseX + effectiveY) / 2f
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
        val dragBoostStep = if (curDragEnabled && curDragIntensity >= 1.85f) 1 else 0
        val pointerSpeed = (basePointerSpeed + dragBoostStep + downscaleCompensation).coerceIn(-7, 7)

        val outSpeed = execCommand(
            listOf("settings", "put", "system", "pointer_speed", pointerSpeed.toString())
        )

        // Stable Aim disables linear touch resampling extrapolation when >=35% to eliminate aim jitter/overshoot
        val resamplingVal = when {
            curStableEnabled && curStablePercent >= 35 -> "0"
            curAcceleration || curDragEnabled -> "1"
            else -> "0"
        }
        execCommand(listOf("setprop", "debug.input.touch_resampling", resamplingVal))

        // Deep-press suppression prevents micro pressure jitter while tracking/holding aim
        if (curStableEnabled && curStablePercent > 0) {
            execCommand(listOf("cmd", "device_config", "put", "input_native_boot", "deep_press_enabled", "false"))
        } else {
            execCommand(listOf("cmd", "device_config", "put", "input_native_boot", "deep_press_enabled", "true"))
        }

        // Coordinated touch_slop: Drag lowers initial swipe friction, Stable Aim dampens micro-tremors
        val stableFrac = if (curStableEnabled) (curStablePercent.coerceIn(0, 100) / 100f) else 0f
        val dragFrac = if (curDragEnabled) ((curDragIntensity - 1f).coerceIn(0f, 4f) / 4f) else 0f
        val coordinatedSlop = when {
            curDragEnabled && curStableEnabled && stableFrac > 0f -> {
                (3f + stableFrac * 3.5f - dragFrac * 1.5f).roundToInt().coerceIn(2, 6)
            }
            curDragEnabled -> {
                (4f / (1f + dragFrac * 2.2f)).roundToInt().coerceIn(1, 4)
            }
            curStableEnabled && stableFrac > 0f -> {
                (3f + stableFrac * 4f).roundToInt().coerceIn(3, 7)
            }
            weighted < 1.0f -> {
                (8f + (1.0f - weighted) * 14f).roundToInt().coerceIn(8, 16)
            }
            else -> {
                (6f / (1f + (weighted - 1.0f).coerceAtLeast(0f) * 0.45f)).roundToInt().coerceIn(1, 6)
            }
        }
        execCommand(listOf("settings", "put", "system", "touch_slop", coordinatedSlop.toString()))
        execCommand(listOf("setprop", "view.touch_slop", coordinatedSlop.toString()))

        if (weighted < 1.0f && !curDragEnabled && !curTouchBoost) {
            val slowTap = (100f + (1.0f - weighted) * 80f).roundToInt().coerceIn(100, 145)
            execCommand(listOf("settings", "put", "system", "tap_timeout", slowTap.toString()))
            execCommand(listOf("settings", "put", "secure", "touch_sensitivity_mode", "0"))
            execCommand(listOf("settings", "put", "system", "touch_sensitivity", "0"))
            execCommand(listOf("settings", "put", "system", "glove_mode", "0"))
            execCommand(listOf("setprop", "windowsmgr.max_events_per_sec", "120"))
            execCommand(listOf("setprop", "touch.pressure.scale", "0.75"))
            execCommand(listOf("setprop", "touch.size.scale", "0.85"))
        } else {
            val factor = (1f + (weighted - 1.0f).coerceAtLeast(0f) * 0.55f + dragFrac * 0.85f)
            val tapTimeoutMs = (64f / factor).roundToInt().coerceIn(8, 64)
            val longPressMs = (220f / (1f + (baseX - 1.0f).coerceAtLeast(0f) * 0.25f))
                .roundToInt().coerceIn(75, 240)
            val multiPressMs = (160f / factor).roundToInt().coerceIn(75, 180)

            execCommand(listOf("settings", "put", "system", "tap_timeout", tapTimeoutMs.toString()))
            execCommand(listOf("settings", "put", "system", "long_press_timeout", longPressMs.toString()))
            execCommand(listOf("settings", "put", "secure", "long_press_timeout", longPressMs.toString()))
            execCommand(listOf("settings", "put", "secure", "multi_press_timeout", multiPressMs.toString()))
            execCommand(listOf("settings", "put", "system", "touch_exploration_enabled", "0"))
            execCommand(listOf("settings", "put", "secure", "touch_sensitivity_mode", "1"))
            execCommand(listOf("settings", "put", "system", "touch_sensitivity", "1"))
            execCommand(listOf("settings", "put", "system", "glove_mode", "1"))

            if (curDragEnabled) {
                execCommand(listOf("setprop", "view.scroll_friction", "0"))
                execCommand(listOf("cmd", "power", "set-fixed-performance-mode-enabled", "true"))
            }

            val eventsPerSec = if (weighted >= 3.0f || curDragEnabled) "300" else "240"
            execCommand(listOf("setprop", "windowsmgr.max_events_per_sec", eventsPerSec))

            val pressureScale = if (curStableEnabled && stableFrac > 0f) {
                String.format(Locale.US, "%.2f", 0.50f + 0.15f * stableFrac)
            } else if (weighted >= 3.0f || curDragEnabled) {
                "0.25"
            } else {
                "0.40"
            }
            execCommand(listOf("setprop", "touch.pressure.scale", pressureScale))
            execCommand(listOf("setprop", "touch.size.scale", if (weighted >= 3.0f || curDragEnabled) "1.50" else "1.20"))
        }

        return pointerSpeed to outSpeed
    }

    private fun clearSessionAngleSettings(pkg: String) {
        val keys = listOf("angle_gl_driver_selection_pkgs", "angle_gl_driver_selection_values", "angle_egl_features")
        fun read(key: String): MutableList<String> {
            val raw = execCommand(listOf("settings", "get", "global", key))
            return if (raw == "null" || raw.isEmpty()) mutableListOf() else raw.split(',').toMutableList()
        }
        fun write(key: String, values: List<String>) {
            val raw = values.joinToString(",")
            if (raw.isEmpty()) execCommand(listOf("settings", "delete", "global", key))
            else execCommand(listOf("settings", "put", "global", key, raw))
        }
        val packages = read(keys[0])
        val drivers = read(keys[1])
        val features = read(keys[2])
        if (packages.isEmpty()) {
            // Earlier ZAYON builds could leave features behind after deleting driver lists.
            val managed = setOf("forceNearestFiltering", "forceNearestMipFiltering", "forceTextureLodOffset", "disableAnisotropicFiltering")
            if (features.isNotEmpty() && features.flatMap { it.split(':') }.all { it.isEmpty() || it in managed }) {
                write(keys[2], emptyList())
            }
            return
        }
        if (packages.size != drivers.size || features.size > packages.size) return
        val index = packages.indexOf(pkg)
        if (index < 0) return
        while (features.size < packages.size) features.add("")
        packages.removeAt(index)
        drivers.removeAt(index)
        features.removeAt(index)
        write(keys[0], packages)
        write(keys[1], drivers)
        write(keys[2], features)
    }

    // ANGLE stores package, driver and feature lists in matching index order.
    @Synchronized
    private fun configureBurikAngle(pkg: String, mode: String): String {
        val keys = listOf("angle_gl_driver_selection_pkgs", "angle_gl_driver_selection_values", "angle_egl_features")
        val before = keys.map { execCommand(listOf("settings", "get", "global", it)) }
        fun parse(value: String): MutableList<String> =
            if (value == "null" || value.isEmpty()) mutableListOf() else value.split(',').toMutableList()
        val packages = parse(before[0])
        val drivers = parse(before[1])
        val features = parse(before[2])
        if (packages.any { !packageRegex.matches(it) } || packages.size != drivers.size ||
            features.size > packages.size || packages.distinct().size != packages.size ||
            drivers.any { it !in setOf("angle", "native", "default") }) {
            return "ERRO: configuração ANGLE existente inconsistente; preservada."
        }
        while (features.size < packages.size) features.add("")
        val index = packages.indexOf(pkg)
        val managed = setOf("forceNearestFiltering", "forceNearestMipFiltering", "forceTextureLodOffset", "disableAnisotropicFiltering")
        if (mode == "OFF") {
            if (index < 0) return "Burik já desligado."
            val current = features[index].split(':').filter { it.isNotBlank() }
            if (current.none { it in managed }) return "Burik já desligado."
            features[index] = current.filterNot { it in managed }.joinToString(":")
            if (features[index].isEmpty() && drivers[index] == "angle") drivers[index] = "default"
        } else {
            val pos = if (index >= 0) index else {
                packages.add(pkg)
                drivers.add("angle")
                features.add("")
                packages.lastIndex
            }
            drivers[pos] = "angle"
            val preset = if (mode == "RETRO") {
                listOf("forceNearestFiltering", "forceNearestMipFiltering", "forceTextureLodOffset", "disableAnisotropicFiltering")
            } else {
                listOf("forceTextureLodOffset", "disableAnisotropicFiltering")
            }
            features[pos] = (features[pos].split(':').filter { it.isNotBlank() && it !in managed } + preset).distinct().joinToString(":")
        }
        val after = listOf(packages.joinToString(","), drivers.joinToString(","), features.joinToString(","))
        fun write(key: String, value: String): String =
            if (value == "null" || value.isEmpty()) execCommand(listOf("settings", "delete", "global", key))
            else execCommand(listOf("settings", "put", "global", key, value))
        for (i in keys.indices) {
            val result = write(keys[i], after[i])
            val read = execCommand(listOf("settings", "get", "global", keys[i]))
            if (result != "OK" || (read != after[i] && !(after[i].isEmpty() && read == "null"))) {
                for (j in keys.indices) write(keys[j], before[j])
                return "ERRO: Android não confirmou a configuração ANGLE de ${keys[i]}."
            }
        }
        return if (mode == "OFF") "Burik ANGLE desligado; reinicie o jogo."
        else "Burik ANGLE $mode configurado para $pkg. Feche e reabra o jogo. Renderização ainda não verificada."
    }

    @Synchronized
    override fun configureBurikGlesLayer(packageName: String?, mode: String?): String {
        val pkg = resolveTargetPackage(packageName) ?: return "Selecione um jogo válido."
        if (!graphicsSessionAllows(pkg)) return "Perfil salvo. Abra o jogo pelo ZAYON para aplicar os gráficos."
        val selectedMode = (mode ?: "OFF").uppercase(Locale.US)
        if (selectedMode !in setOf("OFF", "RETRO", "SMOOTH")) return "Modo Burik inválido."
        // Remove only the old layer owned by ZAYON, not third-party debug layers.
        if (execCommand(listOf("settings", "get", "global", "gpu_debug_layer_app")) == BuildConfig.APPLICATION_ID &&
            execCommand(listOf("settings", "get", "global", "gpu_debug_app")) == pkg &&
            execCommand(listOf("settings", "get", "global", "gpu_debug_layers_gles")) == "libGLES_zayon_burik.so") {
            for (key in listOf("enable_gpu_debug_layers", "gpu_debug_app", "gpu_debug_layers_gles", "gpu_debug_layer_app")) {
                execCommand(listOf("settings", "delete", "global", key))
            }
            execCommand(listOf("setprop", "debug.zayon.burik.mode", "off"))
        }
        return configureBurikAngle(pkg, selectedMode)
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

    @Synchronized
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
        if (!graphicsSessionAllows(pkg)) return "Perfil salvo. Abra o jogo pelo ZAYON para aplicar os gráficos."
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

    private fun detectForegroundPackage(includeOwn: Boolean = false): String? {
        val dumpsys = execCommand(listOf("dumpsys", "activity", "activities"))
        val patterns = listOf(
            Regex("mResumedActivity:.* ([a-zA-Z0-9._]+)/"),
            Regex("mFocusedActivity:.* ([a-zA-Z0-9._]+)/"),
            Regex("topResumedActivity=.* ([a-zA-Z0-9._]+)/")
        )
        for (pattern in patterns) {
            val match = pattern.find(dumpsys)?.groupValues?.getOrNull(1)
            if (!match.isNullOrBlank() && packageRegex.matches(match) && (includeOwn || match != BuildConfig.APPLICATION_ID)) {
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
