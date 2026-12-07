package com.example.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

private const val MOD_BG = 0xF0080D16.toInt()
private const val MOD_CARD = 0xFF101622.toInt()
private const val MOD_PINK = 0xFFFF5FA2.toInt()
private const val MOD_PINK_GLOW = 0xFFF472B6.toInt()
private const val MOD_PINK_BORDER = 0xFF9C3665.toInt()
private const val MOD_CYAN = 0xFF38BDF8.toInt()
private const val MOD_GREEN = 0xFF34D399.toInt()
private const val MOD_TEXT = 0xFFF8FAFC.toInt()
private const val MOD_MUTED = 0xFF94A3B8.toInt()

/**
 * Floating draggable Macro Trigger button (Trigger 1 or 2).
 * Can be dragged when positioning mode is active, or tapped to inject tap at target coordinates.
 */
@SuppressLint("ClickableViewAccessibility")
class ZayonMacroTriggerView(
    context: Context,
    private val triggerLabel: String,
    private val monoFont: Typeface?,
    private val onDragDelta: (dx: Int, dy: Int) -> Unit,
    private val onTapTrigger: () -> Unit
) : View(context) {

    private val density = context.resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    var opacityPercent: Int = 85
        set(value) {
            field = value.coerceIn(15, 100)
            invalidate()
        }

    var isPositioningMode: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = monoFont ?: Typeface.MONOSPACE
        isFakeBoldText = true
    }

    private var downRawX = 0f
    private var downRawY = 0f
    private var lastRawX = 0f
    private var lastRawY = 0f
    private var moved = false

    init {
        setOnTouchListener { _, event ->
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
                            onDragDelta(dx, dy)
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved && !isPositioningMode) {
                        onTapTrigger()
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
        val alphaInt = ((opacityPercent / 100f) * 255f).roundToInt().coerceIn(30, 255)
        val cx = w / 2f
        val cy = h / 2f
        val r = (min(w, h) / 2f) - 2.5f * density

        bgPaint.color = if (isPositioningMode) 0xFF3A1328.toInt() else 0xFF0A0F1A.toInt()
        bgPaint.alpha = (alphaInt * 0.85f).roundToInt()
        canvas.drawCircle(cx, cy, r, bgPaint)

        ringPaint.color = if (isPositioningMode) MOD_CYAN else MOD_PINK
        ringPaint.alpha = alphaInt
        canvas.drawCircle(cx, cy, r, ringPaint)

        textPaint.color = MOD_TEXT
        textPaint.alpha = alphaInt
        textPaint.textSize = r * 0.72f
        val fm = textPaint.fontMetrics
        val baseline = cy - (fm.ascent + fm.descent) / 2f
        canvas.drawText(triggerLabel, cx, baseline, textPaint)
    }
}

/**
 * Draggable Macro Target reticle ("ALVO") placed on screen where macro tap hits.
 */
@SuppressLint("ClickableViewAccessibility")
class ZayonMacroTargetView(
    context: Context,
    private val monoFont: Typeface?,
    private val onDragDelta: (dx: Int, dy: Int) -> Unit
) : View(context) {

    private val density = context.resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    var isPositioningMode: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
        color = MOD_PINK
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = MOD_PINK_GLOW
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        color = MOD_TEXT
        textSize = 9f * density
        typeface = monoFont ?: Typeface.MONOSPACE
        isFakeBoldText = true
    }

    private var downRawX = 0f
    private var downRawY = 0f
    private var lastRawX = 0f
    private var lastRawY = 0f
    private var moved = false

    init {
        setOnTouchListener { _, event ->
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
                            onDragDelta(dx, dy)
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
        val r = min(w, h) * 0.36f
        strokePaint.color = if (isPositioningMode) MOD_CYAN else MOD_PINK
        strokePaint.alpha = if (isPositioningMode) 240 else 150
        canvas.drawCircle(cx, cy, r, strokePaint)
        canvas.drawLine(cx - r * 1.25f, cy, cx + r * 1.25f, cy, strokePaint)
        canvas.drawLine(cx, cy - r * 1.25f, cx, cy + r * 1.25f, strokePaint)
        canvas.drawCircle(cx, cy, 3f * density, dotPaint)
        if (isPositioningMode) {
            canvas.drawText("ALVO", cx, h - 3f * density, textPaint)
        }
    }
}

/**
 * Interactive Stable Aim stabilization zone overlay.
 * - In edit mode (`isEditMode = true`): draggable to position over the aim / crosshair zone.
 * - In gameplay (`isAssistEnabled = true`): short taps pass through via injectTap;
 *   drags apply real-time micro-jitter damping, cross-axis stabilization, and initial delay.
 */
@SuppressLint("ClickableViewAccessibility")
class ZayonStableAimOverlayView(
    context: Context,
    private val onDragCircle: (dx: Int, dy: Int) -> Unit = { _, _ -> },
    private val onTriggerTap: (x: Float, y: Float) -> Unit = { _, _ -> },
    private val onTriggerStabilizedSwipe: (startX: Float, startY: Float, dx: Float, dy: Float, velocityPxPerSec: Float) -> Unit = { _, _, _, _, _ -> }
) : View(context) {
    private val density = context.resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    var opacityPercent: Int = 55
        set(value) {
            field = value.coerceIn(10, 100)
            invalidate()
        }
    var stablePercent: Int = 65
        set(value) {
            field = value.coerceIn(0, 100)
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
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.6f * density
        color = MOD_PINK
    }
    private val innerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.1f * density
        color = MOD_CYAN
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = MOD_PINK
    }
    private val pulsePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = MOD_CYAN
    }

    private var downRawX = 0f
    private var downRawY = 0f
    private var lastRawX = 0f
    private var lastRawY = 0f
    private var downTimeMs = 0L
    private var moved = false
    private var triggered = false
    private var pulseStartMs = 0L
    private var velocityTracker: VelocityTracker? = null

    init {
        setOnTouchListener { _, event ->
            if (isEditMode) {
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
            } else if (isAssistEnabled && stablePercent > 0) {
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        val cx = width / 2f
                        val cy = height / 2f
                        val hitR = (min(width, height) / 2f) + 4f * density
                        if (hypot(event.x - cx, event.y - cy) > hitR) {
                            return@setOnTouchListener false
                        }
                        downRawX = event.rawX
                        downRawY = event.rawY
                        lastRawX = event.rawX
                        lastRawY = event.rawY
                        downTimeMs = System.currentTimeMillis()
                        moved = false
                        triggered = false
                        velocityTracker?.recycle()
                        velocityTracker = VelocityTracker.obtain().apply {
                            val copy = MotionEvent.obtain(event)
                            copy.setLocation(event.rawX, event.rawY)
                            addMovement(copy)
                            copy.recycle()
                        }
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        lastRawX = event.rawX
                        lastRawY = event.rawY
                        velocityTracker?.let { vt ->
                            val copy = MotionEvent.obtain(event)
                            copy.setLocation(event.rawX, event.rawY)
                            vt.addMovement(copy)
                            copy.recycle()
                        }
                        val dx = event.rawX - downRawX
                        val dy = event.rawY - downRawY
                        val dist = hypot(dx, dy)
                        if (dist >= 5f * density) {
                            moved = true
                            if (!triggered && dist >= 10f * density) {
                                triggered = true
                                val elapsed = (System.currentTimeMillis() - downTimeMs).coerceAtLeast(1L)
                                var speedPx = dist / (elapsed / 1000f)
                                velocityTracker?.let { vt ->
                                    vt.computeCurrentVelocity(1000)
                                    val vtSpeed = hypot(vt.xVelocity, vt.yVelocity)
                                    if (vtSpeed > speedPx) speedPx = vtSpeed
                                }
                                pulseStartMs = System.currentTimeMillis()
                                invalidate()
                                onTriggerStabilizedSwipe(downRawX, downRawY, dx, dy, speedPx)
                            }
                        }
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        val elapsed = (System.currentTimeMillis() - downTimeMs).coerceAtLeast(1L)
                        val dx = event.rawX - downRawX
                        val dy = event.rawY - downRawY
                        val dist = hypot(dx, dy)
                        var speedPx = dist / (elapsed / 1000f)
                        velocityTracker?.let { vt ->
                            vt.computeCurrentVelocity(1000)
                            val vtSpeed = hypot(vt.xVelocity, vt.yVelocity)
                            if (vtSpeed > speedPx) speedPx = vtSpeed
                            vt.recycle()
                        }
                        velocityTracker = null

                        if (event.actionMasked == MotionEvent.ACTION_UP && !triggered) {
                            if (!moved && dist < 5f * density && elapsed < 150L) {
                                onTriggerTap(downRawX, downRawY)
                            } else if (dist >= 4f * density) {
                                pulseStartMs = System.currentTimeMillis()
                                invalidate()
                                onTriggerStabilizedSwipe(downRawX, downRawY, dx, dy, speedPx)
                            }
                        }
                        true
                    }
                    else -> false
                }
            } else {
                false
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val alphaInt = ((opacityPercent / 100f) * 235f).roundToInt().coerceIn(20, 245)
        val cx = w / 2f
        val cy = h / 2f
        val r = (min(w, h) / 2f) - 3f * density
        if (r <= 4f) return

        fillPaint.color = if (isEditMode) MOD_CYAN else MOD_PINK
        fillPaint.alpha = (alphaInt * (if (isEditMode) 0.16f else 0.08f)).roundToInt().coerceIn(6, 65)
        canvas.drawCircle(cx, cy, r, fillPaint)

        ringPaint.color = if (isEditMode) MOD_CYAN else MOD_PINK
        ringPaint.strokeWidth = (if (isEditMode) 2.1f else 1.6f) * density
        ringPaint.alpha = alphaInt
        innerPaint.alpha = (alphaInt * 0.78f).roundToInt()
        dotPaint.alpha = alphaInt

        canvas.drawCircle(cx, cy, r, ringPaint)
        canvas.drawCircle(cx, cy, r * (0.28f + 0.35f * (1f - stablePercent / 100f)), innerPaint)
        canvas.drawLine(cx - r * 0.3f, cy, cx - r * 0.1f, cy, ringPaint)
        canvas.drawLine(cx + r * 0.1f, cy, cx + r * 0.3f, cy, ringPaint)
        canvas.drawLine(cx, cy - r * 0.3f, cx, cy - r * 0.1f, ringPaint)
        canvas.drawLine(cx, cy + r * 0.1f, cx, cy + r * 0.3f, ringPaint)
        canvas.drawCircle(cx, cy, 2.2f * density, dotPaint)

        if (pulseStartMs > 0L) {
            val elapsed = System.currentTimeMillis() - pulseStartMs
            if (elapsed in 0..200L) {
                val p = 1f - (elapsed / 200f)
                pulsePaint.strokeWidth = 2.8f * density
                pulsePaint.alpha = (p * 230f).roundToInt().coerceIn(0, 255)
                canvas.drawCircle(cx, cy, r * (0.82f + 0.16f * (1f - p)), pulsePaint)
                postInvalidateOnAnimation()
            } else {
                pulseStartMs = 0L
            }
        }
    }
}

/**
 * Centered animated RAM Cleaning circular HUD dialog matching video 00:30.
 */
class ZayonRamBoostOverlayView(
    context: Context,
    spaceFont: Typeface?,
    monoFont: Typeface?,
    bodyFont: Typeface?
) : FrameLayout(context) {

    private val density = context.resources.displayMetrics.density
    private val ringCanvas: RamProgressRingView
    private val titleTv: TextView
    private val freedTv: TextView

    var progressPercent: Int = 0
        set(value) {
            field = value.coerceIn(0, 100)
            ringCanvas.progressPercent = field
        }

    var freedLabelText: String = "Otimizando memória..."
        set(value) {
            field = value
            freedTv.text = value
        }

    init {
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(22), dp(18), dp(22), dp(18))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 18f * density
                setColor(MOD_BG)
                setStroke(dp(1), MOD_PINK)
            }
        }

        ringCanvas = RamProgressRingView(context, spaceFont, monoFont)
        card.addView(ringCanvas, LinearLayout.LayoutParams(dp(96), dp(96)))

        titleTv = TextView(context).apply {
            text = "LIMPAR RAM"
            setTextColor(MOD_TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = spaceFont ?: Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
            letterSpacing = 0.12f
            setPadding(0, dp(8), 0, dp(2))
        }
        freedTv = TextView(context).apply {
            text = "Liberando processos..."
            setTextColor(MOD_PINK_GLOW)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = bodyFont ?: Typeface.DEFAULT
        }
        card.addView(titleTv)
        card.addView(freedTv)

        addView(card, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
    }

    private fun dp(v: Int): Int = (v * density).roundToInt()

    private class RamProgressRingView(
        context: Context,
        spaceFont: Typeface?,
        monoFont: Typeface?
    ) : View(context) {
        private val density = context.resources.displayMetrics.density
        var progressPercent: Int = 0
            set(value) {
                field = value.coerceIn(0, 100)
                invalidate()
            }

        private val bgRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 6f * density
            color = 0x3364748B
        }
        private val fgRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 6f * density
            strokeCap = Paint.Cap.ROUND
            color = MOD_PINK
        }
        private val zPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            color = MOD_PINK
            textSize = 22f * density
            typeface = spaceFont ?: Typeface.DEFAULT_BOLD
            isFakeBoldText = true
        }
        private val pctPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            color = MOD_TEXT
            textSize = 11f * density
            typeface = monoFont ?: Typeface.MONOSPACE
            isFakeBoldText = true
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return
            val pad = 8f * density
            val rect = RectF(pad, pad, w - pad, h - pad)
            canvas.drawArc(rect, 0f, 360f, false, bgRing)
            canvas.drawArc(rect, -90f, (progressPercent / 100f) * 360f, false, fgRing)
            canvas.drawText("Z", w / 2f, h / 2f + 2f * density, zPaint)
            canvas.drawText("${progressPercent}%", w / 2f, h / 2f + 18f * density, pctPaint)
        }
    }
}

/**
 * Compact dark bottom notification pill matching the video toasts ("● RAM limpa: +X.X GB", "● Drag ON").
 */
class ZayonBottomToastPillView(
    context: Context,
    bodyFont: Typeface?
) : LinearLayout(context) {

    private val density = context.resources.displayMetrics.density
    private val dotView: View
    private val messageTv: TextView

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(14), dp(8), dp(16), dp(8))
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 20f * density
            setColor(0xEE0A0F1A.toInt())
            setStroke(dp(1), MOD_PINK_BORDER)
        }

        dotView = View(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(MOD_PINK)
            }
        }
        addView(dotView, LayoutParams(dp(8), dp(8)).apply { marginEnd = dp(8) })

        messageTv = TextView(context).apply {
            text = ""
            setTextColor(MOD_TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = bodyFont ?: Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
            maxLines = 1
        }
        addView(messageTv)
    }

    fun showMessage(message: String, dotColor: Int = MOD_PINK) {
        messageTv.text = message
        dotView.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(dotColor)
        }
    }

    private fun dp(v: Int): Int = (v * density).roundToInt()
}

class ZayonOverlayAjustesController(
    val rootView: View,
    private val previewBubble: ZayonFloatingBubbleView,
    private val sizeValueTv: TextView,
    private val sizeSlider: ZayonDragStepperSlider,
    private val opacityValueTv: TextView,
    private val opacitySlider: ZayonDragStepperSlider,
    private val vibrationBtn: TextView
) {
    fun sync(scalePct: Int, opacityPct: Int, vibration: Boolean) {
        val safeScale = scalePct.coerceIn(60, 150)
        val safeOpacity = opacityPct.coerceIn(20, 100)
        sizeValueTv.text = "${safeScale}%"
        sizeSlider.currentValue = safeScale
        opacityValueTv.text = "${safeOpacity}%"
        opacitySlider.currentValue = safeOpacity
        previewBubble.scalePercent = safeScale
        previewBubble.opacityPercent = safeOpacity
        vibrationBtn.text = if (vibration) "ATIVO" else "OFF"
        vibrationBtn.setTextColor(if (vibration) MOD_PINK_GLOW else MOD_MUTED)
        vibrationBtn.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 8f * rootView.resources.displayMetrics.density
            setColor(if (vibration) 0xFF3A1328.toInt() else MOD_CARD)
            setStroke((1f * rootView.resources.displayMetrics.density).roundToInt().coerceAtLeast(1), if (vibration) MOD_PINK else MOD_PINK_BORDER)
        }
    }
}

fun buildZayonOverlayAjustesPanel(
    context: Context,
    spaceFont: Typeface?,
    monoFont: Typeface?,
    bodyFont: Typeface?,
    initialScalePct: Int,
    initialOpacityPct: Int,
    initialVibration: Boolean,
    onPanelDrag: (dx: Int, dy: Int) -> Unit,
    onConfigChanged: (scalePct: Int, opacityPct: Int, vibration: Boolean) -> Unit,
    onResetDefault: () -> Unit,
    onClose: () -> Unit
): ZayonOverlayAjustesController {
    val density = context.resources.displayMetrics.density
    fun dp(v: Int): Int = (v * density).roundToInt()

    var curScale = initialScalePct.coerceIn(60, 150)
    var curOpacity = initialOpacityPct.coerceIn(20, 100)
    var curVibration = initialVibration

    val root = ZayonDragPanelFrameLayout(context).apply {
        setPadding(dp(16), dp(14), dp(16), dp(14))
        onPanelDragDelta = onPanelDrag
    }
    val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

    val header = buildModalHeader(context, spaceFont, "AJUSTES DO OVERLAY", onClose)
    col.addView(header)

    val previewHolder = FrameLayout(context).apply {
        setPadding(dp(8), dp(8), dp(8), dp(8))
        background = roundedBg(density, MOD_CARD, MOD_PINK_BORDER, 12f)
    }
    val previewBubble = ZayonFloatingBubbleView(context, spaceFont).apply {
        scalePercent = curScale
        opacityPercent = curOpacity
    }
    previewHolder.addView(previewBubble, FrameLayout.LayoutParams(
        FrameLayout.LayoutParams.WRAP_CONTENT,
        FrameLayout.LayoutParams.WRAP_CONTENT,
        Gravity.CENTER
    ))
    col.addView(previewHolder, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(72)).apply {
        bottomMargin = dp(8)
    })

    val (sizeTv, sizeSlider) = addPinkSlider(
        context, col, spaceFont, monoFont,
        "Tamanho da bola", 60, 150, 5, curScale, "%"
    ) { v ->
        curScale = v
        previewBubble.scalePercent = v
        onConfigChanged(curScale, curOpacity, curVibration)
    }

    val (opTv, opSlider) = addPinkSlider(
        context, col, spaceFont, monoFont,
        "Opacidade da bola", 20, 100, 5, curOpacity, "%"
    ) { v ->
        curOpacity = v
        previewBubble.opacityPercent = v
        onConfigChanged(curScale, curOpacity, curVibration)
    }

    val vibRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(10), dp(8), dp(10), dp(8))
        background = roundedBg(density, MOD_CARD, MOD_PINK_BORDER, 10f)
    }
    val vibLabel = TextView(context).apply {
        text = "Vibração do menu"
        setTextColor(MOD_TEXT)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        typeface = bodyFont ?: Typeface.DEFAULT
    }
    val vibBtn = TextView(context).apply {
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
        typeface = monoFont ?: Typeface.MONOSPACE
        setTypeface(typeface, Typeface.BOLD)
        setPadding(dp(12), dp(5), dp(12), dp(5))
    }
    vibRow.addView(vibLabel, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
    vibRow.addView(vibBtn)
    vibRow.setOnClickListener {
        curVibration = !curVibration
        onConfigChanged(curScale, curOpacity, curVibration)
    }
    col.addView(vibRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
        bottomMargin = dp(10)
    })

    val resetBtn = TextView(context).apply {
        text = "Restaurar Padrão"
        gravity = Gravity.CENTER
        setTextColor(MOD_TEXT)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
        typeface = spaceFont ?: Typeface.DEFAULT_BOLD
        setTypeface(typeface, Typeface.BOLD)
        setPadding(dp(10), dp(9), dp(10), dp(9))
        background = roundedBg(density, MOD_CARD, MOD_PINK_BORDER, 10f)
        setOnClickListener { onResetDefault() }
    }
    col.addView(resetBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

    root.addView(col)
    return ZayonOverlayAjustesController(root, previewBubble, sizeTv, sizeSlider, opTv, opSlider, vibBtn).also {
        it.sync(curScale, curOpacity, curVibration)
    }
}

class ZayonMacroPanelController(
    val rootView: View,
    private val enableBtn: TextView,
    private val sizeTv: TextView,
    private val sizeSlider: ZayonDragStepperSlider,
    private val opTv: TextView,
    private val opSlider: ZayonDragStepperSlider,
    private val trigger2Btn: TextView,
    private val posModeBtn: TextView
) {
    fun sync(enabled: Boolean, sizeDp: Int, opacityPct: Int, trigger2Enabled: Boolean, positioning: Boolean) {
        val density = rootView.resources.displayMetrics.density
        enableBtn.text = if (enabled) "ATIVO" else "OFF"
        enableBtn.setTextColor(if (enabled) MOD_PINK_GLOW else MOD_MUTED)
        enableBtn.background = roundedBg(density, if (enabled) 0xFF3A1328.toInt() else MOD_CARD, if (enabled) MOD_PINK else MOD_PINK_BORDER, 8f)

        sizeTv.text = "${sizeDp}dp"
        sizeSlider.currentValue = sizeDp.coerceIn(36, 96)
        opTv.text = "${opacityPct}%"
        opSlider.currentValue = opacityPct.coerceIn(15, 100)

        trigger2Btn.text = if (trigger2Enabled) "✓ Gatilho 2 Ativo" else "+ Adicionar Gatilho 2"
        trigger2Btn.setTextColor(if (trigger2Enabled) MOD_PINK_GLOW else MOD_TEXT)
        trigger2Btn.background = roundedBg(density, if (trigger2Enabled) 0xFF3A1328.toInt() else MOD_CARD, if (trigger2Enabled) MOD_PINK else MOD_PINK_BORDER, 10f)

        posModeBtn.text = if (positioning) "✓ Concluir Posição" else "Posicionar Botões na Tela"
        posModeBtn.setTextColor(if (positioning) 0xFF1A0510.toInt() else MOD_TEXT)
        posModeBtn.background = roundedBg(density, if (positioning) MOD_PINK else MOD_CARD, MOD_PINK, 10f)
    }
}

fun buildZayonMacroPanel(
    context: Context,
    spaceFont: Typeface?,
    monoFont: Typeface?,
    bodyFont: Typeface?,
    initialEnabled: Boolean,
    initialSizeDp: Int,
    initialOpacityPct: Int,
    initialTrigger2: Boolean,
    onPanelDrag: (dx: Int, dy: Int) -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onConfigChanged: (sizeDp: Int, opacityPct: Int) -> Unit,
    onToggleTrigger2: (Boolean) -> Unit,
    onTogglePositioning: () -> Unit,
    onClose: () -> Unit
): ZayonMacroPanelController {
    val density = context.resources.displayMetrics.density
    fun dp(v: Int): Int = (v * density).roundToInt()

    var curEnabled = initialEnabled
    var curSize = initialSizeDp.coerceIn(36, 96)
    var curOpacity = initialOpacityPct.coerceIn(15, 100)
    var curTrigger2 = initialTrigger2

    val root = ZayonDragPanelFrameLayout(context).apply {
        setPadding(dp(16), dp(14), dp(16), dp(14))
        onPanelDragDelta = onPanelDrag
    }
    val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    col.addView(buildModalHeader(context, spaceFont, "MACRO", onClose))

    val enableRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(10), dp(8), dp(10), dp(8))
        background = roundedBg(density, MOD_CARD, MOD_PINK_BORDER, 10f)
    }
    val enableLbl = TextView(context).apply {
        text = "Ativar Macro na tela"
        setTextColor(MOD_TEXT)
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

    val (sizeTv, sizeSlider) = addPinkSlider(
        context, col, spaceFont, monoFont,
        "Tamanho do botão", 36, 96, 4, curSize, "dp"
    ) { v ->
        curSize = v
        onConfigChanged(curSize, curOpacity)
    }

    val (opTv, opSlider) = addPinkSlider(
        context, col, spaceFont, monoFont,
        "Opacidade", 15, 100, 5, curOpacity, "%"
    ) { v ->
        curOpacity = v
        onConfigChanged(curSize, curOpacity)
    }

    val trig2Btn = TextView(context).apply {
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
        typeface = bodyFont ?: Typeface.DEFAULT_BOLD
        setTypeface(typeface, Typeface.BOLD)
        setPadding(dp(10), dp(9), dp(10), dp(9))
        setOnClickListener {
            curTrigger2 = !curTrigger2
            onToggleTrigger2(curTrigger2)
        }
    }
    col.addView(trig2Btn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
        bottomMargin = dp(8)
    })

    val posBtn = TextView(context).apply {
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
        typeface = spaceFont ?: Typeface.DEFAULT_BOLD
        setTypeface(typeface, Typeface.BOLD)
        setPadding(dp(10), dp(9), dp(10), dp(9))
        setOnClickListener { onTogglePositioning() }
    }
    col.addView(posBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

    root.addView(col)
    return ZayonMacroPanelController(root, enableBtn, sizeTv, sizeSlider, opTv, opSlider, trig2Btn, posBtn).also {
        it.sync(curEnabled, curSize, curOpacity, curTrigger2, false)
    }
}

class ZayonStableAimPanelController(
    val rootView: View,
    private val enableBtn: TextView,
    private val pctTv: TextView,
    private val pctSlider: ZayonDragStepperSlider,
    private val sizeTv: TextView,
    private val sizeSlider: ZayonDragStepperSlider,
    private val opTv: TextView,
    private val opSlider: ZayonDragStepperSlider,
    private val delayTv: TextView,
    private val delaySlider: ZayonDragStepperSlider,
    private val motorStatusTv: TextView
) {
    fun sync(
        enabled: Boolean,
        pct: Int,
        sizeDp: Int,
        opPct: Int,
        delayMs: Int,
        shizukuReady: Boolean = false,
        accessibilityReady: Boolean = false
    ) {
        val density = rootView.resources.displayMetrics.density
        enableBtn.text = if (enabled) "ATIVO" else "OFF"
        enableBtn.setTextColor(if (enabled) MOD_PINK_GLOW else MOD_MUTED)
        enableBtn.background = roundedBg(density, if (enabled) 0xFF3A1328.toInt() else MOD_CARD, if (enabled) MOD_PINK else MOD_PINK_BORDER, 8f)
        pctTv.text = "${pct}%"
        pctSlider.currentValue = pct.coerceIn(0, 100)
        sizeTv.text = "${sizeDp}dp"
        sizeSlider.currentValue = sizeDp.coerceIn(60, 220)
        opTv.text = "${opPct}%"
        opSlider.currentValue = opPct.coerceIn(10, 100)
        delayTv.text = "${delayMs}ms"
        delaySlider.currentValue = delayMs.coerceIn(0, 300)

        when {
            shizukuReady -> {
                motorStatusTv.text = "✓ Shizuku ativo • Estabiliza mira + Drag"
                motorStatusTv.setTextColor(MOD_GREEN)
                motorStatusTv.isClickable = false
            }
            accessibilityReady -> {
                motorStatusTv.text = "✓ Acessibilidade ativa • Estabiliza mira + Drag"
                motorStatusTv.setTextColor(MOD_GREEN)
                motorStatusTv.isClickable = false
            }
            else -> {
                motorStatusTv.text = "⚠ Ativar Acessibilidade ou Shizuku para estabilizar"
                motorStatusTv.setTextColor(0xFFFBBF24.toInt())
                motorStatusTv.isClickable = true
            }
        }
    }
}

fun buildZayonStableAimPanel(
    context: Context,
    spaceFont: Typeface?,
    monoFont: Typeface?,
    bodyFont: Typeface?,
    initialEnabled: Boolean,
    initialPct: Int,
    initialSizeDp: Int,
    initialOpacityPct: Int,
    initialDelayMs: Int,
    onPanelDrag: (dx: Int, dy: Int) -> Unit,
    onConfigChanged: (enabled: Boolean, pct: Int, sizeDp: Int, opacityPct: Int, delayMs: Int) -> Unit,
    onClose: () -> Unit,
    onOpenMotorSettings: () -> Unit = {}
): ZayonStableAimPanelController {
    val density = context.resources.displayMetrics.density
    fun dp(v: Int): Int = (v * density).roundToInt()

    var curEnabled = initialEnabled
    var curPct = initialPct.coerceIn(0, 100)
    var curSize = initialSizeDp.coerceIn(60, 220)
    var curOp = initialOpacityPct.coerceIn(10, 100)
    var curDelay = initialDelayMs.coerceIn(0, 300)

    val root = ZayonDragPanelFrameLayout(context).apply {
        setPadding(dp(16), dp(14), dp(16), dp(14))
        onPanelDragDelta = onPanelDrag
    }
    val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    col.addView(buildModalHeader(context, spaceFont, "AJUSTES STABLE AIM", onClose))

    val enableRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(10), dp(8), dp(10), dp(8))
        background = roundedBg(density, MOD_CARD, MOD_PINK_BORDER, 10f)
    }
    val enableLbl = TextView(context).apply {
        text = "Ativar Estabilização"
        setTextColor(MOD_TEXT)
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
        onConfigChanged(curEnabled, curPct, curSize, curOp, curDelay)
    }
    col.addView(enableRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
        bottomMargin = dp(8)
    })

    val (pctTv, pctSlider) = addPinkSlider(context, col, spaceFont, monoFont, "STABLE", 0, 100, 5, curPct, "%") { v ->
        curPct = v
        onConfigChanged(curEnabled, curPct, curSize, curOp, curDelay)
    }
    val (sizeTv, sizeSlider) = addPinkSlider(context, col, spaceFont, monoFont, "Tamanho do círculo", 60, 220, 10, curSize, "dp") { v ->
        curSize = v
        onConfigChanged(curEnabled, curPct, curSize, curOp, curDelay)
    }
    val (opTv, opSlider) = addPinkSlider(context, col, spaceFont, monoFont, "Opacidade", 10, 100, 5, curOp, "%") { v ->
        curOp = v
        onConfigChanged(curEnabled, curPct, curSize, curOp, curDelay)
    }
    val (delayTv, delaySlider) = addPinkSlider(context, col, spaceFont, monoFont, "Atraso inicial", 0, 300, 10, curDelay, "ms") { v ->
        curDelay = v
        onConfigChanged(curEnabled, curPct, curSize, curOp, curDelay)
    }

    val motorStatusTv = TextView(context).apply {
        text = "⚠ Ativar Acessibilidade ou Shizuku para estabilizar"
        setTextColor(0xFFFBBF24.toInt())
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
        typeface = bodyFont ?: Typeface.DEFAULT_BOLD
        setTypeface(typeface, Typeface.BOLD)
        setPadding(0, dp(3), 0, dp(2))
        setOnClickListener { onOpenMotorSettings() }
    }
    col.addView(motorStatusTv)

    val hintTv = TextView(context).apply {
        text = "Arraste o círculo para posicionar na mira"
        setTextColor(MOD_MUTED)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
        typeface = bodyFont ?: Typeface.DEFAULT
        setPadding(0, dp(2), 0, 0)
    }
    col.addView(hintTv)

    root.addView(col)
    return ZayonStableAimPanelController(
        root, enableBtn, pctTv, pctSlider, sizeTv, sizeSlider, opTv, opSlider, delayTv, delaySlider, motorStatusTv
    ).also {
        it.sync(curEnabled, curPct, curSize, curOp, curDelay)
    }
}

class ZayonTaxaHzPanelController(
    val rootView: View,
    private val optionsCol: LinearLayout,
    private val spaceFont: Typeface?,
    private val monoFont: Typeface?,
    private val onSelectHz: (Int?) -> Unit
) {
    private val density = rootView.resources.displayMetrics.density
    private fun dp(v: Int): Int = (v * density).roundToInt()

    fun syncRates(supportedRates: List<Int>, selectedHz: Int?) {
        optionsCol.removeAllViews()
        val rates = (supportedRates.filter { it >= 60 }.distinct().sortedDescending()).ifEmpty { listOf(120, 90, 60) }

        fun addOption(label: String, hzValue: Int?) {
            val isSelected = selectedHz == hzValue
            val btn = TextView(rootView.context).apply {
                text = label
                gravity = Gravity.CENTER
                setTextColor(if (isSelected) 0xFF1A0510.toInt() else MOD_TEXT)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = if (hzValue == null) (spaceFont ?: Typeface.DEFAULT_BOLD) else (monoFont ?: Typeface.MONOSPACE)
                setTypeface(typeface, Typeface.BOLD)
                setPadding(dp(12), dp(10), dp(12), dp(10))
                background = roundedBg(
                    density,
                    if (isSelected) MOD_PINK else MOD_CARD,
                    if (isSelected) MOD_PINK else MOD_PINK_BORDER,
                    10f
                )
                setOnClickListener { onSelectHz(hzValue) }
            }
            optionsCol.addView(btn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            })
        }

        addOption("PADRÃO DO SISTEMA", null)
        rates.forEach { hz -> addOption("${hz}Hz", hz) }
    }
}

fun buildZayonTaxaHzDialog(
    context: Context,
    spaceFont: Typeface?,
    monoFont: Typeface?,
    onPanelDrag: (dx: Int, dy: Int) -> Unit,
    onSelectHz: (Int?) -> Unit,
    onClose: () -> Unit
): ZayonTaxaHzPanelController {
    val density = context.resources.displayMetrics.density
    fun dp(v: Int): Int = (v * density).roundToInt()

    val root = ZayonDragPanelFrameLayout(context).apply {
        setPadding(dp(16), dp(14), dp(16), dp(10))
        onPanelDragDelta = onPanelDrag
    }
    val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    col.addView(buildModalHeader(context, spaceFont, "TAXA DE ATUALIZAÇÃO", onClose))
    val optionsCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    col.addView(optionsCol)
    root.addView(col)

    return ZayonTaxaHzPanelController(root, optionsCol, spaceFont, monoFont, onSelectHz).also {
        it.syncRates(listOf(120, 90, 60), null)
    }
}

private fun buildModalHeader(
    context: Context,
    spaceFont: Typeface?,
    title: String,
    onClose: () -> Unit
): LinearLayout {
    val density = context.resources.displayMetrics.density
    fun dp(v: Int): Int = (v * density).roundToInt()
    val headerRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, 0, 0, dp(10))
    }
    val gripTv = TextView(context).apply {
        text = "⋮⋮"
        setTextColor(MOD_MUTED)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        setPadding(0, 0, dp(8), 0)
    }
    val titleTv = TextView(context).apply {
        text = title
        setTextColor(MOD_TEXT)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
        typeface = spaceFont ?: Typeface.DEFAULT_BOLD
        setTypeface(typeface, Typeface.BOLD)
        letterSpacing = 0.14f
    }
    val closeBtn = TextView(context).apply {
        text = "✕"
        gravity = Gravity.CENTER
        setTextColor(MOD_TEXT)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        background = roundedBg(density, 0xFF28101C.toInt(), MOD_PINK_BORDER, 8f)
        setOnClickListener { onClose() }
    }
    headerRow.addView(gripTv)
    headerRow.addView(titleTv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
    headerRow.addView(closeBtn, LinearLayout.LayoutParams(dp(30), dp(30)))
    return headerRow
}

private fun addPinkSlider(
    context: Context,
    col: LinearLayout,
    spaceFont: Typeface?,
    monoFont: Typeface?,
    label: String,
    minVal: Int,
    maxVal: Int,
    step: Int,
    initVal: Int,
    suffix: String,
    onChanged: (Int) -> Unit
): Pair<TextView, ZayonDragStepperSlider> {
    val density = context.resources.displayMetrics.density
    fun dp(v: Int): Int = (v * density).roundToInt()

    val labelRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, dp(3), 0, dp(2))
    }
    val nameTv = TextView(context).apply {
        text = label
        setTextColor(0xFFE2E8F0.toInt())
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
        typeface = spaceFont ?: Typeface.DEFAULT_BOLD
    }
    val valTv = TextView(context).apply {
        text = "$initVal$suffix"
        setTextColor(MOD_PINK_GLOW)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        typeface = monoFont ?: Typeface.MONOSPACE
        setTypeface(typeface, Typeface.BOLD)
    }
    labelRow.addView(nameTv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
    labelRow.addView(valTv)
    col.addView(labelRow)

    val slider = ZayonDragStepperSlider(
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

private fun roundedBg(density: Float, fill: Int, stroke: Int, radiusDp: Float): GradientDrawable {
    return GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = radiusDp * density
        setColor(fill)
        setStroke((1f * density).roundToInt().coerceAtLeast(1), stroke)
    }
}
