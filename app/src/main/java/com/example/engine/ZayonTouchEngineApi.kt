package com.example.engine

import android.content.Context
import android.hardware.input.InputManager
import android.view.InputDevice
import android.view.MotionEvent
import com.example.overlay.TouchAreaMode
import com.example.overlay.ZayonDragAccessibilityService
import com.example.shizuku.ShizukuBridge
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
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
    val durationMs: Int
)

/**
 * Hardware InputDevice inspector + unified Touch API dispatcher combining:
 * 1) Shizuku-Next privileged InputManager.injectInputEvent Binder API
 * 2) Android official AccessibilityService.dispatchGesture API fallback
 */
object ZayonTouchEngineApi {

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

        val backend = when {
            ShizukuBridge.status.value.isReady -> "API Shizuku InputManager"
            ZayonDragAccessibilityService.isReady() -> "API Acessibilidade (Gesture)"
            else -> "Aguardando API (Shizuku ou Acessibilidade)"
        }

        return TouchDeviceApiInfo(
            deviceName = foundName,
            maxXRange = maxX,
            maxYRange = maxY,
            activeBackendLabel = backend
        )
    }

    fun isAnyInjectionApiReady(): Boolean {
        return ShizukuBridge.status.value.isReady || ZayonDragAccessibilityService.isReady()
    }

    fun isPointInTouchArea(
        rawX: Float,
        screenWidthPx: Int,
        areaMode: TouchAreaMode
    ): Boolean {
        if (screenWidthPx <= 0) return true
        val half = screenWidthPx / 2f
        return when (areaMode) {
            TouchAreaMode.FULL_SCREEN -> true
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
        density: Float
    ): ScaledSwipeResult {
        val clampedX = Math.max(0.5f, Math.min(20.0f, sensiX))
        val clampedY = Math.max(0.5f, Math.min(20.0f, sensiY))
        val isUpward = rawDy < 0f
        val dragMult = if (dragBoostEnabled && dragPercent > 0 && isUpward) {
            1.0f + (dragPercent.coerceIn(0, 100) / 100f) * 1.45f
        } else {
            1.0f
        }

        val effectiveDx = rawDx * (0.75f + clampedX * 0.45f)
        val effectiveDy = rawDy * (0.75f + clampedY * 0.45f) * dragMult

        val minDist = 12f * density
        val mag = hypot(effectiveDx, effectiveDy)
        val finalDx = if (mag < minDist && abs(rawDx) + abs(rawDy) < 4f * density) 0f else effectiveDx
        val finalDy = if (mag < minDist && abs(rawDx) + abs(rawDy) < 4f * density) 0f else effectiveDy

        val endX = (startX + finalDx).coerceIn(10f, (screenWidthPx - 10f).coerceAtLeast(10f))
        val endY = (startY + finalDy).coerceIn(10f, (screenHeightPx - 10f).coerceAtLeast(10f))

        val distDp = (hypot(endX - startX, endY - startY) / density).coerceIn(8f, 360f)
        val durationMs = (75f + distDp * 0.45f).roundToInt().coerceIn(75, 220)

        return ScaledSwipeResult(
            startX = startX,
            startY = startY,
            endX = endX,
            endY = endY,
            durationMs = durationMs
        )
    }

    suspend fun dispatchScaledSwipe(swipe: ScaledSwipeResult): Boolean {
        if (ShizukuBridge.status.value.isReady) {
            val ok = ShizukuBridge.injectDragSwipe(
                startX = swipe.startX,
                startY = swipe.startY,
                endX = swipe.endX,
                endY = swipe.endY,
                durationMs = swipe.durationMs
            )
            if (ok) return true
        }
        if (ZayonDragAccessibilityService.isReady()) {
            val done = CompletableDeferred<Boolean>()
            val accepted = ZayonDragAccessibilityService.dispatchDragSwipe(
                startX = swipe.startX,
                startY = swipe.startY,
                endX = swipe.endX,
                endY = swipe.endY,
                durationMs = swipe.durationMs.toLong()
            ) {
                if (!done.isCompleted) done.complete(true)
            }
            if (!accepted) return false
            return withTimeoutOrNull(650L) { done.await() } ?: false
        }
        return false
    }
}
