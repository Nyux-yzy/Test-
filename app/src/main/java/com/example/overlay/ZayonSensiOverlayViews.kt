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
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

private const val SENSI_BG_TOP = 0xF2080C15.toInt()
private const val SENSI_BG_BOTTOM = 0xF704070D.toInt()
private const val SENSI_PINK = 0xFFFF5FA2.toInt()
private const val SENSI_PINK_BORDER = 0xFF9C3665.toInt()
private const val SENSI_WHITE = 0xFFF8FAFC.toInt()
private const val SENSI_MUTED = 0xFF94A3B8.toInt()

/**
 * Chamfered dark-navy card with top center notch flare and glowing pink border
 * matching the "SENSIBILIDADE" floating overlay design.
 */
class ZayonSensiCardFrameLayout(context: Context) : FrameLayout(context) {
    private val density = context.resources.displayMetrics.density
    private val path = Path()
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4.2f * density
        color = 0x33FF5FA2
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.4f * density
        color = SENSI_PINK_BORDER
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
 * Chamfered pink switch with a sliding diamond thumb.
 */
@SuppressLint("ClickableViewAccessibility")
class ZayonPinkDiamondSwitch(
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
        color = SENSI_PINK
    }

    init {
        setOnClickListener {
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

        bgPaint.color = if (isChecked) SENSI_PINK else 0xFF141C2B.toInt()
        strokePaint.color = if (isChecked) SENSI_PINK else 0xFF475569.toInt()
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
 * Pink hexagonal icon badge with stylized touch/hand silhouette for "Ajustes de Sensi".
 */
class ZayonSensiHexIconView(context: Context) : View(context) {
    private val density = context.resources.displayMetrics.density
    private val hexPath = Path()
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0xFF280E1E.toInt()
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.4f * density
        color = SENSI_PINK
    }
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.6f * density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = SENSI_PINK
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
class ZayonSensiZonePreviewView(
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
    private val zonePinkFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x44FF5FA2
        style = Paint.Style.FILL
    }
    private val zoneStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = SENSI_PINK
        style = Paint.Style.STROKE
        strokeWidth = 1.8f * density
    }
    private val labelBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xCC190A14.toInt()
        style = Paint.Style.FILL
    }
    private val labelTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = SENSI_PINK
        textSize = 9.5f * density
        typeface = monoFont ?: Typeface.MONOSPACE
        isFakeBoldText = true
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = SENSI_PINK_BORDER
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
                canvas.drawRect(0f, 0f, w / 2f, h, zonePinkFillPaint)
                canvas.drawLine(w / 2f, 0f, w / 2f, h, zoneStrokePaint)
                zoneTag = "ÁREA ESQ."
            }
            TouchAreaMode.FULL_SCREEN -> {
                canvas.drawRect(0f, 0f, w, h, zonePinkFillPaint)
                canvas.drawRect(2f * density, 2f * density, w - 2f * density, h - 2f * density, zoneStrokePaint)
                zoneTag = "TELA INTEIRA"
            }
            TouchAreaMode.RIGHT_SIDE -> {
                canvas.drawRect(w / 2f, 0f, w, h, zonePinkFillPaint)
                canvas.drawLine(w / 2f, 0f, w / 2f, h, zoneStrokePaint)
                zoneTag = "ÁREA DIR."
            }
            TouchAreaMode.FOCUS_CIRCLE -> {
                val cx = (focusXPercent * w).coerceIn(18f * density, w - 18f * density)
                val cy = (focusYPercent * h).coerceIn(18f * density, h - 18f * density)
                val circleR = ((focusSizeDp / 240f) * min(w, h) * 0.36f).coerceIn(14f * density, min(w, h) * 0.42f)
                canvas.drawCircle(cx, cy, circleR, zonePinkFillPaint)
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
 * Interactive floating "Área de foco" circle overlay.
 * - In edit mode: draggable anywhere on screen to position the focus area.
 * - In gameplay: short taps (< 85ms & < 6dp) pass straight through via injectTap;
 *   drags scale via ZayonTouchEngineApi with sensiX, sensiY, and velocity acceleration.
 */
@SuppressLint("ClickableViewAccessibility")
class ZayonFocusAreaCircleView(
    context: Context,
    private val onDragCircle: (dx: Int, dy: Int) -> Unit,
    private val onTriggerTap: (x: Float, y: Float) -> Unit,
    private val onTriggerSwipe: (startX: Float, startY: Float, dx: Float, dy: Float, velocityPxPerSec: Float) -> Unit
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
    private var downTimeMs = 0L
    private var moved = false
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
            } else if (isAssistEnabled) {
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
                        if (hypot(event.rawX - downRawX, event.rawY - downRawY) >= 6f * density) {
                            moved = true
                        }
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        val elapsed = (System.currentTimeMillis() - downTimeMs).coerceAtLeast(1L)
                        val dx = event.rawX - downRawX
                        val dy = event.rawY - downRawY
                        val dist = hypot(dx, dy)
                        var speedPx = (dist / (elapsed / 1000f))
                        velocityTracker?.let { vt ->
                            vt.computeCurrentVelocity(1000)
                            val vtSpeed = hypot(vt.xVelocity, vt.yVelocity)
                            if (vtSpeed > speedPx) speedPx = vtSpeed
                            vt.recycle()
                        }
                        velocityTracker = null

                        if (event.actionMasked == MotionEvent.ACTION_UP) {
                            if (!moved && dist < 6f * density && elapsed < 140L) {
                                onTriggerTap(downRawX, downRawY)
                            } else if (dist >= 4f * density) {
                                onTriggerSwipe(downRawX, downRawY, dx, dy, speedPx)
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

        val cx = w / 2f
        val cy = h / 2f
        val r = (min(w, h) / 2f) - 2.5f * density
        if (r <= 4f) return
        val op = (circleOpacityPercent / 100f).coerceIn(0.10f, 1.0f)

        fillPaint.color = SENSI_PINK
        fillPaint.alpha = (op * (if (isEditMode) 52f else 22f)).roundToInt().coerceIn(8, 120)
        canvas.drawCircle(cx, cy, r, fillPaint)

        ringPaint.color = SENSI_PINK
        ringPaint.strokeWidth = (if (isEditMode) 2.2f else 1.4f) * density
        ringPaint.alpha = (op * 215f).roundToInt().coerceIn(28, 255)
        canvas.drawCircle(cx, cy, r, ringPaint)

        crossPaint.color = SENSI_PINK
        crossPaint.strokeWidth = 1.2f * density
        crossPaint.alpha = (op * 140f).roundToInt().coerceIn(18, 180)
        val cLen = r * 0.16f
        canvas.drawLine(cx - cLen, cy, cx + cLen, cy, crossPaint)
        canvas.drawLine(cx, cy - cLen, cx, cy + cLen, crossPaint)
    }
}

class ZayonFocusAreaPanelController(
    val rootView: View,
    private val sizeValueTv: TextView,
    private val sizeSlider: ZayonDragStepperSlider,
    private val opacityValueTv: TextView,
    private val opacitySlider: ZayonDragStepperSlider,
    private val motorStatusTv: TextView
) {
    fun sync(
        sizeDp: Int,
        opacityPct: Int,
        shizukuReady: Boolean,
        accessibilityReady: Boolean
    ) {
        val safeSize = sizeDp.coerceIn(60, 240)
        val safeOpacity = opacityPct.coerceIn(10, 100)
        sizeValueTv.text = "${safeSize}dp"
        sizeSlider.currentValue = safeSize
        opacityValueTv.text = "${safeOpacity}%"
        opacitySlider.currentValue = safeOpacity

        when {
            shizukuReady -> {
                motorStatusTv.text = "✓ Shizuku-Next ativo • Arraste dentro do círculo aplica a Sensi"
                motorStatusTv.setTextColor(0xFF34D399.toInt())
                motorStatusTv.isClickable = false
            }
            accessibilityReady -> {
                motorStatusTv.text = "✓ Acessibilidade ativa • Arraste dentro do círculo aplica a Sensi"
                motorStatusTv.setTextColor(0xFF34D399.toInt())
                motorStatusTv.isClickable = false
            }
            else -> {
                motorStatusTv.text = "⚠ Ativar Shizuku ou Acessibilidade para área de foco"
                motorStatusTv.setTextColor(0xFFFBBF24.toInt())
                motorStatusTv.isClickable = true
            }
        }
    }
}

fun buildZayonFocusAreaPanel(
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
): ZayonFocusAreaPanelController {
    val density = context.resources.displayMetrics.density
    fun dp(v: Int): Int = (v * density).roundToInt()

    val root = ZayonDragPanelFrameLayout(context).apply {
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
            setStroke(dp(1), SENSI_PINK_BORDER)
        }
        setOnClickListener { onClosePanel() }
    }
    val confirmBtn = TextView(context).apply {
        text = "✓"
        gravity = Gravity.CENTER
        setTextColor(0xFF1A0510.toInt())
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        typeface = Typeface.DEFAULT_BOLD
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 8f * density
            setColor(SENSI_PINK)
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
    ): Pair<TextView, ZayonDragStepperSlider> {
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
            setTextColor(SENSI_PINK)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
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

    return ZayonFocusAreaPanelController(
        rootView = root,
        sizeValueTv = sizeTv,
        sizeSlider = sizeSlider,
        opacityValueTv = opTv,
        opacitySlider = opSlider,
        motorStatusTv = motorStatusTv
    )
}
