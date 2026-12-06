package com.example.ui.screens.texture

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.content.ContentResolver
import android.net.Uri
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint as AndroidPaint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.GridView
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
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
import com.example.ui.theme.ZayonMonoStyles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.random.Random

@Composable
fun TexturaLeveScreen(
    gameRepository: GameRepository,
    preferencesRepository: PreferencesRepository,
    initialPackageName: String = "",
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val pinnedGames by gameRepository.pinnedGames.collectAsStateWithLifecycle(initialValue = emptyList())
    val shizukuStatus by ShizukuBridge.status.collectAsStateWithLifecycle()

    var config by remember {
        mutableStateOf(
            TexturaLeveConfig(
                enabled = true,
                detailLevel = TextureDetailLevel.EXTREMO,
                crispPixels = true,
                steppedDistance = false
            )
        )
    }
    var selectedPackage by remember(initialPackageName) {
        mutableStateOf(initialPackageName.ifBlank { FloatingOverlayBus.state.value.activeGamePackage })
    }

    LaunchedEffect(Unit) {
        config = preferencesRepository.texturaLeveConfig.first()
    }

    LaunchedEffect(pinnedGames) {
        if (selectedPackage.isBlank() && pinnedGames.isNotEmpty()) {
            selectedPackage = pinnedGames.first().packageName
        }
    }

    val activeGame: GameProfile? = remember(pinnedGames, selectedPackage) {
        pinnedGames.firstOrNull { it.packageName == selectedPackage } ?: pinnedGames.firstOrNull()
    }

    fun saveAndApply(newConfig: TexturaLeveConfig) {
        scope.launch {
            preferencesRepository.setTexturaLeveConfig(newConfig)
            val targetPkg = activeGame?.packageName ?: selectedPackage
            val targetScale = if (newConfig.enabled) newConfig.detailLevel.scalePct else 100
            if (activeGame != null) {
                gameRepository.saveProfile(activeGame.copy(resolutionScale = targetScale))
            }
            val overlay = FloatingOverlayBus.state.value
            FloatingOverlayBus.update {
                it.copy(
                    reducedGraphicsScale = targetScale / 100f,
                    texturaCrispPixels = newConfig.crispPixels,
                    texturaSteppedDistance = newConfig.steppedDistance,
                    texturaPreserveSensiAndHud = newConfig.preserveSensiAndHud,
                    texturaForceGpu = newConfig.forceGpuDriver,
                    activeGamePackage = targetPkg.ifBlank { it.activeGamePackage }
                )
            }
            val msg = if (ShizukuBridge.status.value.isReady) {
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
                "Textura ${newConfig.detailLevel.label} salva (${targetScale}%). Autorize o Shizuku-Next para aplicar no sistema."
            }
            snackbarHostState.showSnackbar(msg)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Bar matching Zayon Textura Leve Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .size(44.dp)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("textura_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Voltar",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GridView,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "ZAYON GAME SPACE",
                        style = ZayonMonoStyles.metricSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Textura Leve",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                if (!shizukuStatus.isReady) {
                    OutlinedButton(
                        onClick = {
                            if (shizukuStatus.isBinderAlive) {
                                ShizukuBridge.requestPermission()
                            } else if (shizukuStatus.isShizukuInstalled) {
                                ShizukuBridge.openShizukuApp(context)
                            } else {
                                ShizukuBridge.openShizukuNextDownload(context)
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(40.dp)
                    ) {
                        Text(
                            text = if (shizukuStatus.isShizukuInstalled) "Shizuku-Next" else "Baixar Shizuku-Next",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp)
            ) {
                val isWide = maxWidth >= 620.dp

                if (isWide) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(0.92f)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            TextureComparisonPreviewCard(config = config)
                            TextureImageLabCard()
                            TargetGameActivationCard(
                                activeGame = activeGame,
                                pinnedGames = pinnedGames,
                                enabled = config.enabled,
                                onToggleEnabled = { config = config.copy(enabled = it) },
                                onSelectGame = { selectedPackage = it.packageName }
                            )
                            GraphicsEffectsGuidanceCard()
                        }

                        Column(
                            modifier = Modifier
                                .weight(1.15f)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            TexturaControlsPanel(
                                config = config,
                                onChangeConfig = { config = it },
                                onRestoreOriginal = {
                                    val reset = TexturaLeveConfig(
                                        enabled = false,
                                        detailLevel = TextureDetailLevel.ORIGINAL,
                                        crispPixels = false,
                                        steppedDistance = false,
                                        preserveSensiAndHud = true,
                                        forceGpuDriver = false
                                    )
                                    config = reset
                                    saveAndApply(reset)
                                },
                                onSave = { saveAndApply(config) }
                            )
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
                        TextureComparisonPreviewCard(config = config)
                            TextureImageLabCard()
                        TargetGameActivationCard(
                            activeGame = activeGame,
                            pinnedGames = pinnedGames,
                            enabled = config.enabled,
                            onToggleEnabled = { config = config.copy(enabled = it) },
                            onSelectGame = { selectedPackage = it.packageName }
                        )
                        GraphicsEffectsGuidanceCard()
                        TexturaControlsPanel(
                            config = config,
                            onChangeConfig = { config = it },
                            onRestoreOriginal = {
                                val reset = TexturaLeveConfig(
                                    enabled = false,
                                    detailLevel = TextureDetailLevel.ORIGINAL,
                                    crispPixels = false,
                                    steppedDistance = false,
                                    preserveSensiAndHud = true,
                                    forceGpuDriver = false
                                )
                                config = reset
                                saveAndApply(reset)
                            },
                            onSave = { saveAndApply(config) }
                        )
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
private fun TextureImageLabCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var originalBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var processedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var previewBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var scalePercent by remember { mutableStateOf(75) }
    var status by remember { mutableStateOf("Escolha uma imagem para testar a redução de textura.") }

    fun processImage(percent: Int) {
        val source = originalBitmap ?: return
        scalePercent = percent
        scope.launch {
            val result = withContext(Dispatchers.Default) {
                val width = (source.width * percent / 100f).roundToInt().coerceAtLeast(1)
                val height = (source.height * percent / 100f).roundToInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(source, width, height, false)
            }
            processedBitmap = result
            previewBitmap = withContext(Dispatchers.Default) {
                Bitmap.createScaledBitmap(result, source.width, source.height, false).asImageBitmap()
            }
            status = "Prévia em ${percent}% — arquivo original preservado."
        }
    }

    val openImage = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                status = "Carregando imagem..."
                val decoded = runCatching {
                    withContext(Dispatchers.IO) {
                        decodeTextureImage(context.contentResolver, uri)
                    }
                }.getOrNull()
                if (decoded == null) {
                    status = "Não foi possível abrir essa imagem."
                } else {
                    originalBitmap = decoded
                    processImage(scalePercent)
                }
            }
        }
    }

    val saveImage = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/png")
    ) { uri: Uri? ->
        val imageToSave = processedBitmap
        if (uri != null && imageToSave != null) {
            scope.launch {
                val saved = runCatching {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { output ->
                            imageToSave.compress(Bitmap.CompressFormat.PNG, 100, output)
                        } ?: false
                    }
                }.getOrDefault(false)
                status = if (saved) "PNG exportado. A imagem original não foi alterada." else "Falha ao exportar o PNG."
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "LABORATÓRIO DE TEXTURAS",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "Inspirado no redimensionamento do Benimaru. Teste em uma imagem escolhida por você; isso não modifica arquivos internos do jogo.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedButton(
                onClick = { openImage.launch(arrayOf("image/png", "image/jpeg", "image/webp")) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Escolher imagem")
            }

            if (originalBitmap != null && previewBitmap != null && processedBitmap != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Original", style = MaterialTheme.typography.labelSmall)
                        Image(
                            bitmap = originalBitmap!!.asImageBitmap(),
                            contentDescription = "Imagem original",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(112.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surface)
                        )
                        Text(
                            "${originalBitmap!!.width} × ${originalBitmap!!.height}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Prévia reduzida", style = MaterialTheme.typography.labelSmall)
                        Image(
                            bitmap = previewBitmap!!,
                            contentDescription = "Prévia da textura reduzida",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(112.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surface)
                        )
                        Text(
                            "${processedBitmap!!.width} × ${processedBitmap!!.height}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(100, 75, 50).forEach { percent ->
                        OutlinedButton(
                            onClick = { processImage(percent) },
                            modifier = Modifier.weight(1f),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp)
                        ) {
                            Text(
                                text = "${percent}%",
                                fontWeight = if (scalePercent == percent) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
                Button(
                    onClick = { saveImage.launch("zayon-textura-${scalePercent}.png") },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = processedBitmap != null
                ) {
                    Text("Exportar PNG reduzido")
                }
            }

            Text(
                text = status,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun decodeTextureImage(
    resolver: ContentResolver,
    uri: Uri
): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) } ?: return null
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    val maxDimension = maxOf(bounds.outWidth, bounds.outHeight)
    var sampleSize = 1
    while (maxDimension / sampleSize > 2048) {
        sampleSize *= 2
    }
    val options = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    return resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
}

@Composable
private fun TextureComparisonPreviewCard(
    config: TexturaLeveConfig,
    modifier: Modifier = Modifier
) {
    val baseBitmap = remember { createProceduralSceneBitmap(240, 176) }
    val afterBitmap = remember(config.detailLevel, config.steppedDistance, config.enabled) {
        if (!config.enabled || config.detailLevel == TextureDetailLevel.ORIGINAL) {
            baseBitmap
        } else {
            createDownsampledSceneBitmap(
                source = baseBitmap,
                detailLevel = config.detailLevel,
                steppedDistance = config.steppedDistance
            )
        }
    }

    var splitFraction by remember { mutableFloatStateOf(0.5f) }
    var holdingBefore by remember { mutableStateOf(false) }

    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1.36f)
            .clip(shape)
            .border(1.5.dp, MaterialTheme.colorScheme.outlineVariant, shape)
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

            // Draw ANTES (Left)
            clipRect(left = 0f, top = 0f, right = splitX, bottom = h) {
                drawImage(
                    image = baseBitmap,
                    dstOffset = IntOffset.Zero,
                    dstSize = IntSize(w.roundToInt(), h.roundToInt()),
                    filterQuality = FilterQuality.Medium
                )
            }

            // Draw DEPOIS (Right)
            if (!holdingBefore) {
                clipRect(left = splitX, top = 0f, right = w, bottom = h) {
                    drawImage(
                        image = afterBitmap,
                        dstOffset = IntOffset.Zero,
                        dstSize = IntSize(w.roundToInt(), h.roundToInt()),
                        filterQuality = if (config.crispPixels && config.enabled) {
                            FilterQuality.None
                        } else {
                            FilterQuality.Medium
                        }
                    )
                }

                // Vertical Split Line
                drawLine(
                    color = Color.White.copy(alpha = 0.9f),
                    start = Offset(splitX, 0f),
                    end = Offset(splitX, h),
                    strokeWidth = 2.5.dp.toPx()
                )
            }
        }

        // ANTES / DEPOIS Badges
        Surface(
            color = Color(0xAA070C14),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
        ) {
            Text(
                text = "ANTES",
                style = ZayonMonoStyles.metricSmall,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }

        if (!holdingBefore) {
            Surface(
                color = Color(0xAA070C14),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
            ) {
                Text(
                    text = "DEPOIS",
                    style = ZayonMonoStyles.metricSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            // Center draggable ↔ handle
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

        // Bottom-right "Segure: Antes" press-and-hold pill
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color(0xCC0C1524),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(10.dp)
                .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TargetGameActivationCard(
    activeGame: GameProfile?,
    pinnedGames: List<GameProfile>,
    enabled: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectGame: (GameProfile) -> Unit
) {
    val shape = RoundedCornerShape(18.dp)
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (activeGame != null) {
                    GameAppIcon(
                        packageName = activeGame.packageName,
                        appName = activeGame.appName,
                        size = 44.dp
                    )
                } else {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GridView,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = activeGame?.appName ?: "Nenhum jogo selecionado",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (activeGame != null) "Ativar para ${activeGame.appName}" else "Adicione um jogo no Espaço",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = onToggleEnabled,
                    modifier = Modifier.testTag("textura_enable_switch")
                )
            }

            if (pinnedGames.size > 1) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    pinnedGames.take(4).forEach { game ->
                        val selected = activeGame?.packageName == game.packageName
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                            else MaterialTheme.colorScheme.background,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .border(
                                    1.dp,
                                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable { onSelectGame(game) }
                        ) {
                            Text(
                                text = game.appName,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GraphicsEffectsGuidanceCard(
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(18.dp)
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "OTIMIZAÇÃO DE EFEITOS DO JOGO",
                style = ZayonMonoStyles.metricSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "Para reduzir o trabalho da GPU, ajuste estas opções nas configurações gráficas do próprio jogo:",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            GraphicsGuidanceRow("Sombras", "Desativadas ou no mínimo")
            GraphicsGuidanceRow("Partículas", "Baixa quantidade ou qualidade")
            GraphicsGuidanceRow("Efeitos visuais", "Baixo")
            GraphicsGuidanceRow("Qualidade das texturas", "Baixa ou média, conforme a memória disponível")
            GraphicsGuidanceRow("Filtragem pixelada", "GL_NEAREST é controle do renderizador do jogo; a prévia do Zayon usa amostragem sem suavização.")
            Text(
                text = "Massinha (experimental): solicita escala de renderização de 70% pelo Game Mode. Em aparelhos compatíveis, a imagem inteira pode ficar mais suave, inclusive o HUD. Isso não troca os arquivos de textura do jogo e pode não ser aceito pelo dispositivo.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.tertiary
            )
            Text(
                text = "Limitação: um aplicativo externo não consegue impor sombras, partículas ou shaders em qualquer jogo. O efeito depende do suporte do Android e do jogo.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.tertiary
            )
        }
    }
}

@Composable
private fun GraphicsGuidanceRow(
    title: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = "•",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TexturaControlsPanel(
    config: TexturaLeveConfig,
    onChangeConfig: (TexturaLeveConfig) -> Unit,
    onRestoreOriginal: () -> Unit,
    onSave: () -> Unit
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val activePreset = config.activePreset

    Text(
        text = "PRESET RÁPIDO",
        style = ZayonMonoStyles.metricSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    // Segmented Quick Preset Pill Row
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            TextureQuickPreset.entries.forEach { preset ->
                val selected = activePreset == preset
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) primaryColor else Color.Transparent)
                        .clickable { onChangeConfig(config.applyQuickPreset(preset)) }
                        .testTag("textura_preset_${preset.name}")
                ) {
                    Text(
                        text = preset.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    // Detalhe da Textura Header + Slider + 5 Step Chips
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Escala visual do jogo",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = config.detailLevel.label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = primaryColor
        )
    }

    val levels = TextureDetailLevel.entries
    val currentIdx = levels.indexOf(config.detailLevel).coerceIn(0, levels.lastIndex)

    Slider(
        value = currentIdx.toFloat(),
        onValueChange = { raw ->
            val idx = raw.roundToInt().coerceIn(0, levels.lastIndex)
            val chosen = levels[idx]
            onChangeConfig(
                config.copy(
                    enabled = chosen != TextureDetailLevel.ORIGINAL,
                    detailLevel = chosen
                )
            )
        },
        valueRange = 0f..(levels.lastIndex.toFloat()),
        steps = levels.size - 2,
        colors = SliderDefaults.colors(
            thumbColor = Color.White,
            activeTrackColor = primaryColor,
            inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier.testTag("textura_detail_slider")
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        levels.forEach { level ->
            val selected = config.detailLevel == level
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (selected) primaryColor.copy(alpha = 0.16f) else Color.Transparent
                    )
                    .border(
                        width = 1.dp,
                        color = if (selected) primaryColor else Color.Transparent,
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
                    .padding(vertical = 6.dp, horizontal = 4.dp)
                    .testTag("textura_step_${level.name}")
            ) {
                MiniTextureTileSwatch(level = level, selected = selected)
                Spacer(Modifier.width(4.dp))
                Text(
                    text = level.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    // Two Toggle Cards: Pixels Nítidos & Distância em Degraus
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ToggleFeatureBox(
            title = "Pixels Nítidos",
            subtitle = "Bordas das texturas em blocos. Desative para um desfoque suave.",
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

    ToggleFeatureBox(
        title = "Preservar Sensi e HUD Nítido",
        subtitle = "Mantém a escala nativa e o HUD mais nítido. Desative para solicitar redução da imagem inteira; o HUD também pode perder nitidez.",
        checked = config.preserveSensiAndHud,
        onCheckedChange = { onChangeConfig(config.copy(preserveSensiAndHud = it)) },
        testTag = "textura_preserve_sensi_switch",
        modifier = Modifier.fillMaxWidth()
    )

    ToggleFeatureBox(
        title = "Forçar GPU (ANGLE / Vulkan)",
        subtitle = "Solicita opções de driver/ANGLE e Game Mode quando o Android oferece suporte. Não injeta shaders nem altera diretamente o filtro de textura do jogo.",
        checked = config.forceGpuDriver,
        onCheckedChange = { onChangeConfig(config.copy(enabled = true, forceGpuDriver = it)) },
        testTag = "textura_force_gpu_switch",
        modifier = Modifier.fillMaxWidth()
    )

    // Helpful Tips matching screenshot
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Info,
                contentDescription = null,
                tint = primaryColor,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = "Mudou durante o jogo? Feche o jogo e abra de novo.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Lightbulb,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = "Fica mais visível com os gráficos do jogo no mínimo.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    // Bottom Actions: Restaurar Original + Salvar
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OutlinedButton(
            onClick = onRestoreOriginal,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .weight(0.95f)
                .height(50.dp)
                .testTag("textura_restore_button")
        ) {
            Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Restaurar Original", maxLines = 1)
        }

        Button(
            onClick = onSave,
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = primaryColor,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            modifier = Modifier
                .weight(1.25f)
                .height(50.dp)
                .testTag("textura_save_button")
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
    val shape = RoundedCornerShape(16.dp)
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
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
                    color = MaterialTheme.colorScheme.onSurface,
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
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun MiniTextureTileSwatch(
    level: TextureDetailLevel,
    selected: Boolean
) {
    val cells = when (level) {
        TextureDetailLevel.ORIGINAL -> 5
        TextureDetailLevel.LEVE -> 4
        TextureDetailLevel.MASSINHA -> 4
        TextureDetailLevel.RETRO -> 3
        TextureDetailLevel.BLOCOS -> 2
        TextureDetailLevel.EXTREMO -> 2
    }
    val tint = if (selected) MaterialTheme.colorScheme.primary else Color(0xFF94A3B8)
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

    // 1. Stone/Brick Wall Mortar Background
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

            // Fine brick grain
            paint.color = android.graphics.Color.argb(45, 255, 235, 210)
            canvas.drawRect(x + 4f, r * brickH + 3f, x + brickW - 5f, r * brickH + 5f, paint)
            x += brickW
        }
    }

    // 2. Grass & Dirt Ground
    for (y in wallHeight until height) {
        val t = (y - wallHeight).toFloat() / (height - wallHeight).coerceAtLeast(1)
        val r = (74 - t * 28).toInt().coerceIn(20, 120)
        val g = (84 - t * 24).toInt().coerceIn(30, 130)
        val b = (56 - t * 20).toInt().coerceIn(20, 90)
        paint.color = android.graphics.Color.rgb(r, g, b)
        canvas.drawLine(0f, y.toFloat(), width.toFloat(), y.toFloat(), paint)
    }

    // Grass blade patches
    for (i in 0 until 180) {
        val gx = rng.nextFloat() * width
        val gy = wallHeight + rng.nextFloat() * (height - wallHeight)
        val depth = (gy - wallHeight) / (height - wallHeight)
        val len = 6f + depth * 12f
        val isBright = rng.nextFloat() > 0.35f
        paint.color = if (isBright) {
            android.graphics.Color.rgb(88, 138, 52)
        } else {
            android.graphics.Color.rgb(58, 102, 42)
        }
        paint.strokeWidth = 1.5f + depth * 1.4f
        canvas.drawLine(gx, gy, gx - 5f - depth * 4f, gy + len, paint)
    }

    return bmp.asImageBitmap()
}

private fun createDownsampledSceneBitmap(
    source: ImageBitmap,
    detailLevel: TextureDetailLevel,
    steppedDistance: Boolean
): ImageBitmap {
    val srcAndroid = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
    val buffer = IntArray(source.width * source.height)
    source.readPixels(buffer)
    srcAndroid.setPixels(buffer, 0, source.width, 0, 0, source.width, source.height)

    val cols = detailLevel.previewGridCount.coerceAtLeast(6)
    val rows = ((cols.toFloat() * source.height) / source.width).roundToInt().coerceAtLeast(5)
    // Nearest-neighbor downsampling keeps hard pixel edges in the preview.
    val tiny = Bitmap.createScaledBitmap(srcAndroid, cols, rows, false)

    if (!steppedDistance) {
        return tiny.asImageBitmap()
    }

    // Apply stepped LOD bands across lower/farther area to visualize "Distância em Degraus"
    val out = Bitmap.createScaledBitmap(tiny, source.width, source.height, false)
    val canvas = AndroidCanvas(out)
    val farCols = (cols * 0.55f).roundToInt().coerceAtLeast(4)
    val farRows = (rows * 0.55f).roundToInt().coerceAtLeast(4)
    val farTiny = Bitmap.createScaledBitmap(srcAndroid, farCols, farRows, true)
    val farFull = Bitmap.createScaledBitmap(farTiny, source.width, source.height, false)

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
