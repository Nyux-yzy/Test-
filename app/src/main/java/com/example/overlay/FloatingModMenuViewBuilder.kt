package com.example.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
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
import com.example.data.model.SavedResolutionState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

private const val COL_BG = 0xEE070C12.toInt()
private const val COL_CARD = 0xFF0E1621.toInt()
private const val COL_CARD_ACTIVE = 0xFF102A40.toInt()
private const val COL_CYAN = 0xFF7DD3FC.toInt()
private const val COL_MINT = 0xFF38BDF8.toInt()
private const val COL_AMBER = 0xFFFBBF24.toInt()
private const val COL_CORAL = 0xFFFF4D6D.toInt()
private const val COL_TEXT = 0xFFF1F5F9.toInt()
private const val COL_TEXT_DIM = 0xFF94A3B8.toInt()
private const val COL_BORDER = 0xFF26476A.toInt()

enum class BubbleDockEdge {
    LEFT,
    RIGHT,
    TOP,
    FLOATING
}

private enum class HudDrawerSection(val title: String) {
    SENSI("Sensibilidade X / Y"),
    GRAFICOS("Gráficos Reduzidos (Shizuku)"),
    CROSSHAIR("Mira Tática na Tela"),
    AJUSTES("Ajustes de Desempenho"),
    MONITOR("Monitor de Telemetria"),
    AUDIO("Áudio & Equalizador")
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
    private val onOpenDragAdjustPanel: () -> Unit,
    private val onDragPanelMove: (dx: Int, dy: Int) -> Unit,
    private val onChangeDragCircleConfig: (dragPercent: Int, circleSizeDp: Int, circleOpacity: Int) -> Unit,
    private val onCloseDragAdjustPanel: () -> Unit,
    private val onConfirmDragAdjustPanel: () -> Unit,
    private val onOpenDragMotorSettings: () -> Unit,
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
    private val onResetResolutionScale: () -> Unit = {}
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
    private val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())

    // Bubble view refs
    private lateinit var bubbleRootFrame: FrameLayout
    private lateinit var bubbleContentRow: LinearLayout
    private lateinit var bubbleEdgeBar: View
    private lateinit var bubbleFpsTv: TextView
    private var currentDockEdge: BubbleDockEdge = BubbleDockEdge.LEFT

    // Wing HUD refs
    private lateinit var clockTv: TextView
    private lateinit var fpsGaugeView: ZayonFpsGaugeView
    private lateinit var ramBarView: ZayonSegmentedBarView
    private lateinit var cpuBarView: ZayonSegmentedBarView
    private lateinit var brightnessSlider: ZayonSciFiSlider
    private lateinit var volumeSlider: ZayonSciFiSlider
    private lateinit var quickBannerTv: TextView

    // Hex buttons
    private val hexButtons = mutableMapOf<ZayonHexIcon, ZayonHexButtonView>()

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
    private lateinit var shizukuAuthBtn: TextView
    private lateinit var crosshairPill: TextView
    private var dragPanelController: ZayonDragAdjustPanelController? = null
    private lateinit var sensiXValueTv: TextView
    private lateinit var sensiYValueTv: TextView
    private lateinit var sensiXSeekBar: SeekBar
    private lateinit var sensiYSeekBar: SeekBar
    private lateinit var sensiLimitHintTv: TextView
    private lateinit var sensiFocusAreaBtn: TextView
    private lateinit var sensiPreviewLeftZone: TextView
    private lateinit var sensiPreviewRightZone: TextView
    private lateinit var touchZoneApiPill: TextView
    private lateinit var monitorReadoutTv: TextView
    private lateinit var statusBannerTv: TextView
    private lateinit var escaleQuickPill: TextView
    private var resolutionController: FloatingResolutionScaleController? = null
    private var pendingResolutionState: SavedResolutionState? = null

    private fun dp(value: Int): Int = (value * density).roundToInt()

    @SuppressLint("ClickableViewAccessibility")
    fun createBubbleView(): View {
        bubbleRootFrame = FrameLayout(context).apply {
            elevation = dp(8).toFloat()
        }

        bubbleContentRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(5), dp(10), dp(5))
        }

        val iconView = ImageView(context).apply {
            setImageResource(R.drawable.ic_zayon_fg_1796507991511)
            scaleType = ImageView.ScaleType.CENTER_CROP
            clipToOutline = true
            background = roundedRect(0xFF080B12.toInt(), COL_CYAN, radiusDp = 16, strokeDp = 1f)
        }
        bubbleContentRow.addView(iconView, LinearLayout.LayoutParams(dp(30), dp(30)))

        val textCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(7), 0, dp(2), 0)
        }
        val titleTv = TextView(context).apply {
            text = "ZAYON"
            setTextColor(COL_CYAN)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            typeface = spaceFont ?: Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
            letterSpacing = 0.06f
        }
        bubbleFpsTv = TextView(context).apply {
            text = "60 FPS"
            setTextColor(COL_MINT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = monoFont ?: Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
        }
        textCol.addView(titleTv)
        textCol.addView(bubbleFpsTv)
        bubbleContentRow.addView(textCol)

        bubbleRootFrame.addView(
            bubbleContentRow,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        )

        bubbleEdgeBar = View(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 2f * density
                setColor(COL_CYAN)
            }
        }
        bubbleRootFrame.addView(
            bubbleEdgeBar,
            FrameLayout.LayoutParams(dp(3), dp(22)).apply {
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
            }
        )

        setBubbleDockState(BubbleDockEdge.LEFT, isDragging = false)

        // Floating livre: arraste para reposicionar e toque para abrir o menu.
        val bubbleTouchSlop = ViewConfiguration.get(context).scaledTouchSlop
        var bubbleDownRawX = 0f
        var bubbleDownRawY = 0f
        var bubbleLastRawX = 0f
        var bubbleLastRawY = 0f
        var bubbleMoved = false

        bubbleRootFrame.setOnTouchListener { _, event ->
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
                        setBubbleDockState(BubbleDockEdge.FLOATING, isDragging = true)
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
                    if (bubbleMoved) {
                        onDragBubbleEnd()
                        setBubbleDockState(currentDockEdge, isDragging = false)
                    } else {
                        onTapBubble()
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    if (bubbleMoved) {
                        onDragBubbleEnd()
                        setBubbleDockState(currentDockEdge, isDragging = false)
                    }
                    true
                }
                else -> true
            }
        }
        return bubbleRootFrame
    }

    fun setBubbleDockState(edge: BubbleDockEdge, isDragging: Boolean) {
        if (!::bubbleRootFrame.isInitialized) return
        currentDockEdge = edge
        val r = 24f * density
        val rSmall = 6f * density
        val radii = when (edge) {
            BubbleDockEdge.LEFT -> floatArrayOf(rSmall, rSmall, r, r, r, r, rSmall, rSmall)
            BubbleDockEdge.RIGHT -> floatArrayOf(r, r, rSmall, rSmall, rSmall, rSmall, r, r)
            BubbleDockEdge.TOP -> floatArrayOf(rSmall, rSmall, rSmall, rSmall, r, r, r, r)
            BubbleDockEdge.FLOATING -> floatArrayOf(r, r, r, r, r, r, r, r)
        }
        val bg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadii = radii
            setColor(if (isDragging) 0xF50B1420.toInt() else 0xDD070C12.toInt())
            setStroke((1.3f * density).roundToInt().coerceAtLeast(1), if (isDragging) 0xFF38BDF8.toInt() else COL_CYAN)
        }
        bubbleContentRow.background = bg

        when (edge) {
            BubbleDockEdge.LEFT -> {
                bubbleContentRow.setPadding(dp(10), dp(5), dp(10), dp(5))
                bubbleEdgeBar.visibility = View.VISIBLE
                bubbleEdgeBar.layoutParams = FrameLayout.LayoutParams(dp(3), dp(22)).apply {
                    gravity = Gravity.START or Gravity.CENTER_VERTICAL
                    marginStart = dp(2)
                }
            }
            BubbleDockEdge.RIGHT -> {
                bubbleContentRow.setPadding(dp(10), dp(5), dp(10), dp(5))
                bubbleEdgeBar.visibility = View.VISIBLE
                bubbleEdgeBar.layoutParams = FrameLayout.LayoutParams(dp(3), dp(22)).apply {
                    gravity = Gravity.END or Gravity.CENTER_VERTICAL
                    marginEnd = dp(2)
                }
            }
            BubbleDockEdge.TOP -> {
                bubbleContentRow.setPadding(dp(10), dp(6), dp(10), dp(5))
                bubbleEdgeBar.visibility = View.VISIBLE
                bubbleEdgeBar.layoutParams = FrameLayout.LayoutParams(dp(28), dp(3)).apply {
                    gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                    topMargin = dp(2)
                }
            }
            BubbleDockEdge.FLOATING -> {
                bubbleContentRow.setPadding(dp(9), dp(6), dp(11), dp(6))
                bubbleEdgeBar.visibility = View.GONE
            }
        }

        val targetScale = if (isDragging) 1.06f else 1.0f
        val targetAlpha = if (isDragging) 1.0f else 0.90f
        bubbleRootFrame.animate()
            .scaleX(targetScale)
            .scaleY(targetScale)
            .alpha(targetAlpha)
            .setDuration(110L)
            .start()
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
            setPadding(dp(4), dp(8), dp(4), dp(4))
        }

        // Main Chamfered Wing HUD (draggable from anywhere on the HUD while keeping hex taps active)
        val wingFrame = ZayonHudWingFrameLayout(context).apply {
            setPadding(dp(14), dp(4), dp(14), dp(14))
            // Locked by default: null disables drag interception so child controls remain clickable.
            onHudDragDelta = null
            onHudDragEnd = null
        }

        val wingInnerCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }

        // Top Clock Notch (visual drag anchor)
        val topNotchBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(2), dp(10), dp(4))
        }
        clockTv = TextView(context).apply {
            text = "◆  ${timeFormat.format(Date())}  ◆"
            setTextColor(COL_TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = monoFont ?: Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
            letterSpacing = 0.08f
        }
        topNotchBar.addView(clockTv)
        wingInnerCol.addView(topNotchBar)

        // Large movement lock placed directly above the function grid.
        val menuLockButton = TextView(context).apply {
            gravity = Gravity.CENTER
            setTextColor(COL_TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = spaceFont ?: Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
            letterSpacing = 0.06f
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = roundedRect(COL_CARD, COL_BORDER, radiusDp = 12, strokeDp = 1.2f)
            text = "🔒  TRAVADO"
            setOnClickListener {
                menuMovementLocked = !menuMovementLocked
                if (menuMovementLocked) {
                    wingFrame.onHudDragDelta = null
                    wingFrame.onHudDragEnd = null
                } else {
                    wingFrame.onHudDragDelta = { dx: Int, dy: Int -> onDragMenu(dx, dy) }
                    wingFrame.onHudDragEnd = { onDragMenuEnd() }
                }
                text = if (menuMovementLocked) "🔒  TRAVADO" else "🔓  DESTRAVADO"
                background = roundedRect(COL_CARD, COL_CYAN, radiusDp = 12, strokeDp = 1.2f)
            }
        }
        wingInnerCol.addView(menuLockButton, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(44)
        ).apply {
            bottomMargin = dp(8)
            leftMargin = dp(6)
            rightMargin = dp(6)
        })

        if (isLandscape) {
            buildLandscapeHudBody(wingInnerCol)
        } else {
            buildPortraitHudBody(wingInnerCol)
        }

        // Subtle status toast inside bottom of wing
        quickBannerTv = TextView(context).apply {
            text = "Zayon Game Space • Toque nos hexágonos"
            gravity = Gravity.CENTER
            setTextColor(COL_CYAN)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            typeface = monoFont ?: Typeface.MONOSPACE
            setPadding(0, dp(2), 0, 0)
        }
        wingInnerCol.addView(quickBannerTv)

        escaleQuickPill = TextView(context).apply {
            text = "📐 Escala de Resolução"
            gravity = Gravity.CENTER
            setTextColor(COL_CYAN)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = spaceFont ?: Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(12), dp(5), dp(12), dp(5))
            background = roundedRect(COL_CARD, COL_BORDER, radiusDp = 12, strokeDp = 1f)
            setOnClickListener {
                toggleDrawer(null)
                resolutionController?.revertToSaved()
                onOpenResolutionPanel()
            }
        }
        wingInnerCol.addView(escaleQuickPill, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(4) })

        wingFrame.addView(wingInnerCol)
        mainCol.addView(wingFrame, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        // Bottom Diamond Grip Handle (drag or tap to toggle drawer / minimize)
        val diamondRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(2), dp(12), dp(2))
        }

        brightnessSlider = ZayonSciFiSlider(
            context = context,
            isBrightnessIcon = true,
            monoFont = monoFont,
            initialProgress = (initialBrightnessRatio * 100f).roundToInt(),
            onProgressChanged = { pct -> onChangeBrightness(pct / 100f) }
        )
        volumeSlider = ZayonSciFiSlider(
            context = context,
            isBrightnessIcon = false,
            monoFont = monoFont,
            initialProgress = (initialVolumeRatio * 100f).roundToInt(),
            onProgressChanged = { pct -> onChangeMediaVolume(pct / 100f) }
        )

        val diamondGrip = TextView(context).apply {
            text = "❖"
            gravity = Gravity.CENTER
            setTextColor(COL_CYAN)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            background = roundedRect(0xFF0A192D.toInt(), COL_CYAN, radiusDp = 8, strokeDp = 1.2f)
            setPadding(dp(10), dp(4), dp(10), dp(4))
        }
        attachDragListener(diamondGrip) {
            if (activeDrawer != null) {
                toggleDrawer(null)
            } else {
                onMinimize()
            }
        }

        diamondRow.addView(brightnessSlider, LinearLayout.LayoutParams(0, dp(26), 1f))
        diamondRow.addView(diamondGrip, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { marginStart = dp(10); marginEnd = dp(10) })
        diamondRow.addView(volumeSlider, LinearLayout.LayoutParams(0, dp(26), 1f))

        mainCol.addView(diamondRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        // Expandable Sci-Fi Sub-Drawer (opens when clicking Sensi / Gráficos / Crosshair / Ajustes / Monitor / Áudio)
        drawerContainer = buildSubDrawer(isLandscape)
        drawerContainer.visibility = View.GONE
        mainCol.addView(drawerContainer, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(4) })

        rootFrame.addView(mainCol)
        mainMenuRoot = mainCol

        val sensiOverlay = FrameLayout(context).apply {
            setBackgroundColor(0x99000000.toInt())
            visibility = View.GONE
        }
        val sensiPanel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(16), dp(12), dp(16), dp(14))
            background = roundedRect(COL_BG, COL_BORDER, radiusDp = 18, strokeDp = 1.4f)
        }
        val sensiHeader = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(2), dp(2), dp(10))
        }
        val sensiTitle = TextView(context).apply {
            text = "SENSIBILIDADE"
            setTextColor(COL_TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = spaceFont ?: Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
        }
        sensiHeader.addView(sensiTitle, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        sensiHeader.addView(TextView(context).apply {
            text = "‹ VOLTAR"
            gravity = Gravity.CENTER
            setTextColor(COL_CYAN)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = roundedRect(COL_CARD, COL_CYAN, radiusDp = 9, strokeDp = 1f)
            setOnClickListener {
                sensiOverlay.visibility = View.GONE
                mainCol.visibility = View.VISIBLE
            }
        })
        sensiPanel.addView(sensiHeader)
        sensiPanel.addView(View(context).apply { setBackgroundColor(COL_BORDER) }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)).apply { bottomMargin = dp(10) })
        val sensiScroll = ScrollView(context).apply {
            isFillViewport = false
            clipToPadding = false
            setPadding(0, dp(2), 0, dp(2))
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        sensiScroll.addView(buildSensiSection(isLandscape), FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))
        sensiPanel.addView(sensiScroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        sensiOverlay.addView(sensiPanel, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT).apply {
            gravity = Gravity.CENTER
            setMargins(dp(18), dp(18), dp(18), dp(18))
        })
        rootFrame.addView(sensiOverlay, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        sensiScreenRoot = sensiOverlay

        // Floating Top-Left Minimize Pill ("—") & Top-Right Coral Close Button ("✕") matching screenshot
        val minBtn = TextView(context).apply {
            text = "—"
            gravity = Gravity.CENTER
            setTextColor(COL_TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            background = roundedRect(0xEE102036.toInt(), COL_CYAN, radiusDp = 14, strokeDp = 1.2f)
            setOnClickListener { onMinimize() }
        }
        rootFrame.addView(minBtn, FrameLayout.LayoutParams(dp(28), dp(28)).apply {
            gravity = Gravity.TOP or Gravity.START
            marginStart = dp(10)
            topMargin = dp(2)
        })

        val closeBtn = TextView(context).apply {
            text = "✕"
            gravity = Gravity.CENTER
            setTextColor(COL_CORAL)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            background = roundedRect(0xEE2B1018.toInt(), COL_CORAL, radiusDp = 14, strokeDp = 1.4f)
            setOnClickListener { onCloseService() }
        }
        rootFrame.addView(closeBtn, FrameLayout.LayoutParams(dp(28), dp(28)).apply {
            gravity = Gravity.TOP or Gravity.END
            marginEnd = dp(10)
            topMargin = dp(2)
        })

        return rootFrame
    }

    private fun buildLandscapeHudBody(parent: LinearLayout) {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        // Left Wing: 2 rows x 3 Hexagons
        val leftGrid = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        val leftRow1 = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        leftRow1.addView(createHexTile(ZayonHexIcon.SENSI, "Sensi") { toggleDrawer(HudDrawerSection.SENSI) }, hexCellLp())
        leftRow1.addView(createHexTile(ZayonHexIcon.DRAG, "Drag") { onOpenDragAdjustPanel() }, hexCellLp())
        leftRow1.addView(createHexTile(ZayonHexIcon.FOCO, "Foco") {
            onToggleFocusMode(!FloatingOverlayBus.state.value.focusModeEnabled)
        }, hexCellLp())

        val leftRow2 = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, 0)
        }
        leftRow2.addView(createHexTile(ZayonHexIcon.GRAFICOS, "Gráficos") { toggleDrawer(HudDrawerSection.GRAFICOS) }, hexCellLp())
        leftRow2.addView(createHexTile(ZayonHexIcon.CROSSHAIR, "Crosshair") {
            val nowEnabled = !FloatingOverlayBus.state.value.crosshairEnabled
            onToggleCrosshair(nowEnabled)
            if (nowEnabled) toggleDrawer(HudDrawerSection.CROSSHAIR)
        }, hexCellLp())
        leftRow2.addView(createHexTile(ZayonHexIcon.MONITOR, "Monitor") { toggleDrawer(HudDrawerSection.MONITOR) }, hexCellLp())

        leftGrid.addView(leftRow1)
        leftGrid.addView(leftRow2)
        row.addView(leftGrid, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.1f))

        // Center Gauge Column
        val centerCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(6), 0, dp(6), 0)
        }
        fpsGaugeView = ZayonFpsGaugeView(context, monoFont, spaceFont)
        centerCol.addView(fpsGaugeView, LinearLayout.LayoutParams(dp(116), dp(86)))

        val barsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(2), 0, 0)
        }
        ramBarView = ZayonSegmentedBarView(context, "RAM", monoFont).apply { barColor = COL_CYAN }
        cpuBarView = ZayonSegmentedBarView(context, "CPU", monoFont).apply { barColor = COL_MINT }
        barsRow.addView(ramBarView, LinearLayout.LayoutParams(dp(64), dp(24)).apply { marginEnd = dp(8) })
        barsRow.addView(cpuBarView, LinearLayout.LayoutParams(dp(64), dp(24)))
        centerCol.addView(barsRow)

        row.addView(centerCol, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        // Right Wing: 2 rows x 3 Hexagons
        val rightGrid = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        val rightRow1 = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        rightRow1.addView(createHexTile(ZayonHexIcon.IR_APP, "Ir ao App") { onOpenAppRequested() }, hexCellLp())
        rightRow1.addView(createHexTile(ZayonHexIcon.DESLIGAR, "Desligar") { onCloseService() }, hexCellLp())
        rightRow1.addView(createHexTile(ZayonHexIcon.TURBO, "Turbo") { onBoostRequested() }, hexCellLp())

        val rightRow2 = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, 0)
        }
        rightRow2.addView(createHexTile(ZayonHexIcon.AJUSTES, "Ajustes") { toggleDrawer(HudDrawerSection.AJUSTES) }, hexCellLp())
        rightRow2.addView(createHexTile(ZayonHexIcon.SHIZUKU, "Shizuku-Next") {
            if (com.example.shizuku.ShizukuBridge.status.value.isReady) {
                toggleDrawer(HudDrawerSection.GRAFICOS)
            } else {
                onRequestShizukuPermission()
            }
        }, hexCellLp())
        rightRow2.addView(createHexTile(ZayonHexIcon.AUDIO_EQ, "Áudio EQ") { toggleDrawer(HudDrawerSection.AUDIO) }, hexCellLp())

        rightGrid.addView(rightRow1)
        rightGrid.addView(rightRow2)
        row.addView(rightGrid, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.1f))

        parent.addView(row, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))
    }

    private fun buildPortraitHudBody(parent: LinearLayout) {
        // Top Telemetry Row (FPS Gauge + RAM / CPU bars)
        val topRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(6))
        }
        fpsGaugeView = ZayonFpsGaugeView(context, monoFont, spaceFont)
        topRow.addView(fpsGaugeView, LinearLayout.LayoutParams(dp(116), dp(86)))

        val barsCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), 0, dp(4), 0)
        }
        ramBarView = ZayonSegmentedBarView(context, "RAM", monoFont).apply { barColor = COL_CYAN }
        cpuBarView = ZayonSegmentedBarView(context, "CPU", monoFont).apply { barColor = COL_MINT }
        barsCol.addView(ramBarView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(26)).apply { bottomMargin = dp(8) })
        barsCol.addView(cpuBarView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(26)))
        topRow.addView(barsCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        parent.addView(topRow)

        // Compact 4x3 Hex Grid for portrait width
        val gridRow1 = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        gridRow1.addView(createHexTile(ZayonHexIcon.SENSI, "Sensi") { toggleDrawer(HudDrawerSection.SENSI) }, hexCellLp())
        gridRow1.addView(createHexTile(ZayonHexIcon.DRAG, "Drag") { onOpenDragAdjustPanel() }, hexCellLp())
        gridRow1.addView(createHexTile(ZayonHexIcon.GRAFICOS, "Gráficos") { toggleDrawer(HudDrawerSection.GRAFICOS) }, hexCellLp())
        gridRow1.addView(createHexTile(ZayonHexIcon.CROSSHAIR, "Crosshair") {
            val nowEnabled = !FloatingOverlayBus.state.value.crosshairEnabled
            onToggleCrosshair(nowEnabled)
            if (nowEnabled) toggleDrawer(HudDrawerSection.CROSSHAIR)
        }, hexCellLp())

        val gridRow2 = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, 0)
        }
        gridRow2.addView(createHexTile(ZayonHexIcon.AJUSTES, "Ajustes") { toggleDrawer(HudDrawerSection.AJUSTES) }, hexCellLp())
        gridRow2.addView(createHexTile(ZayonHexIcon.SHIZUKU, "Shizuku-Next") {
            if (com.example.shizuku.ShizukuBridge.status.value.isReady) {
                toggleDrawer(HudDrawerSection.GRAFICOS)
            } else {
                onRequestShizukuPermission()
            }
        }, hexCellLp())
        gridRow2.addView(createHexTile(ZayonHexIcon.AUDIO_EQ, "Áudio") { toggleDrawer(HudDrawerSection.AUDIO) }, hexCellLp())
        gridRow2.addView(createHexTile(ZayonHexIcon.MONITOR, "Monitor") { toggleDrawer(HudDrawerSection.MONITOR) }, hexCellLp())

        val gridRow3 = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, 0)
        }
        gridRow3.addView(createHexTile(ZayonHexIcon.FOCO, "Foco") {
            onToggleFocusMode(!FloatingOverlayBus.state.value.focusModeEnabled)
        }, hexCellLp())
        gridRow3.addView(createHexTile(ZayonHexIcon.TURBO, "Turbo") { onBoostRequested() }, hexCellLp())
        gridRow3.addView(createHexTile(ZayonHexIcon.IR_APP, "Ir ao App") { onOpenAppRequested() }, hexCellLp())
        gridRow3.addView(createHexTile(ZayonHexIcon.DESLIGAR, "Desligar") { onCloseService() }, hexCellLp())

        parent.addView(gridRow1)
        parent.addView(gridRow2)
        parent.addView(gridRow3)
    }

    private fun hexCellLp(): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
    }

    private fun createHexTile(
        icon: ZayonHexIcon,
        label: String,
        onClick: () -> Unit
    ): ZayonHexButtonView {
        val btn = ZayonHexButtonView(context, icon, label, bodyFont, monoFont, onClick)
        hexButtons[icon] = btn
        return btn
    }

    private fun buildSubDrawer(isLandscape: Boolean): LinearLayout {
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedRect(COL_BG, COL_BORDER, radiusDp = 16, strokeDp = 1.2f)
            setPadding(dp(16), dp(10), dp(16), dp(12))
        }

        val headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(6))
        }
        drawerTitleTv = TextView(context).apply {
            text = "Configurações"
            setTextColor(COL_CYAN)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = spaceFont ?: Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
        }
        val hideBtn = TextView(context).apply {
            text = "Ocultar ▴"
            setTextColor(COL_TEXT_DIM)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setPadding(dp(8), dp(4), dp(4), dp(4))
            setOnClickListener { toggleDrawer(null) }
        }
        headerRow.addView(drawerTitleTv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        headerRow.addView(hideBtn)
        box.addView(headerRow)

        val scroll = ScrollView(context).apply { isVerticalScrollBarEnabled = false }
        val holder = FrameLayout(context)

        val sensiSec = buildSensiSection(isLandscape)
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
        val maxDrawerHeight = if (isLandscape) dp(250) else dp(340)
        box.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            maxDrawerHeight
        ))
        return box
    }

    private fun buildSensiSection(isLandscape: Boolean): LinearLayout {
        val root = LinearLayout(context).apply {
            orientation = if (isLandscape) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
            gravity = Gravity.TOP
        }

        fun panel(): LinearLayout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = roundedRect(COL_CARD, COL_BORDER, radiusDp = 12, strokeDp = 1f)
        }

        // LEFT: existing sensitivity-related switches and quick presets.
        val left = panel()
        left.addView(sectionLabel("RECURSO"))
        val intro = TextView(context).apply {
            text = "Ajuste a resposta do toque para cada eixo."
            setTextColor(COL_TEXT_DIM)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = bodyFont ?: Typeface.DEFAULT
            setPadding(0, 0, 0, dp(8))
        }
        left.addView(intro)

        touchBoostPill = addToggleRow(left, "Resposta tátil Pro", FloatingOverlayBus.state.value.touchBoostEnabled) {
            onToggleTouchBoost(!FloatingOverlayBus.state.value.touchBoostEnabled)
        }
        touchZoneApiPill = addToggleRow(left, "Zona de toque (API)", FloatingOverlayBus.state.value.touchZoneApiEnabled) {
            onToggleTouchZoneApi(!FloatingOverlayBus.state.value.touchZoneApiEnabled)
        }

        left.addView(sectionLabel("PREDEFINIÇÕES"))
        val presets = listOf(
            Triple("PADRÃO", 1.0f, 1.0f),
            Triple("EQUILÍBRIO", 1.8f, 2.6f),
            Triple("PRECISÃO", 2.3f, 2.61f)
        )
        presets.forEach { (label, px, py) ->
            val preset = TextView(context).apply {
                text = label
                gravity = Gravity.CENTER
                setTextColor(COL_TEXT)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                typeface = spaceFont ?: Typeface.DEFAULT_BOLD
                setTypeface(typeface, Typeface.BOLD)
                setPadding(dp(8), dp(8), dp(8), dp(8))
                background = roundedRect(COL_BG, COL_BORDER, radiusDp = 8, strokeDp = 1f)
                setOnClickListener { onChangeSensiXY(px, py) }
            }
            left.addView(preset, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(5) })
        }

        // CENTER: visual touch-area preview and area selector.
        val center = panel()
        center.addView(sectionLabel("ÁREA DE TOQUE"))
        val preview = FrameLayout(context).apply {
            background = roundedRect(COL_BG, COL_BORDER, radiusDp = 12, strokeDp = 1f)
            setPadding(dp(7), dp(7), dp(7), dp(7))
        }
        val previewRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        sensiPreviewLeftZone = TextView(context).apply {
            text = "ESQUERDA"
            gravity = Gravity.CENTER
            setTextColor(COL_TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f)
            typeface = monoFont ?: Typeface.MONOSPACE
            background = roundedRect(0xFF18324A.toInt(), COL_BORDER, radiusDp = 8, strokeDp = 1f)
        }
        sensiPreviewRightZone = TextView(context).apply {
            text = "DIREITA"
            gravity = Gravity.CENTER
            setTextColor(COL_TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f)
            typeface = monoFont ?: Typeface.MONOSPACE
            background = roundedRect(0xFF18324A.toInt(), COL_BORDER, radiusDp = 8, strokeDp = 1f)
        }
        previewRow.addView(sensiPreviewLeftZone, LinearLayout.LayoutParams(0, dp(92), 1f).apply { marginEnd = dp(4) })
        previewRow.addView(sensiPreviewRightZone, LinearLayout.LayoutParams(0, dp(92), 1f).apply { marginStart = dp(4) })
        preview.addView(previewRow, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))
        center.addView(preview, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(112)
        ).apply { bottomMargin = dp(8) })

        val areaLabel = TextView(context).apply {
            text = "SELECIONE A REGIÃO"
            setTextColor(COL_TEXT_DIM)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            typeface = monoFont ?: Typeface.MONOSPACE
            gravity = Gravity.CENTER
        }
        center.addView(areaLabel, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(5) })

        val areaRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        touchAreaButtons.clear()
        listOf(
            TouchAreaMode.LEFT_SIDE to "Esq.",
            TouchAreaMode.FULL_SCREEN to "Tudo",
            TouchAreaMode.RIGHT_SIDE to "Dir."
        ).forEach { (mode, label) ->
            val button = TextView(context).apply {
                text = label
                gravity = Gravity.CENTER
                setTextColor(COL_TEXT_DIM)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                typeface = bodyFont ?: Typeface.DEFAULT_BOLD
                setPadding(dp(5), dp(9), dp(5), dp(9))
                background = roundedRect(COL_BG, COL_BORDER, radiusDp = 8, strokeDp = 1f)
                setOnClickListener { onSelectTouchArea(mode) }
            }
            touchAreaButtons[mode] = button
            areaRow.addView(button, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (mode != TouchAreaMode.RIGHT_SIDE) marginEnd = dp(5)
            })
        }
        center.addView(areaRow)

        sensiFocusAreaBtn = TextView(context).apply {
            text = "◎  FOCO"
            gravity = Gravity.CENTER
            setTextColor(COL_TEXT_DIM)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = bodyFont ?: Typeface.DEFAULT_BOLD
            setPadding(dp(8), dp(8), dp(8), dp(8))
            background = roundedRect(COL_BG, COL_BORDER, radiusDp = 8, strokeDp = 1f)
            setOnClickListener { onToggleFocusMode(!FloatingOverlayBus.state.value.focusModeEnabled) }
        }
        center.addView(sensiFocusAreaBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(6) })

        // RIGHT: independent X/Y values with direct decrement/increment controls.
        val right = panel()
        right.addView(sectionLabel("SENSIBILIDADE"))
        sensiLimitHintTv = TextView(context).apply {
            text = "Escala disponível: 1.00x–5.00x"
            setTextColor(COL_AMBER)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            typeface = monoFont ?: Typeface.MONOSPACE
            setPadding(0, 0, 0, dp(8))
        }
        right.addView(sensiLimitHintTv)

        val (xTv, xBar) = addSensiSliderRow(right, "Sensi X", COL_CYAN, FloatingOverlayBus.state.value.sensiX) { newX ->
            onChangeSensiXY(newX, FloatingOverlayBus.state.value.sensiY)
        }
        sensiXValueTv = xTv
        sensiXSeekBar = xBar

        val (yTv, yBar) = addSensiSliderRow(right, "Sensi Y", COL_MINT, FloatingOverlayBus.state.value.sensiY) { newY ->
            onChangeSensiXY(FloatingOverlayBus.state.value.sensiX, newY)
        }
        sensiYValueTv = yTv
        sensiYSeekBar = yBar

        val actions = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val applyBtn = TextView(context).apply {
            text = "APLICAR SHIZUKU"
            gravity = Gravity.CENTER
            setTextColor(0xFF001E24.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = spaceFont ?: Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(6), dp(10), dp(6), dp(10))
            background = roundedRect(COL_MINT, COL_MINT, radiusDp = 9, strokeDp = 0f)
            setOnClickListener { onApplyShizukuSensi() }
        }
        val resetBtn = TextView(context).apply {
            text = "RESTAURAR"
            gravity = Gravity.CENTER
            setTextColor(COL_TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = bodyFont ?: Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(6), dp(10), dp(6), dp(10))
            background = roundedRect(COL_BG, COL_BORDER, radiusDp = 9, strokeDp = 1f)
            setOnClickListener { onResetShizukuSensi() }
        }
        actions.addView(applyBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.2f).apply { marginEnd = dp(5) })
        actions.addView(resetBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        right.addView(actions, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(8) })

        if (isLandscape) {
            root.addView(left, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.95f).apply { marginEnd = dp(8) })
            root.addView(center, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.05f).apply { marginEnd = dp(8) })
            root.addView(right, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f))
        } else {
            root.addView(left, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
            root.addView(center, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
            root.addView(right, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        return root
    }

    private fun buildGraphicsSection(): LinearLayout {
        val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        col.addView(sectionLabel("Detalhe da Textura Leve (Sem alterar tela)"))
        val graphicsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(4), 0, dp(6))
        }
        graphicsScaleButtons.clear()
        listOf(
            100 to "Orig.",
            80 to "Leve",
            65 to "Retrô",
            50 to "Blocos",
            35 to "Extremo"
        ).forEachIndexed { idx, (pct, label) ->
            val btn = TextView(context).apply {
                text = label
                gravity = Gravity.CENTER
                setPadding(dp(6), dp(11), dp(6), dp(11))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                typeface = monoFont ?: Typeface.MONOSPACE
                setTypeface(typeface, Typeface.BOLD)
                setOnClickListener { onSelectReducedGraphics(pct / 100f) }
            }
            graphicsScaleButtons[pct] = btn
            graphicsRow.addView(btn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (idx < 4) marginEnd = dp(4)
            })
        }
        col.addView(graphicsRow)

        crispPixelsPill = addToggleRow(col, "Pixels Nítidos (Blocos)", true) {
            onToggleCrispPixels(!FloatingOverlayBus.state.value.texturaCrispPixels)
        }
        steppedDistPill = addToggleRow(col, "Distância em Degraus", false) {
            onToggleSteppedDistance(!FloatingOverlayBus.state.value.texturaSteppedDistance)
        }
        preserveSensiPill = addToggleRow(col, "Preservar Sensi & HUD", true) {
            onTogglePreserveSensiHud(!FloatingOverlayBus.state.value.texturaPreserveSensiAndHud)
        }
        forceGpuPill = addToggleRow(col, "Forçar GPU (ANGLE/Vulkan)", true) {
            onToggleForceGpu(!FloatingOverlayBus.state.value.texturaForceGpu)
        }

        val btnRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(4), 0, 0)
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
            setOnClickListener { onRequestShizukuPermission() }
        }
        val editorBtn = TextView(context).apply {
            text = "🎨 EDITOR VISUAL"
            gravity = Gravity.CENTER
            setTextColor(0xFF001E24.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = spaceFont ?: Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(6), dp(8), dp(6), dp(8))
            background = roundedRect(COL_CYAN, COL_CYAN, radiusDp = 9, strokeDp = 0f)
            setOnClickListener { onOpenTexturaEditor() }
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
                setOnClickListener { onSelectCrosshairStyle(style) }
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
                setOnClickListener { onSelectCrosshairColor(opt) }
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
        return col
    }

    private fun buildMonitorSection(): LinearLayout {
        val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        monitorReadoutTv = TextView(context).apply {
            text = "FPS: 60 • TEMP: --°C • PING: -- ms • RAM: --% • CPU: --%"
            setTextColor(COL_CYAN)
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
            background = roundedRect(0x2200FF9D, COL_MINT, radiusDp = 10, strokeDp = 1f)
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
                setOnClickListener { onSelectAudioPreset(preset) }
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
            setTextColor(0xFF002614.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = spaceFont ?: Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(10), dp(9), dp(10), dp(9))
            background = roundedRect(COL_MINT, COL_MINT, radiusDp = 10, strokeDp = 0f)
            setOnClickListener { onPlayTestAudio() }
        }
        col.addView(testBtn)
        return col
    }

    private fun showSensiScreen() {
        toggleDrawer(null)
        mainMenuRoot?.visibility = View.GONE
        sensiScreenRoot?.visibility = View.VISIBLE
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
        if (::bubbleFpsTv.isInitialized) {
            bubbleFpsTv.text = "$liveFps FPS"
        }
        if (::clockTv.isInitialized) {
            clockTv.text = "◆  ${timeFormat.format(Date())}  ◆"
        }
        if (::fpsGaugeView.isInitialized) {
            fpsGaugeView.maxRefreshHz = telemetry.displayRefreshRateHz
            fpsGaugeView.currentFps = liveFps
            ramBarView.percent = telemetry.ramUsagePercent
            cpuBarView.percent = telemetry.cpuLoadPercent
        }
        hexButtons[ZayonHexIcon.HZ_RATE]?.badgeText = "${telemetry.displayRefreshRateHz}"

        if (::monitorReadoutTv.isInitialized) {
            val pingTxt = telemetry.lastPingMs?.let { "${it}ms" } ?: "--"
            monitorReadoutTv.text =
                "FPS: $liveFps • ${telemetry.displayRefreshRateHz}Hz • TEMP: ${String.format("%.1f°C", telemetry.batteryTempCelsius)} • PING: $pingTxt • RAM: ${telemetry.ramUsagePercent}% • CPU: ${telemetry.cpuLoadPercent}%"
        }
        if (::statusBannerTv.isInitialized && boostMessage != null) {
            statusBannerTv.text = boostMessage
        }
        if (::quickBannerTv.isInitialized && boostMessage != null) {
            quickBannerTv.text = boostMessage
        }
    }

    fun syncState(state: FloatingOverlayState, brightnessRatio: Float, volumeRatio: Float) {
        if (::brightnessSlider.isInitialized) {
            brightnessSlider.progress = (brightnessRatio * 100f).roundToInt()
        }
        if (::volumeSlider.isInitialized) {
            volumeSlider.progress = (volumeRatio * 100f).roundToInt()
        }

        refreshHexActiveStates(state)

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

        // The centered Sensi-only menu does not create every control from the
        // legacy drawer. Guard each lateinit independently so the first bus
        // emission cannot crash before those legacy views are constructed.
        if (::touchBoostPill.isInitialized) {
            updateTogglePill(touchBoostPill, state.touchBoostEnabled)
        }
        if (::focusModePill.isInitialized) {
            updateTogglePill(focusModePill, state.focusModeEnabled)
        }
        if (::crosshairPill.isInitialized) {
            updateTogglePill(crosshairPill, state.crosshairEnabled)
        }
        if (::crispPixelsPill.isInitialized) {
            updateTogglePill(crispPixelsPill, state.texturaCrispPixels)
        }
        if (::steppedDistPill.isInitialized) {
            updateTogglePill(steppedDistPill, state.texturaSteppedDistance)
        }
        if (::preserveSensiPill.isInitialized) {
            updateTogglePill(preserveSensiPill, state.texturaPreserveSensiAndHud)
        }
        if (::forceGpuPill.isInitialized) {
            updateTogglePill(forceGpuPill, state.texturaForceGpu)
        }
        if (::sensiFocusAreaBtn.isInitialized) {
            val focused = state.focusModeEnabled
            sensiFocusAreaBtn.text = if (focused) "◎  FOCO ATIVO" else "◎  FOCO"
            sensiFocusAreaBtn.background = roundedRect(
                if (focused) COL_CARD_ACTIVE else COL_BG,
                if (focused) COL_CYAN else COL_BORDER,
                radiusDp = 8,
                strokeDp = 1f
            )
            sensiFocusAreaBtn.setTextColor(if (focused) COL_CYAN else COL_TEXT_DIM)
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

        val shizukuStatus = com.example.shizuku.ShizukuBridge.status.value
        val shizukuReady = shizukuStatus.isReady
        val maxScaleProg = 400

        if (::shizukuAuthBtn.isInitialized) {
            if (shizukuReady) {
                shizukuAuthBtn.text = "✓ SHIZUKU-NEXT (${shizukuStatus.uidLabel})"
                shizukuAuthBtn.setTextColor(COL_MINT)
                shizukuAuthBtn.background = roundedRect(0x2238BDF8, COL_MINT, radiusDp = 10, strokeDp = 1f)
            } else {
                shizukuAuthBtn.text = "🔓 SHIZUKU-NEXT (SENSI 5X + GPU)"
                shizukuAuthBtn.setTextColor(COL_AMBER)
                shizukuAuthBtn.background = roundedRect(0x22FBBF24, COL_AMBER, radiusDp = 10, strokeDp = 1f)
            }
        }

        val currentScalePct = (state.reducedGraphicsScale * 100f).roundToInt()
        graphicsScaleButtons.forEach { (pct, tv) ->
            val selected = abs(currentScalePct - pct) <= 3
            tv.background = roundedRect(
                if (selected) COL_CARD_ACTIVE else COL_CARD,
                if (selected) COL_CYAN else COL_BORDER,
                radiusDp = 9,
                strokeDp = 1f
            )
            tv.setTextColor(if (selected) COL_CYAN else COL_TEXT_DIM)
        }

        if (::sensiLimitHintTv.isInitialized) {
            if (shizukuReady) {
                sensiLimitHintTv.text = "Shizuku-Next 1.00x–5.00x ativo (sem alterar DPI/tela)"
                sensiLimitHintTv.setTextColor(COL_MINT)
            } else {
                sensiLimitHintTv.text = "Escala 1.00x–5.00x pronta (autorize Shizuku-Next para sistema)"
                sensiLimitHintTv.setTextColor(COL_AMBER)
            }
        }

        if (::sensiXSeekBar.isInitialized && ::sensiYSeekBar.isInitialized) {
            if (sensiXSeekBar.max != maxScaleProg) sensiXSeekBar.max = maxScaleProg
            if (sensiYSeekBar.max != maxScaleProg) sensiYSeekBar.max = maxScaleProg
            val clampedX = Math.max(1.0f, Math.min(5.0f, state.sensiX))
            val clampedY = Math.max(1.0f, Math.min(5.0f, state.sensiY))
            sensiXValueTv.text = String.format("%.2fx", clampedX)
            sensiYValueTv.text = String.format("%.2fx", clampedY)
            val targetXProg = ((clampedX - 1.0f) * 100f).roundToInt().coerceIn(0, maxScaleProg)
            val targetYProg = ((clampedY - 1.0f) * 100f).roundToInt().coerceIn(0, maxScaleProg)
            if (sensiXSeekBar.progress != targetXProg) sensiXSeekBar.progress = targetXProg
            if (sensiYSeekBar.progress != targetYProg) sensiYSeekBar.progress = targetYProg
        }

        touchAreaButtons.forEach { (mode, tv) ->
            val selected = mode == state.touchAreaMode
            tv.background = roundedRect(
                if (selected) COL_CARD_ACTIVE else COL_CARD,
                if (selected) COL_CYAN else COL_BORDER,
                radiusDp = 8,
                strokeDp = 1f
            )
            tv.setTextColor(if (selected) COL_CYAN else COL_TEXT_DIM)
        }
        if (::sensiPreviewLeftZone.isInitialized && ::sensiPreviewRightZone.isInitialized) {
            val leftSelected = state.touchAreaMode == TouchAreaMode.LEFT_SIDE || state.touchAreaMode == TouchAreaMode.FULL_SCREEN
            val rightSelected = state.touchAreaMode == TouchAreaMode.RIGHT_SIDE || state.touchAreaMode == TouchAreaMode.FULL_SCREEN
            sensiPreviewLeftZone.background = roundedRect(
                if (leftSelected) 0xFF214D68.toInt() else COL_BG,
                if (leftSelected) COL_CYAN else COL_BORDER,
                radiusDp = 8,
                strokeDp = 1f
            )
            sensiPreviewRightZone.background = roundedRect(
                if (rightSelected) 0xFF214D68.toInt() else COL_BG,
                if (rightSelected) COL_MINT else COL_BORDER,
                radiusDp = 8,
                strokeDp = 1f
            )
        }

        if (::touchZoneApiPill.isInitialized) {
            updateTogglePill(touchZoneApiPill, state.touchZoneApiEnabled)
        }
        if (::touchBoostPill.isInitialized) {
            updateTogglePill(touchBoostPill, state.touchBoostEnabled)
        }
        if (::sensiFocusAreaBtn.isInitialized) {
            val focusOn = state.focusModeEnabled
            sensiFocusAreaBtn.background = roundedRect(
                if (focusOn) COL_CARD_ACTIVE else COL_BG,
                if (focusOn) COL_CYAN else COL_BORDER,
                radiusDp = 8,
                strokeDp = 1f
            )
            sensiFocusAreaBtn.setTextColor(if (focusOn) COL_CYAN else COL_TEXT_DIM)
        }

        if (::escaleQuickPill.isInitialized) {
            val activeEscala = state.isResolutionPanelOpen
            escaleQuickPill.background = roundedRect(
                if (activeEscala) COL_CARD_ACTIVE else COL_CARD,
                if (activeEscala) COL_CYAN else COL_BORDER,
                radiusDp = 12,
                strokeDp = 1f
            )
            escaleQuickPill.setTextColor(if (activeEscala) COL_CYAN else COL_TEXT)
        }

        syncDragPanel(state)
    }

    fun createDragAdjustPanel(
        initialDragPercent: Int,
        initialSizeDp: Int,
        initialOpacity: Int
    ): View {
        val controller = buildZayonDragAdjustPanel(
            context = context,
            spaceFont = spaceFont,
            monoFont = monoFont,
            bodyFont = bodyFont,
            initialDragPercent = initialDragPercent,
            initialCircleSizeDp = initialSizeDp,
            initialOpacityPercent = initialOpacity,
            onPanelDrag = onDragPanelMove,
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
        dragPanelController?.sync(
            dragPercent = state.dragPercent,
            circleSizeDp = state.dragCircleSizeDp,
            opacityPercent = state.dragCircleOpacity,
            shizukuReady = com.example.shizuku.ShizukuBridge.status.value.isReady,
            accessibilityReady = ZayonDragAccessibilityService.isReady()
        )
    }

    private fun refreshHexActiveStates(state: FloatingOverlayState) {
        val shizukuReady = com.example.shizuku.ShizukuBridge.status.value.isReady
        hexButtons[ZayonHexIcon.SENSI]?.isActive = activeDrawer == HudDrawerSection.SENSI
        hexButtons[ZayonHexIcon.DRAG]?.apply {
            isActive = state.dragBoostEnabled || state.isDragAdjustOpen
            accentColor = if (state.isDragAdjustOpen) COL_CYAN else COL_MINT
        }
        hexButtons[ZayonHexIcon.AJUSTES]?.isActive = activeDrawer == HudDrawerSection.AJUSTES
        hexButtons[ZayonHexIcon.GRAFICOS]?.isActive =
            activeDrawer == HudDrawerSection.GRAFICOS || state.reducedGraphicsScale < 0.98f
        hexButtons[ZayonHexIcon.CROSSHAIR]?.apply {
            isActive = state.crosshairEnabled || activeDrawer == HudDrawerSection.CROSSHAIR
            accentColor = if (state.crosshairEnabled) COL_MINT else COL_CYAN
        }
        hexButtons[ZayonHexIcon.MONITOR]?.isActive = activeDrawer == HudDrawerSection.MONITOR
        hexButtons[ZayonHexIcon.FOCO]?.apply {
            isActive = state.focusModeEnabled
            accentColor = COL_MINT
        }
        hexButtons[ZayonHexIcon.SHIZUKU]?.apply {
            isActive = shizukuReady
            accentColor = if (shizukuReady) COL_MINT else COL_AMBER
        }
        hexButtons[ZayonHexIcon.AUDIO_EQ]?.isActive = activeDrawer == HudDrawerSection.AUDIO
        hexButtons[ZayonHexIcon.TURBO]?.apply {
            isActive = state.performanceMode == "Turbo Pro"
            accentColor = COL_CYAN
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachDragListener(target: View, onClick: (() -> Unit)? = null) {
        val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
        var downRawX = 0f
        var downRawY = 0f
        var lastUsedRawX = 0f
        var lastUsedRawY = 0f
        var moved = false

        target.setOnTouchListener { _, event ->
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
                            onDragMenu(dx, dy)
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        onClick?.invoke()
                    } else {
                        onDragMenuEnd()
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    if (moved) {
                        onDragMenuEnd()
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun addSensiSliderRow(
        parent: LinearLayout,
        title: String,
        accentColor: Int,
        initialValue: Float,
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
            text = String.format("%.2fx", initialValue)
            setTextColor(accentColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = monoFont ?: Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
        }
        header.addView(titleTv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(valueTv)
        parent.addView(header)

        val clampedInit = Math.max(1.0f, Math.min(maxScale, initialValue))
        val maxProg = ((maxScale - 1.0f) * 100f).roundToInt().coerceAtLeast(100)
        val seekBar = SeekBar(context).apply {
            max = maxProg
            progress = ((clampedInit - 1.0f) * 100f).roundToInt().coerceIn(0, maxProg)
            progressTintList = android.content.res.ColorStateList.valueOf(accentColor)
            thumbTintList = android.content.res.ColorStateList.valueOf(COL_TEXT)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (fromUser) {
                        val value = Math.max(1.0f, Math.min(maxScale, 1.0f + (progress / 100f)))
                        valueTv.text = String.format("%.2fx", value)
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
                val current = 1.0f + seekBar.progress / 100f
                onChanged((current + delta).coerceIn(1.0f, maxScale))
            }
        }
        sliderRow.addView(stepButton("−", -0.1f), LinearLayout.LayoutParams(dp(34), dp(34)).apply { marginEnd = dp(6) })
        sliderRow.addView(seekBar, LinearLayout.LayoutParams(0, dp(38), 1f))
        sliderRow.addView(stepButton("+", 0.1f), LinearLayout.LayoutParams(dp(34), dp(34)).apply { marginStart = dp(6) })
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
            setOnClickListener { onToggle() }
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
        pill.text = if (enabled) "ATIVO" else "OFF"
        pill.setTextColor(if (enabled) COL_MINT else COL_TEXT_DIM)
        pill.background = roundedRect(
            if (enabled) 0xFF003B26.toInt() else COL_CARD,
            if (enabled) COL_MINT else COL_BORDER,
            radiusDp = 10,
            strokeDp = 1f
        )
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
