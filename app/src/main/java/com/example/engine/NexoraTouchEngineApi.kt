package com.example.engine

import android.content.Context
import android.hardware.input.InputManager
import android.view.InputDevice
import android.view.MotionEvent
import com.example.overlay.TouchAreaMode
import com.example.shizuku.ShizukuBridge
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

data class TouchDeviceApiInfo(
    val deviceName: String,
    val maxXRange: Int,
    val maxYRange: Int,
    val activeBackendLabel: String
)

data class ScaledSwipeResult(
    val startX: Float,
    val startY: Float,
    val endX: Float,
    val endY: Float,
    val durationMs: Int,
    val holdDurationMs: Int = 0,
    val initialDelayMs: Int = 0
)

/**
 * Hardware InputDevice inspector + pure Shizuku-Next Touch API helper.
 * AccessibilityService is never used or required; all gameplay touches pass
 * directly to the game underneath without interception.
 */
object NexoraTouchEngineApi {

    fun inspectTouchscreenApi(context: Context): TouchDeviceApiInfo {
        val inputManager = context.getSystemService(InputManager::class.java)
        var foundName = "Touchscreen Padrão"
        var maxX = context.resources.displayMetrics.widthPixels
        var maxY = context.resources.displayMetrics.heightPixels

        if (inputManager != null) {
            for (id in inputManager.inputDeviceIds) {
                val dev = runCatching { inputManager.getInputDevice(id) }.getOrNull() ?: continue
                if (dev.supportsSource(InputDevice.SOURCE_TOUCHSCREEN)) {
                    foundName = dev.name.ifBlank { "Touchscreen #$id" }
                    val rangeX = dev.getMotionRange(MotionEvent.AXIS_X, InputDevice.SOURCE_TOUCHSCREEN)
                    val rangeY = dev.getMotionRange(MotionEvent.AXIS_Y, InputDevice.SOURCE_TOUCHSCREEN)
                    if (rangeX != null) maxX = rangeX.max.roundToInt().coerceAtLeast(1)
                    if (rangeY != null) maxY = rangeY.max.roundToInt().coerceAtLeast(1)
                    break
                }
            }
        }

        val backend = if (ShizukuBridge.status.value.isReady) {
            "API Shizuku-Next (${ShizukuBridge.status.value.uidLabel})"
        } else {
            "Aguardando Shizuku-Next"
        }

        return TouchDeviceApiInfo(
            deviceName = foundName,
            maxXRange = maxX,
            maxYRange = maxY,
            activeBackendLabel = backend
        )
    }

    fun isShizukuTouchReady(): Boolean = ShizukuBridge.status.value.isReady

    fun isPointInTouchArea(
        rawX: Float,
        screenWidthPx: Int,
        areaMode: TouchAreaMode
    ): Boolean {
        if (screenWidthPx <= 0) return true
        val half = screenWidthPx / 2f
        return when (areaMode) {
            TouchAreaMode.FULL_SCREEN,
            TouchAreaMode.FOCUS_CIRCLE -> true
            TouchAreaMode.LEFT_SIDE -> rawX <= half
            TouchAreaMode.RIGHT_SIDE -> rawX >= half
        }
    }

    fun computeScaledSwipe(
        startX: Float,
        startY: Float,
        rawDx: Float,
        rawDy: Float,
        sensiX: Float,
        sensiY: Float,
        dragBoostEnabled: Boolean,
        dragPercent: Int,
        screenWidthPx: Int,
        screenHeightPx: Int,
        density: Float,
        sensiEnabled: Boolean = true,
        sensiAcceleration: Boolean = true,
        velocityPxPerSec: Float = 0f,
        stableAimEnabled: Boolean = false,
        stableAimPercent: Int = 50,
        stableAimDelayMs: Int = 0
    ): ScaledSwipeResult {
        val clampedX = Math.max(0.5f, Math.min(5.0f, sensiX))
        val clampedY = Math.max(0.5f, Math.min(5.0f, sensiY))
        val isUpward = rawDy < 0f
        val dragMult = if (dragBoostEnabled && dragPercent > 0) {
            val pct = dragPercent.coerceIn(0, 100) / 100f
            if (isUpward) 1.0f + pct * 0.85f else 1.0f + pct * 0.35f
        } else {
            1.0f
        }

        val scaleX = if (!sensiEnabled) 1.0f else clampedX
        val scaleY = if (!sensiEnabled) 1.0f else clampedY

        val velocityDpPerSec = if (velocityPxPerSec > 0f && density > 0f) {
            velocityPxPerSec / density
        } else {
            0f
        }
        val accelMult = if (sensiEnabled && sensiAcceleration && velocityDpPerSec > 280f) {
            1.0f + (((velocityDpPerSec - 280f) / 1800f).coerceIn(0f, 1f) * 0.70f)
        } else {
            1.0f
        }

        var stabilizedDx = rawDx
        var stabilizedDy = rawDy
        val stableFrac = if (stableAimEnabled && stableAimPercent > 0) {
            (stableAimPercent.coerceIn(0, 100) / 100f)
        } else {
            0f
        }
        if (stableFrac > 0f) {
            // Suppress unwanted micro-oscillations / cross-axis wobble while keeping intentional aim smooth
            if (abs(rawDy) > abs(rawDx) * 1.15f) {
                stabilizedDx *= (1f - 0.65f * stableFrac)
            } else if (abs(rawDx) > abs(rawDy) * 1.15f) {
                stabilizedDy *= (1f - 0.55f * stableFrac)
            }
        }

        val effectiveDx = stabilizedDx * scaleX * accelMult
        val effectiveDy = stabilizedDy * scaleY * accelMult * dragMult * (1f - 0.16f * stableFrac)

        val minDist = (2f + stableFrac * 4f) * density
        val mag = hypot(effectiveDx, effectiveDy)
        val finalDx = if (mag < minDist && abs(rawDx) + abs(rawDy) < 2f * density) 0f else effectiveDx
        val finalDy = if (mag < minDist && abs(rawDx) + abs(rawDy) < 2f * density) 0f else effectiveDy

        val endX = (startX + finalDx).coerceIn(10f, (screenWidthPx - 10f).coerceAtLeast(10f))
        val endY = (startY + finalDy).coerceIn(10f, (screenHeightPx - 10f).coerceAtLeast(10f))

        val distDp = (hypot(endX - startX, endY - startY) / density).coerceIn(8f, 420f)
        val baseDurationMs = (65f + distDp * 0.36f).roundToInt().coerceIn(65, 200)
        val stableSmoothAdd = (stableFrac * 24f).roundToInt()

        return ScaledSwipeResult(
            startX = startX,
            startY = startY,
            endX = endX,
            endY = endY,
            durationMs = (baseDurationMs + stableSmoothAdd).coerceIn(65, 230),
            holdDurationMs = if (stableFrac > 0f) (25 + (stableFrac * 45f).roundToInt()) else 0,
            initialDelayMs = if (stableAimEnabled) stableAimDelayMs.coerceIn(0, 300) else 0
        )
    }

    suspend fun dispatchScaledSwipe(swipe: ScaledSwipeResult): Boolean {
        if (!ShizukuBridge.status.value.isReady) return false
        return ShizukuBridge.injectDragSwipeHold(
            startX = swipe.startX,
            startY = swipe.startY,
            endX = swipe.endX,
            endY = swipe.endY,
            moveDurationMs = swipe.durationMs,
            holdDurationMs = swipe.holdDurationMs,
            initialDelayMs = swipe.initialDelayMs
        )
    }

    fun deriveCoherentMidGain(
        peakGain: Float,
        mode: com.example.overlay.SensiCurveMode
    ): Float {
        val peak = peakGain.coerceIn(0.5f, 20.0f)
        return when (mode) {
            com.example.overlay.SensiCurveMode.LINEAR -> peak
            com.example.overlay.SensiCurveMode.CATMULL_ROM -> {
                if (peak >= 1.0f) (1.0f + (peak - 1.0f) * 0.72f).coerceIn(1.0f, peak)
                else (1.0f - (1.0f - peak) * 0.72f).coerceIn(peak, 1.0f)
            }
            com.example.overlay.SensiCurveMode.EXPONENTIAL -> {
                if (peak >= 1.0f) (1.0f + (peak - 1.0f) * 0.56f).coerceIn(1.0f, peak)
                else (1.0f - (1.0f - peak) * 0.56f).coerceIn(peak, 1.0f)
            }
            com.example.overlay.SensiCurveMode.NEAREST -> {
                if (peak >= 1.0f) (1.0f + (peak - 1.0f) * 0.68f).coerceIn(1.0f, peak)
                else (1.0f - (1.0f - peak) * 0.68f).coerceIn(peak, 1.0f)
            }
        }
    }

    /**
     * Evaluates an X or Y sensitivity multiplier along the active graphics curve [0.5x..5.0x]
     * from normalized swipe velocity uNorm in [0f..1f]. Mirrors nexora_touch_motor.cpp 1:1.
     */
    fun evaluateSensitivityCurve(
        mode: com.example.overlay.SensiCurveMode,
        uNorm: Float,
        midGain: Float,
        peakGain: Float,
        accelerationEnabled: Boolean = true
    ): Float {
        val x = uNorm.coerceIn(0f, 1f)
        val peak = peakGain.coerceIn(0.5f, 20.0f)
        if (!accelerationEnabled && mode == com.example.overlay.SensiCurveMode.LINEAR) {
            return peak
        }

        val startFrac = if (mode == com.example.overlay.SensiCurveMode.LINEAR) 0.68f else 0.48f
        val startGain: Float
        val orderedMid: Float
        if (peak >= 1.0f) {
            startGain = (1.0f + (peak - 1.0f) * startFrac).coerceIn(1.0f, peak)
            orderedMid = midGain.coerceIn(startGain, peak)
        } else {
            startGain = (1.0f - (1.0f - peak) * startFrac).coerceIn(peak, 1.0f)
            orderedMid = midGain.coerceIn(peak, startGain)
        }

        if (mode == com.example.overlay.SensiCurveMode.LINEAR) {
            return (startGain + (peak - startGain) * x).coerceIn(0.5f, 20.0f)
        }

        val first = x <= 0.5f
        val t = if (first) x * 2f else (x - 0.5f) * 2f
        val left = if (first) startGain else orderedMid
        val right = if (first) orderedMid else peak
        val segMin = minOf(left, right)
        val segMax = maxOf(left, right)

        val result = when (mode) {
            com.example.overlay.SensiCurveMode.LINEAR -> left + (right - left) * t
            com.example.overlay.SensiCurveMode.NEAREST -> if (t < 0.5f) left else right
            com.example.overlay.SensiCurveMode.EXPONENTIAL -> {
                val power = if (first) 1.45 else 1.32
                val eased = Math.pow(t.toDouble(), power).toFloat()
                left + (right - left) * eased
            }
            com.example.overlay.SensiCurveMode.CATMULL_ROM -> {
                val m0 = if (first) (orderedMid - startGain) * 0.85f else (peak - startGain) * 0.50f
                val m1 = if (first) (peak - startGain) * 0.50f else (peak - orderedMid) * 0.85f
                val t2 = t * t
                val t3 = t2 * t
                val hermite = (2f * t3 - 3f * t2 + 1f) * left +
                    (t3 - 2f * t2 + t) * m0 +
                    (-2f * t3 + 3f * t2) * right +
                    (t3 - t2) * m1
                hermite.coerceIn(segMin, segMax)
            }
        }
        return result.coerceIn(0.5f, 20.0f)
    }
}
