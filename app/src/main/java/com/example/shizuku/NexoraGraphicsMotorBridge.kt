package com.example.shizuku

import android.os.Build
import java.io.File

/**
 * JNI bridge to Nexora's dedicated C++ Graphics & GPU Pipeline Engine (`libnexora_graphics_engine.so`),
 * loaded inside the privileged Shizuku UserService process (and available for local EGL/Vulkan GPU inspection).
 */
object NexoraGraphicsMotorBridge {

    @Volatile
    private var libraryLoaded: Boolean = false

    @Volatile
    private var loadError: String? = null

    init {
        ensureLoaded()
    }

    @Synchronized
    fun ensureLoaded(): Boolean {
        if (libraryLoaded) return true
        try {
            System.loadLibrary("nexora_graphics_engine")
            libraryLoaded = true
            loadError = null
            return true
        } catch (primaryErr: Throwable) {
            val directPath = findSoNextToApk()
            if (directPath != null) {
                try {
                    System.load(directPath)
                    libraryLoaded = true
                    loadError = null
                    return true
                } catch (fallbackErr: Throwable) {
                    loadError = fallbackErr.message ?: primaryErr.message ?: "JNI load failed"
                }
            } else {
                loadError = primaryErr.message ?: primaryErr.javaClass.simpleName
            }
            return false
        }
    }

    private fun findSoNextToApk(): String? {
        return runCatching {
            val maps = File("/proc/self/maps").takeIf { it.canRead() }?.readLines() ?: return@runCatching null
            val apkLine = maps.firstOrNull { line ->
                line.contains("nexora", ignoreCase = true) && line.contains(".apk")
            } ?: return@runCatching null
            val apkPath = apkLine.substringAfter('/').let { "/$it" }.substringBefore(" (").trim()
            val libRoot = File(File(apkPath).parentFile ?: return@runCatching null, "lib")
            if (!libRoot.isDirectory) return@runCatching null

            val abiCandidates = buildList {
                Build.SUPPORTED_ABIS.forEach { abi ->
                    when (abi) {
                        "arm64-v8a" -> add("arm64")
                        "armeabi-v7a", "armeabi" -> add("arm")
                        else -> add(abi)
                    }
                    add(abi)
                }
                add("arm64")
                add("arm")
                add("x86_64")
                add("x86")
            }.distinct()

            for (abiDir in abiCandidates) {
                val candidate = File(File(libRoot, abiDir), "libnexora_graphics_engine.so")
                if (candidate.exists() && candidate.canRead()) {
                    return@runCatching candidate.absolutePath
                }
            }
            null
        }.getOrNull()
    }

    fun applyOrUpdateGraphicsMotor(
        packageName: String,
        presetKey: String,
        fpsLimit: Int,
        downscaleFactor: Float,
        gameModeCode: Int,
        msaa4x: Boolean,
        colorSaturation: Float,
        colorMode: String,
        textureLodBias: Float,
        driverMode: String,
        disableVsync: Boolean,
        crispPixels: Boolean,
        steppedDistance: Boolean,
        forceGpu: Boolean,
        preserveSensiAndHud: Boolean
    ): String {
        if (!ensureLoaded()) {
            return "JNI_UNAVAILABLE:${loadError ?: "unknown"}"
        }
        return runCatching {
            nativeApplyGraphicsMotor(
                packageName,
                presetKey,
                fpsLimit,
                downscaleFactor,
                gameModeCode,
                msaa4x,
                colorSaturation,
                colorMode,
                textureLodBias,
                driverMode,
                disableVsync,
                crispPixels,
                steppedDistance,
                forceGpu,
                preserveSensiAndHud
            )
        }.getOrElse { err ->
            "JNI_ERR:${err.message ?: err.javaClass.simpleName}"
        }
    }

    fun stopGraphicsMotor(restoreSystem: Boolean = true): String {
        if (!libraryLoaded) return "PARADO"
        return runCatching { nativeStopGraphicsMotor(restoreSystem) }.getOrElse { "PARADO" }
    }

    fun getStatus(): String {
        if (!libraryLoaded) return "JNI_UNAVAILABLE:${loadError ?: "não carregado"}"
        return runCatching { nativeGetGraphicsStatus() }.getOrElse { "ERRO:${it.message}" }
    }

    fun inspectGpuHardware(): String {
        if (!ensureLoaded()) return "GPU:Indisponível"
        return runCatching { nativeInspectGpuHardware() }.getOrElse { "GPU:Erro" }
    }

    fun isRunning(): Boolean {
        if (!libraryLoaded) return false
        return runCatching { nativeIsGraphicsRunning() }.getOrDefault(false)
    }

    private external fun nativeApplyGraphicsMotor(
        packageName: String,
        presetKey: String,
        fpsLimit: Int,
        downscaleFactor: Float,
        gameModeCode: Int,
        msaa4x: Boolean,
        colorSaturation: Float,
        colorMode: String,
        textureLodBias: Float,
        driverMode: String,
        disableVsync: Boolean,
        crispPixels: Boolean,
        steppedDistance: Boolean,
        forceGpu: Boolean,
        preserveSensiAndHud: Boolean
    ): String

    private external fun nativeStopGraphicsMotor(restoreSystem: Boolean): String

    private external fun nativeGetGraphicsStatus(): String

    private external fun nativeInspectGpuHardware(): String

    private external fun nativeIsGraphicsRunning(): Boolean
}
