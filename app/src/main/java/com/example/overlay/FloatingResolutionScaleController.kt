package com.example.overlay

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import com.example.data.model.SavedResolutionState
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val RES_BG_CARD = 0xFF0E1621.toInt()
private const val RES_BG_ACTIVE = 0xFF102A40.toInt()
private const val RES_BORDER = 0xFF26476A.toInt()
private const val RES_CYAN = 0xFF7DD3FC.toInt()
private const val RES_MINT = 0xFF38BDF8.toInt()
private const val RES_GREEN = 0xFF00FF9D.toInt()
private const val RES_AMBER = 0xFFFBBF24.toInt()
private const val RES_CORAL = 0xFFFF4D6D.toInt()
private const val RES_TEXT = 0xFFF1F5F9.toInt()
private const val RES_DIM = 0xFF94A3B8.toInt()

class FloatingResolutionScaleController(
    private val context: Context,
    private val spaceFont: Typeface?,
    private val monoFont: Typeface?,
    private val bodyFont: Typeface?,
    private val onRequestFocusable: (Boolean) -> Unit,
    private val onSaveResolution: (widthPx: Int, heightPx: Int, dpi: Int, useRecommendedDpi: Boolean, presetKey: String) -> Unit,
    private val onCancelResolution: () -> Unit,
    private val onResetResolution: () -> Unit
) {
    private val density = context.resources.displayMetrics.density
    private fun dp(v: Int): Int = (v * density).roundToInt()

    private var nativeW: Int = context.resources.displayMetrics.widthPixels.coerceIn(480, 4096)
    private var nativeH: Int = context.resources.displayMetrics.heightPixels.coerceIn(480, 4096)
    private var nativeDpi: Int = context.resources.displayMetrics.densityDpi.coerceIn(160, 720)

    private var savedW: Int = nativeW
    private var savedH: Int = nativeH
    private var savedDpi: Int = nativeDpi
    private var savedRecommendedDpi: Boolean = true
    private var savedPresetKey: String = "NATIVA"

    private var draftW: Int = nativeW
    private var draftH: Int = nativeH
    private var draftDpi: Int = nativeDpi
    private var useRecommendedDpi: Boolean = true
    private var activePresetKey: String = "NATIVA"
    private var suppressWatchers: Boolean = false

    private val presetButtons = mutableMapOf<String, TextView>()
    private lateinit var widthEt: EditText
    private lateinit var heightEt: EditText
    private lateinit var dpiEt: EditText
    private lateinit var dpiSeekBar: SeekBar
    private lateinit var aspectRatioTv: TextView
    private lateinit var safetyBadgeTv: TextView
    private lateinit var recommendedDpiPill: TextView
    private lateinit var nativeHintTv: TextView

    val rootView: LinearLayout = buildView()

    private fun buildView(): LinearLayout {
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }

        nativeHintTv = TextView(context).apply {
            text = "Nativa: ${nativeW}×${nativeH} • ${nativeDpi} DPI"
            setTextColor(RES_DIM)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = monoFont ?: Typeface.MONOSPACE
            setPadding(0, 0, 0, dp(4))
        }
        col.addView(nativeHintTv)

        // Presets row
        val presetRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(6))
        }
        val presets = listOf(
            "NATIVA" to "Nativa",
            "HD_720" to "720p",
            "FHD_1080" to "1080p",
            "RATIO_4_3" to "4:3",
            "CUSTOM" to "Custom"
        )
        presetButtons.clear()
        presets.forEachIndexed { idx, (key, label) ->
            val btn = TextView(context).apply {
                text = label
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                typeface = monoFont ?: Typeface.MONOSPACE
                setTypeface(typeface, Typeface.BOLD)
                setPadding(dp(3), dp(6), dp(3), dp(6))
                setOnClickListener { applyPreset(key) }
            }
            presetButtons[key] = btn
            presetRow.addView(btn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (idx < presets.lastIndex) marginEnd = dp(4)
            })
        }
        col.addView(presetRow)

        // Width & Height Pixel Inputs + Steppers + Swap W/H
        val dimRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(6))
        }

        widthEt = createNumberField("L (px)") { newVal ->
            if (!suppressWatchers && newVal in 480..4096) {
                draftW = newVal
                activePresetKey = "CUSTOM"
                if (useRecommendedDpi) {
                    draftDpi = computeRecommendedDpi(draftW, draftH)
                }
                refreshUi(syncInputs = false)
            }
        }
        heightEt = createNumberField("A (px)") { newVal ->
            if (!suppressWatchers && newVal in 480..4096) {
                draftH = newVal
                activePresetKey = "CUSTOM"
                if (useRecommendedDpi) {
                    draftDpi = computeRecommendedDpi(draftW, draftH)
                }
                refreshUi(syncInputs = false)
            }
        }

        val widthCol = buildStepperFieldColumn("Largura (px)", widthEt, onMinus = {
            adjustDimensions(-40, 0)
        }, onPlus = {
            adjustDimensions(40, 0)
        })
        val heightCol = buildStepperFieldColumn("Altura (px)", heightEt, onMinus = {
            adjustDimensions(0, -40)
        }, onPlus = {
            adjustDimensions(0, 40)
        })

        val swapBtn = TextView(context).apply {
            text = "⇄"
            gravity = Gravity.CENTER
            setTextColor(RES_CYAN)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = spaceFont ?: Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(8), dp(8), dp(8), dp(8))
            background = roundedRect(RES_BG_CARD, RES_BORDER, radiusDp = 9, strokeDp = 1f)
            setOnClickListener {
                val oldW = draftW
                draftW = draftH
                draftH = oldW
                activePresetKey = "CUSTOM"
                refreshUi(syncInputs = true)
            }
        }

        dimRow.addView(widthCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        dimRow.addView(swapBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            marginStart = dp(6)
            marginEnd = dp(6)
            topMargin = dp(10)
        })
        dimRow.addView(heightCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        col.addView(dimRow)

        // Aspect Ratio & Safety Indicator Row
        val infoRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(6))
        }
        aspectRatioTv = TextView(context).apply {
            text = "Proporção: 16:9"
            setTextColor(RES_CYAN)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = monoFont ?: Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(8), dp(5), dp(8), dp(5))
            background = roundedRect(RES_BG_CARD, RES_BORDER, radiusDp = 8, strokeDp = 1f)
        }
        safetyBadgeTv = TextView(context).apply {
            text = "✓ Seguro"
            gravity = Gravity.END
            setTextColor(RES_GREEN)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = monoFont ?: Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(8), dp(5), dp(8), dp(5))
            background = roundedRect(0x2200FF9D, RES_GREEN, radiusDp = 8, strokeDp = 1f)
        }
        infoRow.addView(aspectRatioTv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.1f).apply {
            marginEnd = dp(6)
        })
        infoRow.addView(safetyBadgeTv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.9f))
        col.addView(infoRow)

        // Recommended DPI Toggle
        val recRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(2), 0, dp(4))
            setOnClickListener {
                useRecommendedDpi = !useRecommendedDpi
                if (useRecommendedDpi) {
                    draftDpi = computeRecommendedDpi(draftW, draftH)
                }
                refreshUi(syncInputs = true)
            }
        }
        val recLabel = TextView(context).apply {
            text = "Usar DPI recomendado"
            setTextColor(RES_TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = bodyFont ?: Typeface.DEFAULT
        }
        recommendedDpiPill = TextView(context).apply {
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = monoFont ?: Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(10), dp(4), dp(10), dp(4))
        }
        recRow.addView(recLabel, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        recRow.addView(recommendedDpiPill)
        col.addView(recRow)

        // DPI Control Row (EditText + -/+ + SeekBar)
        val dpiHeader = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(2))
        }
        val dpiLabel = TextView(context).apply {
            text = "Controle de DPI (160–720)"
            setTextColor(RES_TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = bodyFont ?: Typeface.DEFAULT
        }
        dpiEt = createNumberField("DPI") { valInt ->
            if (!suppressWatchers && valInt in 160..720) {
                draftDpi = valInt
                useRecommendedDpi = false
                refreshUi(syncInputs = false)
            }
        }
        val dpiMinus = miniStepperButton("-") {
            draftDpi = (draftDpi - 10).coerceIn(160, 720)
            useRecommendedDpi = false
            refreshUi(syncInputs = true)
        }
        val dpiPlus = miniStepperButton("+") {
            draftDpi = (draftDpi + 10).coerceIn(160, 720)
            useRecommendedDpi = false
            refreshUi(syncInputs = true)
        }
        dpiHeader.addView(dpiLabel, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        dpiHeader.addView(dpiMinus)
        dpiHeader.addView(dpiEt, LinearLayout.LayoutParams(dp(58), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            marginStart = dp(4)
            marginEnd = dp(4)
        })
        dpiHeader.addView(dpiPlus)
        col.addView(dpiHeader)

        dpiSeekBar = SeekBar(context).apply {
            max = 560 // 160..720
            progress = (draftDpi - 160).coerceIn(0, 560)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (fromUser) {
                        draftDpi = (160 + progress).coerceIn(160, 720)
                        useRecommendedDpi = false
                        refreshUi(syncInputs = true)
                    }
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        col.addView(dpiSeekBar, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(6) })

        // Action Buttons Row: Salvar | Cancelar | Resetar
        val actionsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(2), 0, 0)
        }
        val saveBtn = TextView(context).apply {
            text = "Salvar"
            gravity = Gravity.CENTER
            setTextColor(0xFF001E24.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = spaceFont ?: Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(6), dp(8), dp(6), dp(8))
            background = roundedRect(RES_MINT, RES_MINT, radiusDp = 9, strokeDp = 0f)
            setOnClickListener {
                commitFieldValuesBeforeAction()
                onRequestFocusable(false)
                onSaveResolution(draftW, draftH, draftDpi, useRecommendedDpi, activePresetKey)
            }
        }
        val cancelBtn = TextView(context).apply {
            text = "Cancelar"
            gravity = Gravity.CENTER
            setTextColor(RES_TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = bodyFont ?: Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(6), dp(8), dp(6), dp(8))
            background = roundedRect(RES_BG_CARD, RES_BORDER, radiusDp = 9, strokeDp = 1f)
            setOnClickListener {
                revertToSaved()
                onRequestFocusable(false)
                onCancelResolution()
            }
        }
        val resetBtn = TextView(context).apply {
            text = "Resetar"
            gravity = Gravity.CENTER
            setTextColor(RES_AMBER)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = bodyFont ?: Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(6), dp(8), dp(6), dp(8))
            background = roundedRect(0x22FBBF24, RES_AMBER, radiusDp = 9, strokeDp = 1f)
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
        actionsRow.addView(saveBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.15f).apply { marginEnd = dp(5) })
        actionsRow.addView(cancelBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(5) })
        actionsRow.addView(resetBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        col.addView(actionsRow)

        refreshUi(syncInputs = true)
        return col
    }

    private fun buildStepperFieldColumn(
        title: String,
        editText: EditText,
        onMinus: () -> Unit,
        onPlus: () -> Unit
    ): LinearLayout {
        val box = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val lbl = TextView(context).apply {
            text = title
            setTextColor(RES_DIM)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            typeface = bodyFont ?: Typeface.DEFAULT
            setPadding(0, 0, 0, dp(2))
        }
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row.addView(miniStepperButton("-", onMinus))
        row.addView(editText, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = dp(4)
            marginEnd = dp(4)
        })
        row.addView(miniStepperButton("+", onPlus))
        box.addView(lbl)
        box.addView(row)
        return box
    }

    private fun miniStepperButton(symbol: String, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            text = symbol
            gravity = Gravity.CENTER
            setTextColor(RES_CYAN)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = monoFont ?: Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(8), dp(5), dp(8), dp(5))
            background = roundedRect(RES_BG_CARD, RES_BORDER, radiusDp = 8, strokeDp = 1f)
            setOnClickListener { onClick() }
        }
    }

    private fun createNumberField(hintText: String, onNumberChanged: (Int) -> Unit): EditText {
        return EditText(context).apply {
            hint = hintText
            gravity = Gravity.CENTER
            inputType = InputType.TYPE_CLASS_NUMBER
            setTextColor(RES_TEXT)
            setHintTextColor(RES_DIM)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = monoFont ?: Typeface.MONOSPACE
            setPadding(dp(4), dp(5), dp(4), dp(5))
            background = roundedRect(0xFF070B12.toInt(), RES_BORDER, radiusDp = 8, strokeDp = 1f)
            isSingleLine = true
            setOnClickListener {
                onRequestFocusable(true)
                requestFocus()
            }
            setOnFocusChangeListener { _, hasFocus ->
                if (hasFocus) {
                    onRequestFocusable(true)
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
        val baseW = state.baselineWidthPx.takeIf { it >= 480 } ?: currentMetricsW.coerceIn(480, 4096)
        val baseH = state.baselineHeightPx.takeIf { it >= 480 } ?: currentMetricsH.coerceIn(480, 4096)
        val baseDpi = state.baselineDensityDpi.takeIf { it in 160..720 } ?: currentMetricsDpi.coerceIn(160, 720)
        nativeW = baseW
        nativeH = baseH
        nativeDpi = baseDpi

        savedW = state.currentWidthPx.takeIf { it in 480..4096 } ?: baseW
        savedH = state.currentHeightPx.takeIf { it in 480..4096 } ?: baseH
        savedDpi = state.currentDensityDpi.takeIf { it in 160..720 } ?: baseDpi
        savedRecommendedDpi = state.useRecommendedDpi
        savedPresetKey = state.presetKey.ifBlank { "NATIVA" }

        draftW = savedW
        draftH = savedH
        draftDpi = savedDpi
        useRecommendedDpi = savedRecommendedDpi
        activePresetKey = savedPresetKey

        nativeHintTv.text = "Nativa: ${nativeW}×${nativeH} • ${nativeDpi} DPI"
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
            dpiEt.text?.toString()?.trim()?.toIntOrNull()?.let { draftDpi = it.coerceIn(160, 720) }
        }
        refreshUi(syncInputs = true)
    }

    private fun adjustDimensions(dw: Int, dh: Int) {
        draftW = (draftW + dw).coerceIn(480, 4096)
        draftH = (draftH + dh).coerceIn(480, 4096)
        activePresetKey = "CUSTOM"
        if (useRecommendedDpi) {
            draftDpi = computeRecommendedDpi(draftW, draftH)
        }
        refreshUi(syncInputs = true)
    }

    private fun applyPreset(key: String) {
        activePresetKey = key
        val isLand = draftW > draftH || nativeW > nativeH
        when (key) {
            "NATIVA" -> {
                draftW = nativeW
                draftH = nativeH
            }
            "HD_720" -> {
                val ratio = max(nativeW, nativeH).toFloat() / min(nativeW, nativeH).coerceAtLeast(1).toFloat()
                val shortSide = 720
                val longSide = ((shortSide * ratio) / 2f).roundToInt() * 2
                draftW = if (isLand) longSide.coerceIn(480, 4096) else shortSide
                draftH = if (isLand) shortSide else longSide.coerceIn(480, 4096)
            }
            "FHD_1080" -> {
                val ratio = max(nativeW, nativeH).toFloat() / min(nativeW, nativeH).coerceAtLeast(1).toFloat()
                val shortSide = 1080
                val longSide = ((shortSide * ratio) / 2f).roundToInt() * 2
                draftW = if (isLand) longSide.coerceIn(480, 4096) else shortSide
                draftH = if (isLand) shortSide else longSide.coerceIn(480, 4096)
            }
            "RATIO_4_3" -> {
                val longSide = max(nativeW, nativeH).coerceIn(640, 4096)
                val shortSide = ((longSide * 3f / 4f) / 2f).roundToInt() * 2
                draftW = if (isLand) longSide else shortSide.coerceIn(480, 4096)
                draftH = if (isLand) shortSide.coerceIn(480, 4096) else longSide
            }
            "CUSTOM" -> Unit
        }
        if (useRecommendedDpi) {
            draftDpi = if (key == "NATIVA") nativeDpi else computeRecommendedDpi(draftW, draftH)
        }
        refreshUi(syncInputs = true)
    }

    private fun computeRecommendedDpi(w: Int, h: Int): Int {
        val baseMin = min(nativeW, nativeH).coerceAtLeast(1)
        val curMin = min(w, h).coerceAtLeast(480)
        return ((nativeDpi.toFloat() * curMin / baseMin)).roundToInt().coerceIn(160, 720)
    }

    private fun refreshUi(syncInputs: Boolean) {
        if (syncInputs) {
            suppressWatchers = true
            widthEt.setText(draftW.toString())
            heightEt.setText(draftH.toString())
            dpiEt.setText(draftDpi.toString())
            dpiSeekBar.progress = (draftDpi - 160).coerceIn(0, 560)
            suppressWatchers = false
        } else {
            suppressWatchers = true
            val dpiProg = (draftDpi - 160).coerceIn(0, 560)
            if (dpiSeekBar.progress != dpiProg) dpiSeekBar.progress = dpiProg
            if (useRecommendedDpi) dpiEt.setText(draftDpi.toString())
            suppressWatchers = false
        }

        presetButtons.forEach { (key, tv) ->
            val selected = activePresetKey == key
            tv.background = roundedRect(
                if (selected) RES_BG_ACTIVE else RES_BG_CARD,
                if (selected) RES_CYAN else RES_BORDER,
                radiusDp = 8,
                strokeDp = 1f
            )
            tv.setTextColor(if (selected) RES_CYAN else RES_DIM)
        }

        recommendedDpiPill.text = if (useRecommendedDpi) "ATIVO" else "MANUAL"
        recommendedDpiPill.setTextColor(if (useRecommendedDpi) RES_GREEN else RES_DIM)
        recommendedDpiPill.background = roundedRect(
            if (useRecommendedDpi) 0xFF003B26.toInt() else RES_BG_CARD,
            if (useRecommendedDpi) RES_GREEN else RES_BORDER,
            radiusDp = 10,
            strokeDp = 1f
        )

        val gcdVal = gcd(draftW.coerceAtLeast(1), draftH.coerceAtLeast(1))
        val simpW = draftW / gcdVal
        val simpH = draftH / gcdVal
        val ratioDecimal = draftW.toFloat() / draftH.coerceAtLeast(1).toFloat()
        aspectRatioTv.text = if (simpW <= 40 && simpH <= 40) {
            String.format("Prop.: %d:%d (%.2f)", simpW, simpH, ratioDecimal)
        } else {
            String.format("Proporção: %.2f:1", ratioDecimal)
        }

        // Safety indicator within device limits
        val wRatio = draftW.toFloat() / nativeW.coerceAtLeast(1).toFloat()
        val hRatio = draftH.toFloat() / nativeH.coerceAtLeast(1).toFloat()
        val minScale = min(wRatio, hRatio)
        val maxScale = max(wRatio, hRatio)
        when {
            draftW < 540 || draftH < 540 || draftDpi < 180 || draftDpi > 640 || minScale < 0.45f || maxScale > 1.35f -> {
                safetyBadgeTv.text = "⛔ Limite Extremo"
                safetyBadgeTv.setTextColor(RES_CORAL)
                safetyBadgeTv.background = roundedRect(0x22FF4D6D, RES_CORAL, radiusDp = 8, strokeDp = 1f)
            }
            minScale < 0.65f || maxScale > 1.15f || abs(draftDpi - nativeDpi) > 160 -> {
                safetyBadgeTv.text = "⚠ Moderado"
                safetyBadgeTv.setTextColor(RES_AMBER)
                safetyBadgeTv.background = roundedRect(0x22FBBF24, RES_AMBER, radiusDp = 8, strokeDp = 1f)
            }
            else -> {
                safetyBadgeTv.text = "✓ Seguro"
                safetyBadgeTv.setTextColor(RES_GREEN)
                safetyBadgeTv.background = roundedRect(0x2200FF9D, RES_GREEN, radiusDp = 8, strokeDp = 1f)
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

    private fun roundedRect(
        fillColor: Int,
        strokeColor: Int,
        radiusDp: Int,
        strokeDp: Float
    ): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = radiusDp * density
        setColor(fillColor)
        if (strokeDp > 0f) {
            setStroke((strokeDp * density).roundToInt().coerceAtLeast(1), strokeColor)
        }
    }
}
