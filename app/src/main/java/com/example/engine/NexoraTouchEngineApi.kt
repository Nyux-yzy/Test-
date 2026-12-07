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
        val clampedX = Math.max(0.5f, Math.min(20.0f, sensiX))
        val clampedY = Math.max(0.5f, Math.min(20.0f, sensiY))
        val isUpward = rawDy < 0f
        val dragMult = if (dragBoostEnabled && dragPercent > 0) {
            val pct = dragPercent.coerceIn(0, 100) / 100f
            if (isUpward) 1.0f + pct * 0.85f else 1.0f + pct * 0.35f
        } else {
            1.0f
        }

        val scaleX = when {
            !sensiEnabled -> 1.0f
            clampedX < 1.0f -> clampedX
            else -> 1.0f + (clampedX - 1.0f) * 0.95f
        }
        val scaleY = when {
            !sensiEnabled -> 1.0f
            clampedY < 1.0f -> clampedY
            else -> 1.0f + (clampedY - 1.0f) * 0.85f
        }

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
}
