package com.example.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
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

private const val DRAG_BG_TOP = 0xEE060A18.toInt()
private const val DRAG_BG_BOTTOM = 0xF5071024.toInt()
private const val DRAG_ICE_CYAN = 0xFF24F3FF.toInt()
private const val DRAG_ICE_BORDER = 0xFF1E4B94.toInt()
private const val DRAG_TEXT_WHITE = 0xFFF3F8FF.toInt()
private const val DRAG_TEXT_MUTED = 0xFF9BB0D4.toInt()

/**
 * Chamfered translucent dark-navy card matching the Nexora "AJUSTES DE DRAG" panel.
 */
class NexoraDragPanelFrameLayout(context: Context) : FrameLayout(context) {

    private val density = context.resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val path = Path()

    var onPanelDragDelta: ((dx: Int, dy: Int) -> Unit)? = null

    private var downRawX = 0f
    private var downRawY = 0f
    private var lastUsedRawX = 0f
    private var lastUsedRawY = 0f
    private var isDragging = false

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.3f * density
        color = DRAG_ICE_BORDER
    }

    init {
        setWillNotDraw(false)
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (onPanelDragDelta == null) return super.onInterceptTouchEvent(ev)
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downRawX = ev.rawX
                downRawY = ev.rawY
                lastUsedRawX = ev.rawX
                lastUsedRawY = ev.rawY
                isDragging = false
            }
            MotionEvent.ACTION_MOVE -> {
                // Only intercept vertical/free drags if user starts from header/non-slider area;
                // sliders call requestDisallowInterceptTouchEvent(true) on ACTION_DOWN.
                if (!isDragging && hypot(ev.rawX - downRawX, ev.rawY - downRawY) > touchSlop) {
                    isDragging = true
                    lastUsedRawX = ev.rawX
                    lastUsedRawY = ev.rawY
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
        if (onPanelDragDelta == null) return super.onTouchEvent(event)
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
                }
                if (isDragging) {
                    val dx = (event.rawX - lastUsedRawX).roundToInt()
                    val dy = (event.rawY - lastUsedRawY).roundToInt()
                    if (dx != 0 || dy != 0) {
                        lastUsedRawX += dx
                        lastUsedRawY += dy
                        onPanelDragDelta?.invoke(dx, dy)
                    }
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                isDragging = false
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0) {
            fillPaint.shader = LinearGradient(
                0f, 0f, w.toFloat(), h.toFloat(),
                DRAG_BG_TOP, DRAG_BG_BOTTOM,
                Shader.TileMode.CLAMP
            )
        }
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val pad = 1.5f * density
        val chamfer = 18f * density
        val r = 4f * density

        path.reset()
        path.moveTo(pad + r, pad)
        path.lineTo(w - pad - r, pad)
        path.lineTo(w - pad, pad + r)
        path.lineTo(w - pad, h - pad - chamfer)
        path.lineTo(w - pad - chamfer, h - pad)
        path.lineTo(pad + r, h - pad)
        path.lineTo(pad, h - pad - r)
        path.lineTo(pad, pad + r)
        path.close()

        canvas.drawPath(path, fillPaint)
        canvas.drawPath(path, borderPaint)
        super.onDraw(canvas)
    }
}

/**
 * Custom Nexora slider with circular '-' / '+' steppers, violet track, and diamond thumb.
 */
@SuppressLint("ClickableViewAccessibility")
class NexoraDragStepperSlider(
    context: Context,
    private val minValue: Int,
    private val maxValue: Int,
    private val stepSize: Int,
    initialValue: Int,
    private val onValueChanged: (Int) -> Unit
) : View(context) {

    private val density = context.resources.displayMetrics.density
    private val diamondPath = Path()

    var currentValue: Int = initialValue.coerceIn(minValue, maxValue)
        set(value) {
            val clamped = value.coerceIn(minValue, maxValue)
            if (field != clamped) {
                field = clamped
                invalidate()
            }
        }

    private val btnFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x9912243A.toInt()
        style = Paint.Style.FILL
    }
    private val btnSymbolPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = DRAG_TEXT_WHITE
        strokeWidth = 1.7f * density
        strokeCap = Paint.Cap.ROUND
    }
    private val trackBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x66405973
        strokeWidth = 4f * density
        strokeCap = Paint.Cap.ROUND
    }
    private val trackFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = DRAG_ICE_CYAN
        strokeWidth = 4.2f * density
        strokeCap = Paint.Cap.ROUND
    }
    private val thumbFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFEDE7FF.toInt()
        style = Paint.Style.FILL
    }
    private val thumbStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF06101E.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 1.8f * density
    }

    private var activePointerMode = 0 // 0 = track, -1 = minus, 1 = plus

    init {
        setOnTouchListener { v, event ->
            if (!isEnabled) return@setOnTouchListener false
            v.parent?.requestDisallowInterceptTouchEvent(true)
            val btnRadius = 13f * density
            val leftBtnCx = btnRadius + 2f * density
            val rightBtnCx = width - btnRadius - 2f * density
            val trackStart = leftBtnCx + btnRadius + 10f * density
            val trackEnd = (rightBtnCx - btnRadius - 10f * density).coerceAtLeast(trackStart + 12f)

            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    activePointerMode = when {
                        event.x <= leftBtnCx + btnRadius + 6f * density -> -1
                        event.x >= rightBtnCx - btnRadius - 6f * density -> 1
                        else -> {
                            updateFromX(event.x, trackStart, trackEnd)
                            0
                        }
                    }
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (activePointerMode == 0) {
                        updateFromX(event.x, trackStart, trackEnd)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (activePointerMode == -1) {
                        val next = (currentValue - stepSize).coerceIn(minValue, maxValue)
                        if (next != currentValue) {
                            currentValue = next
                            onValueChanged(next)
                        }
                    } else if (activePointerMode == 1) {
                        val next = (currentValue + stepSize).coerceIn(minValue, maxValue)
                        if (next != currentValue) {
                            currentValue = next
                            onValueChanged(next)
                        }
                    }
                    v.parent?.requestDisallowInterceptTouchEvent(false)
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    v.parent?.requestDisallowInterceptTouchEvent(false)
                    true
                }
                else -> false
            }
        }
    }

    private fun updateFromX(x: Float, trackStart: Float, trackEnd: Float) {
        val ratio = ((x - trackStart) / (trackEnd - trackStart)).coerceIn(0f, 1f)
        val raw = (minValue + ratio * (maxValue - minValue)).roundToInt().coerceIn(minValue, maxValue)
        if (raw != currentValue) {
            currentValue = raw
            onValueChanged(raw)
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val cy = h / 2f
        val btnRadius = 13f * density
        val leftBtnCx = btnRadius + 2f * density
        val rightBtnCx = w - btnRadius - 2f * density

        // '-' button
        canvas.drawCircle(leftBtnCx, cy, btnRadius, btnFillPaint)
        canvas.drawLine(leftBtnCx - 4.5f * density, cy, leftBtnCx + 4.5f * density, cy, btnSymbolPaint)

        // '+' button
        canvas.drawCircle(rightBtnCx, cy, btnRadius, btnFillPaint)
        canvas.drawLine(rightBtnCx - 4.5f * density, cy, rightBtnCx + 4.5f * density, cy, btnSymbolPaint)
        canvas.drawLine(rightBtnCx, cy - 4.5f * density, rightBtnCx, cy + 4.5f * density, btnSymbolPaint)

        // Track
        val trackStart = leftBtnCx + btnRadius + 10f * density
        val trackEnd = (rightBtnCx - btnRadius - 10f * density).coerceAtLeast(trackStart + 12f)
        val ratio = ((currentValue - minValue).toFloat() / (maxValue - minValue).coerceAtLeast(1)).coerceIn(0f, 1f)
        val thumbX = trackStart + (trackEnd - trackStart) * ratio

        canvas.drawLine(trackStart, cy, trackEnd, cy, trackBgPaint)
        canvas.drawLine(trackStart, cy, thumbX, cy, trackFillPaint)

        // Diamond thumb
        val r = 7.5f * density
        diamondPath.reset()
        diamondPath.moveTo(thumbX, cy - r)
        diamondPath.lineTo(thumbX + r, cy)
        diamondPath.lineTo(thumbX, cy + r)
        diamondPath.lineTo(thumbX - r, cy)
        diamondPath.close()
        canvas.drawPath(diamondPath, thumbFillPaint)
        canvas.drawPath(diamondPath, thumbStrokePaint)
    }
}

/**
 * Translucent on-screen "Círculo de Drag" zone positioned over the fire/aim button.
 * - In edit mode (`isEditMode = true`): draggable to reposition over the fire button.
 * - In gameplay (`isEditMode = false`): strictly pass-through (`FLAG_NOT_TOUCHABLE` + false)
 *   so 100% of clicks and upward/downward swipes reach the game button underneath unimpeded.
 */
@SuppressLint("ClickableViewAccessibility")
class NexoraDragCircleView(
    context: Context,
    private val onDragCircle: (dx: Int, dy: Int) -> Unit
) : View(context) {

    private val density = context.resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    var circleOpacityPercent: Int = 40
        set(value) {
            field = value.coerceIn(10, 100)
            invalidate()
        }

    var dragPercent: Int = 50
        set(value) {
            field = value.coerceIn(0, 100)
            invalidate()
        }

    var onAssistTouch: ((MotionEvent) -> Boolean)? = null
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
    private val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val pulsePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = DRAG_ICE_CYAN
    }

    private var downRawX = 0f
    private var downRawY = 0f
    private var lastUsedRawX = 0f
    private var lastUsedRawY = 0f
    private var moved = false
    private var pulseStartMs = 0L

    init {
        setOnTouchListener { _, event ->
            if (!isEditMode) {
                onAssistTouch?.let { return@setOnTouchListener it(event) }
                return@setOnTouchListener false
            }
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    lastUsedRawX = event.rawX
                    lastUsedRawY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!moved && hypot(event.rawX - downRawX, event.rawY - downRawY) > touchSlop) {
                        moved = true
                        lastUsedRawX = event.rawX
                        lastUsedRawY = event.rawY
                    }
                    if (moved) {
                        val dx = (event.rawX - lastUsedRawX).roundToInt()
                        val dy = (event.rawY - lastUsedRawY).roundToInt()
                        if (dx != 0 || dy != 0) {
                            lastUsedRawX += dx
                            lastUsedRawY += dy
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
        val opacityFraction = (circleOpacityPercent / 100f).coerceIn(0.10f, 1.0f)
        val r = (min(w, h) / 2f) - 2.5f * density
        if (r <= 4f) return

        fillPaint.color = when {
            isEditMode -> 0xFF24F3FF.toInt()
            isAssistEnabled -> 0xFF24F3FF.toInt()
            else -> 0xFF9BB0D4.toInt()
        }
        fillPaint.alpha = (opacityFraction * (if (isEditMode) 48f else 28f)).roundToInt().coerceIn(8, 120)
        canvas.drawCircle(cx, cy, r, fillPaint)

        ringPaint.color = if (isEditMode || isAssistEnabled) DRAG_ICE_CYAN else 0xFFE2E8F0.toInt()
        ringPaint.strokeWidth = (if (isEditMode) 2.2f else 1.5f) * density
        ringPaint.alpha = (opacityFraction * 220f).roundToInt().coerceIn(28, 255)
        canvas.drawCircle(cx, cy, r, ringPaint)

        // Subtle inner guide cross + upward drag chevron
        guidePaint.color = if (isEditMode || isAssistEnabled) DRAG_ICE_CYAN else 0xFFE2E8F0.toInt()
        guidePaint.strokeWidth = 1.2f * density
        guidePaint.alpha = (opacityFraction * 135f).roundToInt().coerceIn(16, 180)
        val crossLen = r * 0.18f
        canvas.drawLine(cx - crossLen, cy, cx + crossLen, cy, guidePaint)
        canvas.drawLine(cx, cy - crossLen, cx, cy + crossLen, guidePaint)

        if (dragPercent > 0) {
            val arcY = cy - r * 0.42f
            val chevW = r * 0.16f
            canvas.drawLine(cx - chevW, arcY + chevW * 0.7f, cx, arcY, guidePaint)
            canvas.drawLine(cx + chevW, arcY + chevW * 0.7f, cx, arcY, guidePaint)
        }

        if (pulseStartMs > 0L) {
            val elapsed = System.currentTimeMillis() - pulseStartMs
            if (elapsed in 0..180L) {
                val p = 1f - (elapsed / 180f)
                pulsePaint.strokeWidth = 3f * density
                pulsePaint.alpha = (p * 230f).roundToInt().coerceIn(0, 255)
                canvas.drawCircle(cx, cy, r * (0.85f + 0.14f * (1f - p)), pulsePaint)
                postInvalidateOnAnimation()
            } else {
                pulseStartMs = 0L
            }
        }
    }
}

class NexoraDragAdjustPanelController(
    val rootView: View,
    private val enableBtn: TextView,
    private val dragPercentValueTv: TextView,
    private val dragPercentSlider: NexoraDragStepperSlider,
    private val circleSizeValueTv: TextView,
    private val circleSizeSlider: NexoraDragStepperSlider,
    private val opacityValueTv: TextView,
    private val opacitySlider: NexoraDragStepperSlider,
    private val motorStatusTv: TextView
) {
    fun sync(
        dragEnabled: Boolean,
        dragPercent: Int,
        circleSizeDp: Int,
        opacityPercent: Int,
        shizukuReady: Boolean,
        nativeMotorActive: Boolean = false,
        nativeMotorLabel: String = ""
    ) {
        val density = rootView.resources.displayMetrics.density
        if (enableBtn.tag != dragEnabled) {
            enableBtn.tag = dragEnabled
            enableBtn.text = if (dragEnabled) "ATIVO" else "OFF"
            enableBtn.setTextColor(if (dragEnabled) 0xFF7DD3FC.toInt() else DRAG_TEXT_MUTED)
            enableBtn.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 8f * density
                setColor(if (dragEnabled) 0xFF0E2B57.toInt() else 0xFF091430.toInt())
                setStroke((1f * density).roundToInt().coerceAtLeast(1), if (dragEnabled) DRAG_ICE_CYAN else DRAG_ICE_BORDER)
            }
        }

        val safePct = dragPercent.coerceIn(0, 100)
        val safeSize = circleSizeDp.coerceIn(60, 220)
        val safeOpacity = opacityPercent.coerceIn(10, 100)
        dragPercentValueTv.text = "${safePct}%"
        dragPercentSlider.currentValue = safePct
        circleSizeValueTv.text = "${safeSize}dp"
        circleSizeSlider.currentValue = safeSize
        opacityValueTv.text = "${safeOpacity}%"
        opacitySlider.currentValue = safeOpacity

        if (shizukuReady) {
            motorStatusTv.text = when {
                nativeMotorActive && dragEnabled && safePct > 0 ->
                    "✓ Motor Nativo EVDEV ativo • Drag ${safePct}% no círculo"
                dragEnabled && safePct > 0 && nativeMotorLabel.isNotBlank() ->
                    "✓ $nativeMotorLabel • Drag ${safePct}%"
                dragEnabled && safePct > 0 ->
                    "✓ Shizuku-Next ativo • Resposta de arrasto ${safePct}%"
                else ->
                    "✓ Shizuku-Next conectado • Ative o Drag acima"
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

fun buildNexoraDragAdjustPanel(
    context: Context,
    spaceFont: Typeface?,
    monoFont: Typeface?,
    bodyFont: Typeface?,
    initialEnabled: Boolean,
    initialDragPercent: Int,
    initialCircleSizeDp: Int,
    initialOpacityPercent: Int,
    onPanelDrag: (dx: Int, dy: Int) -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onDragPercentChanged: (Int) -> Unit,
    onCircleSizeChanged: (Int) -> Unit,
    onOpacityChanged: (Int) -> Unit,
    onClosePanel: () -> Unit,
    onConfirmPanel: () -> Unit,
    onOpenMotorSettings: () -> Unit
): NexoraDragAdjustPanelController {
    val density = context.resources.displayMetrics.density
    fun dp(v: Int): Int = (v * density).roundToInt()

    var curEnabled = initialEnabled

    val root = NexoraDragPanelFrameLayout(context).apply {
        setPadding(dp(16), dp(14), dp(16), dp(14))
        onPanelDragDelta = onPanelDrag
    }

    val col = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
    }

    // Header: 6-dot grip + "AJUSTES DE DRAG" + [X] + [✓]
    val headerRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, 0, 0, dp(10))
    }

    val gripTv = TextView(context).apply {
        text = "⋮⋮"
        setTextColor(DRAG_TEXT_MUTED)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        setPadding(0, 0, dp(8), 0)
    }

    val titleTv = TextView(context).apply {
        text = "AJUSTES DE DRAG"
        setTextColor(DRAG_TEXT_WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
        typeface = spaceFont ?: Typeface.DEFAULT_BOLD
        setTypeface(typeface, Typeface.BOLD)
        letterSpacing = 0.16f
    }

    val closeBtn = TextView(context).apply {
        text = "✕"
        gravity = Gravity.CENTER
        setTextColor(DRAG_TEXT_WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 8f * density
            setColor(0x9912243A.toInt())
            setStroke(dp(1), DRAG_ICE_BORDER)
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
            setColor(DRAG_ICE_CYAN)
        }
        setOnClickListener { onConfirmPanel() }
    }

    headerRow.addView(gripTv)
    headerRow.addView(titleTv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
    headerRow.addView(closeBtn, LinearLayout.LayoutParams(dp(30), dp(30)).apply { marginEnd = dp(8) })
    headerRow.addView(confirmBtn, LinearLayout.LayoutParams(dp(30), dp(30)))
    col.addView(headerRow)

    val enableRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(10), dp(8), dp(10), dp(8))
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 10f * density
            setColor(0xFF091430.toInt())
            setStroke(dp(1), DRAG_ICE_BORDER)
        }
    }
    val enableLbl = TextView(context).apply {
        text = "Ativar Drag"
        setTextColor(DRAG_TEXT_WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        typeface = bodyFont ?: Typeface.DEFAULT
    }
    val enableBtn = TextView(context).apply {
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
        typeface = monoFont ?: Typeface.MONOSPACE
        setTypeface(typeface, Typeface.BOLD)
        setPadding(dp(12), dp(5), dp(12), dp(5))
    }
    enableRow.addView(enableLbl, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
    enableRow.addView(enableBtn)
    enableRow.setOnClickListener {
        curEnabled = !curEnabled
        onToggleEnabled(curEnabled)
    }
    col.addView(enableRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
        bottomMargin = dp(8)
    })

    fun addSliderBlock(
        label: String,
        isPrimaryUpper: Boolean,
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
            setTextColor(if (isPrimaryUpper) DRAG_TEXT_WHITE else 0xFFD0DFEE.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, if (isPrimaryUpper) 12.5f else 12f)
            typeface = if (isPrimaryUpper) (spaceFont ?: Typeface.DEFAULT_BOLD) else (bodyFont ?: Typeface.DEFAULT)
            if (isPrimaryUpper) {
                setTypeface(typeface, Typeface.BOLD)
                letterSpacing = 0.14f
            }
        }
        val valTv = TextView(context).apply {
            text = "$initVal$suffix"
            setTextColor(DRAG_ICE_CYAN)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = monoFont ?: Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
        }
        labelRow.addView(nameTv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        labelRow.addView(valTv)
        col.addView(labelRow)

        lateinit var slider: NexoraDragStepperSlider
        slider = NexoraDragStepperSlider(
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

    val (dragPctTv, dragPctSlider) = addSliderBlock(
        label = "DRAG",
        isPrimaryUpper = true,
        minVal = 0,
        maxVal = 100,
        step = 5,
        initVal = initialDragPercent,
        suffix = "%",
        onChanged = onDragPercentChanged
    )

    val (sizeTv, sizeSlider) = addSliderBlock(
        label = "Tamanho do círculo",
        isPrimaryUpper = false,
        minVal = 60,
        maxVal = 220,
        step = 10,
        initVal = initialCircleSizeDp,
        suffix = "dp",
        onChanged = onCircleSizeChanged
    )

    val (opTv, opSlider) = addSliderBlock(
        label = "Opacidade",
        isPrimaryUpper = false,
        minVal = 10,
        maxVal = 100,
        step = 5,
        initVal = initialOpacityPercent,
        suffix = "%",
        onChanged = onOpacityChanged
    )

    val motorStatusTv = TextView(context).apply {
        text = "⚠ Toque aqui para conectar o Shizuku-Next"
        setTextColor(0xFFFBBF24.toInt())
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
        typeface = bodyFont ?: Typeface.DEFAULT_BOLD
        setTypeface(typeface, Typeface.BOLD)
        setPadding(0, dp(4), 0, dp(2))
        setOnClickListener { onOpenMotorSettings() }
    }
    col.addView(motorStatusTv)

    val footerHint = TextView(context).apply {
        text = "Arraste o círculo para posicionar • Toque livre no jogo"
        setTextColor(DRAG_TEXT_MUTED)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
        typeface = bodyFont ?: Typeface.DEFAULT
        setPadding(0, dp(2), 0, 0)
    }
    col.addView(footerHint)

    root.addView(col, FrameLayout.LayoutParams(
        FrameLayout.LayoutParams.MATCH_PARENT,
        FrameLayout.LayoutParams.WRAP_CONTENT
    ))

    return NexoraDragAdjustPanelController(
        rootView = root,
        enableBtn = enableBtn,
        dragPercentValueTv = dragPctTv,
        dragPercentSlider = dragPctSlider,
        circleSizeValueTv = sizeTv,
        circleSizeSlider = sizeSlider,
        opacityValueTv = opTv,
        opacitySlider = opSlider,
        motorStatusTv = motorStatusTv
    )
}
