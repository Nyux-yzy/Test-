package com.example.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View

enum class CrosshairStyle(val label: String) {
    DOT("Ponto"),
    CROSS("Cruz"),
    CIRCLE_DOT("Círculo"),
    DIAMOND("Diamante")
}

enum class CrosshairColorOption(val label: String, val colorInt: Int) {
    CYAN("Ciano", 0xFF00E5FF.toInt()),
    MINT("Verde", 0xFF00FF9D.toInt()),
    CORAL("Vermelho", 0xFFFF476F.toInt()),
    AMBER("Amarelo", 0xFFFFB020.toInt())
}

class CrosshairOverlayView(context: Context) : View(context) {

    var style: CrosshairStyle = CrosshairStyle.CROSS
        set(value) {
            field = value
            invalidate()
        }

    var colorInt: Int = CrosshairColorOption.CYAN.colorInt
        set(value) {
            field = value
            paint.color = value
            invalidate()
        }

    var sizeDp: Float = 20f
        set(value) {
            field = value
            invalidate()
        }

    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(180, 0, 0, 0)
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = colorInt
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = colorInt
        style = Paint.Style.FILL
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val density = resources.displayMetrics.density
        val cx = width / 2f
        val cy = height / 2f
        val radiusPx = sizeDp * density * 0.5f
        val strokePx = (2.2f * density).coerceAtLeast(2f)

        paint.color = colorInt
        paint.strokeWidth = strokePx
        fillPaint.color = colorInt
        shadowPaint.strokeWidth = strokePx + 2f * density

        when (style) {
            CrosshairStyle.DOT -> {
                canvas.drawCircle(cx, cy, (radiusPx * 0.35f).coerceAtLeast(4f) + density, shadowPaint)
                canvas.drawCircle(cx, cy, (radiusPx * 0.35f).coerceAtLeast(4f), fillPaint)
            }
            CrosshairStyle.CROSS -> {
                val gap = radiusPx * 0.28f
                val arm = radiusPx
                drawCrossLine(canvas, cx - arm, cy, cx - gap, cy)
                drawCrossLine(canvas, cx + gap, cy, cx + arm, cy)
                drawCrossLine(canvas, cx, cy - arm, cx, cy - gap)
                drawCrossLine(canvas, cx, cy + gap, cx, cy + arm)
                canvas.drawCircle(cx, cy, 1.8f * density, fillPaint)
            }
            CrosshairStyle.CIRCLE_DOT -> {
                canvas.drawCircle(cx, cy, radiusPx * 0.78f, shadowPaint)
                canvas.drawCircle(cx, cy, radiusPx * 0.78f, paint)
                canvas.drawCircle(cx, cy, 2.5f * density, fillPaint)
            }
            CrosshairStyle.DIAMOND -> {
                val r = radiusPx * 0.8f
                val path = android.graphics.Path().apply {
                    moveTo(cx, cy - r)
                    lineTo(cx + r, cy)
                    lineTo(cx, cy + r)
                    lineTo(cx - r, cy)
                    close()
                }
                canvas.drawPath(path, shadowPaint)
                canvas.drawPath(path, paint)
                canvas.drawCircle(cx, cy, 2.2f * density, fillPaint)
            }
        }
    }

    private fun drawCrossLine(canvas: Canvas, x1: Float, y1: Float, x2: Float, y2: Float) {
        canvas.drawLine(x1, y1, x2, y2, shadowPaint)
        canvas.drawLine(x1, y1, x2, y2, paint)
    }
}
