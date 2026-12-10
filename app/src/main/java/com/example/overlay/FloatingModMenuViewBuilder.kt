package com.example.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.model.AudioPresetType
import com.example.data.model.DeviceTelemetry
import com.example.data.model.SavedResolutionState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

private const val COL_BG = 0xEE0B0A14.toInt()
private const val COL_CARD = 0xFF151827.toInt()
private const val COL_CARD_ACTIVE = 0xFF2A2345.toInt()
private const val COL_VIOLET = 0xFFB49AFF.toInt()
private const val COL_VIOLET_GLOW = 0xFFD0C3FF.toInt()
private const val COL_CYAN = 0xFF5EEAD4.toInt()
private const val COL_MINT = 0xFF34D399.toInt()
private const val COL_AMBER = 0xFFFBBF24.toInt()
private const val COL_CORAL = 0xFFFF4D6D.toInt()
private const val COL_TEXT = 0xFFF8FAFC.toInt()
private const val COL_TEXT_DIM = 0xFF94A3B8.toInt()
private const val COL_BORDER = 0xFF51456B.toInt()

enum class BubbleDockEdge {
    LEFT,
    RIGHT,
    TOP,
    FLOATING
}

private enum class HudDrawerSection(val title: String) {
    SENSI("Sensibilidade X / Y"),
    GRAFICOS("Qualidade Gráfica (Motor C++)"),
    CROSSHAIR("Mira Tática na Tela"),
    AJUSTES("Ajustes de Desempenho"),
    MONITOR("Monitor de Telemetria"),
    AUDIO("Som do Jogo & Equalizador")
}

class FloatingModMenuViewBuilder(
    private val context: Context,
    private val onDragBubbleStart: () -> Unit,
    private val onDragBubble: (dx: Int, dy: Int) -> Unit,
    private val onDragBubbleEnd: () -> Unit,
    private val onTapBubble: () -> Unit,
    private val onDragMenu: (dx: Int, dy: Int) -> Unit,
    private val onDragMenuEnd: () -> Unit,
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
    private val onSelectTouchArea: (TouchAreaMode) -> Unit,
    private val onToggleTouchZoneApi: (Boolean) -> Unit,
    private val onToggleDragQuick: () -> Unit,
    private val onOpenDragAdjustPanel: () -> Unit,
    private val onDragPanelMove: (dx: Int, dy: Int) -> Unit,
    private val onChangeDragCircleConfig: (dragPercent: Int, circleSizeDp: Int, circleOpacity: Int) -> Unit,
    private val onCloseDragAdjustPanel: () -> Unit,
    private val onConfirmDragAdjustPanel: () -> Unit,
    private val onOpenDragMotorSettings: () -> Unit,
    private val onToggleDragEnabled: (Boolean) -> Unit = {},
    private val onApplyShizukuSensi: () -> Unit,
    private val onResetShizukuSensi: () -> Unit,
    private val onSelectReducedGraphics: (Float) -> Unit,
    private val onToggleCrispPixels: (Boolean) -> Unit,
    private val onToggleSteppedDistance: (Boolean) -> Unit,
    private val onTogglePreserveSensiHud: (Boolean) -> Unit,
    private val onToggleForceGpu: (Boolean) -> Unit,
    private val onOpenTexturaEditor: () -> Unit,
    private val onRequestShizukuPermission: () -> Unit,
    private val onChangeBrightness: (Float) -> Unit,
    private val onChangeMediaVolume: (Float) -> Unit,
    private val onSelectAudioPreset: (AudioPresetType) -> Unit,
    private val onPlayTestAudio: () -> Unit,
    private val onSetResolutionPanelFocusable: (Boolean) -> Unit = {},
    private val onOpenResolutionPanel: () -> Unit = {},
    private val onResolutionPanelMove: (dx: Int, dy: Int) -> Unit = { _, _ -> },
    private val onApplyResolutionScale: (widthPx: Int, heightPx: Int, dpi: Int, useRecommendedDpi: Boolean, presetKey: String) -> Unit = { _, _, _, _, _ -> },
    private val onCancelResolutionScale: () -> Unit = {},
    private val onResetResolutionScale: () -> Unit = {},
    private val onOpenMacroPanel: () -> Unit = {},
    private val onOpenOverlayAjustesPanel: () -> Unit = {},
    private val onOpenStableAimPanel: () -> Unit = {},
    private val onOpenHzPanel: () -> Unit = {},
    private val onToggleScreenRecord: () -> Unit = {},
    private val onCaptureScreenshot: () -> Unit = {},
    private val onSaveSensiConfig: (enabled: Boolean, accel: Boolean, areaMode: TouchAreaMode, sensiX: Float, sensiY: Float, curveMode: SensiCurveMode) -> Unit = { _, _, _, _, _, _ -> },
    private val onOpenFocusAreaPanel: () -> Unit = {},
    private val onSelectGraphicsPreset: (String) -> Unit = {},
    private val onSelectGpuDriver: (String) -> Unit = {},
    private val onToggleVsync: (Boolean) -> Unit = {},
    private val onChangeLodBias: (Float) -> Unit = {},
    private val onSelectColorMode: (String) -> Unit = {},
    private val onToggleMsaa4x: (Boolean) -> Unit = {},
    private val onResetGraphics: () -> Unit = {},
    private val onOpenAudioPanel: () -> Unit = {},
    private val onSensiScreenVisibilityChanged: (Boolean) -> Unit = {}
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

    private var activeDrawer: HudDrawerSection? = null
    private var menuMovementLocked: Boolean = true
    private var menuVibrationEnabled: Boolean = true
    private val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())

    // Nexora monogram bubble ref
    private lateinit var bubbleCircleView: NexoraFloatingBubbleView

    // Wing HUD refs
    private lateinit var clockTv: TextView
    private lateinit var fpsGaugeView: NexoraFpsGaugeView
    private lateinit var ramBarView: NexoraSegmentedBarView
    private lateinit var cpuBarView: NexoraSegmentedBarView
    private lateinit var brightnessSlider: NexoraSciFiSlider
    private lateinit var volumeSlider: NexoraSciFiSlider

    // Hex buttons
    private val hexButtons = mutableMapOf<NexoraHexIcon, NexoraHexButtonView>()

    // Sub-drawer refs
    private lateinit var drawerContainer: LinearLayout
    private lateinit var drawerTitleTv: TextView
    private val drawerSections = mutableMapOf<HudDrawerSection, LinearLayout>()

    // Inside drawer controls
    private val modeButtons = mutableMapOf<String, TextView>()
    private val styleButtons = mutableMapOf<CrosshairStyle, TextView>()
    private val colorButtons = mutableMapOf<CrosshairColorOption, TextView>()
    private val presetButtons = mutableMapOf<AudioPresetType, TextView>()
    private val graphicsScaleButtons = mutableMapOf<Int, TextView>()
    private val touchAreaButtons = mutableMapOf<TouchAreaMode, TextView>()

    private var mainMenuRoot: View? = null
    private var sensiScreenRoot: View? = null

    private lateinit var touchBoostPill: TextView
    private lateinit var focusModePill: TextView
    private lateinit var crispPixelsPill: TextView
    private lateinit var steppedDistPill: TextView
    private lateinit var preserveSensiPill: TextView
    private lateinit var forceGpuPill: TextView
    private lateinit var disableVsyncPill: TextView
    private lateinit var msaa4xPill: TextView
    private lateinit var graphicsMotorBannerTv: TextView
    private lateinit var shizukuAuthBtn: TextView
    private lateinit var crosshairPill: TextView
    private val gfxPresetButtons = mutableMapOf<String, TextView>()
    private val gpuDriverButtons = mutableMapOf<String, TextView>()
    private val lodBiasButtons = mutableMapOf<Int, TextView>()
    private val colorModeButtons = mutableMapOf<String, TextView>()
    private var landscapeGraphicsNavTv: TextView? = null
    private var portraitGraphicsCard: LinearLayout? = null
    private var portraitGraphicsBadgeTv: TextView? = null
    private var dragPanelController: NexoraDragAdjustPanelController? = null

    // Draft state & view refs for the rebuilt "SENSIBILIDADE" screen
    private var draftSensiEnabled: Boolean = true
    private var draftSensiAccel: Boolean = true
    private var draftTouchAreaMode: TouchAreaMode = TouchAreaMode.RIGHT_SIDE
    private var draftSensiX: Float = 2.61f
    private var draftSensiY: Float = 2.30f
    private var draftSensiCurveMode: SensiCurveMode = SensiCurveMode.CATMULL_ROM
    private var sensiEnableSwitch: NexoraVioletDiamondSwitch? = null
    private var sensiAccelSwitch: NexoraVioletDiamondSwitch? = null
    private var sensiAccelCardView: LinearLayout? = null
    private var sensiCurveMiniView: NexoraSensiCurveMiniView? = null
    private val sensiCurveButtons = mutableMapOf<SensiCurveMode, TextView>()
    private var sensiZonePreviewView: NexoraSensiZonePreviewView? = null
    private var sensiReadoutTv: TextView? = null
    private var sensiYReadoutTv: TextView? = null
    private var sensiXReadoutTv: TextView? = null
    private var sensiYHeaderRow: LinearLayout? = null
    private var sensiXHeaderRow: LinearLayout? = null
    private var sensiYStepperSlider: NexoraDragStepperSlider? = null
    private var sensiXStepperSlider: NexoraDragStepperSlider? = null
    private var sensiFocusCardView: LinearLayout? = null

    private lateinit var monitorReadoutTv: TextView
    private lateinit var statusBannerTv: TextView
    private var resolutionController: FloatingResolutionScaleController? = null
    private var pendingResolutionState: SavedResolutionState? = null

    private fun dp(value: Int): Int = (value * density).roundToInt()

    private fun performHapticIfEnabled(view: View) {
        if (menuVibrationEnabled) {
            runCatching { view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    fun createBubbleView(): View {
        bubbleCircleView = NexoraFloatingBubbleView(context, spaceFont).apply {
            val st = FloatingOverlayBus.state.value
            scalePercent = st.overlayBubbleScale
            opacityPercent = st.overlayBubbleOpacity
            isRecordingActive = st.isRecordingScreen
        }

        val bubbleTouchSlop = ViewConfiguration.get(context).scaledTouchSlop
        var bubbleDownRawX = 0f
        var bubbleDownRawY = 0f
        var bubbleLastRawX = 0f
        var bubbleLastRawY = 0f
        var bubbleMoved = false

        bubbleCircleView.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    bubbleDownRawX = event.rawX
                    bubbleDownRawY = event.rawY
                    bubbleLastRawX = event.rawX
                    bubbleLastRawY = event.rawY
                    bubbleMoved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!bubbleMoved &&
                        hypot(event.rawX - bubbleDownRawX, event.rawY - bubbleDownRawY) > bubbleTouchSlop
                    ) {
                        bubbleMoved = true
                        onDragBubbleStart()
                        bubbleCircleView.isDraggingBubble = true
                    }
                    if (bubbleMoved) {
                        val dx = (event.rawX - bubbleLastRawX).roundToInt()
                        val dy = (event.rawY - bubbleLastRawY).roundToInt()
                        if (dx != 0 || dy != 0) {
                            onDragBubble(dx, dy)
                            bubbleLastRawX = event.rawX
                            bubbleLastRawY = event.rawY
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    bubbleCircleView.isDraggingBubble = false
                    if (bubbleMoved) {
                        onDragBubbleEnd()
                    } else {
                        performHapticIfEnabled(v)
                        onTapBubble()
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    bubbleCircleView.isDraggingBubble = false
                    if (bubbleMoved) onDragBubbleEnd()
                    true
                }
                else -> true
            }
        }
        return bubbleCircleView
    }

    fun setBubbleDockState(@Suppress("UNUSED_PARAMETER") edge: BubbleDockEdge, isDragging: Boolean) {
        if (!::bubbleCircleView.isInitialized) return
        bubbleCircleView.isDraggingBubble = isDragging
    }

    @SuppressLint("ClickableViewAccessibility")
    fun createMenuView(
        initialBrightnessRatio: Float,
        initialVolumeRatio: Float,
        isLandscape: Boolean
    ): View {
        hexButtons.clear()
        drawerSections.clear()
        activeDrawer = null

        val rootFrame = FrameLayout(context)

        val mainCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(3), if (isLandscape) dp(2) else dp(5), dp(3), if (isLandscape) dp(2) else dp(3))
        }

        val wingFrame = NexoraHudWingFrameLayout(context).apply {
            setPadding(dp(9), dp(2), dp(9), if (isLandscape) dp(5) else dp(7))
            onHudDragDelta = null
            onHudDragEnd = null
        }

        val wingInnerCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }

        // Top Clock Notch + compact lock button
        val topNotchBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(1), dp(8), dp(2))
        }
        clockTv = TextView(context).apply {
            text = "${timeFormat.format(Date())}"
            setTextColor(COL_TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = monoFont ?: Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
            letterSpacing = 0.04f
        }
        topNotchBar.addView(clockTv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        val lockToggleTv = TextView(context).apply {
            text = if (menuMovementLocked) "🔒" else "🔓"
            contentDescription = "Travar posição do floating"
            gravity = Gravity.CENTER
            setTextColor(if (menuMovementLocked) COL_TEXT_DIM else COL_VIOLET_GLOW)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(dp(8), dp(4), dp(8), dp(4))
            setOnClickListener {
                performHapticIfEnabled(this)
                menuMovementLocked = !menuMovementLocked
                if (menuMovementLocked) {
                    wingFrame.onHudDragDelta = null
                    wingFrame.onHudDragEnd = null
                    text = "🔒"
                    setTextColor(COL_TEXT_DIM)
                } else {
                    wingFrame.onHudDragDelta = { dx: Int, dy: Int -> onDragMenu(dx, dy) }
                    wingFrame.onHudDragEnd = { onDragMenuEnd() }
                    text = "🔓"
                    setTextColor(COL_VIOLET_GLOW)
                }
            }
        }
        topNotchBar.addView(lockToggleTv)

        val returnToAppBtn = TextView(context).apply {
            text = "⌂  Voltar ao app"
            contentDescription = "Voltar ao app"
            gravity = Gravity.CENTER
            setTextColor(COL_TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.5f)
            typeface = spaceFont ?: Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(8), dp(6), dp(8), dp(6))
            background = roundedRect(COL_CARD, COL_BORDER, radiusDp = 10, strokeDp = 1f)
            setOnClickListener {
                performHapticIfEnabled(this)
                onOpenAppRequested()
            }
        }
        topNotchBar.addView(returnToAppBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { marginStart = dp(6) })

        val headerMinimizeBtn = TextView(context).apply {
            text = "—"
            contentDescription = "Minimizar floating"
            gravity = Gravity.CENTER
            setTextColor(COL_TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            background = roundedRect(0xEE140C1C.toInt(), COL_VIOLET, radiusDp = 10, strokeDp = 1.2f)
            setOnClickListener {
                performHapticIfEnabled(this)
                onMinimize()
            }
        }
        topNotchBar.addView(headerMinimizeBtn, LinearLayout.LayoutParams(dp(30), dp(26)).apply {
            marginStart = dp(6)
        })
        wingInnerCol.addView(topNotchBar)

        if (isLandscape) {
            buildLandscapeHudBody(wingInnerCol)
        } else {
            buildPortraitHudBody(wingInnerCol)
        }

        // Bottom Brightness / Volume row inside wing
        val controlsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), if (isLandscape) dp(3) else dp(5), dp(4), if (isLandscape) 0 else dp(1))
        }
        brightnessSlider = NexoraSciFiSlider(
            context = context,
            isBrightnessIcon = true,
            monoFont = monoFont,
            initialProgress = (initialBrightnessRatio * 100f).roundToInt(),
            onProgressChanged = { pct -> onChangeBrightness(pct / 100f) }
        )
        volumeSlider = NexoraSciFiSlider(
            context = context,
            isBrightnessIcon = false,
            monoFont = monoFont,
            initialProgress = (initialVolumeRatio * 100f).roundToInt(),
            onProgressChanged = { pct -> onChangeMediaVolume(pct / 100f) }
        )
        val sliderH = if (isLandscape) dp(22) else dp(26)
        controlsRow.addView(brightnessSlider, LinearLayout.LayoutParams(0, sliderH, 1f))
        controlsRow.addView(volumeSlider, LinearLayout.LayoutParams(0, sliderH, 1f).apply {
            marginStart = dp(12)
        })
        wingInnerCol.addView(controlsRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        wingFrame.addView(wingInnerCol)
        mainCol.addView(wingFrame, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))


        // Expandable Sub-Drawer
        drawerContainer = buildSubDrawer(isLandscape)
        drawerContainer.visibility = View.GONE
        mainCol.addView(drawerContainer, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(3) })

        rootFrame.addView(mainCol)
        mainMenuRoot = mainCol

        // Full-Screen Violet-Themed "SENSIBILIDADE" Overlay
        val sensiOverlay = FrameLayout(context).apply {
            setBackgroundColor(0x00000000)
            visibility = View.GONE
        }
        val sensiCard = NexoraSensiCardFrameLayout(context).apply {
            val hPad = if (isLandscape) dp(10) else dp(12)
            val vPad = if (isLandscape) dp(8) else dp(10)
            setPadding(hPad, vPad, hPad, vPad)
        }
        val sensiOuterCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }

        // Top Bar: "< VOLTAR AO MENU" (left) + "◆ SENSIBILIDADE ◆" (center)
        val topHeaderBox = FrameLayout(context).apply {
            setPadding(dp(2), 0, dp(2), if (isLandscape) dp(5) else dp(7))
        }
        val backMenuBtn = TextView(context).apply {
            text = "‹  VOLTAR AO MENU"
            gravity = Gravity.CENTER_VERTICAL
            maxLines = 1
            setSingleLine(true)
            setTextColor(COL_VIOLET)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            typeface = spaceFont ?: Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
            letterSpacing = 0.05f
            setPadding(dp(4), dp(4), dp(8), dp(4))
            setOnClickListener {
                performHapticIfEnabled(this)
                closeSensiScreen(restoreMain = true)
            }
        }
        val headerTitleTv = TextView(context).apply {
            text = "◆  SENSIBILIDADE  ◆"
            gravity = Gravity.CENTER
            maxLines = 1
            setSingleLine(true)
            setTextColor(COL_TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = spaceFont ?: Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
            letterSpacing = 0.10f
        }
        topHeaderBox.addView(backMenuBtn, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply { gravity = Gravity.START or Gravity.CENTER_VERTICAL })
        topHeaderBox.addView(headerTitleTv, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply { gravity = Gravity.CENTER })
        sensiOuterCol.addView(topHeaderBox)

        val sensiScroll = ScrollView(context).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            clipToPadding = false
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        sensiScroll.addView(
            buildSensiSection(isLandscape, onCloseScreen = {
                closeSensiScreen(restoreMain = true)
            }),
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT)
        )
        sensiOuterCol.addView(sensiScroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        sensiCard.addView(sensiOuterCol, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))

        val cardWidthLp = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ).apply {
            gravity = Gravity.CENTER
            setMargins(dp(2), dp(2), dp(2), dp(2))
        }
        sensiOverlay.addView(sensiCard, cardWidthLp)
        rootFrame.addView(sensiOverlay, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))
        sensiScreenRoot = sensiOverlay

        rootFrame.setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_OUTSIDE) {
                onMinimize()
            }
            false
        }

        return rootFrame
    }

    private fun buildLandscapeHudBody(parent: LinearLayout) {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        // Compact navigation column keeps all six existing destinations accessible.
        val navCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundedRect(COL_CARD, COL_BORDER, radiusDp = 14, strokeDp = 1f)
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        navCol.addView(createHudNavItem("◎", "Macro") { onOpenMacroPanel() })
        navCol.addView(createHudNavItem("⌖", "Ajustes") { onOpenOverlayAjustesPanel() })
        navCol.addView(createHudNavItem("+", "Sensi") { showSensiScreen() })
        navCol.addView(createHudNavItem("▱", "Resolução") {
            toggleDrawer(null)
            resolutionController?.revertToSaved()
            onOpenResolutionPanel()
        })
        landscapeGraphicsNavTv = createHudNavItem("◧", "Gráficos") {
            toggleDrawer(HudDrawerSection.GRAFICOS)
        }
        navCol.addView(landscapeGraphicsNavTv)
        navCol.addView(createHudNavItem("ϟ", "Limpar RAM") { onBoostRequested() })
        navCol.addView(createHudNavItem("♫", "Som do Jogo") { onOpenAudioPanel() })
        row.addView(navCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.9f).apply {
            marginEnd = dp(6)
        })

        // Center telemetry module.
        val centerCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = roundedRect(0xE80C0A14.toInt(), COL_VIOLET, radiusDp = 18, strokeDp = 1.2f)
            setPadding(dp(4), dp(5), dp(4), dp(5))
        }
        fpsGaugeView = NexoraFpsGaugeView(context, monoFont, spaceFont)
        centerCol.addView(fpsGaugeView, LinearLayout.LayoutParams(dp(98), dp(70)))
        val barsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(2), 0, 0)
        }
        ramBarView = NexoraSegmentedBarView(context, "RAM", monoFont).apply { barColor = COL_VIOLET }
        cpuBarView = NexoraSegmentedBarView(context, "CPU", monoFont).apply { barColor = COL_VIOLET_GLOW }
        barsRow.addView(ramBarView, LinearLayout.LayoutParams(0, dp(22), 1f).apply { marginEnd = dp(3) })
        barsRow.addView(cpuBarView, LinearLayout.LayoutParams(0, dp(22), 1f).apply { marginStart = dp(3) })
        centerCol.addView(barsRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        row.addView(centerCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.1f).apply {
            marginEnd = dp(6)
        })

        // Right side remains a two-column action grid; all original callbacks are preserved.
        val actionsGrid = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        fun addActionRow(left: View, right: View) {
            val actionRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }
            left.minimumHeight = dp(48)
            right.minimumHeight = dp(48)
            actionRow.addView(left, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(2) })
            actionRow.addView(right, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(2) })
            actionsGrid.addView(actionRow, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { if (actionsGrid.childCount > 0) topMargin = dp(2) })
        }
        val dragTile = createHexTile(NexoraHexIcon.DRAG, "Drag", compact = true) { onToggleDragQuick() }.apply {
            setOnLongClickListener {
                performHapticIfEnabled(this)
                onOpenDragAdjustPanel()
                true
            }
        }
        addActionRow(dragTile, createHexTile(NexoraHexIcon.DESLIGAR, "Desligar", compact = true) { onCloseService() })
        addActionRow(createHexTile(NexoraHexIcon.STABLE_AIM, "Stable Aim", compact = true) { onOpenStableAimPanel() },
            createHexTile(NexoraHexIcon.TAXA_HZ, "Taxa de Hz", compact = true) { onOpenHzPanel() })
        addActionRow(createHexTile(NexoraHexIcon.GRAVAR, "Gravar", compact = true) { onToggleScreenRecord() },
            createHexTile(NexoraHexIcon.CAPTURA, "Captura", compact = true) { onCaptureScreenshot() })
        row.addView(actionsGrid, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.65f))

        parent.addView(row, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ))
    }

    private fun createHudNavItem(icon: String, label: String, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            text = "$icon  $label"
            contentDescription = label
            gravity = Gravity.CENTER_VERTICAL
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setTextColor(COL_TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.5f)
            typeface = bodyFont ?: Typeface.DEFAULT
            setPadding(dp(4), dp(1), dp(1), dp(1))
            background = roundedRect(0xFF272039.toInt(), 0x554F4568, radiusDp = 8, strokeDp = 0.6f)
            isClickable = true
            setOnClickListener {
                performHapticIfEnabled(this)
                onClick()
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(21)
            )
        }
    }

    private fun buildPortraitHudBody(parent: LinearLayout) {
        val topRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(6))
        }
        fpsGaugeView = NexoraFpsGaugeView(context, monoFont, spaceFont)
        topRow.addView(fpsGaugeView, LinearLayout.LayoutParams(dp(116), dp(86)))

        val barsCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), 0, dp(4), 0)
        }
        ramBarView = NexoraSegmentedBarView(context, "RAM", monoFont).apply { barColor = COL_VIOLET }
        cpuBarView = NexoraSegmentedBarView(context, "CPU", monoFont).apply { barColor = COL_VIOLET_GLOW }
        barsCol.addView(ramBarView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(26)).apply { bottomMargin = dp(8) })
        barsCol.addView(cpuBarView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(26)))
        topRow.addView(barsCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        parent.addView(topRow)

        val gridRow1 = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        gridRow1.addView(createHexTile(NexoraHexIcon.MACRO, "Macro") { onOpenMacroPanel() }, hexCellLp())
        gridRow1.addView(createHexTile(NexoraHexIcon.AJUSTES, "Ajustes") { onOpenOverlayAjustesPanel() }, hexCellLp())
        gridRow1.addView(createHexTile(NexoraHexIcon.SENSI, "Sensi") { showSensiScreen() }, hexCellLp())
        gridRow1.addView(createHexTile(NexoraHexIcon.RESOLUCAO, "Resolução") {
            toggleDrawer(null)
            resolutionController?.revertToSaved()
            onOpenResolutionPanel()
        }, hexCellLp())

        val gridRow2 = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, 0)
        }
        gridRow2.addView(createHexTile(NexoraHexIcon.LIMPAR_RAM, "Limpar RAM") { onBoostRequested() }, hexCellLp())
        gridRow2.addView(createHexTile(NexoraHexIcon.SOM_JOGO, "Som Jogo") { onOpenAudioPanel() }, hexCellLp())
        gridRow2.addView(createHexTile(NexoraHexIcon.DRAG, "Drag") { onToggleDragQuick() }.apply {
            setOnLongClickListener {
                performHapticIfEnabled(this)
                onOpenDragAdjustPanel()
                true
            }
        }, hexCellLp())
        gridRow2.addView(createHexTile(NexoraHexIcon.STABLE_AIM, "Stable Aim") { onOpenStableAimPanel() }, hexCellLp())

        val gridRow3 = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, 0)
        }
        gridRow3.addView(createHexTile(NexoraHexIcon.TAXA_HZ, "Taxa Hz") { onOpenHzPanel() }, hexCellLp())
        gridRow3.addView(createHexTile(NexoraHexIcon.GRAVAR, "Gravar") { onToggleScreenRecord() }, hexCellLp())
        gridRow3.addView(createHexTile(NexoraHexIcon.CAPTURA, "Captura") { onCaptureScreenshot() }, hexCellLp())
        gridRow3.addView(createHexTile(NexoraHexIcon.DESLIGAR, "Desligar") { onCloseService() }, hexCellLp())

        parent.addView(gridRow1)
        parent.addView(gridRow2)
        parent.addView(gridRow3)

        val gfxBadgeTv = TextView(context).apply {
            text = "Equil. · 100%"
            setTextColor(COL_VIOLET_GLOW)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = monoFont ?: Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(8), dp(3), dp(8), dp(3))
            background = roundedRect(COL_CARD_ACTIVE, COL_BORDER, radiusDp = 8, strokeDp = 1f)
        }
        portraitGraphicsBadgeTv = gfxBadgeTv

        val gfxBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(48)
            contentDescription = "Qualidade Gráfica"
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = roundedRect(COL_CARD, COL_BORDER, radiusDp = 12, strokeDp = 1f)
            setOnClickListener {
                performHapticIfEnabled(this)
                toggleDrawer(HudDrawerSection.GRAFICOS)
            }
        }
        gfxBar.addView(TextView(context).apply {
            text = "◧  Qualidade Gráfica"
            setTextColor(COL_TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = spaceFont ?: Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        gfxBar.addView(gfxBadgeTv)
        portraitGraphicsCard = gfxBar
        parent.addView(gfxBar, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(6) })
    }

    private fun hexCellLp(): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
    }

    private fun createHexTile(
        icon: NexoraHexIcon,
        label: String,
        compact: Boolean = false,
        onClick: () -> Unit
    ): NexoraHexButtonView {
        val btn = NexoraHexButtonView(context, icon, label, bodyFont, monoFont, compact = compact) {
            onClick()
        }
        btn.setOnClickListener { v ->
            performHapticIfEnabled(v)
            onClick()
        }
        hexButtons[icon] = btn
        return btn
    }

    private fun buildSubDrawer(isLandscape: Boolean): LinearLayout {
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedRect(COL_BG, COL_VIOLET_GLOW, radiusDp = 14, strokeDp = 1.2f)
            setPadding(
                if (isLandscape) dp(10) else dp(16),
                if (isLandscape) dp(6) else dp(10),
                if (isLandscape) dp(10) else dp(16),
                if (isLandscape) dp(7) else dp(12)
            )
        }

        val headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, if (isLandscape) dp(4) else dp(6))
        }
        drawerTitleTv = TextView(context).apply {
            text = ""
            setTextColor(COL_VIOLET_GLOW)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, if (isLandscape) 11f else 13.5f)
            typeface = spaceFont ?: Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        val hideBtn = TextView(context).apply {
            text = "Ocultar ▴"
            setTextColor(COL_TEXT_DIM)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, if (isLandscape) 10f else 11f)
            setPadding(dp(6), dp(2), dp(2), dp(2))
            setOnClickListener {
                performHapticIfEnabled(this)
                toggleDrawer(null)
            }
        }
        headerRow.addView(drawerTitleTv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        headerRow.addView(hideBtn)
        box.addView(headerRow)

        val maxDrawerHeight = if (isLandscape) dp(116) else dp(300)
        val scroll = object : ScrollView(context) {
            override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                val cappedSpec = MeasureSpec.makeMeasureSpec(maxDrawerHeight, MeasureSpec.AT_MOST)
                super.onMeasure(widthMeasureSpec, cappedSpec)
            }
        }.apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        val holder = FrameLayout(context)

        val sensiSec = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(TextView(context).apply {
                text = "Abrir Ajustes de Sensi completo"
                gravity = Gravity.CENTER
                setTextColor(0xFF130F22.toInt())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = spaceFont ?: Typeface.DEFAULT_BOLD
                setTypeface(typeface, Typeface.BOLD)
                setPadding(dp(12), dp(12), dp(12), dp(12))
                background = roundedRect(COL_VIOLET, COL_VIOLET, radiusDp = 10, strokeDp = 0f)
                setOnClickListener {
                    performHapticIfEnabled(this)
                    showSensiScreen()
                }
            })
        }
        val graficosSec = buildGraphicsSection()
        val crosshairSec = buildCrosshairSection()
        val ajustesSec = buildAjustesSection()
        val monitorSec = buildMonitorSection()
        val audioSec = buildAudioSection()

        mapOf(
            HudDrawerSection.SENSI to sensiSec,
            HudDrawerSection.GRAFICOS to graficosSec,
            HudDrawerSection.CROSSHAIR to crosshairSec,
            HudDrawerSection.AJUSTES to ajustesSec,
            HudDrawerSection.MONITOR to monitorSec,
            HudDrawerSection.AUDIO to audioSec
        ).forEach { (sec, view) ->
            view.visibility = View.GONE
            drawerSections[sec] = view
            holder.addView(view)
        }

        scroll.addView(holder)
        box.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        return box
    }

    private fun buildSensiSection(
        isLandscape: Boolean,
        onCloseScreen: () -> Unit = {}
    ): LinearLayout {
        val root = LinearLayout(context).apply {
            orientation = if (isLandscape) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
            gravity = Gravity.TOP
            setPadding(dp(2), dp(2), dp(2), dp(2))
        }

        // ── LEFT COLUMN: RECURSO / Ajustes de Sensi + Ativar Sensi + Aceleração ──
        val leftCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }

        val titleBlock = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(4))
        }
        val hexIcon = NexoraSensiHexIconView(context)
        titleBlock.addView(hexIcon, LinearLayout.LayoutParams(dp(32), dp(32)).apply { marginEnd = dp(8) })

        val titleStack = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        titleStack.addView(TextView(context).apply {
            text = "RECURSO"
            maxLines = 1
            setSingleLine(true)
            setTextColor(COL_TEXT_DIM)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 8f)
            typeface = monoFont ?: Typeface.MONOSPACE
            letterSpacing = 0.12f
        })
        titleStack.addView(TextView(context).apply {
            text = "Ajustes de Sensi"
            maxLines = 1
            setSingleLine(true)
            setTextColor(COL_TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = spaceFont ?: Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
        })
        titleBlock.addView(titleStack, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        leftCol.addView(titleBlock)

        leftCol.addView(TextView(context).apply {
            text = "Ajuste X e Y para calibrar os toques."
            setTextColor(COL_TEXT_DIM)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.5f)
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            typeface = bodyFont ?: Typeface.DEFAULT
            setPadding(0, 0, 0, dp(7))
        })

        fun addSensiSwitchCard(
            badgeGlyph: String,
            title: String,
            subtitle: String,
            initialChecked: Boolean,
            onToggle: (Boolean) -> Unit
        ): Pair<LinearLayout, NexoraVioletDiamondSwitch> {
            val card = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(7), dp(6), dp(7), dp(6))
                background = roundedRect(0xFF171A2B.toInt(), 0xFF302A46.toInt(), radiusDp = 10, strokeDp = 1f)
            }
            val iconCircle = TextView(context).apply {
                text = badgeGlyph
                gravity = Gravity.CENTER
                setTextColor(COL_VIOLET)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                background = roundedRect(0xFF211B36.toInt(), 0xFF5A4BA0.toInt(), radiusDp = 12, strokeDp = 1f)
            }
            card.addView(iconCircle, LinearLayout.LayoutParams(dp(20), dp(20)).apply { marginEnd = dp(6) })

            val textStack = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            textStack.addView(TextView(context).apply {
                text = title
                maxLines = 1
                setSingleLine(true)
                setTextColor(COL_TEXT)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
                typeface = spaceFont ?: Typeface.DEFAULT_BOLD
                setTypeface(typeface, Typeface.BOLD)
            })
            textStack.addView(TextView(context).apply {
                text = subtitle
                maxLines = 1
                setSingleLine(true)
                setTextColor(COL_TEXT_DIM)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 7.8f)
                ellipsize = android.text.TextUtils.TruncateAt.END
                typeface = bodyFont ?: Typeface.DEFAULT
            })
            card.addView(textStack, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(5) })

            val diamondSwitch = NexoraVioletDiamondSwitch(context, initialChecked, onToggle)
            card.addView(diamondSwitch, LinearLayout.LayoutParams(dp(36), dp(19)))

            card.setOnClickListener {
                if (!it.isEnabled) return@setOnClickListener
                performHapticIfEnabled(it)
                diamondSwitch.setChecked(!diamondSwitch.isChecked, notify = true)
            }

            leftCol.addView(card, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(7) })
            return card to diamondSwitch
        }

        val (_, enableSwitch) = addSensiSwitchCard(
            badgeGlyph = "↗",
            title = "Ativar Sensi",
            subtitle = "Aplica nos toques",
            initialChecked = draftSensiEnabled
        ) { checked ->
            draftSensiEnabled = checked
            updateDraftSensiUi()
        }
        sensiEnableSwitch = enableSwitch

        val (accelCard, accelSwitch) = addSensiSwitchCard(
            badgeGlyph = "◔",
            title = "Aceleração",
            subtitle = "Deslize mais rápido",
            initialChecked = draftSensiAccel
        ) { checked ->
            if (!draftSensiEnabled) return@addSensiSwitchCard
            draftSensiAccel = checked
            updateDraftSensiUi()
        }
        sensiAccelCardView = accelCard
        sensiAccelSwitch = accelSwitch

        val curveMini = NexoraSensiCurveMiniView(context, monoFont).apply {
            curveMode = draftSensiCurveMode
            midGainX = com.example.engine.NexoraTouchEngineApi.deriveCoherentMidGain(draftSensiX, draftSensiCurveMode)
            midGainY = com.example.engine.NexoraTouchEngineApi.deriveCoherentMidGain(draftSensiY, draftSensiCurveMode)
            peakGainX = draftSensiX
            peakGainY = draftSensiY
            accelerationEnabled = draftSensiAccel
        }
        sensiCurveMiniView = curveMini
        leftCol.addView(curveMini, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            if (isLandscape) dp(38) else dp(44)
        ).apply { bottomMargin = dp(4) })

        val curveRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        sensiCurveButtons.clear()
        val curvePills = listOf(
            SensiCurveMode.LINEAR to "Lin",
            SensiCurveMode.CATMULL_ROM to "S-Curv",
            SensiCurveMode.EXPONENTIAL to "Prog",
            SensiCurveMode.NEAREST to "Degrau"
        )
        curvePills.forEachIndexed { idx, (mode, label) ->
            val btn = TextView(context).apply {
                text = label
                gravity = Gravity.CENTER
                maxLines = 1
                setSingleLine(true)
                setTextColor(COL_TEXT_DIM)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 8f)
                typeface = spaceFont ?: Typeface.DEFAULT_BOLD
                setTypeface(typeface, Typeface.BOLD)
                setPadding(dp(2), dp(4), dp(2), dp(4))
                setOnClickListener {
                    if (!draftSensiEnabled || !it.isEnabled) return@setOnClickListener
                    performHapticIfEnabled(this)
                    draftSensiCurveMode = mode
                    updateDraftSensiUi()
                }
            }
            sensiCurveButtons[mode] = btn
            curveRow.addView(btn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (idx < curvePills.lastIndex) marginEnd = dp(3)
            })
        }
        leftCol.addView(curveRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        // ── CENTER COLUMN: Tactical Zone Preview + 4 Pills + Readout + CANCELAR/SALVAR ──
        val centerCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }

        val preview = NexoraSensiZonePreviewView(context, monoFont).apply {
            areaMode = draftTouchAreaMode
        }
        sensiZonePreviewView = preview
        centerCol.addView(preview, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            if (isLandscape) dp(74) else dp(90)
        ).apply { bottomMargin = dp(5) })

        val areaRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        touchAreaButtons.clear()
        val areaPills = listOf(
            TouchAreaMode.LEFT_SIDE to "Esq.",
            TouchAreaMode.FULL_SCREEN to "Tudo",
            TouchAreaMode.RIGHT_SIDE to "Dir.",
            TouchAreaMode.FOCUS_CIRCLE to "Foco"
        )
        areaPills.forEachIndexed { idx, (mode, label) ->
            val btn = TextView(context).apply {
                text = label
                gravity = Gravity.CENTER
                maxLines = 1
                setSingleLine(true)
                setTextColor(COL_TEXT_DIM)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f)
                typeface = spaceFont ?: Typeface.DEFAULT_BOLD
                setTypeface(typeface, Typeface.BOLD)
                setPadding(dp(2), dp(5), dp(2), dp(5))
                setOnClickListener {
                    if (!draftSensiEnabled || !it.isEnabled) return@setOnClickListener
                    performHapticIfEnabled(this)
                    draftTouchAreaMode = mode
                    updateDraftSensiUi()
                }
            }
            touchAreaButtons[mode] = btn
            areaRow.addView(btn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (idx < areaPills.lastIndex) marginEnd = dp(3)
            })
        }
        centerCol.addView(areaRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(5) })

        val readoutTv = TextView(context).apply {
            text = "DIR. · Y 2.30 · X 2.61"
            gravity = Gravity.CENTER
            maxLines = 1
            setSingleLine(true)
            setTextColor(COL_TEXT_DIM)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f)
            typeface = monoFont ?: Typeface.MONOSPACE
            letterSpacing = 0.03f
            setPadding(0, dp(2), 0, dp(6))
        }
        sensiReadoutTv = readoutTv
        centerCol.addView(readoutTv)

        val bottomBtnsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val cancelBtn = TextView(context).apply {
            text = "CANCELAR"
            gravity = Gravity.CENTER
            maxLines = 1
            setSingleLine(true)
            setTextColor(COL_TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            typeface = spaceFont ?: Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
            letterSpacing = 0.04f
            setPadding(dp(4), dp(9), dp(4), dp(9))
            background = roundedRect(0xFF171A2B.toInt(), 0xFF475569.toInt(), radiusDp = 8, strokeDp = 1f)
            setOnClickListener {
                performHapticIfEnabled(this)
                onCloseScreen()
            }
        }
        val saveBtn = TextView(context).apply {
            text = "✓  SALVAR"
            gravity = Gravity.CENTER
            maxLines = 1
            setSingleLine(true)
            setTextColor(0xFF130F22.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            typeface = spaceFont ?: Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
            letterSpacing = 0.04f
            setPadding(dp(4), dp(9), dp(4), dp(9))
            background = roundedRect(COL_VIOLET, COL_VIOLET, radiusDp = 8, strokeDp = 0f)
            setOnClickListener {
                performHapticIfEnabled(this)
                onSaveSensiConfig(
                    draftSensiEnabled,
                    draftSensiAccel,
                    draftTouchAreaMode,
                    draftSensiX,
                    draftSensiY,
                    draftSensiCurveMode
                )
                onCloseScreen()
            }
        }
        bottomBtnsRow.addView(cancelBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })
        bottomBtnsRow.addView(saveBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        centerCol.addView(bottomBtnsRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        // ── RIGHT COLUMN: Sensi Y (0.50..5.00), Sensi X (0.50..5.00), Área de foco ──
        val rightCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }

        fun addAxisBlock(
            axisTag: String,
            axisTitle: String,
            initialVal: Float,
            onValChanged: (Float) -> Unit
        ): Triple<LinearLayout, TextView, NexoraDragStepperSlider> {
            val topRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(2), 0, dp(3))
            }
            val badge = TextView(context).apply {
                text = axisTag
                gravity = Gravity.CENTER
                setTextColor(COL_VIOLET)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
                typeface = monoFont ?: Typeface.MONOSPACE
                setTypeface(typeface, Typeface.BOLD)
                background = roundedRect(0xFF211B36.toInt(), 0xFF6D5CC4.toInt(), radiusDp = 4, strokeDp = 1f)
            }
            val titleTv = TextView(context).apply {
                text = axisTitle
                maxLines = 1
                setSingleLine(true)
                setTextColor(COL_TEXT)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                typeface = spaceFont ?: Typeface.DEFAULT_BOLD
                setTypeface(typeface, Typeface.BOLD)
            }
            val valTv = TextView(context).apply {
                text = String.format(Locale.US, "%.2f", initialVal.coerceIn(0.5f, 5.0f))
                maxLines = 1
                setSingleLine(true)
                setTextColor(COL_TEXT)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = monoFont ?: Typeface.MONOSPACE
                setTypeface(typeface, Typeface.BOLD)
            }
            topRow.addView(badge, LinearLayout.LayoutParams(dp(17), dp(17)).apply { marginEnd = dp(6) })
            topRow.addView(titleTv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            topRow.addView(valTv)
            rightCol.addView(topRow)

            val initProg = (initialVal.coerceIn(0.5f, 5.0f) * 100f).roundToInt().coerceIn(50, 500)
            val slider = NexoraDragStepperSlider(
                context = context,
                minValue = 50,
                maxValue = 500,
                stepSize = 10,
                initialValue = initProg,
                onValueChanged = { hundredths ->
                    if (!draftSensiEnabled) return@NexoraDragStepperSlider
                    val v = (hundredths / 100f).coerceIn(0.5f, 5.0f)
                    onValChanged(v)
                }
            )
            rightCol.addView(slider, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(28)
            ).apply { bottomMargin = dp(4) })
            return Triple(topRow, valTv, slider)
        }

        val (yHdr, yTv, ySlider) = addAxisBlock("Y", "Sensi Y", draftSensiY) { newY ->
            draftSensiY = newY
            updateDraftSensiUi()
        }
        sensiYHeaderRow = yHdr
        sensiYReadoutTv = yTv
        sensiYStepperSlider = ySlider

        val (xHdr, xTv, xSlider) = addAxisBlock("X", "Sensi X", draftSensiX) { newX ->
            draftSensiX = newX
            updateDraftSensiUi()
        }
        sensiXHeaderRow = xHdr
        sensiXReadoutTv = xTv
        sensiXStepperSlider = xSlider

        val focusCard = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(7), dp(6), dp(7), dp(6))
            background = roundedRect(0xFF171A2B.toInt(), 0xFF302A46.toInt(), radiusDp = 10, strokeDp = 1f)
            setOnClickListener {
                if (!draftSensiEnabled || !it.isEnabled) return@setOnClickListener
                performHapticIfEnabled(this)
                draftTouchAreaMode = TouchAreaMode.FOCUS_CIRCLE
                updateDraftSensiUi()
                onSaveSensiConfig(
                    draftSensiEnabled,
                    draftSensiAccel,
                    draftTouchAreaMode,
                    draftSensiX,
                    draftSensiY,
                    draftSensiCurveMode
                )
                onCloseScreen()
                onOpenFocusAreaPanel()
            }
        }
        val focusIcon = TextView(context).apply {
            text = "◎"
            gravity = Gravity.CENTER
            setTextColor(COL_VIOLET)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            background = roundedRect(0xFF211B36.toInt(), 0xFF5A4BA0.toInt(), radiusDp = 12, strokeDp = 1f)
        }
        focusCard.addView(focusIcon, LinearLayout.LayoutParams(dp(24), dp(24)).apply { marginEnd = dp(6) })

        val focusStack = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        focusStack.addView(TextView(context).apply {
            text = "Área de foco"
            maxLines = 1
            setSingleLine(true)
            setTextColor(COL_TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = spaceFont ?: Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
        })
        focusStack.addView(TextView(context).apply {
            text = "Posição e tamanho"
            setTextColor(COL_TEXT_DIM)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 7.8f)
            maxLines = 1
            setSingleLine(true)
            ellipsize = android.text.TextUtils.TruncateAt.END
            typeface = bodyFont ?: Typeface.DEFAULT
        })
        focusCard.addView(focusStack, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(4) })
        focusCard.addView(TextView(context).apply {
            text = "›"
            setTextColor(COL_VIOLET)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = Typeface.DEFAULT_BOLD
        })
        sensiFocusCardView = focusCard
        rightCol.addView(focusCard, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        if (isLandscape) {
            root.addView(leftCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.04f).apply { marginEnd = dp(8) })
            root.addView(centerCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.02f).apply { marginEnd = dp(8) })
            root.addView(rightCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.98f))
        } else {
            root.addView(leftCol, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
            root.addView(centerCol, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
            root.addView(rightCol, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        return root
    }

    private fun updateDraftSensiUi() {
        val state = FloatingOverlayBus.state.value
        val funcsEnabled = draftSensiEnabled
        sensiEnableSwitch?.setChecked(draftSensiEnabled, notify = false)
        sensiAccelSwitch?.setChecked(draftSensiAccel, notify = false)

        sensiAccelCardView?.apply {
            isEnabled = funcsEnabled
            isClickable = funcsEnabled
            alpha = if (funcsEnabled) 1.0f else 0.40f
        }
        sensiAccelSwitch?.apply {
            isEnabled = funcsEnabled
            isClickable = funcsEnabled
        }

        sensiCurveMiniView?.apply {
            curveMode = draftSensiCurveMode
            midGainX = com.example.engine.NexoraTouchEngineApi.deriveCoherentMidGain(draftSensiX, draftSensiCurveMode)
            midGainY = com.example.engine.NexoraTouchEngineApi.deriveCoherentMidGain(draftSensiY, draftSensiCurveMode)
            peakGainX = draftSensiX
            peakGainY = draftSensiY
            accelerationEnabled = draftSensiAccel
            alpha = if (funcsEnabled) 1.0f else 0.40f
        }
        sensiCurveButtons.forEach { (mode, tv) ->
            val selected = funcsEnabled && mode == draftSensiCurveMode
            tv.isEnabled = funcsEnabled
            tv.isClickable = funcsEnabled
            tv.alpha = if (funcsEnabled) 1.0f else 0.40f
            applyPillStyleIfChanged(
                tv = tv,
                stateKey = "curve_${funcsEnabled}:$selected",
                fillColor = if (selected) COL_VIOLET else 0xFF171A2B.toInt(),
                strokeColor = if (selected) COL_VIOLET else 0xFF283548.toInt(),
                textColor = if (selected) 0xFF130F22.toInt() else COL_TEXT_DIM,
                radiusDp = 6
            )
        }

        sensiZonePreviewView?.apply {
            areaMode = draftTouchAreaMode
            focusXPercent = state.focusCircleXPercent
            focusYPercent = state.focusCircleYPercent
            focusSizeDp = state.focusCircleSizeDp
            alpha = if (funcsEnabled) 1.0f else 0.40f
        }

        touchAreaButtons.forEach { (mode, tv) ->
            val selected = funcsEnabled && mode == draftTouchAreaMode
            tv.isEnabled = funcsEnabled
            tv.isClickable = funcsEnabled
            tv.alpha = if (funcsEnabled) 1.0f else 0.40f
            applyPillStyleIfChanged(
                tv = tv,
                stateKey = "${funcsEnabled}:$selected",
                fillColor = if (selected) COL_VIOLET else 0xFF171A2B.toInt(),
                strokeColor = if (selected) COL_VIOLET else 0xFF283548.toInt(),
                textColor = if (selected) 0xFF130F22.toInt() else COL_TEXT_DIM,
                radiusDp = 8
            )
        }

        val zoneLabel = when (draftTouchAreaMode) {
            TouchAreaMode.LEFT_SIDE -> "ESQ."
            TouchAreaMode.FULL_SCREEN -> "TUDO"
            TouchAreaMode.RIGHT_SIDE -> "DIR."
            TouchAreaMode.FOCUS_CIRCLE -> "FOCO"
        }
        val yStr = String.format(Locale.US, "%.2f", draftSensiY.coerceIn(0.5f, 5.0f))
        val xStr = String.format(Locale.US, "%.2f", draftSensiX.coerceIn(0.5f, 5.0f))
        sensiReadoutTv?.text = if (funcsEnabled) {
            "$zoneLabel · Y $yStr · X $xStr"
        } else {
            "SENSI DESATIVADA"
        }
        sensiReadoutTv?.alpha = if (funcsEnabled) 1.0f else 0.55f
        sensiYReadoutTv?.text = yStr
        sensiXReadoutTv?.text = xStr
        sensiYHeaderRow?.alpha = if (funcsEnabled) 1.0f else 0.40f
        sensiXHeaderRow?.alpha = if (funcsEnabled) 1.0f else 0.40f
        sensiYStepperSlider?.apply {
            isEnabled = funcsEnabled
            alpha = if (funcsEnabled) 1.0f else 0.40f
            currentValue = (draftSensiY.coerceIn(0.5f, 5.0f) * 100f).roundToInt().coerceIn(50, 500)
        }
        sensiXStepperSlider?.apply {
            isEnabled = funcsEnabled
            alpha = if (funcsEnabled) 1.0f else 0.40f
            currentValue = (draftSensiX.coerceIn(0.5f, 5.0f) * 100f).roundToInt().coerceIn(50, 500)
        }

        val focusSelected = funcsEnabled && draftTouchAreaMode == TouchAreaMode.FOCUS_CIRCLE
        sensiFocusCardView?.let { card ->
            card.isEnabled = funcsEnabled
            card.isClickable = funcsEnabled
            card.alpha = if (funcsEnabled) 1.0f else 0.40f
            if (card.tag != focusSelected) {
                card.tag = focusSelected
                card.background = roundedRect(
                    if (focusSelected) 0xFF220E1E.toInt() else 0xFF171A2B.toInt(),
                    if (focusSelected) COL_VIOLET else 0xFF302A46.toInt(),
                    radiusDp = 10,
                    strokeDp = 1f
                )
            }
        }
    }

    private fun buildGraphicsSection(): LinearLayout {
        val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

        col.addView(sectionLabel("Perfil Rápido (Fórum: Baixo / Massinha / Ultra)"))
        val presetRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(3), 0, dp(6))
        }
        gfxPresetButtons.clear()
        val gfxPresets = listOf(
            "ULTRA_BAIXO" to "Massinha",
            "BAIXO" to "Baixo",
            "EQUILIBRADO" to "Equil.",
            "ALTO" to "Alto",
            "ULTRA_MAX" to "Ultra"
        )
        gfxPresets.forEachIndexed { idx, (key, label) ->
            val btn = TextView(context).apply {
                text = label
                gravity = Gravity.CENTER
                setPadding(dp(4), dp(9), dp(4), dp(9))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                typeface = spaceFont ?: Typeface.DEFAULT_BOLD
                setTypeface(typeface, Typeface.BOLD)
                setOnClickListener {
                    performHapticIfEnabled(this)
                    onSelectGraphicsPreset(key)
                }
            }
            gfxPresetButtons[key] = btn
            presetRow.addView(btn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (idx < gfxPresets.lastIndex) marginEnd = dp(4)
            })
        }
        col.addView(presetRow)

        col.addView(sectionLabel("Escala de Renderização"))
        val graphicsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(3), 0, dp(6))
        }
        graphicsScaleButtons.clear()
        listOf(
            100 to "100%",
            80 to "80%",
            65 to "65%",
            50 to "50%",
            40 to "40%",
            30 to "30%"
        ).forEachIndexed { idx, (pct, label) ->
            val btn = TextView(context).apply {
                text = label
                gravity = Gravity.CENTER
                setPadding(dp(5), dp(9), dp(5), dp(9))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                typeface = monoFont ?: Typeface.MONOSPACE
                setTypeface(typeface, Typeface.BOLD)
                setOnClickListener {
                    performHapticIfEnabled(this)
                    onSelectReducedGraphics(pct / 100f)
                }
            }
            graphicsScaleButtons[pct] = btn
            graphicsRow.addView(btn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (idx < 5) marginEnd = dp(4)
            })
        }
        col.addView(graphicsRow)

        col.addView(sectionLabel("Qualidade de Texturas (LOD Bias)"))
        val lodRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(3), 0, dp(6))
        }
        lodBiasButtons.clear()
        listOf(
            40 to "+4 Mass.",
            20 to "+2 Baixo",
            0 to "0 Padrão",
            -10 to "-1 Nítido",
            -20 to "-2 Ultra"
        ).forEachIndexed { idx, (tenths, label) ->
            val btn = TextView(context).apply {
                text = label
                gravity = Gravity.CENTER
                setPadding(dp(3), dp(8), dp(3), dp(8))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
                typeface = monoFont ?: Typeface.MONOSPACE
                setTypeface(typeface, Typeface.BOLD)
                setOnClickListener {
                    performHapticIfEnabled(this)
                    onChangeLodBias(tenths / 10f)
                }
            }
            lodBiasButtons[tenths] = btn
            lodRow.addView(btn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (idx < 4) marginEnd = dp(4)
            })
        }
        col.addView(lodRow)

        col.addView(sectionLabel("Driver GPU"))
        val driverRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(3), 0, dp(6))
        }
        gpuDriverButtons.clear()
        listOf(
            "DEFAULT" to "Padrão",
            "ANGLE_VULKAN" to "ANGLE",
            "GAME_DRIVER" to "GameDrv",
            "SKIAVK" to "SkiaVK"
        ).forEachIndexed { idx, (key, label) ->
            val btn = TextView(context).apply {
                text = label
                gravity = Gravity.CENTER
                setPadding(dp(4), dp(8), dp(4), dp(8))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
                typeface = monoFont ?: Typeface.MONOSPACE
                setTypeface(typeface, Typeface.BOLD)
                setOnClickListener {
                    performHapticIfEnabled(this)
                    onSelectGpuDriver(key)
                }
            }
            gpuDriverButtons[key] = btn
            driverRow.addView(btn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (idx < 3) marginEnd = dp(4)
            })
        }
        col.addView(driverRow)

        col.addView(sectionLabel("Modo de Cor & Saturação"))
        val colorModeRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(3), 0, dp(6))
        }
        colorModeButtons.clear()
        listOf(
            "NATURAL" to "Natural",
            "VIVID" to "Vívido",
            "HIGH_CONTRAST" to "Contraste"
        ).forEachIndexed { idx, (key, label) ->
            val btn = TextView(context).apply {
                text = label
                gravity = Gravity.CENTER
                setPadding(dp(4), dp(8), dp(4), dp(8))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
                typeface = spaceFont ?: Typeface.DEFAULT_BOLD
                setTypeface(typeface, Typeface.BOLD)
                setOnClickListener {
                    performHapticIfEnabled(this)
                    onSelectColorMode(key)
                }
            }
            colorModeButtons[key] = btn
            colorModeRow.addView(btn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (idx < 2) marginEnd = dp(4)
            })
        }
        col.addView(colorModeRow)

        msaa4xPill = addToggleRow(col, "MSAA 4x (Anti-Aliasing)", false) {
            onToggleMsaa4x(!FloatingOverlayBus.state.value.msaa4x)
        }
        disableVsyncPill = addToggleRow(col, "Desativar VSync (Menor Input Lag)", false) {
            onToggleVsync(!FloatingOverlayBus.state.value.disableVsync)
        }
        crispPixelsPill = addToggleRow(col, "Pixels Nítidos (Blocos)", true) {
            onToggleCrispPixels(!FloatingOverlayBus.state.value.texturaCrispPixels)
        }
        steppedDistPill = addToggleRow(col, "Distância em Degraus", false) {
            onToggleSteppedDistance(!FloatingOverlayBus.state.value.texturaSteppedDistance)
        }
        preserveSensiPill = addToggleRow(col, "Preservar Sensi & HUD", true) {
            onTogglePreserveSensiHud(!FloatingOverlayBus.state.value.texturaPreserveSensiAndHud)
        }
        forceGpuPill = addToggleRow(col, "Forçar GPU (ANGLE/Vulkan)", false) {
            onToggleForceGpu(!FloatingOverlayBus.state.value.texturaForceGpu)
        }

        graphicsMotorBannerTv = TextView(context).apply {
            text = "⚡ Motor Gráfico Nativo (C++): Em espera"
            gravity = Gravity.CENTER_VERTICAL
            setTextColor(COL_TEXT_DIM)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            typeface = monoFont ?: Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(8), dp(6), dp(8), dp(6))
            background = roundedRect(COL_CARD, COL_BORDER, radiusDp = 8, strokeDp = 1f)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        col.addView(graphicsMotorBannerTv, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(4); bottomMargin = dp(4) })

        val resetGfxBtn = TextView(context).apply {
            text = "↺  Restaurar Gráficos Padrão"
            gravity = Gravity.CENTER
            setTextColor(COL_TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = spaceFont ?: Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(8), dp(7), dp(8), dp(7))
            background = roundedRect(COL_CARD, COL_BORDER, radiusDp = 9, strokeDp = 1f)
            setOnClickListener {
                performHapticIfEnabled(this)
                onResetGraphics()
            }
        }
        col.addView(resetGfxBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(4) })

        val btnRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(2), 0, 0)
        }
        shizukuAuthBtn = TextView(context).apply {
            text = "🔓 SHIZUKU-NEXT"
            gravity = Gravity.CENTER
            setTextColor(COL_AMBER)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = spaceFont ?: Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(6), dp(8), dp(6), dp(8))
            background = roundedRect(0x22FFB020, COL_AMBER, radiusDp = 9, strokeDp = 1f)
            setOnClickListener {
                performHapticIfEnabled(this)
                onRequestShizukuPermission()
            }
        }
        val editorBtn = TextView(context).apply {
            text = "🎨 EDITOR VISUAL"
            gravity = Gravity.CENTER
            setTextColor(0xFF130F22.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = spaceFont ?: Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(6), dp(8), dp(6), dp(8))
            background = roundedRect(COL_VIOLET, COL_VIOLET, radiusDp = 9, strokeDp = 0f)
            setOnClickListener {
                performHapticIfEnabled(this)
                onOpenTexturaEditor()
            }
        }
        btnRow.addView(shizukuAuthBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })
        btnRow.addView(editorBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.1f))
        col.addView(btnRow)
        return col
    }

    private fun buildCrosshairSection(): LinearLayout {
        val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        crosshairPill = addToggleRow(col, "Mira Tática na Tela", false) {
            onToggleCrosshair(!FloatingOverlayBus.state.value.crosshairEnabled)
        }

        col.addView(sectionLabel("Formato"))
        val styleRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(3), 0, dp(6))
        }
        styleButtons.clear()
        CrosshairStyle.entries.forEachIndexed { idx, style ->
            val btn = TextView(context).apply {
                text = style.label
                gravity = Gravity.CENTER
                setPadding(dp(4), dp(7), dp(4), dp(7))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setOnClickListener {
                    performHapticIfEnabled(this)
                    onSelectCrosshairStyle(style)
                }
            }
            styleButtons[style] = btn
            styleRow.addView(btn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (idx < CrosshairStyle.entries.lastIndex) marginEnd = dp(4)
            })
        }
        col.addView(styleRow)

        col.addView(sectionLabel("Cor"))
        val colorRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(3), 0, dp(6))
        }
        colorButtons.clear()
        CrosshairColorOption.entries.forEachIndexed { idx, opt ->
            val btn = TextView(context).apply {
                text = opt.label
                gravity = Gravity.CENTER
                setPadding(dp(4), dp(7), dp(4), dp(7))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setOnClickListener {
                    performHapticIfEnabled(this)
                    onSelectCrosshairColor(opt)
                }
            }
            colorButtons[opt] = btn
            colorRow.addView(btn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (idx < CrosshairColorOption.entries.lastIndex) marginEnd = dp(4)
            })
        }
        col.addView(colorRow)

        col.addView(sectionLabel("Tamanho"))
        val sizeBar = SeekBar(context).apply {
            max = 28
            progress = 10
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (fromUser) onChangeCrosshairSize((12 + progress).toFloat())
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        col.addView(sizeBar)
        return col
    }

    private fun buildAjustesSection(): LinearLayout {
        val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        col.addView(sectionLabel("Modo de Desempenho"))
        val modeRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(4), 0, dp(8))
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
                setOnClickListener {
                    performHapticIfEnabled(this)
                    onSetPerformanceMode(mode)
                }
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
        return col
    }

    private fun buildMonitorSection(): LinearLayout {
        val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        monitorReadoutTv = TextView(context).apply {
            text = "FPS: 60 • TEMP: --°C • PING: -- ms • RAM: --% • CPU: --%"
            setTextColor(COL_VIOLET_GLOW)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = monoFont ?: Typeface.MONOSPACE
            setPadding(dp(8), dp(8), dp(8), dp(8))
            background = roundedRect(COL_CARD, COL_BORDER, radiusDp = 10, strokeDp = 1f)
        }
        col.addView(monitorReadoutTv, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(6) })

        statusBannerTv = TextView(context).apply {
            text = "Sistema pronto para partida."
            setTextColor(COL_MINT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = monoFont ?: Typeface.MONOSPACE
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = roundedRect(0x2234D399, COL_MINT, radiusDp = 10, strokeDp = 1f)
        }
        col.addView(statusBannerTv)
        return col
    }

    private fun buildAudioSection(): LinearLayout {
        val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        col.addView(sectionLabel("Perfil de Equalização"))
        val presetRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(4), 0, dp(8))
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
                setOnClickListener {
                    performHapticIfEnabled(this)
                    onSelectAudioPreset(preset)
                }
            }
            presetButtons[preset] = btn
            presetRow.addView(btn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (idx < presets.lastIndex) marginEnd = dp(6)
            })
        }
        col.addView(presetRow)

        val testBtn = TextView(context).apply {
            text = "🔊 TESTAR SOM DE PASSOS"
            gravity = Gravity.CENTER
            setTextColor(0xFF130F22.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = spaceFont ?: Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(10), dp(9), dp(10), dp(9))
            background = roundedRect(COL_VIOLET, COL_VIOLET, radiusDp = 10, strokeDp = 0f)
            setOnClickListener {
                performHapticIfEnabled(this)
                onPlayTestAudio()
            }
        }
        col.addView(testBtn)
        return col
    }

    fun isSensiScreenOpen(): Boolean = sensiScreenRoot?.visibility == View.VISIBLE

    fun closeSensiScreen(restoreMain: Boolean = true) {
        val wasOpen = sensiScreenRoot?.visibility == View.VISIBLE
        sensiScreenRoot?.visibility = View.GONE
        mainMenuRoot?.visibility = if (restoreMain) View.VISIBLE else View.GONE
        if (wasOpen) {
            onSensiScreenVisibilityChanged(false)
        }
        refreshHexActiveStates(FloatingOverlayBus.state.value)
    }

    private fun showSensiScreen() {
        toggleDrawer(null)
        val cur = FloatingOverlayBus.state.value
        draftSensiEnabled = cur.sensiEnabled
        draftSensiAccel = cur.sensiAcceleration
        draftTouchAreaMode = cur.touchAreaMode
        draftSensiX = cur.sensiX.coerceIn(0.5f, 5.0f)
        draftSensiY = cur.sensiY.coerceIn(0.5f, 5.0f)
        draftSensiCurveMode = cur.sensiCurveMode
        updateDraftSensiUi()
        mainMenuRoot?.visibility = View.GONE
        sensiScreenRoot?.visibility = View.VISIBLE
        onSensiScreenVisibilityChanged(true)
        refreshHexActiveStates(FloatingOverlayBus.state.value)
    }

    private fun toggleDrawer(target: HudDrawerSection?) {
        if (!::drawerContainer.isInitialized) return
        val next = if (target == null || activeDrawer == target) null else target
        activeDrawer = next
        if (next == null) {
            drawerContainer.visibility = View.GONE
        } else {
            drawerTitleTv.text = next.title
            drawerSections.forEach { (sec, view) ->
                view.visibility = if (sec == next) View.VISIBLE else View.GONE
            }
            drawerContainer.visibility = View.VISIBLE
        }
        refreshHexActiveStates(FloatingOverlayBus.state.value)
    }

    fun createResolutionScalePanel(): View {
        val resController = FloatingResolutionScaleController(
            context = context,
            spaceFont = spaceFont,
            monoFont = monoFont,
            bodyFont = bodyFont,
            onPanelDrag = onResolutionPanelMove,
            onRequestFocusable = { focusable -> onSetResolutionPanelFocusable(focusable) },
            onSaveResolution = { w, h, dpi, rec, preset ->
                onApplyResolutionScale(w, h, dpi, rec, preset)
            },
            onCancelResolution = onCancelResolutionScale,
            onResetResolution = onResetResolutionScale
        )
        resolutionController = resController
        pendingResolutionState?.let { saved ->
            val dm = context.resources.displayMetrics
            resController.syncResolutionState(saved, dm.widthPixels, dm.heightPixels, dm.densityDpi)
        }
        return resController.rootView
    }

    fun syncResolutionState(state: SavedResolutionState, currentW: Int, currentH: Int, currentDpi: Int) {
        pendingResolutionState = state
        resolutionController?.syncResolutionState(state, currentW, currentH, currentDpi)
    }

    fun updateTelemetry(telemetry: DeviceTelemetry, liveFps: Int, boostMessage: String?) {
        if (::clockTv.isInitialized) {
            clockTv.text = "◆  ${timeFormat.format(Date())}  ◆"
        }
        if (::fpsGaugeView.isInitialized) {
            fpsGaugeView.maxRefreshHz = telemetry.displayRefreshRateHz
            fpsGaugeView.currentFps = liveFps
            ramBarView.percent = telemetry.ramUsagePercent
            cpuBarView.percent = telemetry.cpuLoadPercent
        }
        val hzOverride = FloatingOverlayBus.state.value.sessionHzOverride
        val hzLabel = "${if (hzOverride > 0) hzOverride else telemetry.displayRefreshRateHz}"
        hexButtons[NexoraHexIcon.TAXA_HZ]?.badgeText = hzLabel
        hexButtons[NexoraHexIcon.HZ_RATE]?.badgeText = hzLabel

        if (::monitorReadoutTv.isInitialized) {
            val pingTxt = telemetry.lastPingMs?.let { "${it}ms" } ?: "--"
            monitorReadoutTv.text =
                "FPS: $liveFps • ${telemetry.displayRefreshRateHz}Hz • TEMP: ${String.format("%.1f°C", telemetry.batteryTempCelsius)} • PING: $pingTxt • RAM: ${telemetry.ramUsagePercent}% • CPU: ${telemetry.cpuLoadPercent}%"
        }
        if (::statusBannerTv.isInitialized && boostMessage != null) {
            statusBannerTv.text = boostMessage
        }
    }

    fun syncState(state: FloatingOverlayState, brightnessRatio: Float, volumeRatio: Float) {
        menuVibrationEnabled = state.overlayMenuVibration
        if (::bubbleCircleView.isInitialized) {
            bubbleCircleView.scalePercent = state.overlayBubbleScale
            bubbleCircleView.opacityPercent = state.overlayBubbleOpacity
            bubbleCircleView.isRecordingActive = state.isRecordingScreen
        }
        if (::brightnessSlider.isInitialized) {
            brightnessSlider.progress = (brightnessRatio * 100f).roundToInt()
        }
        if (::volumeSlider.isInitialized) {
            volumeSlider.progress = (volumeRatio * 100f).roundToInt()
        }

        refreshHexActiveStates(state)

        modeButtons.forEach { (mode, tv) ->
            val selected = mode == state.performanceMode
            applyPillStyleIfChanged(
                tv = tv,
                stateKey = selected,
                fillColor = if (selected) COL_CARD_ACTIVE else COL_CARD,
                strokeColor = if (selected) COL_VIOLET else COL_BORDER,
                textColor = if (selected) COL_VIOLET_GLOW else COL_TEXT_DIM,
                radiusDp = 10
            )
        }

        if (::touchBoostPill.isInitialized) updateTogglePill(touchBoostPill, state.touchBoostEnabled)
        if (::focusModePill.isInitialized) updateTogglePill(focusModePill, state.focusModeEnabled)
        if (::crosshairPill.isInitialized) updateTogglePill(crosshairPill, state.crosshairEnabled)
        if (::msaa4xPill.isInitialized) updateTogglePill(msaa4xPill, state.msaa4x)
        if (::disableVsyncPill.isInitialized) updateTogglePill(disableVsyncPill, state.disableVsync)
        if (::crispPixelsPill.isInitialized) updateTogglePill(crispPixelsPill, state.texturaCrispPixels)
        if (::steppedDistPill.isInitialized) updateTogglePill(steppedDistPill, state.texturaSteppedDistance)
        if (::preserveSensiPill.isInitialized) updateTogglePill(preserveSensiPill, state.texturaPreserveSensiAndHud)
        if (::forceGpuPill.isInitialized) updateTogglePill(forceGpuPill, state.texturaForceGpu)

        styleButtons.forEach { (style, tv) ->
            val selected = style == state.crosshairStyle
            applyPillStyleIfChanged(
                tv = tv,
                stateKey = selected,
                fillColor = if (selected) COL_CARD_ACTIVE else COL_CARD,
                strokeColor = if (selected) COL_VIOLET else COL_BORDER,
                textColor = if (selected) COL_VIOLET_GLOW else COL_TEXT_DIM,
                radiusDp = 9
            )
        }

        colorButtons.forEach { (opt, tv) ->
            val selected = opt == state.crosshairColor
            applyPillStyleIfChanged(
                tv = tv,
                stateKey = selected,
                fillColor = if (selected) COL_CARD_ACTIVE else COL_CARD,
                strokeColor = if (selected) opt.colorInt else COL_BORDER,
                textColor = if (selected) opt.colorInt else COL_TEXT_DIM,
                radiusDp = 9
            )
        }

        presetButtons.forEach { (preset, tv) ->
            val selected = preset.label == state.audioPresetLabel
            applyPillStyleIfChanged(
                tv = tv,
                stateKey = selected,
                fillColor = if (selected) COL_CARD_ACTIVE else COL_CARD,
                strokeColor = if (selected) COL_VIOLET else COL_BORDER,
                textColor = if (selected) COL_VIOLET_GLOW else COL_TEXT_DIM,
                radiusDp = 9
            )
        }

        val shizukuStatus = com.example.shizuku.ShizukuBridge.status.value
        val shizukuReady = shizukuStatus.isReady

        if (::shizukuAuthBtn.isInitialized) {
            val authTag = if (shizukuReady) "READY:${shizukuStatus.uidLabel}" else "LOCKED"
            if (shizukuAuthBtn.tag != authTag) {
                shizukuAuthBtn.tag = authTag
                if (shizukuReady) {
                    shizukuAuthBtn.text = "✓ SHIZUKU-NEXT (${shizukuStatus.uidLabel})"
                    shizukuAuthBtn.setTextColor(COL_MINT)
                    shizukuAuthBtn.background = roundedRect(0x2234D399, COL_MINT, radiusDp = 10, strokeDp = 1f)
                } else {
                    shizukuAuthBtn.text = "🔓 SHIZUKU-NEXT (SENSI 5X + GPU)"
                    shizukuAuthBtn.setTextColor(COL_AMBER)
                    shizukuAuthBtn.background = roundedRect(0x22FBBF24, COL_AMBER, radiusDp = 10, strokeDp = 1f)
                }
            }
        }

        if (::graphicsMotorBannerTv.isInitialized) {
            val gfxTag = when {
                !shizukuReady -> "LOCKED"
                shizukuStatus.isGraphicsMotorActive -> "ACTIVE:${shizukuStatus.nativeGraphicsMotorStatus}"
                else -> "STANDBY:${shizukuStatus.nativeGraphicsMotorStatus}"
            }
            if (graphicsMotorBannerTv.tag != gfxTag) {
                graphicsMotorBannerTv.tag = gfxTag
                when {
                    !shizukuReady -> {
                        graphicsMotorBannerTv.text = "⚡ Motor Gráfico C++: Conecte o Shizuku-Next"
                        graphicsMotorBannerTv.setTextColor(COL_AMBER)
                        graphicsMotorBannerTv.background = roundedRect(0x18FBBF24, COL_AMBER, radiusDp = 8, strokeDp = 1f)
                    }
                    shizukuStatus.isGraphicsMotorActive -> {
                        graphicsMotorBannerTv.text = "⚡ Motor Gráfico C++: ${shizukuStatus.nativeGraphicsMotorStatus}"
                        graphicsMotorBannerTv.setTextColor(COL_MINT)
                        graphicsMotorBannerTv.background = roundedRect(0x1E34D399, COL_MINT, radiusDp = 8, strokeDp = 1f)
                    }
                    else -> {
                        graphicsMotorBannerTv.text = "⚡ Motor Gráfico C++: Em espera (Padrão)"
                        graphicsMotorBannerTv.setTextColor(COL_TEXT_DIM)
                        graphicsMotorBannerTv.background = roundedRect(COL_CARD, COL_BORDER, radiusDp = 8, strokeDp = 1f)
                    }
                }
            }
        }

        gfxPresetButtons.forEach { (key, tv) ->
            val selected = key == state.graphicsPreset
            applyPillStyleIfChanged(
                tv = tv,
                stateKey = selected,
                fillColor = if (selected) COL_CARD_ACTIVE else COL_CARD,
                strokeColor = if (selected) COL_VIOLET else COL_BORDER,
                textColor = if (selected) COL_VIOLET_GLOW else COL_TEXT_DIM,
                radiusDp = 9
            )
        }

        val currentScalePct = (state.reducedGraphicsScale * 100f).roundToInt()
        graphicsScaleButtons.forEach { (pct, tv) ->
            val selected = abs(currentScalePct - pct) <= 4
            applyPillStyleIfChanged(
                tv = tv,
                stateKey = selected,
                fillColor = if (selected) COL_CARD_ACTIVE else COL_CARD,
                strokeColor = if (selected) COL_VIOLET else COL_BORDER,
                textColor = if (selected) COL_VIOLET_GLOW else COL_TEXT_DIM,
                radiusDp = 9
            )
        }

        val currentLodTenths = (state.textureLodBias * 10f).roundToInt()
        lodBiasButtons.forEach { (tenths, tv) ->
            val selected = abs(currentLodTenths - tenths) <= 3
            applyPillStyleIfChanged(
                tv = tv,
                stateKey = selected,
                fillColor = if (selected) COL_CARD_ACTIVE else COL_CARD,
                strokeColor = if (selected) COL_VIOLET else COL_BORDER,
                textColor = if (selected) COL_VIOLET_GLOW else COL_TEXT_DIM,
                radiusDp = 9
            )
        }

        gpuDriverButtons.forEach { (driver, tv) ->
            val selected = driver == state.gpuDriverMode
            applyPillStyleIfChanged(
                tv = tv,
                stateKey = selected,
                fillColor = if (selected) COL_CARD_ACTIVE else COL_CARD,
                strokeColor = if (selected) COL_VIOLET else COL_BORDER,
                textColor = if (selected) COL_VIOLET_GLOW else COL_TEXT_DIM,
                radiusDp = 9
            )
        }

        colorModeButtons.forEach { (mode, tv) ->
            val selected = mode == state.colorMode
            applyPillStyleIfChanged(
                tv = tv,
                stateKey = selected,
                fillColor = if (selected) COL_CARD_ACTIVE else COL_CARD,
                strokeColor = if (selected) COL_VIOLET else COL_BORDER,
                textColor = if (selected) COL_VIOLET_GLOW else COL_TEXT_DIM,
                radiusDp = 9
            )
        }

        // Keep tactical preview synced with focus circle geometry when visible
        sensiZonePreviewView?.apply {
            focusXPercent = state.focusCircleXPercent
            focusYPercent = state.focusCircleYPercent
            focusSizeDp = state.focusCircleSizeDp
        }

        syncDragPanel(state)
    }

    fun createDragAdjustPanel(
        initialEnabled: Boolean,
        initialDragPercent: Int,
        initialSizeDp: Int,
        initialOpacity: Int
    ): View {
        val controller = buildNexoraDragAdjustPanel(
            context = context,
            spaceFont = spaceFont,
            monoFont = monoFont,
            bodyFont = bodyFont,
            initialEnabled = initialEnabled,
            initialDragPercent = initialDragPercent,
            initialCircleSizeDp = initialSizeDp,
            initialOpacityPercent = initialOpacity,
            onPanelDrag = onDragPanelMove,
            onToggleEnabled = onToggleDragEnabled,
            onDragPercentChanged = { pct ->
                val cur = FloatingOverlayBus.state.value
                onChangeDragCircleConfig(pct, cur.dragCircleSizeDp, cur.dragCircleOpacity)
            },
            onCircleSizeChanged = { sizeDp ->
                val cur = FloatingOverlayBus.state.value
                onChangeDragCircleConfig(cur.dragPercent, sizeDp, cur.dragCircleOpacity)
            },
            onOpacityChanged = { opacity ->
                val cur = FloatingOverlayBus.state.value
                onChangeDragCircleConfig(cur.dragPercent, cur.dragCircleSizeDp, opacity)
            },
            onClosePanel = onCloseDragAdjustPanel,
            onConfirmPanel = onConfirmDragAdjustPanel,
            onOpenMotorSettings = onOpenDragMotorSettings
        )
        dragPanelController = controller
        return controller.rootView
    }

    fun syncDragPanel(state: FloatingOverlayState) {
        val shizuku = com.example.shizuku.ShizukuBridge.status.value
        dragPanelController?.sync(
            dragEnabled = state.dragBoostEnabled,
            dragPercent = state.dragPercent,
            circleSizeDp = state.dragCircleSizeDp,
            opacityPercent = state.dragCircleOpacity,
            shizukuReady = shizuku.isReady,
            nativeMotorActive = shizuku.isNativeMotorActive,
            nativeMotorLabel = shizuku.nativeMotorStatus
        )
    }

    private fun refreshHexActiveStates(state: FloatingOverlayState) {
        hexButtons[NexoraHexIcon.MACRO]?.apply {
            isActive = state.macroEnabled || state.isMacroPanelOpen
            accentColor = COL_VIOLET
        }
        hexButtons[NexoraHexIcon.AJUSTES]?.apply {
            isActive = state.isOverlayAjustesOpen
            accentColor = COL_VIOLET
        }
        hexButtons[NexoraHexIcon.SENSI]?.apply {
            isActive = activeDrawer == HudDrawerSection.SENSI || (sensiScreenRoot?.visibility == View.VISIBLE)
            accentColor = COL_VIOLET
        }
        hexButtons[NexoraHexIcon.RESOLUCAO]?.apply {
            isActive = state.isResolutionPanelOpen
            accentColor = COL_VIOLET
        }
        hexButtons[NexoraHexIcon.SOM_JOGO]?.apply {
            isActive = state.isAudioPanelOpen
            accentColor = COL_VIOLET
        }
        hexButtons[NexoraHexIcon.DRAG]?.apply {
            isActive = state.dragBoostEnabled || state.isDragAdjustOpen
            accentColor = COL_VIOLET
        }
        hexButtons[NexoraHexIcon.STABLE_AIM]?.apply {
            isActive = state.stableAimEnabled || state.isStableAimPanelOpen
            accentColor = COL_VIOLET
        }
        hexButtons[NexoraHexIcon.TAXA_HZ]?.apply {
            isActive = state.sessionHzOverride > 0 || state.isHzPanelOpen
            accentColor = COL_VIOLET
        }
        hexButtons[NexoraHexIcon.GRAVAR]?.apply {
            isActive = state.isRecordingScreen
            accentColor = COL_CORAL
            badgeText = if (state.isRecordingScreen) {
                String.format(Locale.US, "%02d:%02d", state.recordingSeconds / 60, state.recordingSeconds % 60)
            } else {
                ""
            }
            cornerDotColor = if (state.isRecordingScreen) 0xFFFF3B5C.toInt() else 0
        }

        val gfxActive = activeDrawer == HudDrawerSection.GRAFICOS ||
            com.example.shizuku.ShizukuBridge.status.value.isGraphicsMotorActive ||
            state.graphicsPreset != "EQUILIBRADO" ||
            (state.reducedGraphicsScale * 100f).roundToInt() < 99 ||
            state.msaa4x ||
            state.texturaForceGpu ||
            state.disableVsync ||
            state.gpuDriverMode != "DEFAULT"

        landscapeGraphicsNavTv?.let { navTv ->
            val selected = activeDrawer == HudDrawerSection.GRAFICOS
            applyPillStyleIfChanged(
                tv = navTv,
                stateKey = "gfx_nav:$selected:$gfxActive",
                fillColor = if (selected || gfxActive) COL_CARD_ACTIVE else 0xFF272039.toInt(),
                strokeColor = if (selected) COL_VIOLET else if (gfxActive) 0x88B49AFF.toInt() else 0x554F4568,
                textColor = if (selected || gfxActive) COL_VIOLET_GLOW else COL_TEXT,
                radiusDp = 8,
                strokeDp = if (selected) 1.0f else 0.6f
            )
        }

        val scalePct = (state.reducedGraphicsScale * 100f).roundToInt().coerceIn(30, 100)
        val presetShort = when (state.graphicsPreset) {
            "ULTRA_BAIXO" -> "Mass."
            "BAIXO" -> "Baixo"
            "ALTO" -> "Alto"
            "ULTRA_MAX" -> "Ultra"
            else -> "Equil."
        }
        portraitGraphicsBadgeTv?.let { badgeTv ->
            badgeTv.text = "$presetShort · $scalePct%"
            applyPillStyleIfChanged(
                tv = badgeTv,
                stateKey = "gfx_badge:$gfxActive:${badgeTv.text}",
                fillColor = if (gfxActive) COL_CARD_ACTIVE else 0xFF1A1E2F.toInt(),
                strokeColor = if (gfxActive) COL_VIOLET else COL_BORDER,
                textColor = if (gfxActive) COL_VIOLET_GLOW else COL_TEXT_DIM,
                radiusDp = 8
            )
        }
        portraitGraphicsCard?.let { bar ->
            val drawerOpen = activeDrawer == HudDrawerSection.GRAFICOS
            val tagKey = "gfx_bar:$drawerOpen:$gfxActive"
            if (bar.tag != tagKey) {
                bar.tag = tagKey
                bar.background = roundedRect(
                    if (drawerOpen) COL_CARD_ACTIVE else COL_CARD,
                    if (drawerOpen || gfxActive) COL_VIOLET else COL_BORDER,
                    radiusDp = 12,
                    strokeDp = if (drawerOpen) 1.2f else 1f
                )
            }
        }
    }

    private fun addSensiSliderRow(
        parent: LinearLayout,
        title: String,
        accentColor: Int,
        initialValue: Float,
        minScale: Float = 0.5f,
        maxScale: Float = 5.0f,
        onChanged: (Float) -> Unit
    ): Pair<TextView, SeekBar> {
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(5), 0, dp(2))
        }
        val titleTv = TextView(context).apply {
            text = title
            setTextColor(COL_TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = bodyFont ?: Typeface.DEFAULT
        }
        val valueTv = TextView(context).apply {
            text = String.format(Locale.US, "%.2fx", initialValue.coerceIn(minScale, maxScale))
            setTextColor(accentColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = monoFont ?: Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
        }
        header.addView(titleTv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(valueTv)
        parent.addView(header)

        val clampedInit = initialValue.coerceIn(minScale, maxScale)
        val maxProg = ((maxScale - minScale) * 100f).roundToInt().coerceAtLeast(100)
        val seekBar = SeekBar(context).apply {
            max = maxProg
            progress = ((clampedInit - minScale) * 100f).roundToInt().coerceIn(0, maxProg)
            progressTintList = android.content.res.ColorStateList.valueOf(accentColor)
            thumbTintList = android.content.res.ColorStateList.valueOf(COL_TEXT)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (fromUser) {
                        val value = (minScale + (progress / 100f)).coerceIn(minScale, maxScale)
                        valueTv.text = String.format(Locale.US, "%.2fx", value)
                        onChanged(value)
                    }
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }

        val sliderRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        fun stepButton(label: String, delta: Float): TextView = TextView(context).apply {
            text = label
            gravity = Gravity.CENTER
            setTextColor(accentColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            typeface = bodyFont ?: Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
            background = roundedRect(COL_BG, COL_BORDER, radiusDp = 8, strokeDp = 1f)
            setOnClickListener {
                performHapticIfEnabled(this)
                val current = minScale + seekBar.progress / 100f
                onChanged((current + delta).coerceIn(minScale, maxScale))
            }
        }
        sliderRow.addView(stepButton("−", -0.25f), LinearLayout.LayoutParams(dp(34), dp(34)).apply { marginEnd = dp(6) })
        sliderRow.addView(seekBar, LinearLayout.LayoutParams(0, dp(38), 1f))
        sliderRow.addView(stepButton("+", 0.25f), LinearLayout.LayoutParams(dp(34), dp(34)).apply { marginStart = dp(6) })
        parent.addView(sliderRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(8) })
        return valueTv to seekBar
    }

    private fun addToggleRow(
        parent: LinearLayout,
        title: String,
        initialValue: Boolean,
        onToggle: () -> Unit
    ): TextView {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = roundedRect(COL_CARD, COL_BORDER, radiusDp = 10, strokeDp = 0.8f)
            setOnClickListener {
                performHapticIfEnabled(this)
                onToggle()
            }
        }
        val label = TextView(context).apply {
            text = title
            setTextColor(COL_TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = bodyFont ?: Typeface.DEFAULT
        }
        val pill = TextView(context).apply {
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = monoFont ?: Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(10), dp(4), dp(10), dp(4))
        }
        updateTogglePill(pill, initialValue)
        row.addView(label, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(pill)
        parent.addView(row, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(7) })
        return pill
    }

    private fun updateTogglePill(pill: TextView, enabled: Boolean) {
        if (pill.tag == enabled) return
        pill.tag = enabled
        pill.text = if (enabled) "ATIVO" else "OFF"
        pill.setTextColor(if (enabled) COL_VIOLET_GLOW else COL_TEXT_DIM)
        pill.background = roundedRect(
            if (enabled) COL_CARD_ACTIVE else COL_CARD,
            if (enabled) COL_VIOLET else COL_BORDER,
            radiusDp = 10,
            strokeDp = 1f
        )
    }

    private fun applyPillStyleIfChanged(
        tv: TextView,
        stateKey: Any,
        fillColor: Int,
        strokeColor: Int,
        textColor: Int,
        radiusDp: Int,
        strokeDp: Float = 1f
    ) {
        if (tv.tag == stateKey) return
        tv.tag = stateKey
        tv.background = roundedRect(fillColor, strokeColor, radiusDp = radiusDp, strokeDp = strokeDp)
        tv.setTextColor(textColor)
    }

    private fun sectionLabel(text: String): TextView = TextView(context).apply {
        this.text = text
        setTextColor(COL_TEXT_DIM)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        typeface = bodyFont ?: Typeface.DEFAULT_BOLD
        setTypeface(typeface, Typeface.BOLD)
        setPadding(dp(2), dp(7), 0, dp(4))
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
