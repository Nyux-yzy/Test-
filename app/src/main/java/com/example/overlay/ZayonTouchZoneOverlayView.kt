package com.example.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import kotlin.math.hypot

/**
 * Transparent on-screen Touch Zone overlay ("Tela inteira", "Lado esquerdo", "Lado direito")
 * that captures swipes when the user enables the live Sensi X/Y API zone and dispatches
 * multiplied X/Y movement via Shizuku InputManager or AccessibilityService.
 */
@SuppressLint("ClickableViewAccessibility")
class ZayonTouchZoneOverlayView(
    context: Context,
    private val onZoneSwipe: (startX: Float, startY: Float, rawDx: Float, rawDy: Float) -> Unit
) : View(context) {

    private val density = context.resources.displayMetrics.density

    var areaMode: TouchAreaMode = TouchAreaMode.FULL_SCREEN
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
        color = 0x5538BDF8.toInt()
    }

    private val cornerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.4f * density
        strokeCap = Paint.Cap.ROUND
        color = 0xAA38BDF8.toInt()
    }

    private var downRawX = 0f
    private var downRawY = 0f
    private var lastRawX = 0f
    private var lastRawY = 0f
    private var dispatched = false

    init {
        setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    lastRawX = event.rawX
                    lastRawY = event.rawY
                    dispatched = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    lastRawX = event.rawX
                    lastRawY = event.rawY
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    if (!dispatched && hypot(dx, dy) >= 16f * density) {
                        dispatched = true
                        onZoneSwipe(downRawX, downRawY, dx, dy)
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (!dispatched && event.actionMasked == MotionEvent.ACTION_UP) {
                        dispatched = true
                        onZoneSwipe(downRawX, downRawY, lastRawX - downRawX, lastRawY - downRawY)
                    }
                    true
                }
                else -> false
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val pad = 2f * density
        val len = 18f * density

        // Subtle cyan outline + crisp corner brackets indicating active Sensi API zone
        canvas.drawRect(pad, pad, w - pad, h - pad, borderPaint)

        // Top-left
        canvas.drawLine(pad, pad, pad + len, pad, cornerPaint)
        canvas.drawLine(pad, pad, pad, pad + len, cornerPaint)
        // Top-right
        canvas.drawLine(w - pad - len, pad, w - pad, pad, cornerPaint)
        canvas.drawLine(w - pad, pad, w - pad, pad + len, cornerPaint)
        // Bottom-left
        canvas.drawLine(pad, h - pad, pad + len, h - pad, cornerPaint)
        canvas.drawLine(pad, h - pad - len, pad, h - pad, cornerPaint)
        // Bottom-right
        canvas.drawLine(w - pad - len, h - pad, w - pad, h - pad, cornerPaint)
        canvas.drawLine(w - pad, h - pad - len, w - pad, h - pad, cornerPaint)
    }
}
