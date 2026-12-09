package com.example.shizuku

import android.os.Build
import java.io.File

/**
 * JNI bridge to Nexora's own C++ multi-touch evdev/uinput motor (`libnexora_touch_engine.so`),
 * loaded inside the privileged Shizuku UserService process.
 */
object NexoraTouchMotorBridge {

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
            System.loadLibrary("nexora_touch_engine")
            libraryLoaded = true
            loadError = null
            return true
        } catch (primaryErr: Throwable) {
            // Fallback for Shizuku app_process instances where nativeLibraryDir wasn't propagated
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
                val candidate = File(File(libRoot, abiDir), "libnexora_touch_engine.so")
                if (candidate.exists() && candidate.canRead()) {
                    return@runCatching candidate.absolutePath
                }
            }
            null
        }.getOrNull()
    }

    fun startOrUpdateMotor(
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
        if (!ensureLoaded()) {
            return "JNI_UNAVAILABLE:${loadError ?: "unknown"}"
        }
        return runCatching {
            nativeStartOrUpdateMotor(
                screenW, screenH, rotation,
                dragEnabled, dragPercent, dragCxPx, dragCyPx, dragRadiusPx,
                stableEnabled, stablePercent, stableDelayMs, stableCxPx, stableCyPx, stableRadiusPx,
                focusEnabled, focusCxPx, focusCyPx, focusRadiusPx,
                touchAreaMode, sensiEnabled, sensiAccel, sensiX, sensiY
            )
        }.getOrElse { err ->
            "JNI_ERR:${err.message ?: err.javaClass.simpleName}"
        }
    }

    fun updateSensitivityCurve(
        curveMode: Int,
        midX: Float,
        midY: Float,
        smoothing: Int,
        deadzonePx: Float
    ): String {
        if (!ensureLoaded()) {
            return "JNI_UNAVAILABLE:${loadError ?: "unknown"}"
        }
        return runCatching {
            nativeUpdateSensitivityCurve(curveMode, midX, midY, smoothing, deadzonePx)
        }.getOrElse { err ->
            "JNI_ERR:${err.message ?: err.javaClass.simpleName}"
        }
    }

    fun stopMotor(): String {
        if (!libraryLoaded) return "PARADO"
        return runCatching { nativeStopMotor() }.getOrElse { "PARADO" }
    }

    fun getStatus(): String {
        if (!libraryLoaded) return "JNI_UNAVAILABLE:${loadError ?: "não carregado"}"
        return runCatching { nativeGetStatus() }.getOrElse { "ERRO:${it.message}" }
    }

    fun isRunning(): Boolean {
        if (!libraryLoaded) return false
        return runCatching { nativeIsRunning() }.getOrDefault(false)
    }

    private external fun nativeStartOrUpdateMotor(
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
    ): String

    private external fun nativeUpdateSensitivityCurve(
        curveMode: Int,
        midX: Float,
        midY: Float,
        smoothing: Int,
        deadzonePx: Float
    ): String

    private external fun nativeStopMotor(): String

    private external fun nativeGetStatus(): String

    private external fun nativeIsRunning(): Boolean
}
