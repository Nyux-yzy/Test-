package com.example.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.model.AudioPresetType
import com.example.data.model.DeviceTelemetry
import kotlin.math.abs
import kotlin.math.roundToInt

private const val COL_BG = 0xF20B101C.toInt()
private const val COL_CARD = 0xFF141D30.toInt()
private const val COL_CARD_ACTIVE = 0xFF004552.toInt()
private const val COL_CYAN = 0xFF00E5FF.toInt()
private const val COL_MINT = 0xFF00FF9D.toInt()
private const val COL_AMBER = 0xFFFFB020.toInt()
private const val COL_CORAL = 0xFFFF476F.toInt()
private const val COL_TEXT = 0xFFF0F5FF.toInt()
private const val COL_TEXT_DIM = 0xFF94A3B8.toInt()
private const val COL_BORDER = 0xFF283754.toInt()

class FloatingModMenuViewBuilder(
    private val context: Context,
    private val onDragBubble: (dx: Int, dy: Int) -> Unit,
    private val onTapBubble: () -> Unit,
    private val onDragMenu: (dx: Int, dy: Int) -> Unit,
    private val onMinimize: () -> Unit,
    private val onCloseService: () -> Unit,
    private val onBoostRequested: () -> Unit,
    private val onOpenAppRequested: () -> Unit,
    private val onSetPerformanceMode: (String) -> Unit,
    private val onToggleTouchBoost: (Boolean) -> Unit,
    private val onToggleFocusMode: (Boolean) -> Unit,
    private val onToggleCrosshair: (Boolean) -> Unit,
    private val onSelectCrosshairStyle: (CrosshairStyle) -> Unit,
    private val onSelectCrosshairColor: (CrosshairColorOption) -> Unit,
    private val onChangeCrosshairSize: (Float) -> Unit,
    private val onChangeSensiXY: (Float, Float) -> Unit,
    private val onToggleHighDpiBoost: (Boolean) -> Unit,
    private val onApplyShizukuSensi: () -> Unit,
    private val onResetShizukuSensi: () -> Unit,
    private val onSelectReducedGraphics: (Float) -> Unit,
    private val onRequestShizukuPermission: () -> Unit,
    private val onChangeMediaVolume: (Float) -> Unit,
    private val onSelectAudioPreset: (AudioPresetType) -> Unit,
    private val onPlayTestAudio: () -> Unit
) {
    private val density = context.resources.displayMetrics.density
    private val spaceFont: Typeface? = runCatching {
        ResourcesCompat.getFont(context, R.font.space_grotesk)
    }.getOrNull()
    private val monoFont: Typeface? = runCatching {
        ResourcesCompat.getFont(context, R.font.jetbrains_mono)
    }.getOrNull()
    private val bodyFont: Typeface? = runCatching {
        ResourcesCompat.getFont(context, R.font.plus_jakarta_sans)
    }.getOrNull()

    private var activeTabIndex = 0

    private lateinit var fpsValueTv: TextView
    private lateinit var tempValueTv: TextView
    private lateinit var pingValueTv: TextView
    private lateinit var ramValueTv: TextView
    private lateinit var statusBannerTv: TextView
    private lateinit var bubbleFpsTv: TextView

    private val tabButtons = mutableListOf<TextView>()
    private val tabContainers = mutableListOf<LinearLayout>()
    private val modeButtons = mutableMapOf<String, TextView>()
    private val styleButtons = mutableMapOf<CrosshairStyle, TextView>()
    private val colorButtons = mutableMapOf<CrosshairColorOption, TextView>()
    private val presetButtons = mutableMapOf<AudioPresetType, TextView>()
    private val graphicsScaleButtons = mutableMapOf<Int, TextView>()

    private lateinit var touchBoostPill: TextView
    private lateinit var focusModePill: TextView
    private lateinit var highDpiPill: TextView
    private lateinit var shizukuAuthBtn: TextView
    private lateinit var crosshairPill: TextView
    private lateinit var volumeSeekBar: SeekBar
    private lateinit var sensiXValueTv: TextView
    private lateinit var sensiYValueTv: TextView
    private lateinit var sensiXSeekBar: SeekBar
    private lateinit var sensiYSeekBar: SeekBar
    private lateinit var sensiLimitHintTv: TextView

    private fun dp(value: Int): Int = (value * density).roundToInt()

    @SuppressLint("ClickableViewAccessibility")
    fun createBubbleView(): View {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(6), dp(10), dp(6))
            background = roundedRect(COL_BG, COL_CYAN, radiusDp = 28, strokeDp = 1.5f)
            elevation = dp(8).toFloat()
        }

        val iconView = ImageView(context).apply {
            setImageResource(R.drawable.ic_zayon_fg_1796507991511)
            scaleType = ImageView.ScaleType.CENTER_CROP
            clipToOutline = true
            background = roundedRect(0xFF080B12.toInt(), COL_CYAN, radiusDp = 18, strokeDp = 1f)
        }
        root.addView(iconView, LinearLayout.LayoutParams(dp(34), dp(34)))

        val textCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), 0, dp(2), 0)
        }
        val titleTv = TextView(context).apply {
            text = "ZAYON"
            setTextColor(COL_CYAN)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = spaceFont ?: Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
        }
        bubbleFpsTv = TextView(context).apply {
            text = "60 FPS"
            setTextColor(COL_MINT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = monoFont ?: Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
        }
        textCol.addView(titleTv)
        textCol.addView(bubbleFpsTv)
        root.addView(textCol)

        val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
        var downRawX = 0f
        var downRawY = 0f
        var lastRawX = 0f
        var lastRawY = 0f
        var moved = false

        root.setOnTouchListener { _, event ->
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
                    val totalDx = event.rawX - downRawX
                    val totalDy = event.rawY - downRawY
                    if (abs(totalDx) > touchSlop || abs(totalDy) > touchSlop) {
                        moved = true
                    }
                    val stepDx = (event.rawX - lastRawX).roundToInt()
                    val stepDy = (event.rawY - lastRawY).roundToInt()
                    lastRawX = event.rawX
                    lastRawY = event.rawY
                    if (moved) {
                        onDragBubble(stepDx, stepDy)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        onTapBubble()
                    }
                    true
                }
                else -> false
            }
        }

        return root
    }

    @SuppressLint("ClickableViewAccessibility")
    fun createMenuView(initialVolumeRatio: Float): View {
        val wrapper = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedRect(COL_BG, COL_CYAN, radiusDp = 22, strokeDp = 1.5f)
            elevation = dp(14).toFloat()
            setPadding(dp(14), dp(12), dp(14), dp(14))
        }

        // Draggable Header Bar
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(10))
        }

        val badgeIcon = ImageView(context).apply {
            setImageResource(R.drawable.ic_zayon_fg_1796507991511)
            scaleType = ImageView.ScaleType.CENTER_CROP
        }
        header.addView(badgeIcon, LinearLayout.LayoutParams(dp(28), dp(28)))

        val titleCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), 0, dp(6), 0)
        }
        titleCol.addView(TextView(context).apply {
            text = "ZAYON MOD MENU"
            setTextColor(COL_TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = spaceFont ?: Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
        })
        titleCol.addView(TextView(context).apply {
            text = "Arraste aqui • Toque tático"
            setTextColor(COL_MINT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = bodyFont ?: Typeface.DEFAULT
        })
        header.addView(titleCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        val minimizeBtn = createIconPill("—", COL_CARD, COL_TEXT) { onMinimize() }
        val closeBtn = createIconPill("✕", 0xFF3D1322.toInt(), COL_CORAL) { onCloseService() }
        header.addView(minimizeBtn, LinearLayout.LayoutParams(dp(34), dp(34)).apply { marginEnd = dp(6) })
        header.addView(closeBtn, LinearLayout.LayoutParams(dp(34), dp(34)))

        var lastRawX = 0f
        var lastRawY = 0f
        header.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    lastRawX = event.rawX
                    lastRawY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - lastRawX).roundToInt()
                    val dy = (event.rawY - lastRawY).roundToInt()
                    lastRawX = event.rawX
                    lastRawY = event.rawY
                    onDragMenu(dx, dy)
                    true
                }
                else -> false
            }
        }
        wrapper.addView(header)

        // Live Telemetry Strip
        val telemetryRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            background = roundedRect(COL_CARD, COL_BORDER, radiusDp = 12, strokeDp = 1f)
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        fpsValueTv = addTelemetryCell(telemetryRow, "FPS", "60", COL_MINT)
        tempValueTv = addTelemetryCell(telemetryRow, "TEMP", "30°C", COL_AMBER)
        pingValueTv = addTelemetryCell(telemetryRow, "PING", "--", COL_CYAN)
        ramValueTv = addTelemetryCell(telemetryRow, "RAM", "--%", COL_TEXT)
        wrapper.addView(telemetryRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(10) })

        // Tabs Row
        val tabRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        tabButtons.clear()
        listOf("Painel", "Sensi & Mira", "Áudio").forEachIndexed { idx, label ->
            val tabBtn = TextView(context).apply {
                text = label
                gravity = Gravity.CENTER
                setPadding(dp(8), dp(8), dp(8), dp(8))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = spaceFont ?: Typeface.DEFAULT_BOLD
                setTypeface(typeface, Typeface.BOLD)
                setOnClickListener { selectTab(idx) }
            }
            tabButtons.add(tabBtn)
            tabRow.addView(tabBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (idx < 2) marginEnd = dp(6)
            })
        }
        wrapper.addView(tabRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(10) })

        // Scrollable Content Body
        val scroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
        }
        val bodyHolder = FrameLayout(context)
        tabContainers.clear()

        val painelTab = buildPainelTab()
        val miraTab = buildMiraTab()
        val audioTab = buildAudioTab(initialVolumeRatio)

        tabContainers.add(painelTab)
        tabContainers.add(miraTab)
        tabContainers.add(audioTab)

        bodyHolder.addView(painelTab)
        bodyHolder.addView(miraTab)
        bodyHolder.addView(audioTab)
        scroll.addView(bodyHolder)

        wrapper.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(250)
        ))

        selectTab(0)
        return wrapper
    }

    private fun buildPainelTab(): LinearLayout {
        val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

        col.addView(sectionLabel("Modo de Desempenho"))
        val modeRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(4), 0, dp(10))
        }
        modeButtons.clear()
        listOf("Economia", "Equilibrado", "Turbo Pro").forEachIndexed { idx, mode ->
            val btn = TextView(context).apply {
                text = if (mode == "Equilibrado") "Equil." else mode
                gravity = Gravity.CENTER
                setPadding(dp(6), dp(8), dp(6), dp(8))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                typeface = bodyFont ?: Typeface.DEFAULT_BOLD
                setTypeface(typeface, Typeface.BOLD)
                setOnClickListener { onSetPerformanceMode(mode) }
            }
            modeButtons[mode] = btn
            modeRow.addView(btn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (idx < 2) marginEnd = dp(6)
            })
        }
        col.addView(modeRow)

        touchBoostPill = addToggleRow(col, "Resposta Tátil Pro", true) {
            onToggleTouchBoost(!FloatingOverlayBus.state.value.touchBoostEnabled)
        }
        focusModePill = addToggleRow(col, "Modo Foco (Anti-Distração)", true) {
            onToggleFocusMode(!FloatingOverlayBus.state.value.focusModeEnabled)
        }

        col.addView(sectionLabel("Gráficos Reduzidos (Shizuku)"))
        val graphicsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(4), 0, dp(10))
        }
        graphicsScaleButtons.clear()
        listOf(50, 65, 75, 100).forEachIndexed { idx, pct ->
            val btn = TextView(context).apply {
                text = if (pct == 100) "100%" else "${pct}%"
                gravity = Gravity.CENTER
                setPadding(dp(4), dp(7), dp(4), dp(7))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                typeface = monoFont ?: Typeface.MONOSPACE
                setTypeface(typeface, Typeface.BOLD)
                setOnClickListener { onSelectReducedGraphics(pct / 100f) }
            }
            graphicsScaleButtons[pct] = btn
            graphicsRow.addView(btn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (idx < 3) marginEnd = dp(5)
            })
        }
        col.addView(graphicsRow)

        shizukuAuthBtn = TextView(context).apply {
            text = "🔓 AUTORIZAR SHIZUKU"
            gravity = Gravity.CENTER
            setTextColor(COL_AMBER)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = spaceFont ?: Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(10), dp(9), dp(10), dp(9))
            background = roundedRect(0x22FFB020, COL_AMBER, radiusDp = 10, strokeDp = 1f)
            setOnClickListener { onRequestShizukuPermission() }
        }
        col.addView(shizukuAuthBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(8) })

        statusBannerTv = TextView(context).apply {
            text = "Sistema pronto para partida."
            setTextColor(COL_MINT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = monoFont ?: Typeface.MONOSPACE
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = roundedRect(0x2200FF9D, COL_MINT, radiusDp = 10, strokeDp = 1f)
        }
        col.addView(statusBannerTv, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(2); bottomMargin = dp(10) })

        val boostBtn = TextView(context).apply {
            text = "⚡ OTIMIZAR RAM & PING"
            gravity = Gravity.CENTER
            setTextColor(0xFF001E24.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = spaceFont ?: Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = roundedRect(COL_CYAN, COL_CYAN, radiusDp = 12, strokeDp = 0f)
            setOnClickListener { onBoostRequested() }
        }
        col.addView(boostBtn)
        return col
    }

    private fun buildMiraTab(): LinearLayout {
        val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

        // Sensi X & Y Header + Presets
        col.addView(sectionLabel("Sensibilidade (Sensi X / Y)"))
        sensiLimitHintTv = TextView(context).apply {
            text = "Máx 3.00x (autorize Shizuku para 5.00x)"
            setTextColor(COL_AMBER)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = monoFont ?: Typeface.MONOSPACE
            setPadding(0, dp(2), 0, dp(4))
        }
        col.addView(sensiLimitHintTv)

        val sensiPresetsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(2), 0, dp(8))
        }
        val sensiPresets = listOf(
            Triple("1.0 / 1.0", 1.0f, 1.0f),
            Triple("Capa 1.8/2.6", 1.8f, 2.6f),
            Triple("Ultra 3.5/4.5", 3.5f, 4.5f)
        )
        sensiPresets.forEachIndexed { idx, (label, px, py) ->
            val btn = TextView(context).apply {
                text = label
                gravity = Gravity.CENTER
                setTextColor(COL_CYAN)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                typeface = monoFont ?: Typeface.MONOSPACE
                setPadding(dp(4), dp(6), dp(4), dp(6))
                background = roundedRect(COL_CARD, COL_BORDER, radiusDp = 8, strokeDp = 1f)
                setOnClickListener { onChangeSensiXY(px, py) }
            }
            sensiPresetsRow.addView(btn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (idx < sensiPresets.lastIndex) marginEnd = dp(4)
            })
        }
        col.addView(sensiPresetsRow)

        val (xTv, xBar) = addSensiSliderRow(col, "Sensi X (Horizontal)", COL_CYAN, 1.25f) { newX ->
            onChangeSensiXY(newX, FloatingOverlayBus.state.value.sensiY)
        }
        sensiXValueTv = xTv
        sensiXSeekBar = xBar

        val (yTv, yBar) = addSensiSliderRow(col, "Sensi Y (Vertical)", COL_MINT, 1.45f) { newY ->
            onChangeSensiXY(FloatingOverlayBus.state.value.sensiX, newY)
        }
        sensiYValueTv = yTv
        sensiYSeekBar = yBar

        highDpiPill = addToggleRow(col, "DPI Elevado (Shizuku)", false) {
            onToggleHighDpiBoost(!FloatingOverlayBus.state.value.highDpiBoost)
        }

        val shizukuSensiActions = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(10))
        }
        val applySensiBtn = TextView(context).apply {
            text = "APLICAR SHIZUKU"
            gravity = Gravity.CENTER
            setTextColor(0xFF001E24.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = spaceFont ?: Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(6), dp(8), dp(6), dp(8))
            background = roundedRect(COL_MINT, COL_MINT, radiusDp = 10, strokeDp = 0f)
            setOnClickListener { onApplyShizukuSensi() }
        }
        val resetSensiBtn = TextView(context).apply {
            text = "RESTAURAR"
            gravity = Gravity.CENTER
            setTextColor(COL_TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = bodyFont ?: Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(6), dp(8), dp(6), dp(8))
            background = roundedRect(COL_CARD, COL_BORDER, radiusDp = 10, strokeDp = 1f)
            setOnClickListener { onResetShizukuSensi() }
        }
        shizukuSensiActions.addView(applySensiBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.3f).apply { marginEnd = dp(6) })
        shizukuSensiActions.addView(resetSensiBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        col.addView(shizukuSensiActions)

        crosshairPill = addToggleRow(col, "Mira Tática na Tela", false) {
            onToggleCrosshair(!FloatingOverlayBus.state.value.crosshairEnabled)
        }

        col.addView(sectionLabel("Formato da Mira"))
        val styleRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(4), 0, dp(10))
        }
        styleButtons.clear()
        CrosshairStyle.entries.forEachIndexed { idx, style ->
            val btn = TextView(context).apply {
                text = style.label
                gravity = Gravity.CENTER
                setPadding(dp(4), dp(8), dp(4), dp(8))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setOnClickListener { onSelectCrosshairStyle(style) }
            }
            styleButtons[style] = btn
            styleRow.addView(btn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (idx < CrosshairStyle.entries.lastIndex) marginEnd = dp(4)
            })
        }
        col.addView(styleRow)

        col.addView(sectionLabel("Cor da Mira"))
        val colorRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(4), 0, dp(10))
        }
        colorButtons.clear()
        CrosshairColorOption.entries.forEachIndexed { idx, opt ->
            val btn = TextView(context).apply {
                text = opt.label
                gravity = Gravity.CENTER
                setPadding(dp(4), dp(8), dp(4), dp(8))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setOnClickListener { onSelectCrosshairColor(opt) }
            }
            colorButtons[opt] = btn
            colorRow.addView(btn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (idx < CrosshairColorOption.entries.lastIndex) marginEnd = dp(4)
            })
        }
        col.addView(colorRow)

        col.addView(sectionLabel("Tamanho da Mira"))
        val sizeBar = SeekBar(context).apply {
            max = 28
            progress = 10
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (fromUser) {
                        onChangeCrosshairSize((12 + progress).toFloat())
                    }
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        col.addView(sizeBar, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(4) })

        return col
    }

    private fun buildAudioTab(initialVolumeRatio: Float): LinearLayout {
        val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

        col.addView(sectionLabel("Volume de Mídia"))
        volumeSeekBar = SeekBar(context).apply {
            max = 100
            progress = (initialVolumeRatio * 100).roundToInt().coerceIn(0, 100)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (fromUser) onChangeMediaVolume(progress / 100f)
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        col.addView(volumeSeekBar, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(4); bottomMargin = dp(10) })

        col.addView(sectionLabel("Perfil de Equalização"))
        val presetRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(4), 0, dp(10))
        }
        presetButtons.clear()
        val presets = listOf(AudioPresetType.FOOTSTEPS, AudioPresetType.DEEP_BASS, AudioPresetType.VOICE_CLARITY)
        presets.forEachIndexed { idx, preset ->
            val btn = TextView(context).apply {
                text = when (preset) {
                    AudioPresetType.FOOTSTEPS -> "Passos"
                    AudioPresetType.DEEP_BASS -> "Graves"
                    AudioPresetType.VOICE_CLARITY -> "Voz"
                    else -> preset.label
                }
                gravity = Gravity.CENTER
                setPadding(dp(6), dp(8), dp(6), dp(8))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setOnClickListener { onSelectAudioPreset(preset) }
            }
            presetButtons[preset] = btn
            presetRow.addView(btn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (idx < presets.lastIndex) marginEnd = dp(6)
            })
        }
        col.addView(presetRow)

        val testAudioBtn = TextView(context).apply {
            text = "🔊 TESTAR SOM DE PASSOS"
            gravity = Gravity.CENTER
            setTextColor(0xFF002614.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = spaceFont ?: Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(12), dp(11), dp(12), dp(11))
            background = roundedRect(COL_MINT, COL_MINT, radiusDp = 12, strokeDp = 0f)
            setOnClickListener { onPlayTestAudio() }
        }
        col.addView(testAudioBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(8) })

        val openAppBtn = TextView(context).apply {
            text = "ABRIR APP ZAYON SPACE"
            gravity = Gravity.CENTER
            setTextColor(COL_TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = bodyFont ?: Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(10), dp(10), dp(10), dp(10))
            background = roundedRect(COL_CARD, COL_BORDER, radiusDp = 12, strokeDp = 1f)
            setOnClickListener { onOpenAppRequested() }
        }
        col.addView(openAppBtn)

        return col
    }

    fun updateTelemetry(telemetry: DeviceTelemetry, liveFps: Int, boostMessage: String?) {
        if (::bubbleFpsTv.isInitialized) {
            bubbleFpsTv.text = "$liveFps FPS"
        }
        if (::fpsValueTv.isInitialized) {
            fpsValueTv.text = "$liveFps"
            tempValueTv.text = String.format("%.1f°", telemetry.batteryTempCelsius)
            pingValueTv.text = telemetry.lastPingMs?.let { "${it}ms" } ?: "--"
            ramValueTv.text = "${telemetry.ramUsagePercent}%"
            if (boostMessage != null) {
                statusBannerTv.text = boostMessage
            }
        }
    }

    fun syncState(state: FloatingOverlayState, volumeRatio: Float) {
        modeButtons.forEach { (mode, tv) ->
            val selected = mode == state.performanceMode
            tv.background = roundedRect(
                if (selected) COL_CARD_ACTIVE else COL_CARD,
                if (selected) COL_CYAN else COL_BORDER,
                radiusDp = 10,
                strokeDp = 1f
            )
            tv.setTextColor(if (selected) COL_CYAN else COL_TEXT_DIM)
        }

        if (::touchBoostPill.isInitialized) {
            updateTogglePill(touchBoostPill, state.touchBoostEnabled)
            updateTogglePill(focusModePill, state.focusModeEnabled)
            updateTogglePill(crosshairPill, state.crosshairEnabled)
        }

        styleButtons.forEach { (style, tv) ->
            val selected = style == state.crosshairStyle
            tv.background = roundedRect(
                if (selected) COL_CARD_ACTIVE else COL_CARD,
                if (selected) COL_CYAN else COL_BORDER,
                radiusDp = 9,
                strokeDp = 1f
            )
            tv.setTextColor(if (selected) COL_CYAN else COL_TEXT_DIM)
        }

        colorButtons.forEach { (opt, tv) ->
            val selected = opt == state.crosshairColor
            tv.background = roundedRect(
                if (selected) COL_CARD_ACTIVE else COL_CARD,
                if (selected) opt.colorInt else COL_BORDER,
                radiusDp = 9,
                strokeDp = 1f
            )
            tv.setTextColor(if (selected) opt.colorInt else COL_TEXT_DIM)
        }

        presetButtons.forEach { (preset, tv) ->
            val selected = preset.label == state.audioPresetLabel
            tv.background = roundedRect(
                if (selected) 0xFF004F30.toInt() else COL_CARD,
                if (selected) COL_MINT else COL_BORDER,
                radiusDp = 9,
                strokeDp = 1f
            )
            tv.setTextColor(if (selected) COL_MINT else COL_TEXT_DIM)
        }

        if (::volumeSeekBar.isInitialized) {
            volumeSeekBar.progress = (volumeRatio * 100).roundToInt().coerceIn(0, 100)
        }

        val shizukuStatus = com.example.shizuku.ShizukuBridge.status.value
        val shizukuReady = shizukuStatus.isReady
        val maxScaleProg = if (shizukuReady) 450 else 250

        if (::shizukuAuthBtn.isInitialized) {
            if (shizukuReady) {
                shizukuAuthBtn.text = "✓ SHIZUKU CONECTADO (${shizukuStatus.uidLabel})"
                shizukuAuthBtn.setTextColor(COL_MINT)
                shizukuAuthBtn.background = roundedRect(0x2200FF9D, COL_MINT, radiusDp = 10, strokeDp = 1f)
            } else {
                shizukuAuthBtn.text = "🔓 AUTORIZAR SHIZUKU (SENSI 5X + GRÁFICOS)"
                shizukuAuthBtn.setTextColor(COL_AMBER)
                shizukuAuthBtn.background = roundedRect(0x22FFB020, COL_AMBER, radiusDp = 10, strokeDp = 1f)
            }
        }

        val currentScalePct = (state.reducedGraphicsScale * 100f).roundToInt()
        graphicsScaleButtons.forEach { (pct, tv) ->
            val selected = kotlin.math.abs(currentScalePct - pct) <= 3
            tv.background = roundedRect(
                if (selected) COL_CARD_ACTIVE else COL_CARD,
                if (selected) COL_CYAN else COL_BORDER,
                radiusDp = 9,
                strokeDp = 1f
            )
            tv.setTextColor(if (selected) COL_CYAN else COL_TEXT_DIM)
        }

        if (::highDpiPill.isInitialized) {
            updateTogglePill(highDpiPill, state.highDpiBoost)
        }

        if (::sensiLimitHintTv.isInitialized) {
            if (shizukuReady) {
                sensiLimitHintTv.text = "Modo Shizuku Turbo liberado (até 5.00x)"
                sensiLimitHintTv.setTextColor(COL_MINT)
            } else {
                sensiLimitHintTv.text = "Máx 3.00x (autorize Shizuku para 5.00x)"
                sensiLimitHintTv.setTextColor(COL_AMBER)
            }
        }

        if (::sensiXSeekBar.isInitialized && ::sensiYSeekBar.isInitialized) {
            if (sensiXSeekBar.max != maxScaleProg) sensiXSeekBar.max = maxScaleProg
            if (sensiYSeekBar.max != maxScaleProg) sensiYSeekBar.max = maxScaleProg
            sensiXValueTv.text = String.format("%.2fx", state.sensiX)
            sensiYValueTv.text = String.format("%.2fx", state.sensiY)
            val targetXProg = ((state.sensiX - 0.5f) * 100f).roundToInt().coerceIn(0, maxScaleProg)
            val targetYProg = ((state.sensiY - 0.5f) * 100f).roundToInt().coerceIn(0, maxScaleProg)
            if (sensiXSeekBar.progress != targetXProg) sensiXSeekBar.progress = targetXProg
            if (sensiYSeekBar.progress != targetYProg) sensiYSeekBar.progress = targetYProg
        }
    }

    private fun addSensiSliderRow(
        parent: LinearLayout,
        title: String,
        accentColor: Int,
        initialValue: Float,
        onChanged: (Float) -> Unit
    ): Pair<TextView, SeekBar> {
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleTv = TextView(context).apply {
            text = title
            setTextColor(COL_TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = bodyFont ?: Typeface.DEFAULT
        }
        val valueTv = TextView(context).apply {
            text = String.format("%.2fx", initialValue)
            setTextColor(accentColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = monoFont ?: Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
        }
        header.addView(titleTv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(valueTv)
        parent.addView(header)

        val seekBar = SeekBar(context).apply {
            max = 250 // 0.50x to 3.00x
            progress = ((initialValue - 0.5f) * 100f).roundToInt().coerceIn(0, 250)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (fromUser) {
                        val value = 0.5f + (progress / 100f)
                        valueTv.text = String.format("%.2fx", value)
                        onChanged(value)
                    }
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        parent.addView(seekBar, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(2); bottomMargin = dp(8) })
        return valueTv to seekBar
    }

    private fun selectTab(index: Int) {
        activeTabIndex = index
        tabContainers.forEachIndexed { idx, layout ->
            layout.visibility = if (idx == index) View.VISIBLE else View.GONE
        }
        tabButtons.forEachIndexed { idx, btn ->
            val selected = idx == index
            btn.background = roundedRect(
                if (selected) COL_CARD_ACTIVE else COL_CARD,
                if (selected) COL_CYAN else COL_BORDER,
                radiusDp = 10,
                strokeDp = 1f
            )
            btn.setTextColor(if (selected) COL_CYAN else COL_TEXT_DIM)
        }
    }

    private fun addTelemetryCell(parent: LinearLayout, label: String, value: String, valueColor: Int): TextView {
        val cell = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        val valTv = TextView(context).apply {
            text = value
            setTextColor(valueColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = monoFont ?: Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
            maxLines = 1
        }
        val lblTv = TextView(context).apply {
            text = label
            setTextColor(COL_TEXT_DIM)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f)
            typeface = monoFont ?: Typeface.MONOSPACE
        }
        cell.addView(valTv)
        cell.addView(lblTv)
        parent.addView(cell, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        return valTv
    }

    private fun sectionLabel(text: String): TextView = TextView(context).apply {
        this.text = text
        setTextColor(COL_TEXT_DIM)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        typeface = bodyFont ?: Typeface.DEFAULT_BOLD
        setTypeface(typeface, Typeface.BOLD)
    }

    private fun addToggleRow(parent: LinearLayout, label: String, initial: Boolean, onClick: () -> Unit): TextView {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundedRect(COL_CARD, COL_BORDER, radiusDp = 12, strokeDp = 1f)
            setPadding(dp(12), dp(10), dp(10), dp(10))
            setOnClickListener { onClick() }
        }
        val labelTv = TextView(context).apply {
            text = label
            setTextColor(COL_TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = bodyFont ?: Typeface.DEFAULT
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        val pill = TextView(context).apply {
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(4), dp(10), dp(4))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = monoFont ?: Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
        }
        updateTogglePill(pill, initial)
        row.addView(labelTv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(pill)
        parent.addView(row, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(8) })
        return pill
    }

    private fun updateTogglePill(pill: TextView, enabled: Boolean) {
        pill.text = if (enabled) "ON" else "OFF"
        pill.setTextColor(if (enabled) 0xFF002614.toInt() else COL_TEXT_DIM)
        pill.background = roundedRect(
            if (enabled) COL_MINT else 0xFF1E293B.toInt(),
            if (enabled) COL_MINT else COL_BORDER,
            radiusDp = 99,
            strokeDp = 1f
        )
    }

    private fun createIconPill(symbol: String, bg: Int, fg: Int, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            text = symbol
            gravity = Gravity.CENTER
            setTextColor(fg)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
            background = roundedRect(bg, COL_BORDER, radiusDp = 10, strokeDp = 1f)
            setOnClickListener { onClick() }
        }
    }

    private fun roundedRect(fill: Int, stroke: Int, radiusDp: Int, strokeDp: Float): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusDp * density
            setColor(fill)
            if (strokeDp > 0f) {
                setStroke((strokeDp * density).roundToInt(), stroke)
            }
        }
    }
}
