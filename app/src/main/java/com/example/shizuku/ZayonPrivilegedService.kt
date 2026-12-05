package com.example.shizuku

import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.Locale
import kotlin.system.exitProcess

class ZayonPrivilegedService : IZayonPrivilegedService.Stub() {

    private val packageRegex = Regex("^[a-zA-Z0-9._]+$")

    override fun destroy() {
        exitProcess(0)
    }

    override fun applyTouchAndDpi(pointerSpeed: Int, targetDensityDpi: Int): String {
        val safeSpeed = pointerSpeed.coerceIn(-7, 7)
        val out1 = execCommand(listOf("settings", "put", "system", "pointer_speed", safeSpeed.toString()))
        val out2 = if (targetDensityDpi in 180..640) {
            execCommand(listOf("wm", "density", targetDensityDpi.toString()))
        } else {
            "DPI mantido"
        }
        return "Velocidade ponteiro=$safeSpeed | $out1 | $out2".trim()
    }

    override fun resetTouchAndDpi(): String {
        val out1 = execCommand(listOf("settings", "put", "system", "pointer_speed", "0"))
        val out2 = execCommand(listOf("wm", "density", "reset"))
        return "Padrão restaurado ($out1 / $out2)".trim()
    }

    override fun applyReducedGraphics(
        packageName: String?,
        downscaleFactor: Float,
        performanceMode: Boolean
    ): String {
        val safeScale = downscaleFactor.coerceIn(0.35f, 1.0f)
        val pkg = packageName?.trim().orEmpty()

        if (pkg.isNotEmpty() && packageRegex.matches(pkg)) {
            val modeArg = if (performanceMode) "performance" else "standard"
            val scaleArg = if (safeScale >= 0.99f) "disable" else String.format(Locale.US, "%.2f", safeScale)
            val modeRes = execCommand(listOf("cmd", "game", "mode", modeArg, pkg))
            val downRes = execCommand(listOf("cmd", "game", "downscale", scaleArg, pkg))
            return "Jogo=$pkg | Escala=$scaleArg | $modeRes | $downRes".trim()
        }

        // Global display downscale fallback via wm size when no specific package is provided
        if (safeScale >= 0.99f) {
            val resetRes = execCommand(listOf("wm", "size", "reset"))
            return "Resolução global restaurada: $resetRes"
        }

        val phys = parsePhysicalResolution() ?: return "Não foi possível ler resolução física"
        val scaledW = ((phys.first * safeScale).toInt() / 2) * 2
        val scaledH = ((phys.second * safeScale).toInt() / 2) * 2
        val sizeRes = execCommand(listOf("wm", "size", "${scaledW}x${scaledH}"))
        return "Resolução global ${scaledW}x${scaledH} (${(safeScale * 100).toInt()}%): $sizeRes"
    }

    override fun resetReducedGraphics(packageName: String?): String {
        val pkg = packageName?.trim().orEmpty()
        val results = mutableListOf<String>()
        if (pkg.isNotEmpty() && packageRegex.matches(pkg)) {
            results += execCommand(listOf("cmd", "game", "downscale", "disable", pkg))
            results += execCommand(listOf("cmd", "game", "mode", "standard", pkg))
        }
        results += execCommand(listOf("wm", "size", "reset"))
        return "Gráficos restaurados: ${results.joinToString(" | ")}"
    }

    override fun getDisplayBaseline(): String {
        val size = execCommand(listOf("wm", "size"))
        val density = execCommand(listOf("wm", "density"))
        return "$size • $density"
    }

    private fun parsePhysicalResolution(): Pair<Int, Int>? {
        val output = execCommand(listOf("wm", "size"))
        val match = Regex("(\\d+)x(\\d+)").find(output) ?: return null
        val w = match.groupValues[1].toIntOrNull() ?: return null
        val h = match.groupValues[2].toIntOrNull() ?: return null
        return w to h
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
