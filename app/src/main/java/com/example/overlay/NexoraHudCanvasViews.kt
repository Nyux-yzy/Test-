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
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

internal const val HUD_NAVY_TOP = 0xEE0B0A14.toInt()
internal const val HUD_NAVY_BOTTOM = 0xF50A0A14.toInt()
internal const val HUD_VIOLET = 0xFFB49AFF.toInt()
internal const val HUD_VIOLET_GLOW = 0xFFD0C3FF.toInt()
internal const val HUD_VIOLET_DIM = 0xAA5145A4.toInt()
internal const val HUD_CYAN = 0xFF5EEAD4.toInt()
internal const val HUD_CYAN_BRIGHT = 0xFFD0C3FF.toInt()
internal const val HUD_MINT = 0xFF34D399.toInt()
internal const val HUD_CORAL = 0xFFFF4D6D.toInt()
internal const val HUD_AMBER = 0xFFFBBF24.toInt()
internal const val HUD_TEXT = 0xFFF8FAFC.toInt()
internal const val HUD_TEXT_DIM = 0xFF94A3B8.toInt()
internal const val HUD_HEX_FILL = 0xAA101622.toInt()
internal const val HUD_HEX_ACTIVE = 0xCC281E4A.toInt()

/**
 * Circular Nexora monogram bubble matching the violet-and-cyan HUD design.
 */
class NexoraFloatingBubbleView(
    context: Context,
    private val spaceFont: Typeface?
) : View(context) {

    private val density = context.resources.displayMetrics.density

    var scalePercent: Int = 100
        set(value) {
            field = value.coerceIn(60, 150)
            requestLayout()
            invalidate()
        }

    var opacityPercent: Int = 92
        set(value) {
            field = value.coerceIn(20, 100)
            invalidate()
        }

    var isRecordingActive: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    var isDraggingBubble: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.0f * density
    }
    private val innerGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.0f * density
    }
    private val letterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        typeface = spaceFont ?: Typeface.DEFAULT_BOLD
    }
    private val recDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0xFFFF3B5C.toInt()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val baseDp = 46f * (scalePercent / 100f)
        val px = (baseDp * density).roundToInt().coerceAtLeast((32 * density).roundToInt())
        setMeasuredDimension(px, px)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val alphaRatio = (opacityPercent / 100f).coerceIn(0.20f, 1.0f)
        val mainAlpha = (alphaRatio * 255f).roundToInt().coerceIn(45, 255)
        val cx = w / 2f
        val cy = h / 2f
        val r = (min(w, h) / 2f) - 2.2f * density

        bgPaint.color = if (isDraggingBubble) 0xFF171A2B.toInt() else 0xFF11121D.toInt()
        bgPaint.alpha = (alphaRatio * 238f).roundToInt().coerceIn(55, 245)
        canvas.drawCircle(cx, cy, r, bgPaint)

        ringPaint.color = if (isDraggingBubble) HUD_VIOLET_GLOW else HUD_VIOLET
        ringPaint.alpha = mainAlpha
        canvas.drawCircle(cx, cy, r, ringPaint)

        innerGlowPaint.color = HUD_VIOLET
        innerGlowPaint.alpha = (mainAlpha * 0.35f).roundToInt()
        canvas.drawCircle(cx, cy, r * 0.78f, innerGlowPaint)

        // Nexora monogram: a luminous geometric N.
        letterPaint.color = HUD_VIOLET
        letterPaint.alpha = mainAlpha
        letterPaint.style = Paint.Style.STROKE
        letterPaint.strokeWidth = r * 0.18f
        letterPaint.strokeCap = Paint.Cap.ROUND
        letterPaint.strokeJoin = Paint.Join.ROUND
        val leftX = cx - r * 0.34f
        val rightX = cx + r * 0.34f
        val topY = cy - r * 0.34f
        val bottomY = cy + r * 0.34f
        canvas.drawLine(leftX, bottomY, leftX, topY, letterPaint)
        canvas.drawLine(leftX, topY, rightX, bottomY, letterPaint)
        canvas.drawLine(rightX, bottomY, rightX, topY, letterPaint)
        innerGlowPaint.color = HUD_CYAN
        innerGlowPaint.alpha = mainAlpha
        canvas.drawCircle(rightX, topY, r * 0.08f, innerGlowPaint)

        if (isRecordingActive) {
            recDotPaint.alpha = mainAlpha
            val dotR = (3.4f * density * (scalePercent / 100f)).coerceAtLeast(2.5f * density)
            canvas.drawCircle(cx + r * 0.64f, cy - r * 0.64f, dotR, recDotPaint)
        }
    }
}

/**
 * Rounded Nexora command surface with a crisp accent rail and midnight glass finish.
 */
class NexoraHudWingFrameLayout(context: Context) : FrameLayout(context) {

    private val density = context.resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val path = Path()
    private val innerTickPath = Path()

    var onHudDragStart: (() -> Unit)? = null
    var onHudDragDelta: ((dx: Int, dy: Int) -> Unit)? = null
    var onHudDragEnd: (() -> Unit)? = null

    private var downRawX = 0f
    private var downRawY = 0f
    private var lastUsedRawX = 0f
    private var lastUsedRawY = 0f
    private var isDragging = false

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.6f * density
        color = HUD_VIOLET
    }
    private val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = HUD_VIOLET_GLOW
    }

    init {
        setWillNotDraw(false)
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (onHudDragDelta == null) return super.onInterceptTouchEvent(ev)
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downRawX = ev.rawX
                downRawY = ev.rawY
                lastUsedRawX = ev.rawX
                lastUsedRawY = ev.rawY
                isDragging = false
            }
            MotionEvent.ACTION_MOVE -> {
                if (!isDragging && hypot(ev.rawX - downRawX, ev.rawY - downRawY) > touchSlop) {
                    isDragging = true
                    lastUsedRawX = ev.rawX
                    lastUsedRawY = ev.rawY
                    onHudDragStart?.invoke()
                    return true
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                isDragging = false
            }
        }
        return super.onInterceptTouchEvent(ev)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (onHudDragDelta == null) return super.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downRawX = event.rawX
                downRawY = event.rawY
                lastUsedRawX = event.rawX
                lastUsedRawY = event.rawY
                isDragging = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!isDragging && hypot(event.rawX - downRawX, event.rawY - downRawY) > touchSlop) {
                    isDragging = true
                    lastUsedRawX = event.rawX
                    lastUsedRawY = event.rawY
                    onHudDragStart?.invoke()
                }
                if (isDragging) {
                    val dx = (event.rawX - lastUsedRawX).roundToInt()
                    val dy = (event.rawY - lastUsedRawY).roundToInt()
                    if (dx != 0 || dy != 0) {
                        lastUsedRawX += dx
                        lastUsedRawY += dy
                        onHudDragDelta?.invoke(dx, dy)
                    }
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (isDragging) {
                    isDragging = false
                    onHudDragEnd?.invoke()
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0) {
            fillPaint.shader = LinearGradient(
                0f, 0f, 0f, h.toFloat(),
                HUD_NAVY_TOP, HUD_NAVY_BOTTOM,
                Shader.TileMode.CLAMP
            )
        }
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val pad = 2f * density
        val left = pad
        val top = pad
        val right = w - pad
        val bottom = h - pad
        val radius = 20f * density
        val surfaceRect = RectF(left, top, right, bottom)

        path.reset()
        path.addRoundRect(surfaceRect, radius, radius, Path.Direction.CW)
        canvas.drawPath(path, fillPaint)
        canvas.drawPath(path, borderPaint)

        // Slim brand rails replace the former wing cutouts.
        val railY = top + 8f * density
        accentPaint.color = HUD_VIOLET_GLOW
        canvas.drawRoundRect(
            left + 18f * density,
            railY,
            left + 58f * density,
            railY + 3f * density,
            2f * density,
            2f * density,
            accentPaint
        )
        accentPaint.color = HUD_CYAN
        canvas.drawRoundRect(
            right - 58f * density,
            railY,
            right - 18f * density,
            railY + 3f * density,
            2f * density,
            2f * density,
            accentPaint
        )
        accentPaint.color = HUD_VIOLET_GLOW

        val cx = w / 2f
        innerTickPath.reset()
        innerTickPath.moveTo(left + 22f * density, bottom - 5f * density)
        innerTickPath.lineTo(right - 22f * density, bottom - 5f * density)
        canvas.drawPath(innerTickPath, borderPaint)

        super.onDraw(canvas)
    }
}

/**
 * Center radial segmented FPS arc gauge in violet and cyan.
 */
class NexoraFpsGaugeView(
    context: Context,
    private val monoFont: Typeface?,
    private val titleFont: Typeface?
) : View(context) {

    private val density = context.resources.displayMetrics.density

    var currentFps: Int = 60
        set(value) {
            field = value
            invalidate()
        }
    var maxRefreshHz: Int = 60
        set(value) {
            field = value.coerceAtLeast(30)
            invalidate()
        }

    private val segPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.BUTT
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        color = HUD_TEXT_DIM
        typeface = titleFont ?: Typeface.DEFAULT_BOLD
    }
    private val fpsValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        color = HUD_TEXT
        typeface = monoFont ?: Typeface.MONOSPACE
        isFakeBoldText = true
    }
    private val statusPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = titleFont ?: Typeface.DEFAULT_BOLD
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val cx = w / 2f
        val cy = h * 0.54f
        val radius = min(w, h) * 0.42f
        val segLen = (radius * 0.24f).coerceIn(5f * density, 9f * density)
        segPaint.strokeWidth = (radius * 0.095f).coerceIn(2.2f * density, 3.2f * density)

        val totalSegments = 28
        val startAngleDeg = 140.0
        val sweepDeg = 260.0
        val ratio = (currentFps.toFloat() / maxRefreshHz.coerceAtLeast(60)).coerceIn(0f, 1f)
        val litCount = (ratio * totalSegments).roundToInt().coerceIn(1, totalSegments)

        val isStable = currentFps >= (maxRefreshHz * 0.72f)
        val activeColor = when {
            currentFps < 36 -> HUD_CORAL
            isStable -> HUD_VIOLET
            else -> HUD_AMBER
        }

        for (i in 0 until totalSegments) {
            val angleDeg = startAngleDeg + (sweepDeg * i / (totalSegments - 1))
            val rad = angleDeg * PI / 180.0
            val rInner = radius - segLen
            val x1 = (cx + cos(rad) * rInner).toFloat()
            val y1 = (cy + sin(rad) * rInner).toFloat()
            val x2 = (cx + cos(rad) * radius).toFloat()
            val y2 = (cy + sin(rad) * radius).toFloat()

            segPaint.color = if (i < litCount) activeColor else 0x3364748B
            canvas.drawLine(x1, y1, x2, y2, segPaint)
        }

        val rInner = radius - segLen
        labelPaint.textSize = (rInner * 0.34f).coerceIn(7f * density, 9.5f * density)
        canvas.drawText("FPS", cx, cy - rInner * 0.36f, labelPaint)

        fpsValuePaint.textSize = (rInner * 0.96f).coerceIn(18f * density, 27f * density)
        canvas.drawText(currentFps.toString(), cx, cy + rInner * 0.36f, fpsValuePaint)

        statusPaint.textSize = (rInner * 0.29f).coerceIn(6.4f * density, 8.2f * density)
        statusPaint.color = if (isStable) HUD_VIOLET_GLOW else HUD_CORAL
        canvas.drawText(if (isStable) "FPS ESTÁVEL" else "FPS DROP", cx, cy + rInner * 0.76f, statusPaint)
    }
}

/**
 * Segmented metric bar (RAM XX% / CPU XX%) rendered in futuristic skewed blocks.
 */
class NexoraSegmentedBarView(
    context: Context,
    private val labelText: String,
    private val monoFont: Typeface?
) : View(context) {

    private val density = context.resources.displayMetrics.density

    var percent: Int = 50
        set(value) {
            field = value.coerceIn(0, 100)
            invalidate()
        }
    var barColor: Int = HUD_VIOLET
        set(value) {
            field = value
            invalidate()
        }

    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = HUD_TEXT_DIM
        textSize = 9.5f * density
        typeface = monoFont ?: Typeface.MONOSPACE
    }
    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = HUD_TEXT
        textSize = 10.5f * density
        typeface = monoFont ?: Typeface.MONOSPACE
        isFakeBoldText = true
    }
    private val blockPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val blockPath = Path()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val topTextY = 10.5f * density
        canvas.drawText(labelText, 0f, topTextY, labelPaint)
        val valStr = "${percent}%"
        val valW = valuePaint.measureText(valStr)
        canvas.drawText(valStr, w - valW, topTextY, valuePaint)

        val blocks = 10
        val gap = 2.2f * density
        val barTop = 14f * density
        val barBottom = h - 1f * density
        val blockW = (w - gap * (blocks - 1)) / blocks
        val lit = (percent / 10f).roundToInt().coerceIn(0, blocks)
        val skew = 2f * density

        for (i in 0 until blocks) {
            val left = i * (blockW + gap)
            val right = left + blockW
            blockPath.reset()
            blockPath.moveTo(left + skew, barTop)
            blockPath.lineTo(right + skew, barTop)
            blockPath.lineTo(right, barBottom)
            blockPath.lineTo(left, barBottom)
            blockPath.close()

            blockPaint.color = if (i < lit) barColor else 0x33475569
            canvas.drawPath(blockPath, blockPaint)
        }
    }
}

enum class NexoraHexIcon {
    MACRO,
    AJUSTES,
    SENSI,
    RESOLUCAO,
    LIMPAR_RAM,
    SOM_JOGO,
    DRAG,
    DESLIGAR,
    STABLE_AIM,
    TAXA_HZ,
    GRAVAR,
    CAPTURA,
    // Legacy/drawer compatibility entries:
    GRAFICOS,
    CROSSHAIR,
    MONITOR,
    FOCO,
    IR_APP,
    TURBO,
    HZ_RATE,
    SHIZUKU,
    AUDIO_EQ
}

/**
 * Hexagonal HUD action tile with sharp Canvas vector icon, active glow, optional live corner badge, and bottom label.
 */
class NexoraHexButtonView(
    context: Context,
    iconType: NexoraHexIcon,
    label: String,
    bodyFont: Typeface?,
    monoFont: Typeface?,
    compact: Boolean = false,
    private val onClickAction: () -> Unit
) : LinearLayout(context) {

    private val density = context.resources.displayMetrics.density
    private val hexCanvasView: HexIconCanvas
    private val labelTv: TextView

    var isActive: Boolean = false
        set(value) {
            field = value
            hexCanvasView.isActive = value
            labelTv.setTextColor(if (value) accentColor else HUD_TEXT)
        }

    var badgeText: String = "60"
        set(value) {
            field = value
            hexCanvasView.badgeText = value
        }

    var cornerDotColor: Int = 0
        set(value) {
            field = value
            hexCanvasView.cornerDotColor = value
        }

    var accentColor: Int = HUD_VIOLET
        set(value) {
            field = value
            hexCanvasView.accentColor = value
            if (isActive) {
                labelTv.setTextColor(value)
            }
        }

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        isClickable = true
        isFocusable = true
        val hPad = (2 * density).roundToInt()
        val vPad = if (compact) (1 * density).roundToInt() else (2 * density).roundToInt()
        setPadding(hPad, vPad, hPad, vPad)

        hexCanvasView = HexIconCanvas(context, iconType, monoFont)
        val hexSize = ((if (compact) 32 else 38) * density).roundToInt()
        addView(hexCanvasView, LayoutParams(hexSize, hexSize))

        labelTv = TextView(context).apply {
            text = label
            gravity = Gravity.CENTER
            setTextColor(HUD_TEXT)
            textSize = if (compact) 8.8f else 9.0f
            includeFontPadding = false
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            typeface = bodyFont ?: Typeface.DEFAULT
        }
        addView(labelTv, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = if (compact) (1 * density).roundToInt() else (2 * density).roundToInt()
        })

        setOnClickListener { onClickAction() }
    }

    private class HexIconCanvas(
        context: Context,
        private val iconType: NexoraHexIcon,
        private val monoFont: Typeface?
    ) : View(context) {

        private val density = context.resources.displayMetrics.density
        private val hexPath = Path()
        private val iconPath = Path()

        var isActive: Boolean = false
            set(value) {
                field = value
                invalidate()
            }
        var badgeText: String = "60"
            set(value) {
                field = value
                invalidate()
            }
        var cornerDotColor: Int = 0
            set(value) {
                field = value
                invalidate()
            }
        var accentColor: Int = HUD_VIOLET
            set(value) {
                field = value
                invalidate()
            }

        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.3f * density
        }
        private val iconStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.6f * density
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        private val iconFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = monoFont ?: Typeface.MONOSPACE
            isFakeBoldText = true
        }
        private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        private val recordBadgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            val cx = w / 2f
            val cy = h / 2f
            val r = min(w, h) * 0.45f

            hexPath.reset()
            for (i in 0 until 6) {
                val angle = (PI / 3.0) * i - (PI / 2.0)
                val x = (cx + cos(angle) * r).toFloat()
                val y = (cy + sin(angle) * r).toFloat()
                if (i == 0) hexPath.moveTo(x, y) else hexPath.lineTo(x, y)
            }
            hexPath.close()

            fillPaint.color = if (isActive) HUD_HEX_ACTIVE else HUD_HEX_FILL
            strokePaint.color = if (isActive) accentColor else 0x885C4D6E.toInt()
            canvas.drawPath(hexPath, fillPaint)
            canvas.drawPath(hexPath, strokePaint)

            val iconColor = if (isActive) accentColor else HUD_TEXT
            iconStroke.color = iconColor
            iconFill.color = iconColor
            val s = r * 0.44f

            when (iconType) {
                NexoraHexIcon.MACRO -> {
                    // Rapid tap / target pulse circles
                    canvas.drawCircle(cx, cy, s * 0.80f, iconStroke)
                    canvas.drawCircle(cx, cy, s * 0.36f, iconFill)
                    canvas.drawLine(cx - s, cy - s * 0.7f, cx - s * 0.55f, cy - s * 0.7f, iconStroke)
                }
                NexoraHexIcon.AJUSTES -> {
                    // Gear circle + 4 teeth
                    canvas.drawCircle(cx, cy, s * 0.55f, iconStroke)
                    canvas.drawCircle(cx, cy, 1.8f * density, iconFill)
                    for (a in 0..3) {
                        val rad = a * (PI / 2.0)
                        val x1 = (cx + cos(rad) * s * 0.65f).toFloat()
                        val y1 = (cy + sin(rad) * s * 0.65f).toFloat()
                        val x2 = (cx + cos(rad) * s * 1.02f).toFloat()
                        val y2 = (cy + sin(rad) * s * 1.02f).toFloat()
                        canvas.drawLine(x1, y1, x2, y2, iconStroke)
                    }
                }
                NexoraHexIcon.SENSI -> {
                    canvas.drawLine(cx - s, cy, cx + s, cy, iconStroke)
                    canvas.drawLine(cx, cy - s, cx, cy + s, iconStroke)
                    canvas.drawCircle(cx, cy, 2.2f * density, iconFill)
                }
                NexoraHexIcon.RESOLUCAO, NexoraHexIcon.GRAFICOS -> {
                    val rect = RectF(cx - s, cy - s * 0.72f, cx + s, cy + s * 0.72f)
                    canvas.drawRoundRect(rect, 2f * density, 2f * density, iconStroke)
                    canvas.drawLine(cx - s * 0.4f, cy + s * 0.3f, cx + s * 0.4f, cy - s * 0.3f, iconStroke)
                }
                NexoraHexIcon.LIMPAR_RAM, NexoraHexIcon.TURBO -> {
                    // Lightning / rocket boost bolt
                    iconPath.reset()
                    iconPath.moveTo(cx + s * 0.2f, cy - s * 0.9f)
                    iconPath.lineTo(cx - s * 0.55f, cy + s * 0.08f)
                    iconPath.lineTo(cx + s * 0.05f, cy + s * 0.08f)
                    iconPath.lineTo(cx - s * 0.2f, cy + s * 0.9f)
                    iconPath.lineTo(cx + s * 0.55f, cy - s * 0.08f)
                    iconPath.lineTo(cx - s * 0.05f, cy - s * 0.08f)
                    iconPath.close()
                    canvas.drawPath(iconPath, iconFill)
                }
                NexoraHexIcon.SOM_JOGO, NexoraHexIcon.AUDIO_EQ -> {
                    canvas.drawLine(cx - s * 0.65f, cy + s * 0.6f, cx - s * 0.65f, cy - s * 0.25f, iconStroke)
                    canvas.drawLine(cx, cy + s * 0.6f, cx, cy - s * 0.75f, iconStroke)
                    canvas.drawLine(cx + s * 0.65f, cy + s * 0.6f, cx + s * 0.65f, cy - s * 0.4f, iconStroke)
                }
                NexoraHexIcon.DRAG -> {
                    canvas.drawCircle(cx, cy + s * 0.1f, s * 0.78f, iconStroke)
                    canvas.drawLine(cx, cy + s * 0.48f, cx, cy - s * 0.45f, iconStroke)
                    canvas.drawLine(cx - s * 0.34f, cy - s * 0.12f, cx, cy - s * 0.48f, iconStroke)
                    canvas.drawLine(cx + s * 0.34f, cy - s * 0.12f, cx, cy - s * 0.48f, iconStroke)
                }
                NexoraHexIcon.DESLIGAR -> {
                    val arc = RectF(cx - s * 0.75f, cy - s * 0.65f, cx + s * 0.75f, cy + s * 0.85f)
                    canvas.drawArc(arc, -55f, 290f, false, iconStroke)
                    canvas.drawLine(cx, cy - s * 0.95f, cx, cy - s * 0.05f, iconStroke)
                }
                NexoraHexIcon.STABLE_AIM, NexoraHexIcon.CROSSHAIR -> {
                    canvas.drawCircle(cx, cy, s * 0.72f, iconStroke)
                    canvas.drawLine(cx - s * 1.05f, cy, cx - s * 0.4f, cy, iconStroke)
                    canvas.drawLine(cx + s * 0.4f, cy, cx + s * 1.05f, cy, iconStroke)
                    canvas.drawLine(cx, cy - s * 1.05f, cx, cy - s * 0.4f, iconStroke)
                    canvas.drawLine(cx, cy + s * 0.4f, cx, cy + s * 1.05f, iconStroke)
                }
                NexoraHexIcon.TAXA_HZ, NexoraHexIcon.HZ_RATE -> {
                    textPaint.color = iconColor
                    textPaint.textSize = 11.0f * density
                    canvas.drawText(badgeText, cx, cy + 4f * density, textPaint)
                }
                NexoraHexIcon.GRAVAR -> {
                    // Camcorder / Record lens
                    val body = RectF(cx - s * 0.85f, cy - s * 0.55f, cx + s * 0.35f, cy + s * 0.55f)
                    canvas.drawRoundRect(body, 2f * density, 2f * density, iconStroke)
                    iconPath.reset()
                    iconPath.moveTo(cx + s * 0.4f, cy - s * 0.25f)
                    iconPath.lineTo(cx + s * 0.92f, cy - s * 0.48f)
                    iconPath.lineTo(cx + s * 0.92f, cy + s * 0.48f)
                    iconPath.lineTo(cx + s * 0.4f, cy + s * 0.25f)
                    iconPath.close()
                    canvas.drawPath(iconPath, iconStroke)
                    if (badgeText.isNotEmpty()) {
                        val badge = RectF(cx + r * 0.16f, cy - r * 0.68f, cx + r * 0.92f, cy - r * 0.30f)
                        recordBadgePaint.color = 0xFF32121C.toInt()
                        canvas.drawRoundRect(badge, 5f * density, 5f * density, recordBadgePaint)
                        textPaint.color = 0xFFFFFFFF.toInt()
                        textPaint.textSize = 8f * density
                        canvas.drawText(badgeText, badge.centerX(), badge.centerY() + 2.8f * density, textPaint)
                    }
                }
                NexoraHexIcon.CAPTURA -> {
                    // Screenshot camera outline
                    val frame = RectF(cx - s * 0.85f, cy - s * 0.55f, cx + s * 0.85f, cy + s * 0.65f)
                    canvas.drawRoundRect(frame, 2f * density, 2f * density, iconStroke)
                    canvas.drawCircle(cx, cy + s * 0.05f, s * 0.34f, iconStroke)
                }
                NexoraHexIcon.MONITOR -> {
                    canvas.drawLine(cx - s * 0.7f, cy + s * 0.7f, cx - s * 0.7f, cy + s * 0.1f, iconStroke)
                    canvas.drawLine(cx, cy + s * 0.7f, cx, cy - s * 0.6f, iconStroke)
                    canvas.drawLine(cx + s * 0.7f, cy + s * 0.7f, cx + s * 0.7f, cy - s * 0.2f, iconStroke)
                }
                NexoraHexIcon.FOCO -> {
                    canvas.drawCircle(cx, cy, s * 0.78f, iconStroke)
                    canvas.drawLine(cx - s * 0.45f, cy, cx + s * 0.45f, cy, iconStroke)
                }
                NexoraHexIcon.IR_APP -> {
                    iconPath.reset()
                    iconPath.moveTo(cx - s * 0.2f, cy - s * 0.75f)
                    iconPath.lineTo(cx + s * 0.75f, cy - s * 0.75f)
                    iconPath.lineTo(cx + s * 0.75f, cy + s * 0.75f)
                    iconPath.lineTo(cx - s * 0.2f, cy + s * 0.75f)
                    canvas.drawPath(iconPath, iconStroke)
                    canvas.drawLine(cx - s * 0.85f, cy, cx + s * 0.35f, cy, iconStroke)
                    canvas.drawLine(cx + s * 0.05f, cy - s * 0.35f, cx + s * 0.35f, cy, iconStroke)
                    canvas.drawLine(cx + s * 0.05f, cy + s * 0.35f, cx + s * 0.35f, cy, iconStroke)
                }
                NexoraHexIcon.SHIZUKU -> {
                    iconPath.reset()
                    iconPath.moveTo(cx, cy - s * 0.9f)
                    iconPath.lineTo(cx + s * 0.75f, cy - s * 0.5f)
                    iconPath.lineTo(cx + s * 0.65f, cy + s * 0.35f)
                    iconPath.lineTo(cx, cy + s * 0.95f)
                    iconPath.lineTo(cx - s * 0.65f, cy + s * 0.35f)
                    iconPath.lineTo(cx - s * 0.75f, cy - s * 0.5f)
                    iconPath.close()
                    canvas.drawPath(iconPath, iconStroke)
                    canvas.drawLine(cx - s * 0.3f, cy + s * 0.05f, cx - s * 0.05f, cy + s * 0.32f, iconStroke)
                    canvas.drawLine(cx - s * 0.05f, cy + s * 0.32f, cx + s * 0.35f, cy - s * 0.25f, iconStroke)
                }
            }

            if (cornerDotColor != 0) {
                dotPaint.color = cornerDotColor
                canvas.drawCircle(cx + r * 0.64f, cy - r * 0.62f, 3.2f * density, dotPaint)
            }
        }
    }
}

/**
 * Slim futuristic slider with slanted neon-violet thumb (Brightness / Media Volume).
 */
@SuppressLint("ClickableViewAccessibility")
class NexoraSciFiSlider(
    context: Context,
    private val isBrightnessIcon: Boolean,
    private val monoFont: Typeface?,
    initialProgress: Int,
    private val onProgressChanged: (Int) -> Unit
) : View(context) {

    private val density = context.resources.displayMetrics.density
    private val thumbPath = Path()

    var progress: Int = initialProgress.coerceIn(0, 100)
        set(value) {
            field = value.coerceIn(0, 100)
            invalidate()
        }

    private val trackBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x55475569
        strokeWidth = 3f * density
        strokeCap = Paint.Cap.ROUND
    }
    private val trackFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = HUD_VIOLET
        strokeWidth = 3.2f * density
        strokeCap = Paint.Cap.ROUND
    }
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = HUD_TEXT
        style = Paint.Style.FILL
    }
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = HUD_TEXT_DIM
        strokeWidth = 1.4f * density
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val numPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = HUD_VIOLET_GLOW
        textSize = 10f * density
        typeface = monoFont ?: Typeface.MONOSPACE
        isFakeBoldText = true
    }

    init {
        setOnTouchListener { _, event ->
            val leftPad = 24f * density
            val rightPad = 28f * density
            val trackW = (width - leftPad - rightPad).coerceAtLeast(1f)
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    val ratio = ((event.x - leftPad) / trackW).coerceIn(0f, 1f)
                    val newVal = (ratio * 100f).roundToInt()
                    if (newVal != progress) {
                        progress = newVal
                        onProgressChanged(newVal)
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

        val cy = h / 2f
        val iconCx = 10f * density
        if (isBrightnessIcon) {
            canvas.drawCircle(iconCx, cy, 3.2f * density, iconPaint)
            for (i in 0 until 8) {
                val rad = i * (PI / 4.0)
                val x1 = (iconCx + cos(rad) * 5.2f * density).toFloat()
                val y1 = (cy + sin(rad) * 5.2f * density).toFloat()
                val x2 = (iconCx + cos(rad) * 7f * density).toFloat()
                val y2 = (cy + sin(rad) * 7f * density).toFloat()
                canvas.drawLine(x1, y1, x2, y2, iconPaint)
            }
        } else {
            val spPath = Path().apply {
                moveTo(iconCx - 5f * density, cy - 2.5f * density)
                lineTo(iconCx - 2f * density, cy - 2.5f * density)
                lineTo(iconCx + 2f * density, cy - 5.5f * density)
                lineTo(iconCx + 2f * density, cy + 5.5f * density)
                lineTo(iconCx - 2f * density, cy + 2.5f * density)
                lineTo(iconCx - 5f * density, cy + 2.5f * density)
                close()
            }
            canvas.drawPath(spPath, iconPaint)
            val arcRect = RectF(iconCx + 1f * density, cy - 4f * density, iconCx + 6.5f * density, cy + 4f * density)
            canvas.drawArc(arcRect, -55f, 110f, false, iconPaint)
        }

        val leftPad = 24f * density
        val rightPad = 28f * density
        val trackEnd = (w - rightPad).coerceAtLeast(leftPad + 10f)
        val thumbX = leftPad + (trackEnd - leftPad) * (progress / 100f)

        canvas.drawLine(leftPad, cy, trackEnd, cy, trackBgPaint)
        canvas.drawLine(leftPad, cy, thumbX, cy, trackFillPaint)

        val tw = 4f * density
        val th = 6.5f * density
        val skew = 2.5f * density
        thumbPath.reset()
        thumbPath.moveTo(thumbX - tw + skew, cy - th)
        thumbPath.lineTo(thumbX + tw + skew, cy - th)
        thumbPath.lineTo(thumbX + tw - skew, cy + th)
        thumbPath.lineTo(thumbX - tw - skew, cy + th)
        thumbPath.close()
        canvas.drawPath(thumbPath, thumbPaint)

        val numStr = progress.toString()
        canvas.drawText(numStr, trackEnd + 6f * density, cy + 3.5f * density, numPaint)
    }
}
