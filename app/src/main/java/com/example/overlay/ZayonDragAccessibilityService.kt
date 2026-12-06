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
            onFinished: (() -> Unit)? = null
        ): Boolean {
            val service = activeInstance ?: return false
            val safeDuration = durationMs.coerceIn(70L, 420L)
            val path = Path().apply {
                moveTo(startX, startY)
                // Quadratic curve accelerates upward first (capa flick) and eases at the top
                val ctrlX = startX + (endX - startX) * 0.38f
                val ctrlY = startY + (endY - startY) * 0.74f
                quadTo(ctrlX, ctrlY, endX, endY)
            }
            val stroke = GestureDescription.StrokeDescription(path, 0L, safeDuration)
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
