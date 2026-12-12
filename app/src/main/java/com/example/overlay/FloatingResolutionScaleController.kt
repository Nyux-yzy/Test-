package com.example.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.example.data.model.SavedResolutionState
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private const val RES_PANEL_BG_TOP = 0xEE060A18.toInt()
private const val RES_PANEL_BG_BOTTOM = 0xF5071024.toInt()
private const val RES_PANEL_BORDER = 0xFF24F3FF.toInt()
private const val RES_BOX_BG = 0xAA091430.toInt()
private const val RES_BOX_ACTIVE_BG = 0xCC0E2B57.toInt()
private const val RES_BOX_BORDER = 0xFF1E4B94.toInt()
private const val RES_BOX_ACTIVE_BORDER = 0xFF24F3FF.toInt()
private const val RES_CYAN = 0xFF24F3FF.toInt()
private const val RES_CYAN_SOLID = 0xFF24F3FF.toInt()
private const val RES_GREEN = 0xFF2CEAA3.toInt()
private const val RES_AMBER = 0xFFFBBF24.toInt()
private const val RES_WARN_CORAL = 0xFFE89A84.toInt()
private const val RES_CLOSE_CORAL = 0xFFFF4D6D.toInt()
private const val RES_TEXT = 0xFFF3F8FF.toInt()
private const val RES_MUTED = 0xFF9BB0D4.toInt()
private const val RES_DIM = 0xFF64748B.toInt()

private data class DevicePresetOption(
    val key: String,
    val title: String,
    val subtitle: String,
    val widthPx: Int?,
    val heightPx: Int?,
    val dpi: Int?,
    val isFoldable: Boolean = false,
    val isCustom: Boolean = false
)

/**
 * Chamfered dark-navy translucent floating panel matching the Nexora "Escala de resolução" dialog.
 */
class NexoraResolutionPanelFrameLayout(context: Context) : FrameLayout(context) {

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
        strokeWidth = 1.4f * density
        color = RES_PANEL_BORDER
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
                if (!isDragging && hypot(ev.rawX - downRawX, ev.rawY - downRawY) > touchSlop * 1.4f) {
                    isDragging = true
                    lastUsedRawX = ev.rawX
                    lastUsedRawY = ev.rawY
                    return true
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> isDragging = false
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
                RES_PANEL_BG_TOP, RES_PANEL_BG_BOTTOM,
                Shader.TileMode.CLAMP
            )
        }
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val pad = 1.5f * density
        val c = min(18f * density, min(w, h) * 0.14f)

        path.reset()
        path.moveTo(pad + c, pad)
        path.lineTo(w - pad - c, pad)
        path.lineTo(w - pad, pad + c)
        path.lineTo(w - pad, h - pad - c)
        path.lineTo(w - pad - c, h - pad)
        path.lineTo(pad + c, h - pad)
        path.lineTo(pad, h - pad - c)
        path.lineTo(pad, pad + c)
        path.close()

        canvas.drawPath(path, fillPaint)
        canvas.drawPath(path, borderPaint)
        super.onDraw(canvas)
    }
}

private class ChamferedRectDrawable(
    private val density: Float,
    private val fillColor: Int,
    private val strokeColor: Int,
    private val chamferDp: Float = 8f,
    private val strokeDp: Float = 1f,
    private val chamferAllCorners: Boolean = true
) : Drawable() {

    private val path = Path()
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = fillColor
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = strokeColor
        strokeWidth = strokeDp * density
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        val w = b.width().toFloat()
        val h = b.height().toFloat()
        if (w <= 0f || h <= 0f) return
        val pad = (strokeDp * density) * 0.6f
        val c = min(chamferDp * density, min(w, h) * 0.28f)
        val r = 2f * density

        path.reset()
        if (chamferAllCorners) {
            path.moveTo(pad + c, pad)
            path.lineTo(w - pad - c, pad)
            path.lineTo(w - pad, pad + c)
            path.lineTo(w - pad, h - pad - c)
            path.lineTo(w - pad - c, h - pad)
            path.lineTo(pad + c, h - pad)
            path.lineTo(pad, h - pad - c)
            path.lineTo(pad, pad + c)
        } else {
            path.moveTo(pad + r, pad)
            path.lineTo(w - pad - c, pad)
            path.lineTo(w - pad, pad + c)
            path.lineTo(w - pad, h - pad - r)
            path.lineTo(w - pad - r, h - pad)
            path.lineTo(pad + c, h - pad)
            path.lineTo(pad, h - pad - c)
            path.lineTo(pad, pad + r)
        }
        path.close()

        canvas.drawPath(path, fillPaint)
        if (strokeDp > 0f) {
            canvas.drawPath(path, strokePaint)
        }
    }

    override fun setAlpha(alpha: Int) {
        fillPaint.alpha = alpha
        strokePaint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        fillPaint.colorFilter = colorFilter
        strokePaint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

private class SlantedActionDrawable(
    private val density: Float,
    private val fillColor: Int,
    private val strokeColor: Int,
    private val strokeDp: Float = 1f
) : Drawable() {

    private val path = Path()
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = fillColor
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = strokeColor
        strokeWidth = strokeDp * density
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        val w = b.width().toFloat()
        val h = b.height().toFloat()
        if (w <= 0f || h <= 0f) return
        val pad = strokeDp * density * 0.6f
        val skew = min(10f * density, w * 0.14f)

        path.reset()
        path.moveTo(pad + skew, pad)
        path.lineTo(w - pad, pad)
        path.lineTo(w - pad - skew, h - pad)
        path.lineTo(pad, h - pad)
        path.close()

        canvas.drawPath(path, fillPaint)
        if (strokeDp > 0f) {
            canvas.drawPath(path, strokePaint)
        }
    }

    override fun setAlpha(alpha: Int) {
        fillPaint.alpha = alpha
        strokePaint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        fillPaint.colorFilter = colorFilter
        strokePaint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

private class ResolutionHexBadgeView(
    context: Context,
    private val isCloseIcon: Boolean
) : View(context) {

    private val density = context.resources.displayMetrics.density
    private val hexPath = Path()
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = if (isCloseIcon) 0x88241016.toInt() else 0x880C2239.toInt()
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.3f * density
        color = if (isCloseIcon) RES_CLOSE_CORAL else RES_CYAN
    }
    private val glyphPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.6f * density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = if (isCloseIcon) RES_CLOSE_CORAL else RES_CYAN
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val cx = w / 2f
        val cy = h / 2f
        val r = min(w, h) * 0.45f

        hexPath.reset()
        for (i in 0 until 6) {
            val angle = (PI / 3.0) * i // flat-top hexagon like screenshot
            val x = (cx + cos(angle) * r).toFloat()
            val y = (cy + sin(angle) * r).toFloat()
            if (i == 0) hexPath.moveTo(x, y) else hexPath.lineTo(x, y)
        }
        hexPath.close()
        canvas.drawPath(hexPath, fillPaint)
        canvas.drawPath(hexPath, strokePaint)

        if (isCloseIcon) {
            val s = r * 0.34f
            canvas.drawLine(cx - s, cy - s, cx + s, cy + s, glyphPaint)
            canvas.drawLine(cx + s, cy - s, cx - s, cy + s, glyphPaint)
        } else {
            val rw = r * 0.46f
            val rh = r * 0.34f
            canvas.drawRoundRect(RectF(cx - rw, cy - rh, cx + rw, cy + rh), 1.5f * density, 1.5f * density, glyphPaint)
            // Tiny scale brackets inside screen
            canvas.drawLine(cx - rw * 0.55f, cy - rh * 0.4f, cx - rw * 0.2f, cy - rh * 0.4f, glyphPaint)
            canvas.drawLine(cx - rw * 0.55f, cy - rh * 0.4f, cx - rw * 0.55f, cy - rh * 0.05f, glyphPaint)
            canvas.drawLine(cx + rw * 0.55f, cy + rh * 0.4f, cx + rw * 0.2f, cy + rh * 0.4f, glyphPaint)
            canvas.drawLine(cx + rw * 0.55f, cy + rh * 0.4f, cx + rw * 0.55f, cy + rh * 0.05f, glyphPaint)
        }
    }
}

private class PresetDeviceGlyphView(
    context: Context,
    private val isCustom: Boolean,
    private val isFoldable: Boolean
) : View(context) {

    private val density = context.resources.displayMetrics.density
    var active: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.4f * density
        strokeCap = Paint.Cap.ROUND
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val cx = w / 2f
        val cy = h / 2f
        val col = if (active) RES_CYAN else RES_MUTED
        paint.color = col
        dotPaint.color = col

        if (isCustom) {
            val s = min(w, h) * 0.34f
            for (row in -1..1) {
                val y = cy + row * s * 0.65f
                canvas.drawLine(cx - s, y, cx + s, y, paint)
                val knobX = cx + when (row) {
                    -1 -> -s * 0.35f
                    0 -> s * 0.4f
                    else -> -s * 0.1f
                }
                canvas.drawCircle(knobX, y, 1.8f * density, dotPaint)
            }
        } else if (isFoldable) {
            val pw = min(w, h) * 0.34f
            val ph = min(w, h) * 0.36f
            canvas.drawRoundRect(RectF(cx - pw, cy - ph, cx - 1f * density, cy + ph), 1.5f * density, 1.5f * density, paint)
            canvas.drawRoundRect(RectF(cx + 1f * density, cy - ph, cx + pw, cy + ph), 1.5f * density, 1.5f * density, paint)
        } else {
            val pw = min(w, h) * 0.22f
            val ph = min(w, h) * 0.38f
            canvas.drawRoundRect(RectF(cx - pw, cy - ph, cx + pw, cy + ph), 2f * density, 2f * density, paint)
            canvas.drawLine(cx - pw * 0.38f, cy + ph * 0.68f, cx + pw * 0.38f, cy + ph * 0.68f, paint)
        }
    }
}

private class PhoneRatioGlyphView(context: Context) : View(context) {
    private val density = context.resources.displayMetrics.density
    var ratioW: Int = 9
        set(value) {
            field = value.coerceAtLeast(1)
            invalidate()
        }
    var ratioH: Int = 20
        set(value) {
            field = value.coerceAtLeast(1)
            invalidate()
        }

    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.4f * density
        color = RES_CYAN
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0x2224F3FF
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val maxBoxW = w * 0.78f
        val maxBoxH = h * 0.82f
        val aspect = ratioW.toFloat() / ratioH.toFloat()
        val boxW: Float
        val boxH: Float
        if (aspect >= 1f) {
            boxW = maxBoxW
            boxH = (boxW / aspect).coerceIn(maxBoxH * 0.42f, maxBoxH)
        } else {
            boxH = maxBoxH
            boxW = (boxH * aspect).coerceIn(maxBoxW * 0.45f, maxBoxW)
        }
        val left = (w - boxW) / 2f
        val top = (h - boxH) / 2f
        val rect = RectF(left, top, left + boxW, top + boxH)
        canvas.drawRoundRect(rect, 2.5f * density, 2.5f * density, fillPaint)
        canvas.drawRoundRect(rect, 2.5f * density, 2.5f * density, strokePaint)
    }
}

private class LockGlyphView(context: Context) : View(context) {
    private val density = context.resources.displayMetrics.density
    var locked: Boolean = true
        set(value) {
            field = value
            invalidate()
        }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.4f * density
        strokeCap = Paint.Cap.ROUND
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val cx = w / 2f
        val cy = h / 2f
        paint.color = if (locked) RES_DIM else RES_CYAN
        val bw = 4.6f * density
        val bh = 3.8f * density
        canvas.drawRoundRect(RectF(cx - bw, cy - 1f * density, cx + bw, cy + bh * 1.6f), 1.5f * density, 1.5f * density, paint)
        val shackleShift = if (locked) 0f else -2f * density
        val arcRect = RectF(cx - bw * 0.62f + shackleShift, cy - bh * 1.4f, cx + bw * 0.62f + shackleShift, cy + 1f * density)
        canvas.drawArc(arcRect, 180f, if (locked) 180f else 150f, false, paint)
    }
}

private class SafetySealView(context: Context) : View(context) {
    private val density = context.resources.displayMetrics.density
    var badgeColor: Int = RES_GREEN
        set(value) {
            field = value
            invalidate()
        }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val cx = w / 2f
        val cy = h / 2f
        val r = min(w, h) * 0.38f
        strokePaint.color = badgeColor
        canvas.drawCircle(cx, cy, r, strokePaint)
        canvas.drawLine(cx - r * 0.42f, cy + r * 0.05f, cx - r * 0.1f, cy + r * 0.36f, strokePaint)
        canvas.drawLine(cx - r * 0.1f, cy + r * 0.36f, cx + r * 0.45f, cy - r * 0.3f, strokePaint)
    }
}

private class NexoraDpiSwitchView(
    context: Context,
    initialChecked: Boolean,
    private val onToggle: (Boolean) -> Unit
) : View(context) {
    private val density = context.resources.displayMetrics.density
    var isChecked: Boolean = initialChecked
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val trackBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.2f * density
    }
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    init {
        isClickable = true
        setOnClickListener {
            isChecked = !isChecked
            onToggle(isChecked)
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val pad = 2f * density
        val radius = (h - pad * 2f) / 2f
        val rect = RectF(pad, pad, w - pad, h - pad)

        trackPaint.color = if (isChecked) 0xFF5745A4.toInt() else 0xFF1A1423.toInt()
        trackBorderPaint.color = if (isChecked) RES_CYAN else RES_BOX_BORDER
        canvas.drawRoundRect(rect, radius, radius, trackPaint)
        canvas.drawRoundRect(rect, radius, radius, trackBorderPaint)

        val thumbR = radius - 3.2f * density
        val thumbCx = if (isChecked) w - pad - radius else pad + radius
        thumbPaint.color = if (isChecked) 0xFFEDE7FF.toInt() else RES_MUTED
        canvas.drawCircle(thumbCx, h / 2f, thumbR, thumbPaint)
    }
}

class FloatingResolutionScaleController(
    private val context: Context,
    private val spaceFont: Typeface?,
    private val monoFont: Typeface?,
    private val bodyFont: Typeface?,
    private val onPanelDrag: (dx: Int, dy: Int) -> Unit,
    private val onRequestFocusable: (Boolean) -> Unit,
    private val onSaveResolution: (widthPx: Int, heightPx: Int, dpi: Int, useRecommendedDpi: Boolean, presetKey: String) -> Unit,
    private val onCancelResolution: () -> Unit,
    private val onResetResolution: () -> Unit
) {
    private val density = context.resources.displayMetrics.density
    private fun dp(v: Int): Int = (v * density).roundToInt()

    private var nativeW: Int = min(context.resources.displayMetrics.widthPixels, context.resources.displayMetrics.heightPixels).coerceIn(480, 4096)
    private var nativeH: Int = max(context.resources.displayMetrics.widthPixels, context.resources.displayMetrics.heightPixels).coerceIn(480, 4096)
    private var nativeDpi: Int = context.resources.displayMetrics.densityDpi.coerceIn(160, 800)

    private var savedW: Int = nativeW
    private var savedH: Int = nativeH
    private var savedDpi: Int = nativeDpi
    private var savedRecommendedDpi: Boolean = true
    private var savedPresetKey: String = "CUSTOM"

    private var draftW: Int = nativeW
    private var draftH: Int = nativeH
    private var draftDpi: Int = nativeDpi
    private var useRecommendedDpi: Boolean = true
    private var activePresetKey: String = "CUSTOM"
    private var suppressWatchers: Boolean = false

    private data class PresetCardRefs(
        val container: LinearLayout,
        val icon: PresetDeviceGlyphView,
        val titleTv: TextView,
        val subTv: TextView
    )

    private val presetCards = mutableMapOf<String, PresetCardRefs>()
    private lateinit var widthEt: EditText
    private lateinit var heightEt: EditText
    private lateinit var dpiEt: EditText
    private lateinit var dpiMinusBtn: TextView
    private lateinit var dpiPlusBtn: TextView
    private lateinit var lockGlyph: LockGlyphView
    private lateinit var dpiSwitch: NexoraDpiSwitchView
    private lateinit var autoDpiHintTv: TextView
    private lateinit var dpiRangeTv: TextView
    private lateinit var phoneRatioGlyph: PhoneRatioGlyphView
    private lateinit var aspectRatioTv: TextView
    private lateinit var safetySealView: SafetySealView
    private lateinit var safetyTitleTv: TextView
    private lateinit var safetyDescTv: TextView

    val rootView: View = buildView()

    private fun buildPresetsList(): List<DevicePresetOption> = listOf(
        DevicePresetOption(
            key = "CUSTOM",
            title = "Custom",
            subtitle = "Defina você mesmo",
            widthPx = null,
            heightPx = null,
            dpi = null,
            isCustom = true
        ),
        DevicePresetOption(
            key = "NATIVA",
            title = "Nativa",
            subtitle = "${nativeW}×${nativeH} · ${nativeDpi}",
            widthPx = nativeW,
            heightPx = nativeH,
            dpi = nativeDpi
        ),
        DevicePresetOption(
            key = "IPHONE_17_PRO_MAX",
            title = "iPhone 17 Pro Max",
            subtitle = "1320×2868 · 460",
            widthPx = 1320,
            heightPx = 2868,
            dpi = 460
        ),
        DevicePresetOption(
            key = "IPHONE_18_PRO_MAX",
            title = "iPhone 18 Pro Max",
            subtitle = "1320×2868 · 460",
            widthPx = 1320,
            heightPx = 2868,
            dpi = 460
        ),
        DevicePresetOption(
            key = "GALAXY_S25_ULTRA",
            title = "Galaxy S25 Ultra",
            subtitle = "1440×3120 · 500",
            widthPx = 1440,
            heightPx = 3120,
            dpi = 500
        ),
        DevicePresetOption(
            key = "GALAXY_Z_FOLD",
            title = "Galaxy Z Fold",
            subtitle = "1968×2184 · 368",
            widthPx = 1968,
            heightPx = 2184,
            dpi = 368,
            isFoldable = true
        ),
        DevicePresetOption(
            key = "FHD_1080",
            title = "FHD 1080×2400",
            subtitle = "1080×2400 · 380",
            widthPx = 1080,
            heightPx = 2400,
            dpi = 380
        ),
        DevicePresetOption(
            key = "HD_720",
            title = "HD 720×1600",
            subtitle = "720×1600 · 280",
            widthPx = 720,
            heightPx = 1600,
            dpi = 280
        )
    )

    private fun buildView(): View {
        val outerFrame = NexoraResolutionPanelFrameLayout(context).apply {
            setPadding(dp(18), dp(14), dp(18), dp(14))
            onPanelDragDelta = onPanelDrag
        }

        val scroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
        }

        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }

        // 1. Header: Hex Screen Icon + Title & Warning + Coral Close Hex Button
        val headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(10))
        }
        val leftBadge = ResolutionHexBadgeView(context, isCloseIcon = false)
        headerRow.addView(leftBadge, LinearLayout.LayoutParams(dp(40), dp(36)).apply { marginEnd = dp(10) })

        val titleCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        val titleTv = TextView(context).apply {
            text = "Escala de resolução"
            setTextColor(RES_TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f)
            typeface = spaceFont ?: Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
        }
        val warnTv = TextView(context).apply {
            text = "⚠ Muda a largura e altura da tela. Use com cuidado; toque em Resetar se a tela der problema."
            setTextColor(RES_WARN_CORAL)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = bodyFont ?: Typeface.DEFAULT
            maxLines = 2
            setPadding(0, dp(1), 0, 0)
        }
        titleCol.addView(titleTv)
        titleCol.addView(warnTv)
        headerRow.addView(titleCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        val closeHexBtn = ResolutionHexBadgeView(context, isCloseIcon = true).apply {
            isClickable = true
            setOnClickListener {
                revertToSaved()
                onRequestFocusable(false)
                onCancelResolution()
            }
        }
        headerRow.addView(closeHexBtn, LinearLayout.LayoutParams(dp(36), dp(32)).apply { marginStart = dp(8) })
        col.addView(headerRow)

        // 2. PRESETS DE APARELHO + HorizontalScrollView
        val presetsHeader = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(6))
        }
        val presetsTitle = TextView(context).apply {
            text = "PRESETS DE APARELHO"
            setTextColor(RES_MUTED)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = spaceFont ?: Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
            letterSpacing = 0.14f
        }
        val swipeHint = TextView(context).apply {
            text = "deslize para ver mais"
            setTextColor(RES_DIM)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            typeface = bodyFont ?: Typeface.DEFAULT
        }
        presetsHeader.addView(presetsTitle, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        presetsHeader.addView(swipeHint)
        col.addView(presetsHeader)

        val hScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
        }
        val presetsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        presetCards.clear()
        val presets = buildPresetsList()
        presets.forEachIndexed { idx, preset ->
            val card = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(10), dp(8), dp(10), dp(8))
                isClickable = true
                setOnClickListener { applyPreset(preset) }
            }
            val glyph = PresetDeviceGlyphView(
                context = context,
                isCustom = preset.isCustom,
                isFoldable = preset.isFoldable
            )
            card.addView(glyph, LinearLayout.LayoutParams(dp(20), dp(22)).apply { marginEnd = dp(8) })

            val textStack = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
            }
            val pTitle = TextView(context).apply {
                text = preset.title
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                typeface = bodyFont ?: Typeface.DEFAULT_BOLD
                setTypeface(typeface, Typeface.BOLD)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            val pSub = TextView(context).apply {
                text = preset.subtitle
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
                typeface = monoFont ?: Typeface.MONOSPACE
                maxLines = 1
            }
            textStack.addView(pTitle)
            textStack.addView(pSub)
            card.addView(textStack, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))

            presetCards[preset.key] = PresetCardRefs(card, glyph, pTitle, pSub)
            presetsRow.addView(card, LinearLayout.LayoutParams(dp(134), dp(48)).apply {
                if (idx < presets.lastIndex) marginEnd = dp(8)
            })
        }
        hScroll.addView(presetsRow)
        col.addView(hScroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(10) })

        // 3. RESOLUÇÃO label + LARGURA / Swap / ALTURA + Aspect Ratio Preview
        val resLabel = TextView(context).apply {
            text = "RESOLUÇÃO"
            setTextColor(RES_MUTED)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = spaceFont ?: Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
            letterSpacing = 0.14f
            setPadding(0, 0, 0, dp(6))
        }
        col.addView(resLabel)

        val resRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(8))
        }

        widthEt = createLargeNumberField { newVal ->
            if (!suppressWatchers && newVal in 480..4096) {
                draftW = newVal
                activePresetKey = "CUSTOM"
                if (useRecommendedDpi) {
                    draftDpi = computeRecommendedDpi(draftW, draftH)
                }
                refreshUi(syncInputs = false)
            }
        }
        heightEt = createLargeNumberField { newVal ->
            if (!suppressWatchers && newVal in 480..4096) {
                draftH = newVal
                activePresetKey = "CUSTOM"
                if (useRecommendedDpi) {
                    draftDpi = computeRecommendedDpi(draftW, draftH)
                }
                refreshUi(syncInputs = false)
            }
        }

        val widthBox = buildDimensionBox("LARGURA", widthEt)
        val heightBox = buildDimensionBox("ALTURA", heightEt)

        val swapBtn = TextView(context).apply {
            text = "⇄"
            gravity = Gravity.CENTER
            setTextColor(RES_CYAN)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = spaceFont ?: Typeface.DEFAULT_BOLD
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(0xCC240D1B.toInt())
                setStroke(dp(1), 0xFF6D5CC4.toInt())
            }
            setOnClickListener {
                val oldW = draftW
                draftW = draftH
                draftH = oldW
                activePresetKey = "CUSTOM"
                if (useRecommendedDpi) {
                    draftDpi = computeRecommendedDpi(draftW, draftH)
                }
                refreshUi(syncInputs = true)
            }
        }

        val ratioContainer = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), 0, 0, 0)
        }
        phoneRatioGlyph = PhoneRatioGlyphView(context)
        aspectRatioTv = TextView(context).apply {
            text = "9:20"
            setTextColor(RES_TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = monoFont ?: Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(5), 0, 0, 0)
        }
        ratioContainer.addView(phoneRatioGlyph, LinearLayout.LayoutParams(dp(18), dp(26)))
        ratioContainer.addView(aspectRatioTv)

        resRow.addView(widthBox, LinearLayout.LayoutParams(0, dp(48), 1f))
        resRow.addView(swapBtn, LinearLayout.LayoutParams(dp(36), dp(36)).apply {
            marginStart = dp(8)
            marginEnd = dp(8)
        })
        resRow.addView(heightBox, LinearLayout.LayoutParams(0, dp(48), 1f))
        resRow.addView(ratioContainer)
        col.addView(resRow)

        // 4. Safety row: Green check seal + Seguro + Explanation
        val safetyRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(10))
        }
        safetySealView = SafetySealView(context)
        safetyTitleTv = TextView(context).apply {
            text = "Seguro"
            setTextColor(RES_GREEN)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = bodyFont ?: Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(5), 0, dp(8), 0)
        }
        safetyDescTv = TextView(context).apply {
            text = "Uma resolução razoável para este aparelho."
            setTextColor(RES_MUTED)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = bodyFont ?: Typeface.DEFAULT
            maxLines = 2
        }
        safetyRow.addView(safetySealView, LinearLayout.LayoutParams(dp(16), dp(16)))
        safetyRow.addView(safetyTitleTv)
        safetyRow.addView(safetyDescTv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        col.addView(safetyRow)

        // 5. PONTOS POR POLEGADA header + range
        val dpiHeaderRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(6))
        }
        val dpiSectionLabel = TextView(context).apply {
            text = "PONTOS POR POLEGADA"
            setTextColor(RES_MUTED)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = spaceFont ?: Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
            letterSpacing = 0.14f
        }
        dpiRangeTv = TextView(context).apply {
            text = "160 – 800"
            setTextColor(RES_TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = monoFont ?: Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
        }
        dpiHeaderRow.addView(dpiSectionLabel, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        dpiHeaderRow.addView(dpiRangeTv)
        col.addView(dpiHeaderRow)

        val isCompactWidth = (context.resources.displayMetrics.widthPixels / density) < 440f

        // Two-column DPI row in landscape; stacked cleanly in compact portrait
        val dpiRow = LinearLayout(context).apply {
            orientation = if (isCompactWidth) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(12))
        }

        val dpiInputBox = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(6), dp(12), dp(6))
            background = ChamferedRectDrawable(density, RES_BOX_BG, RES_BOX_BORDER, chamferDp = 8f, strokeDp = 1f, chamferAllCorners = false)
        }
        lockGlyph = LockGlyphView(context)
        dpiMinusBtn = TextView(context).apply {
            text = "−"
            gravity = Gravity.CENTER
            setTextColor(RES_CYAN)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = monoFont ?: Typeface.MONOSPACE
            setPadding(dp(6), dp(2), dp(6), dp(2))
            visibility = View.GONE
            setOnClickListener {
                draftDpi = (draftDpi - 10).coerceIn(160, 800)
                useRecommendedDpi = false
                refreshUi(syncInputs = true)
            }
        }
        dpiPlusBtn = TextView(context).apply {
            text = "+"
            gravity = Gravity.CENTER
            setTextColor(RES_CYAN)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = monoFont ?: Typeface.MONOSPACE
            setPadding(dp(6), dp(2), dp(6), dp(2))
            visibility = View.GONE
            setOnClickListener {
                draftDpi = (draftDpi + 10).coerceIn(160, 800)
                useRecommendedDpi = false
                refreshUi(syncInputs = true)
            }
        }
        dpiEt = createLargeNumberField { valInt ->
            if (!suppressWatchers && valInt in 160..800) {
                draftDpi = valInt
                useRecommendedDpi = false
                refreshUi(syncInputs = false)
            }
        }
        val dpiUnitTv = TextView(context).apply {
            text = "dpi"
            setTextColor(RES_DIM)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = monoFont ?: Typeface.MONOSPACE
            setPadding(dp(4), 0, 0, 0)
        }
        dpiInputBox.addView(lockGlyph, LinearLayout.LayoutParams(dp(18), dp(18)))
        dpiInputBox.addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
        dpiInputBox.addView(dpiMinusBtn)
        dpiInputBox.addView(dpiEt, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        dpiInputBox.addView(dpiUnitTv)
        dpiInputBox.addView(dpiPlusBtn)

        val dpiRecBox = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(6), dp(10), dp(6))
            background = ChamferedRectDrawable(density, RES_BOX_BG, RES_BOX_BORDER, chamferDp = 8f, strokeDp = 1f, chamferAllCorners = false)
            setOnClickListener {
                useRecommendedDpi = !useRecommendedDpi
                if (useRecommendedDpi) {
                    draftDpi = computeRecommendedDpi(draftW, draftH)
                }
                refreshUi(syncInputs = true)
            }
        }
        val recTextCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        val recTitleTv = TextView(context).apply {
            text = "Usar DPI recomendado"
            setTextColor(RES_TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = bodyFont ?: Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
            maxLines = 1
        }
        autoDpiHintTv = TextView(context).apply {
            text = "Auto pela resolução: 380 dpi"
            setTextColor(RES_MUTED)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            typeface = bodyFont ?: Typeface.DEFAULT
            maxLines = 1
        }
        recTextCol.addView(recTitleTv)
        recTextCol.addView(autoDpiHintTv)
        dpiSwitch = NexoraDpiSwitchView(context, useRecommendedDpi) { checked ->
            useRecommendedDpi = checked
            if (useRecommendedDpi) {
                draftDpi = computeRecommendedDpi(draftW, draftH)
            }
            refreshUi(syncInputs = true)
        }
        dpiRecBox.addView(recTextCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) })
        dpiRecBox.addView(dpiSwitch, LinearLayout.LayoutParams(dp(44), dp(24)))

        if (isCompactWidth) {
            dpiRow.addView(dpiInputBox, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(46)).apply { bottomMargin = dp(8) })
            dpiRow.addView(dpiRecBox, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(48)))
        } else {
            dpiRow.addView(dpiInputBox, LinearLayout.LayoutParams(0, dp(50), 1f).apply { marginEnd = dp(10) })
            dpiRow.addView(dpiRecBox, LinearLayout.LayoutParams(0, dp(50), 1.15f))
        }
        col.addView(dpiRow)

        // 6. Footer Row: "Manter resolução" / hint + [↻ Resetar] [Cancelar] [✓ Salvar]
        val footerRow = LinearLayout(context).apply {
            orientation = if (isCompactWidth) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
            gravity = if (isCompactWidth) Gravity.START else Gravity.CENTER_VERTICAL
        }
        val footerTextCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        val keepTitleTv = TextView(context).apply {
            text = "Manter resolução"
            setTextColor(RES_TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = bodyFont ?: Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
        }
        val keepSubTv = TextView(context).apply {
            text = "Vale até Resetar ou desinstalar o NEXORA"
            setTextColor(RES_MUTED)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            typeface = bodyFont ?: Typeface.DEFAULT
            maxLines = 2
        }
        footerTextCol.addView(keepTitleTv)
        footerTextCol.addView(keepSubTv)

        val resetBtn = TextView(context).apply {
            text = "↻  Resetar"
            gravity = Gravity.CENTER
            setTextColor(RES_TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = bodyFont ?: Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(12), dp(9), dp(12), dp(9))
            background = SlantedActionDrawable(density, 0xCC0B1522.toInt(), RES_BOX_BORDER, strokeDp = 1f)
            setOnClickListener {
                onRequestFocusable(false)
                draftW = nativeW
                draftH = nativeH
                draftDpi = nativeDpi
                useRecommendedDpi = true
                activePresetKey = "NATIVA"
                refreshUi(syncInputs = true)
                onResetResolution()
            }
        }
        val cancelBtn = TextView(context).apply {
            text = "Cancelar"
            gravity = Gravity.CENTER
            setTextColor(RES_TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = bodyFont ?: Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(12), dp(9), dp(12), dp(9))
            background = SlantedActionDrawable(density, 0xCC0B1522.toInt(), RES_BOX_BORDER, strokeDp = 1f)
            setOnClickListener {
                revertToSaved()
                onRequestFocusable(false)
                onCancelResolution()
            }
        }
        val saveBtn = TextView(context).apply {
            text = "✓  Salvar"
            gravity = Gravity.CENTER
            setTextColor(0xFFFFFFFF.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = spaceFont ?: Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(14), dp(9), dp(14), dp(9))
            background = SlantedActionDrawable(density, RES_CYAN_SOLID, RES_CYAN_SOLID, strokeDp = 0f)
            setOnClickListener {
                commitFieldValuesBeforeAction()
                onRequestFocusable(false)
                onSaveResolution(draftW, draftH, draftDpi, useRecommendedDpi, activePresetKey)
            }
        }

        if (isCompactWidth) {
            footerRow.addView(footerTextCol, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) })
            val btnBar = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            btnBar.addView(resetBtn, LinearLayout.LayoutParams(0, dp(38), 1f).apply { marginEnd = dp(6) })
            btnBar.addView(cancelBtn, LinearLayout.LayoutParams(0, dp(38), 1f).apply { marginEnd = dp(6) })
            btnBar.addView(saveBtn, LinearLayout.LayoutParams(0, dp(38), 1.05f))
            footerRow.addView(btnBar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        } else {
            footerRow.addView(footerTextCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) })
            footerRow.addView(resetBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(38)).apply { marginEnd = dp(8) })
            footerRow.addView(cancelBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(38)).apply { marginEnd = dp(8) })
            footerRow.addView(saveBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(38)))
        }
        col.addView(footerRow)

        scroll.addView(col)
        outerFrame.addView(scroll, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        ))

        refreshUi(syncInputs = true)
        return outerFrame
    }

    private fun buildDimensionBox(label: String, editText: EditText): LinearLayout {
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(6), dp(12), dp(6))
            background = ChamferedRectDrawable(density, RES_BOX_BG, RES_BOX_BORDER, chamferDp = 8f, strokeDp = 1f, chamferAllCorners = false)
        }
        val lbl = TextView(context).apply {
            text = label
            setTextColor(RES_MUTED)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = spaceFont ?: Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
            letterSpacing = 0.10f
        }
        val pxTv = TextView(context).apply {
            text = "px"
            setTextColor(RES_DIM)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = monoFont ?: Typeface.MONOSPACE
            setPadding(dp(3), 0, 0, 0)
        }
        box.addView(lbl, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        box.addView(editText)
        box.addView(pxTv)
        box.setOnClickListener {
            if (editText.isEnabled) {
                onRequestFocusable(true)
                editText.requestFocus()
                editText.setSelection(editText.text?.length ?: 0)
            }
        }
        return box
    }

    private fun createLargeNumberField(onNumberChanged: (Int) -> Unit): EditText {
        return EditText(context).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            inputType = InputType.TYPE_CLASS_NUMBER
            imeOptions = EditorInfo.IME_ACTION_DONE
            setTextColor(RES_TEXT)
            setHintTextColor(RES_DIM)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f)
            typeface = monoFont ?: Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
            background = null
            setPadding(dp(4), 0, dp(2), 0)
            minWidth = dp(52)
            isSingleLine = true
            setOnClickListener {
                if (isEnabled) {
                    onRequestFocusable(true)
                    requestFocus()
                }
            }
            setOnFocusChangeListener { _, hasFocus ->
                if (hasFocus && isEnabled) {
                    onRequestFocusable(true)
                }
            }
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_DONE) {
                    onRequestFocusable(false)
                    clearFocus()
                    true
                } else {
                    false
                }
            }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    val parsed = s?.toString()?.trim()?.toIntOrNull() ?: return
                    onNumberChanged(parsed)
                }
            })
        }
    }

    fun syncResolutionState(state: SavedResolutionState, currentMetricsW: Int, currentMetricsH: Int, currentMetricsDpi: Int) {
        val fallbackW = min(currentMetricsW, currentMetricsH).coerceIn(480, 4096)
        val fallbackH = max(currentMetricsW, currentMetricsH).coerceIn(480, 4096)
        val baseW = state.baselineWidthPx.takeIf { it >= 480 } ?: fallbackW
        val baseH = state.baselineHeightPx.takeIf { it >= 480 } ?: fallbackH
        val baseDpi = state.baselineDensityDpi.takeIf { it in 160..800 } ?: currentMetricsDpi.coerceIn(160, 800)
        nativeW = baseW
        nativeH = baseH
        nativeDpi = baseDpi

        savedW = state.currentWidthPx.takeIf { it in 480..4096 } ?: baseW
        savedH = state.currentHeightPx.takeIf { it in 480..4096 } ?: baseH
        savedDpi = state.currentDensityDpi.takeIf { it in 160..800 } ?: baseDpi
        savedRecommendedDpi = state.useRecommendedDpi
        savedPresetKey = state.presetKey.ifBlank { "CUSTOM" }

        draftW = savedW
        draftH = savedH
        draftDpi = savedDpi
        useRecommendedDpi = savedRecommendedDpi
        activePresetKey = savedPresetKey

        presetCards["NATIVA"]?.subTv?.text = "${nativeW}×${nativeH} · ${nativeDpi}"
        refreshUi(syncInputs = true)
    }

    fun revertToSaved() {
        draftW = savedW
        draftH = savedH
        draftDpi = savedDpi
        useRecommendedDpi = savedRecommendedDpi
        activePresetKey = savedPresetKey
        refreshUi(syncInputs = true)
    }

    private fun commitFieldValuesBeforeAction() {
        widthEt.text?.toString()?.trim()?.toIntOrNull()?.let { draftW = it.coerceIn(480, 4096) }
        heightEt.text?.toString()?.trim()?.toIntOrNull()?.let { draftH = it.coerceIn(480, 4096) }
        if (useRecommendedDpi) {
            draftDpi = computeRecommendedDpi(draftW, draftH)
        } else {
            dpiEt.text?.toString()?.trim()?.toIntOrNull()?.let { draftDpi = it.coerceIn(160, 800) }
        }
        refreshUi(syncInputs = true)
    }

    private fun applyPreset(preset: DevicePresetOption) {
        activePresetKey = preset.key
        if (preset.key == "NATIVA") {
            draftW = nativeW
            draftH = nativeH
            draftDpi = if (useRecommendedDpi) computeRecommendedDpi(draftW, draftH) else nativeDpi
        } else if (preset.widthPx != null && preset.heightPx != null) {
            draftW = preset.widthPx.coerceIn(480, 4096)
            draftH = preset.heightPx.coerceIn(480, 4096)
            draftDpi = if (useRecommendedDpi) {
                computeRecommendedDpi(draftW, draftH)
            } else {
                (preset.dpi ?: computeRecommendedDpi(draftW, draftH)).coerceIn(160, 800)
            }
        }
        refreshUi(syncInputs = true)
    }

    private fun computeRecommendedDpi(w: Int, h: Int): Int {
        val baseMin = min(nativeW, nativeH).coerceAtLeast(1)
        val curMin = min(w, h).coerceIn(480, 4096)
        return ((nativeDpi.toFloat() * curMin / baseMin)).roundToInt().coerceIn(160, 800)
    }

    private fun refreshUi(syncInputs: Boolean) {
        val autoDpi = computeRecommendedDpi(draftW, draftH)
        if (useRecommendedDpi) {
            draftDpi = autoDpi
        }

        if (syncInputs) {
            suppressWatchers = true
            widthEt.setText(draftW.toString())
            heightEt.setText(draftH.toString())
            dpiEt.setText(draftDpi.toString())
            suppressWatchers = false
        } else if (useRecommendedDpi) {
            suppressWatchers = true
            dpiEt.setText(draftDpi.toString())
            suppressWatchers = false
        }

        // Lock state on DPI field
        dpiEt.isEnabled = !useRecommendedDpi
        dpiEt.isFocusable = !useRecommendedDpi
        dpiEt.isFocusableInTouchMode = !useRecommendedDpi
        dpiEt.setTextColor(if (useRecommendedDpi) RES_MUTED else RES_TEXT)
        lockGlyph.locked = useRecommendedDpi
        dpiMinusBtn.visibility = if (useRecommendedDpi) View.GONE else View.VISIBLE
        dpiPlusBtn.visibility = if (useRecommendedDpi) View.GONE else View.VISIBLE
        dpiSwitch.isChecked = useRecommendedDpi
        autoDpiHintTv.text = "Auto pela resolução: $autoDpi dpi"

        presetCards.forEach { (key, refs) ->
            val selected = activePresetKey == key
            refs.container.background = ChamferedRectDrawable(
                density = density,
                fillColor = if (selected) RES_BOX_ACTIVE_BG else RES_BOX_BG,
                strokeColor = if (selected) RES_BOX_ACTIVE_BORDER else RES_BOX_BORDER,
                chamferDp = 8f,
                strokeDp = if (selected) 1.4f else 1f,
                chamferAllCorners = false
            )
            refs.icon.active = selected
            refs.titleTv.setTextColor(if (selected) RES_CYAN else RES_TEXT)
            refs.subTv.setTextColor(if (selected) 0xFFEDE7FF.toInt() else RES_MUTED)
        }

        val gcdVal = gcd(draftW.coerceAtLeast(1), draftH.coerceAtLeast(1))
        val simpW = draftW / gcdVal
        val simpH = draftH / gcdVal
        phoneRatioGlyph.ratioW = simpW
        phoneRatioGlyph.ratioH = simpH
        aspectRatioTv.text = if (simpW <= 45 && simpH <= 45) {
            "$simpW:$simpH"
        } else {
            String.format("%.2f:1", draftW.toFloat() / draftH.coerceAtLeast(1).toFloat())
        }

        val normDraftShort = min(draftW, draftH).toFloat()
        val normDraftLong = max(draftW, draftH).toFloat()
        val normNatShort = min(nativeW, nativeH).coerceAtLeast(1).toFloat()
        val normNatLong = max(nativeW, nativeH).coerceAtLeast(1).toFloat()
        val minScale = min(normDraftShort / normNatShort, normDraftLong / normNatLong)
        val maxScale = max(normDraftShort / normNatShort, normDraftLong / normNatLong)

        when {
            draftW < 540 || draftH < 540 || draftDpi < 180 || draftDpi > 660 || minScale < 0.45f || maxScale > 1.65f -> {
                safetySealView.badgeColor = 0xFFFF4D6D.toInt()
                safetyTitleTv.text = "Limite Extremo"
                safetyTitleTv.setTextColor(0xFFFF4D6D.toInt())
                safetyDescTv.text = "Resolução extrema; use Resetar se a tela ficar difícil de operar."
            }
            minScale < 0.68f || maxScale > 1.38f || abs(draftDpi - autoDpi) > 150 -> {
                safetySealView.badgeColor = RES_AMBER
                safetyTitleTv.text = "Moderado"
                safetyTitleTv.setTextColor(RES_AMBER)
                safetyDescTv.text = "Altera bastante a escala visual do jogo e do sistema."
            }
            else -> {
                safetySealView.badgeColor = RES_GREEN
                safetyTitleTv.text = "Seguro"
                safetyTitleTv.setTextColor(RES_GREEN)
                safetyDescTv.text = "Uma resolução razoável para este aparelho."
            }
        }
    }

    private fun gcd(a: Int, b: Int): Int {
        var x = a
        var y = b
        while (y != 0) {
            val t = x % y
            x = y
            y = t
        }
        return x.coerceAtLeast(1)
    }
}
