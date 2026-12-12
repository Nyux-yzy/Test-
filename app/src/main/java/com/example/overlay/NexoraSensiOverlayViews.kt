package com.example.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

private const val SENSI_BG_TOP = 0xF2060A18.toInt()
private const val SENSI_BG_BOTTOM = 0xF7071024.toInt()
private const val SENSI_VIOLET = 0xFF24F3FF.toInt()
private const val SENSI_VIOLET_BORDER = 0xFF1E4B94.toInt()
private const val SENSI_WHITE = 0xFFF3F8FF.toInt()
private const val SENSI_MUTED = 0xFF9BB0D4.toInt()

/**
 * Chamfered dark-navy card with top center notch flare and glowing cyan border
 * matching the "SENSIBILIDADE" floating overlay design.
 */
class NexoraSensiCardFrameLayout(context: Context) : FrameLayout(context) {
    private val density = context.resources.displayMetrics.density
    private val path = Path()
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4.2f * density
        color = 0x3324F3FF
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.4f * density
        color = SENSI_VIOLET_BORDER
    }

    init {
        setWillNotDraw(false)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0) {
            fillPaint.shader = LinearGradient(
                0f, 0f, w.toFloat(), h.toFloat(),
                SENSI_BG_TOP, SENSI_BG_BOTTOM,
                Shader.TileMode.CLAMP
            )
        }
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val pad = 3f * density
        val chamfer = 18f * density
        val notchDepth = 12f * density
        val topCenterHalf = (w * 0.16f).coerceIn(58f * density, 130f * density)
        val cx = w / 2f

        path.reset()
        path.moveTo(pad + chamfer, pad + notchDepth)
        path.lineTo(cx - topCenterHalf - 16f * density, pad + notchDepth)
        path.lineTo(cx - topCenterHalf, pad)
        path.lineTo(cx + topCenterHalf, pad)
        path.lineTo(cx + topCenterHalf + 16f * density, pad + notchDepth)
        path.lineTo(w - pad - chamfer, pad + notchDepth)
        path.lineTo(w - pad, pad + notchDepth + chamfer)
        path.lineTo(w - pad, h - pad - chamfer)
        path.lineTo(w - pad - chamfer, h - pad)
        path.lineTo(cx + topCenterHalf * 0.85f + 12f * density, h - pad)
        path.lineTo(cx + topCenterHalf * 0.85f, h - pad - 6f * density)
        path.lineTo(cx - topCenterHalf * 0.85f, h - pad - 6f * density)
        path.lineTo(cx - topCenterHalf * 0.85f - 12f * density, h - pad)
        path.lineTo(pad + chamfer, h - pad)
        path.lineTo(pad, h - pad - chamfer)
        path.lineTo(pad, pad + notchDepth + chamfer)
        path.close()

        canvas.drawPath(path, fillPaint)
        canvas.drawPath(path, glowPaint)
        canvas.drawPath(path, borderPaint)
        super.onDraw(canvas)
    }
}

/**
 * Chamfered violet switch with a sliding diamond thumb.
 */
@SuppressLint("ClickableViewAccessibility")
class NexoraVioletDiamondSwitch(
    context: Context,
    initialChecked: Boolean,
    private val onCheckedChange: (Boolean) -> Unit
) : View(context) {
    private val density = context.resources.displayMetrics.density
    private val pillPath = Path()
    private val diamondPath = Path()

    var isChecked: Boolean = initialChecked
        private set

    fun setChecked(checked: Boolean, notify: Boolean = false) {
        if (isChecked != checked) {
            isChecked = checked
            invalidate()
            if (notify) onCheckedChange(checked)
        }
    }

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.3f * density
    }
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val thumbBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.2f * density
        color = SENSI_VIOLET
    }

    init {
        setOnClickListener {
            if (!isEnabled) return@setOnClickListener
            setChecked(!isChecked, notify = true)
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val pad = 1.5f * density
        val ch = (h - pad * 2f) * 0.34f
        pillPath.reset()
        pillPath.moveTo(pad + ch, pad)
        pillPath.lineTo(w - pad - ch, pad)
        pillPath.lineTo(w - pad, h / 2f)
        pillPath.lineTo(w - pad - ch, h - pad)
        pillPath.lineTo(pad + ch, h - pad)
        pillPath.lineTo(pad, h / 2f)
        pillPath.close()

        bgPaint.color = if (isChecked) SENSI_VIOLET else 0xFF1D1D31.toInt()
        strokePaint.color = if (isChecked) SENSI_VIOLET else 0xFF475569.toInt()
        canvas.drawPath(pillPath, bgPaint)
        canvas.drawPath(pillPath, strokePaint)

        val cy = h / 2f
        val r = (h - pad * 2f) * 0.31f
        val thumbCx = if (isChecked) w - pad - ch - r * 0.65f else pad + ch + r * 0.65f
        diamondPath.reset()
        diamondPath.moveTo(thumbCx, cy - r)
        diamondPath.lineTo(thumbCx + r, cy)
        diamondPath.lineTo(thumbCx, cy + r)
        diamondPath.lineTo(thumbCx - r, cy)
        diamondPath.close()

        thumbPaint.color = if (isChecked) 0xFF0A0E17.toInt() else SENSI_MUTED
        canvas.drawPath(diamondPath, thumbPaint)
        if (isChecked) {
            canvas.drawPath(diamondPath, thumbBorderPaint)
        }
    }
}

/**
 * Violet hexagonal icon badge with stylized touch/hand silhouette for "Ajustes de Sensi".
 */
class NexoraSensiHexIconView(context: Context) : View(context) {
    private val density = context.resources.displayMetrics.density
    private val hexPath = Path()
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0xFF211B36.toInt()
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.4f * density
        color = SENSI_VIOLET
    }
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.6f * density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = SENSI_VIOLET
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val cx = w / 2f
        val cy = h / 2f
        val r = (min(w, h) / 2f) - 2f * density

        hexPath.reset()
        for (i in 0 until 6) {
            val angle = Math.toRadians((60.0 * i) - 90.0)
            val px = cx + (r * kotlin.math.cos(angle)).toFloat()
            val py = cy + (r * kotlin.math.sin(angle)).toFloat()
            if (i == 0) hexPath.moveTo(px, py) else hexPath.lineTo(px, py)
        }
        hexPath.close()
        canvas.drawPath(hexPath, fillPaint)
        canvas.drawPath(hexPath, strokePaint)

        // Touch ripple arc + pointer hand inside
        val fingerR = r * 0.25f
        canvas.drawArc(
            RectF(cx - fingerR * 1.3f, cy - fingerR * 1.9f, cx + fingerR * 1.3f, cy + fingerR * 0.7f),
            195f,
            150f,
            false,
            iconPaint
        )
        canvas.drawLine(cx, cy - r * 0.22f, cx, cy + r * 0.34f, iconPaint)
        canvas.drawLine(cx - r * 0.16f, cy + r * 0.12f, cx + r * 0.20f, cy + r * 0.12f, iconPaint)
        canvas.drawCircle(cx, cy - r * 0.24f, 1.5f * density, iconPaint)
    }
}

/**
 * Tactical preview box highlighting the selected touch zone (Left, Fullscreen, Right, Focus Circle).
 */
class NexoraSensiZonePreviewView(
    context: Context,
    private val monoFont: Typeface?
) : View(context) {
    private val density = context.resources.displayMetrics.density
    private val clipPath = Path()

    var areaMode: TouchAreaMode = TouchAreaMode.RIGHT_SIDE
        set(value) {
            field = value
            invalidate()
        }

    var focusXPercent: Float = 0.72f
        set(value) {
            field = value.coerceIn(0.10f, 0.90f)
            invalidate()
        }

    var focusYPercent: Float = 0.56f
        set(value) {
            field = value.coerceIn(0.12f, 0.88f)
            invalidate()
        }

    var focusSizeDp: Int = 130
        set(value) {
            field = value.coerceIn(60, 240)
            invalidate()
        }

    private val skyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val hillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1A2A24.toInt() }
    private val towerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF283A4E.toInt()
        strokeWidth = 1.4f * density
        style = Paint.Style.STROKE
    }
    private val hudMockPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x44CBD5E1
        style = Paint.Style.STROKE
        strokeWidth = 1.1f * density
    }
    private val zoneFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x3D1E40AF.toInt()
        style = Paint.Style.FILL
    }
    private val zoneVioletFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x4424F3FF
        style = Paint.Style.FILL
    }
    private val zoneStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = SENSI_VIOLET
        style = Paint.Style.STROKE
        strokeWidth = 1.8f * density
    }
    private val labelBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xCC130F22.toInt()
        style = Paint.Style.FILL
    }
    private val labelTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = SENSI_VIOLET
        textSize = 9.5f * density
        typeface = monoFont ?: Typeface.MONOSPACE
        isFakeBoldText = true
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = SENSI_VIOLET_BORDER
        style = Paint.Style.STROKE
        strokeWidth = 1.4f * density
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0) {
            skyPaint.shader = LinearGradient(
                0f, 0f, 0f, h.toFloat(),
                0xFF23374B.toInt(), 0xFF131F2B.toInt(),
                Shader.TileMode.CLAMP
            )
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val r = 10f * density
        clipPath.reset()
        clipPath.addRoundRect(RectF(1f, 1f, w - 1f, h - 1f), r, r, Path.Direction.CW)

        canvas.save()
        canvas.clipPath(clipPath)

        // Tactical night map horizon backdrop
        canvas.drawRect(0f, 0f, w, h, skyPaint)
        val groundY = h * 0.62f
        canvas.drawRect(0f, groundY, w, h, hillPaint)
        // Distant silhouette hills + radio tower on right + character silhouette center
        canvas.drawLine(w * 0.78f, groundY + 6f * density, w * 0.82f, h * 0.16f, towerPaint)
        canvas.drawLine(w * 0.86f, groundY + 6f * density, w * 0.82f, h * 0.16f, towerPaint)
        canvas.drawLine(w * 0.79f, h * 0.34f, w * 0.85f, h * 0.34f, towerPaint)
        // Mini character silhouette in middle
        canvas.drawCircle(w * 0.50f, h * 0.52f, 5f * density, hillPaint)
        canvas.drawRoundRect(
            RectF(w * 0.47f, h * 0.58f, w * 0.53f, h * 0.82f),
            3f * density, 3f * density, hillPaint
        )
        // Subtle mock in-game HUD dots
        canvas.drawCircle(w * 0.14f, h * 0.74f, 10f * density, hudMockPaint)
        canvas.drawCircle(w * 0.88f, h * 0.72f, 11f * density, hudMockPaint)
        canvas.drawCircle(w * 0.78f, h * 0.80f, 7f * density, hudMockPaint)

        // Highlight active zone
        val zoneTag: String
        when (areaMode) {
            TouchAreaMode.LEFT_SIDE -> {
                canvas.drawRect(0f, 0f, w / 2f, h, zoneVioletFillPaint)
                zoneTag = "ESQUERDA"
            }
            TouchAreaMode.FULL_SCREEN -> {
                canvas.drawRect(0f, 0f, w, h, zoneVioletFillPaint)
                zoneTag = "TELA INTEIRA"
            }
            TouchAreaMode.RIGHT_SIDE -> {
                canvas.drawRect(w / 2f, 0f, w, h, zoneVioletFillPaint)
                zoneTag = "DIREITA"
            }
            TouchAreaMode.FOCUS_CIRCLE -> {
                val cx = (focusXPercent * w).coerceIn(18f * density, w - 18f * density)
                val cy = (focusYPercent * h).coerceIn(18f * density, h - 18f * density)
                val circleR = ((focusSizeDp / 240f) * min(w, h) * 0.36f).coerceIn(14f * density, min(w, h) * 0.42f)
                canvas.drawCircle(cx, cy, circleR, zoneVioletFillPaint)
                canvas.drawCircle(cx, cy, circleR, zoneStrokePaint)
                canvas.drawLine(cx - 5f * density, cy, cx + 5f * density, cy, zoneStrokePaint)
                canvas.drawLine(cx, cy - 5f * density, cx, cy + 5f * density, zoneStrokePaint)
                zoneTag = "ÁREA DE FOCO"
            }
        }

        // Zone label pill
        val tw = labelTextPaint.measureText(zoneTag)
        val badgeW = tw + 12f * density
        val badgeH = 16f * density
        val bx = when (areaMode) {
            TouchAreaMode.LEFT_SIDE -> 8f * density
            TouchAreaMode.RIGHT_SIDE -> w - badgeW - 8f * density
            else -> (w - badgeW) / 2f
        }
        val by = 7f * density
        canvas.drawRoundRect(RectF(bx, by, bx + badgeW, by + badgeH), 5f * density, 5f * density, labelBgPaint)
        canvas.drawText(zoneTag, bx + 6f * density, by + 11.5f * density, labelTextPaint)

        canvas.restore()
        canvas.drawRoundRect(RectF(1f, 1f, w - 1f, h - 1f), r, r, borderPaint)
    }
}

/**
 * Compact X/Y sensitivity curve preview rendered inside the floating "SENSIBILIDADE" HUD.
 */
class NexoraSensiCurveMiniView(
    context: Context,
    private val monoFont: Typeface?
) : View(context) {
    private val density = context.resources.displayMetrics.density
    private val clipPath = Path()
    private val curvePathX = Path()
    private val curvePathY = Path()
    private val fillPathX = Path()

    var curveMode: SensiCurveMode = SensiCurveMode.CATMULL_ROM
        set(value) {
            field = value
            invalidate()
        }
    var midGainX: Float = 1.85f
        set(value) {
            field = value.coerceIn(0.5f, 20.0f)
            invalidate()
        }
    var midGainY: Float = 2.25f
        set(value) {
            field = value.coerceIn(0.5f, 20.0f)
            invalidate()
        }
    var peakGainX: Float = 2.61f
        set(value) {
            field = value.coerceIn(0.5f, 20.0f)
            invalidate()
        }
    var peakGainY: Float = 2.30f
        set(value) {
            field = value.coerceIn(0.5f, 20.0f)
            invalidate()
        }
    var accelerationEnabled: Boolean = true
        set(value) {
            field = value
            invalidate()
        }

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF101322.toInt()
        style = Paint.Style.FILL
    }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x266D5CC4
        strokeWidth = 0.8f * density
        style = Paint.Style.STROKE
    }
    private val fillPaintX = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x2624F3FF
        style = Paint.Style.FILL
    }
    private val strokePaintX = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = SENSI_VIOLET
        strokeWidth = 1.8f * density
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val strokePaintY = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF5EEAD4.toInt()
        strokeWidth = 1.6f * density
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val tagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = SENSI_VIOLET
        textSize = 7.8f * density
        typeface = monoFont ?: Typeface.MONOSPACE
        isFakeBoldText = true
    }
    private val axisLegendPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 7.5f * density
        typeface = monoFont ?: Typeface.MONOSPACE
        isFakeBoldText = true
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF302A46.toInt()
        strokeWidth = 1f * density
        style = Paint.Style.STROKE
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val r = 8f * density
        clipPath.reset()
        clipPath.addRoundRect(RectF(1f, 1f, w - 1f, h - 1f), r, r, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(clipPath)

        canvas.drawRect(0f, 0f, w, h, bgPaint)

        val padL = 6f * density
        val padR = 6f * density
        val padT = 13f * density
        val padB = 5f * density
        val gw = (w - padL - padR).coerceAtLeast(10f)
        val gh = (h - padT - padB).coerceAtLeast(10f)

        canvas.drawLine(padL, padT + gh * 0.5f, padL + gw, padT + gh * 0.5f, gridPaint)
        canvas.drawLine(padL + gw * 0.5f, padT, padL + gw * 0.5f, padT + gh, gridPaint)

        fun gainToY(gain: Float): Float {
            val norm = ((gain.coerceIn(0.5f, 20.0f) - 0.5f) / 19.5f).coerceIn(0f, 1f)
            return padT + gh * (1f - norm)
        }

        curvePathX.reset()
        curvePathY.reset()
        fillPathX.reset()
        val samples = 24
        for (i in 0..samples) {
            val u = i / samples.toFloat()
            val px = padL + gw * u
            val gx = com.example.engine.NexoraTouchEngineApi.evaluateSensitivityCurve(curveMode, u, midGainX, peakGainX, accelerationEnabled)
            val gy = com.example.engine.NexoraTouchEngineApi.evaluateSensitivityCurve(curveMode, u, midGainY, peakGainY, accelerationEnabled)
            val yx = gainToY(gx)
            val yy = gainToY(gy)
            if (i == 0) {
                curvePathX.moveTo(px, yx)
                curvePathY.moveTo(px, yy)
                fillPathX.moveTo(px, padT + gh)
                fillPathX.lineTo(px, yx)
            } else {
                curvePathX.lineTo(px, yx)
                curvePathY.lineTo(px, yy)
                fillPathX.lineTo(px, yx)
            }
            if (i == samples) {
                fillPathX.lineTo(px, padT + gh)
                fillPathX.close()
            }
        }
        canvas.drawPath(fillPathX, fillPaintX)
        canvas.drawPath(curvePathY, strokePaintY)
        canvas.drawPath(curvePathX, strokePaintX)

        val modeShort = when (curveMode) {
            SensiCurveMode.LINEAR -> "LINEAR"
            SensiCurveMode.CATMULL_ROM -> "CURVA-S"
            SensiCurveMode.EXPONENTIAL -> "PROG"
            SensiCurveMode.NEAREST -> "DEGRAU"
        }
        canvas.drawText("CURVA • $modeShort", padL, 9.5f * density, tagPaint)

        axisLegendPaint.color = SENSI_VIOLET
        canvas.drawText("X", w - 21f * density, 9.5f * density, axisLegendPaint)
        axisLegendPaint.color = 0xFF5EEAD4.toInt()
        canvas.drawText("Y", w - 12f * density, 9.5f * density, axisLegendPaint)

        canvas.restore()
        canvas.drawRoundRect(RectF(1f, 1f, w - 1f, h - 1f), r, r, borderPaint)
    }
}

/**
 * Floating "Área de foco" circle overlay.
 * - In edit mode: draggable anywhere on screen to position the focus area.
 * - In gameplay: strictly pass-through (`FLAG_NOT_TOUCHABLE` + false) so all touches
 *   reach the game unimpeded while Shizuku applies Sensi calibration.
 */
@SuppressLint("ClickableViewAccessibility")
class NexoraFocusAreaCircleView(
    context: Context,
    private val onDragCircle: (dx: Int, dy: Int) -> Unit
) : View(context) {

    private val density = context.resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    var circleOpacityPercent: Int = 45
        set(value) {
            field = value.coerceIn(10, 100)
            invalidate()
        }

    var isEditMode: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    var isAssistEnabled: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val crossPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private var downRawX = 0f
    private var downRawY = 0f
    private var lastRawX = 0f
    private var lastRawY = 0f
    private var moved = false

    init {
        setOnTouchListener { _, event ->
            if (!isEditMode) {
                return@setOnTouchListener false
            }
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    lastRawX = event.rawX
                    lastRawY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!moved && hypot(event.rawX - downRawX, event.rawY - downRawY) > touchSlop) {
                        moved = true
                        lastRawX = event.rawX
                        lastRawY = event.rawY
                    }
                    if (moved) {
                        val dx = (event.rawX - lastRawX).roundToInt()
                        val dy = (event.rawY - lastRawY).roundToInt()
                        if (dx != 0 || dy != 0) {
                            lastRawX += dx
                            lastRawY += dy
                            onDragCircle(dx, dy)
                        }
                    }
                    true
                }
                else -> true
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val cx = w / 2f
        val cy = h / 2f
        val r = (min(w, h) / 2f) - 2.5f * density
        if (r <= 4f) return
        val op = (circleOpacityPercent / 100f).coerceIn(0.10f, 1.0f)

        fillPaint.color = SENSI_VIOLET
        fillPaint.alpha = (op * (if (isEditMode) 52f else 22f)).roundToInt().coerceIn(8, 120)
        canvas.drawCircle(cx, cy, r, fillPaint)

        ringPaint.color = SENSI_VIOLET
        ringPaint.strokeWidth = (if (isEditMode) 2.2f else 1.4f) * density
        ringPaint.alpha = (op * 215f).roundToInt().coerceIn(28, 255)
        canvas.drawCircle(cx, cy, r, ringPaint)

        crossPaint.color = SENSI_VIOLET
        crossPaint.strokeWidth = 1.2f * density
        crossPaint.alpha = (op * 140f).roundToInt().coerceIn(18, 180)
        val cLen = r * 0.16f
        canvas.drawLine(cx - cLen, cy, cx + cLen, cy, crossPaint)
        canvas.drawLine(cx, cy - cLen, cx, cy + cLen, crossPaint)
    }
}

class NexoraFocusAreaPanelController(
    val rootView: View,
    private val sizeValueTv: TextView,
    private val sizeSlider: NexoraDragStepperSlider,
    private val opacityValueTv: TextView,
    private val opacitySlider: NexoraDragStepperSlider,
    private val motorStatusTv: TextView
) {
    fun sync(
        sizeDp: Int,
        opacityPct: Int,
        shizukuReady: Boolean,
        nativeMotorActive: Boolean = false,
        nativeMotorLabel: String = ""
    ) {
        val safeSize = sizeDp.coerceIn(60, 240)
        val safeOpacity = opacityPct.coerceIn(10, 100)
        sizeValueTv.text = "${safeSize}dp"
        sizeSlider.currentValue = safeSize
        opacityValueTv.text = "${safeOpacity}%"
        opacitySlider.currentValue = safeOpacity

        if (shizukuReady) {
            motorStatusTv.text = when {
                nativeMotorActive -> "✓ Motor Nativo EVDEV ativo • Sensi no círculo de foco"
                nativeMotorLabel.isNotBlank() -> "✓ $nativeMotorLabel"
                else -> "✓ Shizuku-Next ativo • Sensi aplicada sem bloquear toque"
            }
            motorStatusTv.setTextColor(0xFF34D399.toInt())
            motorStatusTv.isClickable = false
        } else {
            motorStatusTv.text = "⚠ Toque aqui para conectar o Shizuku-Next"
            motorStatusTv.setTextColor(0xFFFBBF24.toInt())
            motorStatusTv.isClickable = true
        }
    }
}

fun buildNexoraFocusAreaPanel(
    context: Context,
    spaceFont: Typeface?,
    monoFont: Typeface?,
    bodyFont: Typeface?,
    initialSizeDp: Int,
    initialOpacityPct: Int,
    onPanelDrag: (dx: Int, dy: Int) -> Unit,
    onSizeChanged: (Int) -> Unit,
    onOpacityChanged: (Int) -> Unit,
    onClosePanel: () -> Unit,
    onConfirmPanel: () -> Unit,
    onOpenMotorSettings: () -> Unit
): NexoraFocusAreaPanelController {
    val density = context.resources.displayMetrics.density
    fun dp(v: Int): Int = (v * density).roundToInt()

    val root = NexoraDragPanelFrameLayout(context).apply {
        setPadding(dp(16), dp(14), dp(16), dp(14))
        onPanelDragDelta = onPanelDrag
    }

    val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

    val headerRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, 0, 0, dp(10))
    }
    val gripTv = TextView(context).apply {
        text = "⋮⋮"
        setTextColor(SENSI_MUTED)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        setPadding(0, 0, dp(8), 0)
    }
    val titleTv = TextView(context).apply {
        text = "ÁREA DE FOCO"
        setTextColor(SENSI_WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
        typeface = spaceFont ?: Typeface.DEFAULT_BOLD
        setTypeface(typeface, Typeface.BOLD)
        letterSpacing = 0.14f
    }
    val closeBtn = TextView(context).apply {
        text = "✕"
        gravity = Gravity.CENTER
        setTextColor(SENSI_WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 8f * density
            setColor(0x9912243A.toInt())
            setStroke(dp(1), SENSI_VIOLET_BORDER)
        }
        setOnClickListener { onClosePanel() }
    }
    val confirmBtn = TextView(context).apply {
        text = "✓"
        gravity = Gravity.CENTER
        setTextColor(0xFF130F22.toInt())
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        typeface = Typeface.DEFAULT_BOLD
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 8f * density
            setColor(SENSI_VIOLET)
        }
        setOnClickListener { onConfirmPanel() }
    }
    headerRow.addView(gripTv)
    headerRow.addView(titleTv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
    headerRow.addView(closeBtn, LinearLayout.LayoutParams(dp(30), dp(30)).apply { marginEnd = dp(8) })
    headerRow.addView(confirmBtn, LinearLayout.LayoutParams(dp(30), dp(30)))
    col.addView(headerRow)

    fun addBlock(
        label: String,
        minVal: Int,
        maxVal: Int,
        step: Int,
        initVal: Int,
        suffix: String,
        onChanged: (Int) -> Unit
    ): Pair<TextView, NexoraDragStepperSlider> {
        val labelRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(4), 0, dp(2))
        }
        val nameTv = TextView(context).apply {
            text = label
            setTextColor(0xFFD0DFEE.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = bodyFont ?: Typeface.DEFAULT
        }
        val valTv = TextView(context).apply {
            text = "$initVal$suffix"
            setTextColor(SENSI_VIOLET)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = monoFont ?: Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
        }
        labelRow.addView(nameTv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        labelRow.addView(valTv)
        col.addView(labelRow)

        val slider = NexoraDragStepperSlider(
            context = context,
            minValue = minVal,
            maxValue = maxVal,
            stepSize = step,
            initialValue = initVal,
            onValueChanged = { v ->
                valTv.text = "$v$suffix"
                onChanged(v)
            }
        )
        col.addView(slider, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(34)).apply {
            bottomMargin = dp(4)
        })
        return valTv to slider
    }

    val (sizeTv, sizeSlider) = addBlock("Tamanho do círculo", 60, 240, 10, initialSizeDp, "dp", onSizeChanged)
    val (opTv, opSlider) = addBlock("Opacidade", 10, 100, 5, initialOpacityPct, "%", onOpacityChanged)

    val motorStatusTv = TextView(context).apply {
        text = "✓ Shizuku-Next ativo"
        setTextColor(0xFF34D399.toInt())
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
        typeface = bodyFont ?: Typeface.DEFAULT_BOLD
        setTypeface(typeface, Typeface.BOLD)
        setPadding(0, dp(4), 0, dp(2))
        setOnClickListener { onOpenMotorSettings() }
    }
    col.addView(motorStatusTv)

    val hintTv = TextView(context).apply {
        text = "Arraste o círculo rosa na tela para posicionar a área"
        setTextColor(SENSI_MUTED)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
        typeface = bodyFont ?: Typeface.DEFAULT
        setPadding(0, dp(2), 0, 0)
    }
    col.addView(hintTv)

    root.addView(col, FrameLayout.LayoutParams(
        FrameLayout.LayoutParams.MATCH_PARENT,
        FrameLayout.LayoutParams.WRAP_CONTENT
    ))

    return NexoraFocusAreaPanelController(
        rootView = root,
        sizeValueTv = sizeTv,
        sizeSlider = sizeSlider,
        opacityValueTv = opTv,
        opacitySlider = opSlider,
        motorStatusTv = motorStatusTv
    )
}
