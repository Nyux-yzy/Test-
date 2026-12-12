package com.example.ui.screens.texture

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint as AndroidPaint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.GameRepository
import com.example.data.local.PreferencesRepository
import com.example.data.model.GameProfile
import com.example.data.model.TexturaLeveConfig
import com.example.data.model.TextureDetailLevel
import com.example.data.model.TextureQuickPreset
import com.example.overlay.FloatingOverlayBus
import com.example.shizuku.ShizukuBridge
import com.example.ui.components.GameAppIcon
import com.example.ui.theme.NexoraMonoStyles
import com.example.ui.components.NexoraOrbEmblem
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.random.Random

private enum class TexturaSubTab(val label: String) {
    TEXTURA("Textura"),
    MODO_LEVE("Modo Leve")
}

private val VIDEO_TEXTURE_LEVELS = listOf(
    TextureDetailLevel.ORIGINAL,
    TextureDetailLevel.LEVE,
    TextureDetailLevel.RETRO,
    TextureDetailLevel.BLOCOS,
    TextureDetailLevel.EXTREMO
)

private val VIDEO_QUICK_PRESETS = listOf(
    TextureQuickPreset.SUAVE,
    TextureQuickPreset.RETRO,
    TextureQuickPreset.BLOCOS_TOTAL,
    TextureQuickPreset.PERSONALIZADO
)

@Composable
fun TexturaLeveScreen(
    gameRepository: GameRepository,
    preferencesRepository: PreferencesRepository,
    initialPackageName: String = "",
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val pinnedGames by gameRepository.pinnedGames.collectAsStateWithLifecycle(initialValue = emptyList())

    var activeTab by remember { mutableStateOf(TexturaSubTab.TEXTURA) }
    var config by remember {
        mutableStateOf(
            TexturaLeveConfig(
                enabled = false,
                detailLevel = TextureDetailLevel.ORIGINAL,
                crispPixels = true,
                steppedDistance = false
            )
        )
    }
    var modoLeveEnabled by remember { mutableStateOf(false) }
    var modoLeveScalePct by remember { mutableIntStateOf(70) }
    var selectedPackage by remember(initialPackageName) {
        mutableStateOf(initialPackageName.ifBlank { FloatingOverlayBus.state.value.activeGamePackage })
    }

    LaunchedEffect(Unit) {
        config = preferencesRepository.texturaLeveConfig.first()
        modoLeveEnabled = preferencesRepository.modoLeveEnabled.first()
        modoLeveScalePct = preferencesRepository.modoLeveScalePct.first()
    }

    LaunchedEffect(pinnedGames) {
        if (selectedPackage.isBlank() && pinnedGames.isNotEmpty()) {
            selectedPackage = pinnedGames.first().packageName
        }
    }

    val activeGame: GameProfile? = remember(pinnedGames, selectedPackage) {
        pinnedGames.firstOrNull { it.packageName == selectedPackage } ?: pinnedGames.firstOrNull()
    }

    fun saveTextura(newConfig: TexturaLeveConfig) {
        scope.launch {
            preferencesRepository.setTexturaLeveConfig(newConfig)
            val targetPkg = activeGame?.packageName ?: selectedPackage
            val targetScale = if (newConfig.enabled) newConfig.detailLevel.scalePct else 100
            if (activeGame != null) {
                gameRepository.saveProfile(activeGame.copy(resolutionScale = targetScale))
            }
            val currentGfx = preferencesRepository.graphicsConsoleConfig.first()
            val mappedPreset = when {
                !newConfig.enabled && !newConfig.forceGpuDriver -> "EQUILIBRADO"
                targetScale <= 75 -> "ULTRA_BAIXO"
                targetScale <= 90 -> "BAIXO"
                else -> currentGfx.graphicsPreset
            }
            val mappedLod = when {
                !newConfig.enabled -> 0.0f
                targetScale <= 50 -> 4.0f
                targetScale <= 80 -> 2.0f
                else -> currentGfx.textureLodBias
            }
            preferencesRepository.setGraphicsConsoleConfig(
                currentGfx.copy(
                    graphicsPreset = mappedPreset,
                    gameScalePct = targetScale,
                    textureLodBias = mappedLod
                )
            )
            val overlay = FloatingOverlayBus.state.value
            val inGameSession = overlay.isServiceRunning && overlay.activeGamePackage.isNotBlank()
            FloatingOverlayBus.update {
                it.copy(
                    graphicsPreset = mappedPreset,
                    textureLodBias = mappedLod,
                    reducedGraphicsScale = targetScale / 100f,
                    texturaCrispPixels = newConfig.crispPixels,
                    texturaSteppedDistance = newConfig.steppedDistance,
                    texturaPreserveSensiAndHud = newConfig.preserveSensiAndHud,
                    texturaForceGpu = newConfig.forceGpuDriver,
                    activeGamePackage = targetPkg.ifBlank { it.activeGamePackage }
                )
            }
            val msg = if (inGameSession && ShizukuBridge.status.value.isReady) {
                ShizukuBridge.applyTexturaLeve(
                    packageName = targetPkg,
                    scaleFactor = targetScale / 100f,
                    crispPixels = newConfig.crispPixels,
                    steppedDistance = newConfig.steppedDistance,
                    performanceMode = true,
                    sensiX = overlay.sensiX,
                    sensiY = overlay.sensiY,
                    touchBoost = overlay.touchBoostEnabled,
                    preserveSensiAndHud = newConfig.preserveSensiAndHud,
                    forceGpu = newConfig.forceGpuDriver
                )
            } else {
                "Textura ${newConfig.detailLevel.label} salva para ${activeGame?.appName ?: "o jogo"}."
            }
            snackbarHostState.showSnackbar(msg)
        }
    }

    fun saveModoLeve(enabled: Boolean, scalePct: Int) {
        scope.launch {
            preferencesRepository.setModoLeveConfig(enabled, scalePct)
            val targetPkg = activeGame?.packageName ?: selectedPackage
            val effectivePct = if (enabled) scalePct else 100
            if (activeGame != null) {
                gameRepository.saveProfile(activeGame.copy(resolutionScale = effectivePct))
            }
            val currentGfx = preferencesRepository.graphicsConsoleConfig.first()
            val mappedPreset = when {
                !enabled -> "EQUILIBRADO"
                effectivePct <= 75 -> "ULTRA_BAIXO"
                else -> "BAIXO"
            }
            preferencesRepository.setGraphicsConsoleConfig(
                currentGfx.copy(
                    graphicsPreset = mappedPreset,
                    gameScalePct = effectivePct
                )
            )
            val overlay = FloatingOverlayBus.state.value
            val inGameSession = overlay.isServiceRunning && overlay.activeGamePackage.isNotBlank()
            FloatingOverlayBus.update {
                it.copy(
                    graphicsPreset = mappedPreset,
                    reducedGraphicsScale = effectivePct / 100f,
                    activeGamePackage = targetPkg.ifBlank { it.activeGamePackage }
                )
            }
            val msg = if (inGameSession && ShizukuBridge.status.value.isReady && targetPkg.isNotBlank()) {
                ShizukuBridge.applyReducedGraphics(
                    packageName = targetPkg,
                    scaleFactor = effectivePct / 100f,
                    performanceMode = true
                )
            } else {
                if (enabled) "Modo Leve $scalePct% salvo para ${activeGame?.appName ?: "o jogo"}."
                else "Resolução padrão restaurada para ${activeGame?.appName ?: "o jogo"}."
            }
            snackbarHostState.showSnackbar(msg)
        }
    }

    val cyanAccent = MaterialTheme.colorScheme.primary

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = onBack,
                        shape = RoundedCornerShape(15.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .size(44.dp)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(15.dp))
                            .testTag("textura_back_button")
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Voltar",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    NexoraOrbEmblem(size = 44.dp)
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "NEXORA  /  GRAPHICS",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Text(
                            text = "Textura & Modo Leve",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    if (activeGame != null) {
                        Text(
                            text = activeGame.appName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(17.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TexturaSubTab.entries.forEach { tab ->
                        val selected = activeTab == tab
                        Surface(
                            onClick = { activeTab = tab },
                            shape = RoundedCornerShape(13.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer
                            else Color.Transparent,
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .testTag("textura_subtab_${tab.name}")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = tab.label.uppercase(),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp)
            ) {
                val isWide = maxWidth >= 560.dp
                if (isWide) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(0.95f)
                                .fillMaxHeight(),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (activeTab == TexturaSubTab.TEXTURA) {
                                TextureComparisonPreviewCard(
                                    config = config,
                                    modifier = Modifier.weight(1f)
                                )
                                TargetGameActivationBar(
                                    activeGame = activeGame,
                                    pinnedGames = pinnedGames,
                                    enabled = config.enabled,
                                    onToggleEnabled = { config = config.copy(enabled = it) },
                                    onSelectGame = { selectedPackage = it.packageName }
                                )
                            } else {
                                ModoLeveComparisonPreviewCard(
                                    scalePct = if (modoLeveEnabled) modoLeveScalePct else 100,
                                    modifier = Modifier.weight(1f)
                                )
                                TargetGameActivationBar(
                                    activeGame = activeGame,
                                    pinnedGames = pinnedGames,
                                    enabled = modoLeveEnabled,
                                    onToggleEnabled = { modoLeveEnabled = it },
                                    onSelectGame = { selectedPackage = it.packageName }
                                )
                            }
                        }

                        Column(
                            modifier = Modifier
                                .weight(1.08f)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (activeTab == TexturaSubTab.TEXTURA) {
                                TexturaControlsPanel(
                                    config = config,
                                    cyanAccent = cyanAccent,
                                    onChangeConfig = { config = it },
                                    onRestoreOriginal = {
                                        val reset = TexturaLeveConfig(
                                            enabled = false,
                                            detailLevel = TextureDetailLevel.ORIGINAL,
                                            crispPixels = false,
                                            steppedDistance = false
                                        )
                                        config = reset
                                        saveTextura(reset)
                                    },
                                    onSave = { saveTextura(config) }
                                )
                            } else {
                                ModoLeveControlsPanel(
                                    scalePct = modoLeveScalePct,
                                    cyanAccent = cyanAccent,
                                    onChangeScalePct = {
                                        modoLeveEnabled = true
                                        modoLeveScalePct = it
                                    },
                                    onRestoreDefault = {
                                        modoLeveEnabled = false
                                        modoLeveScalePct = 70
                                        saveModoLeve(false, 100)
                                    },
                                    onSave = { saveModoLeve(modoLeveEnabled, modoLeveScalePct) }
                                )
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(bottom = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        if (activeTab == TexturaSubTab.TEXTURA) {
                            TextureComparisonPreviewCard(config = config)
                            TargetGameActivationBar(
                                activeGame = activeGame,
                                pinnedGames = pinnedGames,
                                enabled = config.enabled,
                                onToggleEnabled = { config = config.copy(enabled = it) },
                                onSelectGame = { selectedPackage = it.packageName }
                            )
                            TexturaControlsPanel(
                                config = config,
                                cyanAccent = cyanAccent,
                                onChangeConfig = { config = it },
                                onRestoreOriginal = {
                                    val reset = TexturaLeveConfig(
                                        enabled = false,
                                        detailLevel = TextureDetailLevel.ORIGINAL,
                                        crispPixels = false,
                                        steppedDistance = false
                                    )
                                    config = reset
                                    saveTextura(reset)
                                },
                                onSave = { saveTextura(config) }
                            )
                        } else {
                            ModoLeveComparisonPreviewCard(
                                scalePct = if (modoLeveEnabled) modoLeveScalePct else 100
                            )
                            TargetGameActivationBar(
                                activeGame = activeGame,
                                pinnedGames = pinnedGames,
                                enabled = modoLeveEnabled,
                                onToggleEnabled = { modoLeveEnabled = it },
                                onSelectGame = { selectedPackage = it.packageName }
                            )
                            ModoLeveControlsPanel(
                                scalePct = modoLeveScalePct,
                                cyanAccent = cyanAccent,
                                onChangeScalePct = {
                                    modoLeveEnabled = true
                                    modoLeveScalePct = it
                                },
                                onRestoreDefault = {
                                    modoLeveEnabled = false
                                    modoLeveScalePct = 70
                                    saveModoLeve(false, 100)
                                },
                                onSave = { saveModoLeve(modoLeveEnabled, modoLeveScalePct) }
                            )
                        }
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(16.dp)
        )
    }
}

@Composable
private fun TextureComparisonPreviewCard(
    config: TexturaLeveConfig,
    modifier: Modifier = Modifier
) {
    val baseBitmap = remember { createProceduralSceneBitmap(280, 190) }
    val afterBitmap = remember(config.detailLevel, config.steppedDistance, config.crispPixels, config.enabled) {
        if (!config.enabled || config.detailLevel == TextureDetailLevel.ORIGINAL) {
            baseBitmap
        } else {
            createDownsampledSceneBitmap(
                source = baseBitmap,
                detailLevel = config.detailLevel,
                steppedDistance = config.steppedDistance,
                smooth = !config.crispPixels
            )
        }
    }

    var splitFraction by remember { mutableFloatStateOf(0.5f) }
    var holdingBefore by remember { mutableStateOf(false) }

    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1.42f, matchHeightConstraintsFirst = true)
            .clip(shape)
            .border(1.5.dp, Color(0xFF202B3A), shape)
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    splitFraction = (change.position.x / size.width.toFloat()).coerceIn(0.08f, 0.92f)
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val splitX = if (holdingBefore) w else w * splitFraction

            clipRect(left = 0f, top = 0f, right = splitX, bottom = h) {
                drawImage(
                    image = baseBitmap,
                    dstOffset = IntOffset.Zero,
                    dstSize = IntSize(w.roundToInt(), h.roundToInt()),
                    filterQuality = FilterQuality.Medium
                )
            }

            if (!holdingBefore) {
                clipRect(left = splitX, top = 0f, right = w, bottom = h) {
                    drawImage(
                        image = afterBitmap,
                        dstOffset = IntOffset.Zero,
                        dstSize = IntSize(w.roundToInt(), h.roundToInt()),
                        filterQuality = if (config.crispPixels && config.enabled) {
                            FilterQuality.None
                        } else {
                            FilterQuality.Low
                        }
                    )
                }

                drawLine(
                    color = Color.White.copy(alpha = 0.92f),
                    start = Offset(splitX, 0f),
                    end = Offset(splitX, h),
                    strokeWidth = 2.dp.toPx()
                )
            }
        }

        Surface(
            color = Color(0xCC06090E),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
        ) {
            Text(
                text = "ANTES",
                style = NexoraMonoStyles.metricSmall,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }

        if (!holdingBefore) {
            Surface(
                color = Color(0xCC06090E),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
            ) {
                Text(
                    text = "DEPOIS",
                    style = NexoraMonoStyles.metricSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val handleX = maxWidth * splitFraction - 18.dp
                Surface(
                    shape = CircleShape,
                    color = Color.White,
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .offset(x = handleX)
                        .size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.CompareArrows,
                            contentDescription = "Arrastar comparação",
                            tint = Color(0xFF0A1220),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color(0xD90A1019),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(10.dp)
                .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(12.dp))
                .pointerInput(Unit) {
                    detectTapGestures(
                        onPress = {
                            holdingBefore = true
                            tryAwaitRelease()
                            holdingBefore = false
                        }
                    )
                }
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.TouchApp,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Segure: Antes",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White
                )
            }
        }
    }
}

@Composable
private fun ModoLeveComparisonPreviewCard(
    scalePct: Int,
    modifier: Modifier = Modifier
) {
    val baseBitmap = remember { createHudSceneBitmap(320, 210) }
    val afterBitmap = remember(scalePct) {
        if (scalePct >= 99) baseBitmap
        else {
            val cols = (320 * (scalePct / 100f) * 0.45f).roundToInt().coerceAtLeast(36)
            val rows = (210 * (scalePct / 100f) * 0.45f).roundToInt().coerceAtLeast(24)
            val srcAndroid = Bitmap.createBitmap(baseBitmap.width, baseBitmap.height, Bitmap.Config.ARGB_8888)
            val buf = IntArray(baseBitmap.width * baseBitmap.height)
            baseBitmap.readPixels(buf)
            srcAndroid.setPixels(buf, 0, baseBitmap.width, 0, 0, baseBitmap.width, baseBitmap.height)
            Bitmap.createScaledBitmap(srcAndroid, cols, rows, true).asImageBitmap()
        }
    }

    var splitFraction by remember { mutableFloatStateOf(0.5f) }
    var holdingBefore by remember { mutableStateOf(false) }

    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1.42f, matchHeightConstraintsFirst = true)
            .clip(shape)
            .border(1.5.dp, Color(0xFF202B3A), shape)
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    splitFraction = (change.position.x / size.width.toFloat()).coerceIn(0.08f, 0.92f)
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val splitX = if (holdingBefore) w else w * splitFraction

            clipRect(left = 0f, top = 0f, right = splitX, bottom = h) {
                drawImage(
                    image = baseBitmap,
                    dstOffset = IntOffset.Zero,
                    dstSize = IntSize(w.roundToInt(), h.roundToInt()),
                    filterQuality = FilterQuality.Medium
                )
            }

            if (!holdingBefore) {
                clipRect(left = splitX, top = 0f, right = w, bottom = h) {
                    drawImage(
                        image = afterBitmap,
                        dstOffset = IntOffset.Zero,
                        dstSize = IntSize(w.roundToInt(), h.roundToInt()),
                        filterQuality = FilterQuality.Low
                    )
                }

                drawLine(
                    color = Color.White.copy(alpha = 0.92f),
                    start = Offset(splitX, 0f),
                    end = Offset(splitX, h),
                    strokeWidth = 2.dp.toPx()
                )
            }
        }

        // Crisp simulated game HUD matching video 00:02
        Surface(
            color = Color(0xAA070B12),
            shape = RoundedCornerShape(6.dp),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 10.dp)
        ) {
            Text(
                text = "ZONA SEGURA 02:41",
                style = NexoraMonoStyles.metricSmall,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }

        Surface(
            color = Color(0xCC06090E),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
        ) {
            Text(
                text = "ANTES",
                style = NexoraMonoStyles.metricSmall,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }

        if (!holdingBefore) {
            Surface(
                color = Color(0xCC06090E),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
            ) {
                Text(
                    text = "DEPOIS",
                    style = NexoraMonoStyles.metricSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val handleX = maxWidth * splitFraction - 18.dp
                Surface(
                    shape = CircleShape,
                    color = Color.White,
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .offset(x = handleX)
                        .size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.CompareArrows,
                            contentDescription = "Arrastar comparação",
                            tint = Color(0xFF0A1220),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text("HP 200", style = NexoraMonoStyles.metricSmall, color = Color.White)
            Box(
                modifier = Modifier
                    .width(96.dp)
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF22303D))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.86f)
                        .fillMaxHeight()
                        .background(Color.White)
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color(0xD90A1019),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(10.dp)
                .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(12.dp))
                .pointerInput(Unit) {
                    detectTapGestures(
                        onPress = {
                            holdingBefore = true
                            tryAwaitRelease()
                            holdingBefore = false
                        }
                    )
                }
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.TouchApp,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Segure: Antes",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White
                )
            }
        }
    }
}

@Composable
private fun TargetGameActivationBar(
    activeGame: GameProfile?,
    pinnedGames: List<GameProfile>,
    enabled: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectGame: (GameProfile) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF091430),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, Color(0xFF1A3A75), RoundedCornerShape(18.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (activeGame != null) {
                GameAppIcon(
                    packageName = activeGame.packageName,
                    appName = activeGame.appName,
                    size = 42.dp
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = activeGame?.appName ?: "Selecionar Jogo",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (activeGame != null) "Ativar para ${activeGame.appName}" else "Adicione um jogo no Espaço",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF8C9BB0),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (pinnedGames.size > 1) {
                Text(
                    text = "Trocar",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            val idx = pinnedGames.indexOfFirst { it.packageName == activeGame?.packageName }
                            val next = pinnedGames[(idx + 1) % pinnedGames.size]
                            onSelectGame(next)
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
            Switch(
                checked = enabled,
                onCheckedChange = onToggleEnabled,
                modifier = Modifier.testTag("textura_enable_switch")
            )
        }
    }
}

@Composable
private fun TexturaControlsPanel(
    config: TexturaLeveConfig,
    cyanAccent: Color,
    onChangeConfig: (TexturaLeveConfig) -> Unit,
    onRestoreOriginal: () -> Unit,
    onSave: () -> Unit
) {
    val activePreset = config.activePreset

    Text(
        text = "PRESET RÁPIDO",
        style = NexoraMonoStyles.metricSmall,
        color = Color(0xFF8C9BB0),
        letterSpacing = 1.4.sp
    )

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF091430),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, Color(0xFF1A3A75), RoundedCornerShape(18.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            VIDEO_QUICK_PRESETS.forEach { preset ->
                val selected = activePreset == preset ||
                    (preset == TextureQuickPreset.PERSONALIZADO && activePreset == TextureQuickPreset.MASSINHA)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(if (selected) cyanAccent else Color.Transparent)
                        .clickable { onChangeConfig(config.applyQuickPreset(preset)) }
                        .testTag("textura_preset_${preset.name}")
                ) {
                    Text(
                        text = preset.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary else Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Detalhe da Textura",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
        Text(
            text = config.detailLevel.label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = cyanAccent
        )
    }

    val currentIdx = VIDEO_TEXTURE_LEVELS.indexOf(config.detailLevel).let { if (it >= 0) it else 0 }

    Slider(
        value = currentIdx.toFloat(),
        onValueChange = { raw ->
            val idx = raw.roundToInt().coerceIn(0, VIDEO_TEXTURE_LEVELS.lastIndex)
            val chosen = VIDEO_TEXTURE_LEVELS[idx]
            onChangeConfig(
                config.copy(
                    enabled = chosen != TextureDetailLevel.ORIGINAL,
                    detailLevel = chosen
                )
            )
        },
        valueRange = 0f..(VIDEO_TEXTURE_LEVELS.lastIndex.toFloat()),
        steps = VIDEO_TEXTURE_LEVELS.size - 2,
        colors = SliderDefaults.colors(
            thumbColor = Color.White,
            activeTrackColor = cyanAccent,
            inactiveTrackColor = Color(0xFF233040)
        ),
        modifier = Modifier.testTag("textura_detail_slider")
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        VIDEO_TEXTURE_LEVELS.forEach { level ->
            val selected = config.detailLevel == level
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (selected) cyanAccent.copy(alpha = 0.14f) else Color.Transparent)
                    .border(
                        width = 1.dp,
                        color = if (selected) cyanAccent else Color.Transparent,
                        shape = RoundedCornerShape(10.dp)
                    )
                    .clickable {
                        onChangeConfig(
                            config.copy(
                                enabled = level != TextureDetailLevel.ORIGINAL,
                                detailLevel = level
                            )
                        )
                    }
                    .padding(vertical = 6.dp, horizontal = 3.dp)
                    .testTag("textura_step_${level.name}")
            ) {
                MiniTextureTileSwatch(level = level, selected = selected, accent = cyanAccent)
                Spacer(Modifier.width(4.dp))
                Text(
                    text = level.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) Color.White else Color(0xFF8C9BB0),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ToggleFeatureBox(
            title = "Filtro da prévia",
            subtitle = if (config.crispPixels) "Nearest · em blocos" else "Bilinear · suave",
            checked = config.crispPixels,
            onCheckedChange = { onChangeConfig(config.copy(enabled = true, crispPixels = it)) },
            testTag = "textura_crisp_pixels_switch",
            modifier = Modifier.weight(1f)
        )
        ToggleFeatureBox(
            title = "Distância em Degraus",
            subtitle = "A mudança de detalhe de perto para longe fica em degraus.",
            checked = config.steppedDistance,
            onCheckedChange = { onChangeConfig(config.copy(enabled = true, steppedDistance = it)) },
            testTag = "textura_stepped_distance_switch",
            modifier = Modifier.weight(1f)
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Rounded.Info, contentDescription = null, tint = cyanAccent, modifier = Modifier.size(16.dp))
            Text(
                text = "Mudou durante o jogo? Feche o jogo e abra de novo.",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF8C9BB0)
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Rounded.Lightbulb, contentDescription = null, tint = Color(0xFFFBBF24), modifier = Modifier.size(16.dp))
            Text(
                text = "Fica mais visível com os gráficos do jogo no mínimo.",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF8C9BB0)
            )
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OutlinedButton(
            onClick = onRestoreOriginal,
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier
                .weight(0.95f)
                .height(48.dp)
                .testTag("textura_restore_button")
        ) {
            Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Restaurar Original", maxLines = 1)
        }

        Button(
            onClick = onSave,
            shape = RoundedCornerShape(22.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = cyanAccent,
                contentColor = Color(0xFF04131E)
            ),
            modifier = Modifier
                .weight(1.25f)
                .height(48.dp)
                .testTag("textura_save_button")
        ) {
            Text("Salvar", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ModoLeveControlsPanel(
    scalePct: Int,
    cyanAccent: Color,
    onChangeScalePct: (Int) -> Unit,
    onRestoreDefault: () -> Unit,
    onSave: () -> Unit
) {
    Spacer(Modifier.height(4.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Resolução do jogo",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
        Text(
            text = "${scalePct}%",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = cyanAccent
        )
    }

    Slider(
        value = scalePct.toFloat(),
        onValueChange = { raw ->
            val stepped = ((raw / 5f).roundToInt() * 5).coerceIn(30, 90)
            onChangeScalePct(stepped)
        },
        valueRange = 30f..90f,
        steps = 11,
        colors = SliderDefaults.colors(
            thumbColor = Color.White,
            activeTrackColor = cyanAccent,
            inactiveTrackColor = Color(0xFF233040)
        ),
        modifier = Modifier.testTag("modo_leve_scale_slider")
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text("50%", style = NexoraMonoStyles.metricSmall, color = Color(0xFF8C9BB0))
        Text("RECOMENDADO", style = NexoraMonoStyles.metricSmall, color = cyanAccent, fontWeight = FontWeight.Bold)
        Text("90%", style = NexoraMonoStyles.metricSmall, color = Color(0xFF8C9BB0))
    }

    Spacer(Modifier.height(8.dp))

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF091430),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, Color(0xFF1A3A75), RoundedCornerShape(18.dp))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Info, contentDescription = null, tint = cyanAccent, modifier = Modifier.size(16.dp))
                Text(
                    text = "Aplicado por jogo (Android 12+) — seu launcher e notificações ficam em resolução normal.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFB6C2D2)
                )
            }
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Lightbulb, contentDescription = null, tint = Color(0xFFFBBF24), modifier = Modifier.size(16.dp))
                Text(
                    text = "Diminuir a resolução reduz o uso de GPU e evita quedas de FPS em batalhas pesadas.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFB6C2D2)
                )
            }
        }
    }

    Spacer(Modifier.height(12.dp))

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OutlinedButton(
            onClick = onRestoreDefault,
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier
                .weight(0.95f)
                .height(48.dp)
                .testTag("modo_leve_restore_button")
        ) {
            Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Restaurar Padrão", maxLines = 1)
        }

        Button(
            onClick = onSave,
            shape = RoundedCornerShape(22.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = cyanAccent,
                contentColor = Color(0xFF04131E)
            ),
            modifier = Modifier
                .weight(1.25f)
                .height(48.dp)
                .testTag("modo_leve_save_button")
        ) {
            Text("Salvar", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ToggleFeatureBox(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(18.dp)
    Surface(
        shape = shape,
        color = Color(0xFF091430),
        modifier = modifier
            .border(1.dp, Color(0xFF1A3A75), shape)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = checked,
                    onCheckedChange = onCheckedChange,
                    modifier = Modifier.testTag(testTag)
                )
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF8C9BB0)
            )
        }
    }
}

@Composable
private fun MiniTextureTileSwatch(
    level: TextureDetailLevel,
    selected: Boolean,
    accent: Color
) {
    val cells = when (level) {
        TextureDetailLevel.ORIGINAL -> 5
        TextureDetailLevel.LEVE -> 4
        TextureDetailLevel.MASSINHA -> 4
        TextureDetailLevel.RETRO -> 3
        TextureDetailLevel.BLOCOS -> 2
        TextureDetailLevel.EXTREMO -> 2
    }
    val tint = if (selected) accent else Color(0xFF94A3B8)
    Canvas(
        modifier = Modifier
            .size(16.dp)
            .clip(RoundedCornerShape(4.dp))
    ) {
        val cellSize = size.width / cells
        for (y in 0 until cells) {
            for (x in 0 until cells) {
                val shade = if ((x + y) % 2 == 0) 0.9f else 0.35f
                drawRect(
                    color = tint.copy(alpha = shade),
                    topLeft = Offset(x * cellSize, y * cellSize),
                    size = Size(cellSize, cellSize)
                )
            }
        }
    }
}

private fun createProceduralSceneBitmap(width: Int, height: Int): ImageBitmap {
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bmp)
    val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG)
    val rng = Random(42)

    val wallHeight = (height * 0.42f).roundToInt()

    paint.color = android.graphics.Color.rgb(42, 34, 28)
    canvas.drawRect(0f, 0f, width.toFloat(), wallHeight.toFloat(), paint)

    val rows = 4
    val brickH = wallHeight.toFloat() / rows
    val brickW = 36f
    for (r in 0 until rows) {
        val offset = if (r % 2 == 1) -brickW / 2f else 0f
        var x = offset
        while (x < width) {
            val baseTone = rng.nextInt(96, 148)
            val moss = rng.nextFloat() < 0.25f
            paint.color = if (moss) {
                android.graphics.Color.rgb((baseTone * 0.78f).toInt(), baseTone + 10, (baseTone * 0.55f).toInt())
            } else {
                android.graphics.Color.rgb(baseTone, (baseTone * 0.80f).toInt(), (baseTone * 0.66f).toInt())
            }
            canvas.drawRect(x + 2f, r * brickH + 2f, x + brickW - 2f, (r + 1) * brickH - 2f, paint)
            paint.color = android.graphics.Color.argb(45, 255, 235, 210)
            canvas.drawRect(x + 4f, r * brickH + 3f, x + brickW - 5f, r * brickH + 5f, paint)
            x += brickW
        }
    }

    for (y in wallHeight until height) {
        val t = (y - wallHeight).toFloat() / (height - wallHeight).coerceAtLeast(1)
        val r = (74 - t * 28).toInt().coerceIn(20, 120)
        val g = (84 - t * 24).toInt().coerceIn(30, 130)
        val b = (56 - t * 20).toInt().coerceIn(20, 90)
        paint.color = android.graphics.Color.rgb(r, g, b)
        canvas.drawLine(0f, y.toFloat(), width.toFloat(), y.toFloat(), paint)
    }

    for (i in 0 until 200) {
        val gx = rng.nextFloat() * width
        val gy = wallHeight + rng.nextFloat() * (height - wallHeight)
        val depth = (gy - wallHeight) / (height - wallHeight)
        val len = 6f + depth * 12f
        val isBright = rng.nextFloat() > 0.35f
        paint.color = if (isBright) android.graphics.Color.rgb(88, 138, 52)
        else android.graphics.Color.rgb(58, 102, 42)
        paint.strokeWidth = 1.5f + depth * 1.4f
        canvas.drawLine(gx, gy, gx - 5f - depth * 4f, gy + len, paint)
    }

    return bmp.asImageBitmap()
}

private fun createHudSceneBitmap(width: Int, height: Int): ImageBitmap {
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bmp)
    val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG)
    val horizon = height * 0.44f

    paint.color = android.graphics.Color.rgb(34, 52, 74)
    canvas.drawRect(0f, 0f, width.toFloat(), horizon, paint)

    paint.color = android.graphics.Color.rgb(66, 86, 62)
    canvas.drawRect(0f, horizon, width.toFloat(), height.toFloat(), paint)

    // Distant structures
    paint.color = android.graphics.Color.rgb(48, 58, 70)
    canvas.drawRect(width * 0.15f, horizon - 28f, width * 0.34f, horizon + 6f, paint)
    canvas.drawRect(width * 0.56f, horizon - 38f, width * 0.82f, horizon + 10f, paint)

    // Foreground ground lines
    paint.color = android.graphics.Color.argb(45, 255, 255, 255)
    canvas.drawLine(0f, horizon, width.toFloat(), horizon, paint)
    return bmp.asImageBitmap()
}

private fun createDownsampledSceneBitmap(
    source: ImageBitmap,
    detailLevel: TextureDetailLevel,
    steppedDistance: Boolean,
    smooth: Boolean
): ImageBitmap {
    val srcAndroid = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
    val buffer = IntArray(source.width * source.height)
    source.readPixels(buffer)
    srcAndroid.setPixels(buffer, 0, source.width, 0, 0, source.width, source.height)

    val cols = detailLevel.previewGridCount.coerceAtLeast(6)
    val rows = ((cols.toFloat() * source.height) / source.width).roundToInt().coerceAtLeast(5)
    val tiny = Bitmap.createScaledBitmap(srcAndroid, cols, rows, smooth)

    if (!steppedDistance) {
        return tiny.asImageBitmap()
    }

    val out = Bitmap.createScaledBitmap(tiny, source.width, source.height, smooth)
    val canvas = AndroidCanvas(out)
    val farCols = (cols * 0.55f).roundToInt().coerceAtLeast(4)
    val farRows = (rows * 0.55f).roundToInt().coerceAtLeast(4)
    val farTiny = Bitmap.createScaledBitmap(srcAndroid, farCols, farRows, true)
    val farFull = Bitmap.createScaledBitmap(farTiny, source.width, source.height, smooth)

    val bandTop = (source.height * 0.42f).roundToInt()
    val bandMid = (source.height * 0.68f).roundToInt()
    val paint = AndroidPaint()
    canvas.drawBitmap(
        farFull,
        android.graphics.Rect(0, bandTop, source.width, bandMid),
        android.graphics.Rect(0, bandTop, source.width, bandMid),
        paint
    )
    return out.asImageBitmap()
}
