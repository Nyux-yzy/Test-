package com.example.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View

/**
 * Pass-through visual HUD overlay indicating the active Touch Engine area
 * ("Tela inteira", "Lado esquerdo", "Lado direito").
 *
 * Must remain strictly non-touchable (FLAG_NOT_TOUCHABLE + false from onTouchEvent)
 * so normal taps, multi-touch, joystick, and camera drag pass straight through to the game.
 */
class NexoraTouchZoneOverlayView(
    context: Context
) : View(context) {

    private val density = context.resources.displayMetrics.density

    var areaMode: TouchAreaMode = TouchAreaMode.FULL_SCREEN
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    var showBorder: Boolean = true
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.4f * density
        color = 0x4438BDF8.toInt()
    }

    private val cornerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.2f * density
        strokeCap = Paint.Cap.ROUND
        color = 0x9938BDF8.toInt()
    }

    init {
        isClickable = false
        isFocusable = false
    }

    override fun onTouchEvent(event: MotionEvent?): Boolean = false

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!showBorder) return
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val pad = 2f * density
        val len = 18f * density

        // A moldura acompanha a área selecionada: tela inteira, metade esquerda ou metade direita.
        // O tamanho/posição da janela já é calculado pelo serviço conforme areaMode.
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
