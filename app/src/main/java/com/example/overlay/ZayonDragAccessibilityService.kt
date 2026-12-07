package com.example.overlay

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Fallback gesture injector using Android's official AccessibilityService.dispatchGesture
 * so the Drag Circle can lift the aim upward even when Shizuku-Next is not running.
 */
class ZayonDragAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        private var activeInstance: ZayonDragAccessibilityService? = null

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        fun isReady(): Boolean = activeInstance != null

        fun dispatchDragSwipe(
            startX: Float,
            startY: Float,
            endX: Float,
            endY: Float,
            durationMs: Long,
            holdDurationMs: Long = 0L,
            initialDelayMs: Long = 0L,
            onFinished: (() -> Unit)? = null
        ): Boolean {
            val service = activeInstance ?: return false
            val safeMoveDuration = durationMs.coerceIn(40L, 420L)
            val safeHold = holdDurationMs.coerceIn(0L, 350L)
            val safeInitialDelay = initialDelayMs.coerceIn(0L, 300L)

            val climbPath = Path().apply {
                moveTo(startX, startY)
                val ctrlX = startX + (endX - startX) * 0.35f
                val ctrlY = startY + (endY - startY) * 0.78f
                quadTo(ctrlX, ctrlY, endX, endY)
            }

            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
                (safeHold >= 20L || safeInitialDelay >= 20L)
            ) {
                val hasDelay = safeInitialDelay >= 20L
                val hasHold = safeHold >= 20L

                fun dispatchHoldAtApex(prevStroke: GestureDescription.StrokeDescription) {
                    val holdPath = Path().apply {
                        moveTo(endX, endY)
                        lineTo(endX, endY - 0.5f)
                    }
                    val holdStroke = prevStroke.continueStroke(holdPath, 0L, safeHold, false)
                    val holdGesture = GestureDescription.Builder().addStroke(holdStroke).build()
                    val ok = runCatching {
                        service.dispatchGesture(
                            holdGesture,
                            object : GestureResultCallback() {
                                override fun onCompleted(gestureDescription: GestureDescription?) {
                                    onFinished?.invoke()
                                }
                                override fun onCancelled(gestureDescription: GestureDescription?) {
                                    onFinished?.invoke()
                                }
                            },
                            null
                        )
                    }.getOrDefault(false)
                    if (!ok) onFinished?.invoke()
                }

                fun dispatchClimb(delayStroke: GestureDescription.StrokeDescription?) {
                    val climbStroke = if (delayStroke != null) {
                        delayStroke.continueStroke(climbPath, 0L, safeMoveDuration, hasHold)
                    } else {
                        GestureDescription.StrokeDescription(climbPath, 0L, safeMoveDuration, hasHold)
                    }
                    val climbGesture = GestureDescription.Builder().addStroke(climbStroke).build()
                    val ok = runCatching {
                        service.dispatchGesture(
                            climbGesture,
                            object : GestureResultCallback() {
                                override fun onCompleted(gestureDescription: GestureDescription?) {
                                    if (hasHold) dispatchHoldAtApex(climbStroke) else onFinished?.invoke()
                                }
                                override fun onCancelled(gestureDescription: GestureDescription?) {
                                    onFinished?.invoke()
                                }
                            },
                            null
                        )
                    }.getOrDefault(false)
                    if (!ok) onFinished?.invoke()
                }

                if (hasDelay) {
                    val delayPath = Path().apply {
                        moveTo(startX, startY)
                        lineTo(startX, startY + 0.5f)
                    }
                    val delayStroke = GestureDescription.StrokeDescription(delayPath, 0L, safeInitialDelay, true)
                    val delayGesture = GestureDescription.Builder().addStroke(delayStroke).build()
                    val ok = runCatching {
                        service.dispatchGesture(
                            delayGesture,
                            object : GestureResultCallback() {
                                override fun onCompleted(gestureDescription: GestureDescription?) {
                                    dispatchClimb(delayStroke)
                                }
                                override fun onCancelled(gestureDescription: GestureDescription?) {
                                    onFinished?.invoke()
                                }
                            },
                            null
                        )
                    }.getOrDefault(false)
                    if (!ok) onFinished?.invoke()
                    return ok
                } else {
                    dispatchClimb(null)
                    return true
                }
            }

            val totalDuration = (safeMoveDuration + safeHold).coerceIn(40L, 620L)
            val stroke = GestureDescription.StrokeDescription(climbPath, 0L, totalDuration)
            val gesture = GestureDescription.Builder()
                .addStroke(stroke)
                .build()
            val accepted = runCatching {
                service.dispatchGesture(
                    gesture,
                    object : GestureResultCallback() {
                        override fun onCompleted(gestureDescription: GestureDescription?) {
                            onFinished?.invoke()
                        }

                        override fun onCancelled(gestureDescription: GestureDescription?) {
                            onFinished?.invoke()
                        }
                    },
                    null
                )
            }.getOrDefault(false)
            if (!accepted) {
                onFinished?.invoke()
            }
            return accepted
        }

        fun openAccessibilitySettings(context: Context) {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        activeInstance = this
        _isConnected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // No-op: strictly gesture-only service for Drag Circle assist
    }

    override fun onInterrupt() {
        // No-op
    }

    override fun onUnbind(intent: Intent?): Boolean {
        if (activeInstance === this) {
            activeInstance = null
        }
        _isConnected.value = false
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (activeInstance === this) {
            activeInstance = null
        }
        _isConnected.value = false
        super.onDestroy()
    }
}
