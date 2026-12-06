package com.example.shizuku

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
        val safeX = sensiX.coerceIn(0.5f, 5.0f)
        val safeY = sensiY.coerceIn(0.5f, 5.0f)
        val avg = ((safeX + safeY) / 2f).coerceIn(0.5f, 5.0f)
        val pointerSpeed = (((avg - 0.5f) / 4.5f) * 7f).roundToInt().coerceIn(0, 7)

        val outSpeed = execCommand(
            listOf("settings", "put", "system", "pointer_speed", pointerSpeed.toString())
        )
        if (touchBoost) {
            execCommand(listOf("settings", "put", "system", "touch_exploration_enabled", "0"))
        }

        val xFmt = String.format(Locale.US, "%.2f", safeX)
        val yFmt = String.format(Locale.US, "%.2f", safeY)
        return "Sensi X:${xFmt}x Y:${yFmt}x • Ponteiro $pointerSpeed/7 (DPI mantido • $outSpeed)"
    }

    override fun resetTouchSensitivity(): String {
        val outSpeed = execCommand(listOf("settings", "put", "system", "pointer_speed", "0"))
        return "Sensi restaurada ao padrão (Ponteiro 0 • $outSpeed)"
    }

    override fun applyReducedGraphics(
        packageName: String?,
        downscaleFactor: Float,
        performanceMode: Boolean
    ): String {
        val safeScale = downscaleFactor.coerceIn(0.35f, 1.0f)
        val pkg = resolveTargetPackage(packageName)
            ?: return "Abra um jogo ou selecione-o no Espaço (resolução da tela intacta)."

        val modeArg = if (performanceMode) "performance" else "standard"
        val modeCode = if (performanceMode) 2 else 1
        val scaleArg = if (safeScale >= 0.99f) "disable" else String.format(Locale.US, "%.2f", safeScale)

        val modeRes = execCommand(listOf("cmd", "game", "mode", modeArg, pkg))
        val downRes = execCommand(listOf("cmd", "game", "downscale", scaleArg, pkg))

        // Persist per-game overlay intervention without touching global wm size or wm density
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
                    "mode=$modeCode,downscaleFactor=$scaleArg"
                )
            )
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
        return "Gráficos nativos restaurados em $pkg ($r1 / $r2)"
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
        performanceMode: Boolean
    ): String {
        val safeScale = downscaleFactor.coerceIn(0.35f, 1.0f)
        val pkg = resolveTargetPackage(packageName)
            ?: return "Selecione um jogo no Espaço ou abra o jogo antes de aplicar Textura Leve."

        val modeArg = if (performanceMode) "performance" else "standard"
        val modeCode = if (performanceMode) 2 else 1
        val scaleArg = if (safeScale >= 0.99f) "disable" else String.format(Locale.US, "%.2f", safeScale)

        val modeRes = execCommand(listOf("cmd", "game", "mode", modeArg, pkg))
        val downRes = execCommand(listOf("cmd", "game", "downscale", scaleArg, pkg))

        if (safeScale >= 0.99f) {
            execCommand(listOf("cmd", "device_config", "delete", "game_overlay", pkg))
            execCommand(listOf("setprop", "debug.egl.force_msaa", "0"))
            execCommand(listOf("setprop", "debug.hwui.disable_vsync", "false"))
            return "Textura original restaurada em $pkg ($downRes)"
        }

        execCommand(
            listOf(
                "cmd",
                "device_config",
                "put",
                "game_overlay",
                pkg,
                "mode=$modeCode,downscaleFactor=$scaleArg"
            )
        )
        // Best-effort lightweight GL/Surface hints via shell permissions (never touches wm size / wm density)
        execCommand(listOf("setprop", "debug.egl.force_msaa", "0"))
        if (crispPixels) {
            execCommand(listOf("setprop", "debug.hwui.filter_test_overhead", "false"))
        }
        val pct = (safeScale * 100f).roundToInt()
        val crispTag = if (crispPixels) "Pixels Nítidos" else "Suave"
        val stepTag = if (steppedDistance) " • Degraus" else ""
        return "Textura Leve ($pct% • $crispTag$stepTag) em $pkg ($modeRes / $downRes)"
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
        // Fallback check via resumed activity if window focus didn't capture it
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
