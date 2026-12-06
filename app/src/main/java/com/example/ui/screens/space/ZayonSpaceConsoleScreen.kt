package com.example.ui.screens.space

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.GameProfile
import com.example.data.model.PerformanceMode
import com.example.overlay.FloatingOverlayBus
import com.example.overlay.ZayonFloatingService
import com.example.shizuku.ShizukuBridge
import com.example.ui.components.FloatingModMenuControlCard
import com.example.ui.components.GameAppIcon
import com.example.ui.components.ShizukuControlCard
import com.example.ui.components.ZayonOrbEmblem
import com.example.ui.components.ZayonTelemetryHeroCard
import com.example.ui.theme.ZayonEmerald
import com.example.ui.theme.ZayonMonoStyles
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class ConsoleRailTab(val icon: ImageVector, val label: String) {
    GAMES(Icons.Rounded.SportsEsports, "Jogos"),
    TURBO(Icons.Rounded.Speed, "Turbo"),
    MODES(Icons.Rounded.BatteryChargingFull, "Modos"),
    TUNING(Icons.Rounded.Tune, "Ajustes")
}

@Composable
fun ZayonSpaceConsoleScreen(
    viewModel: GameSpaceViewModel,
    onOpenTexturaLeve: (String) -> Unit,
    onExitConsole: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onExitConsole() }

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val overlayState by FloatingOverlayBus.state.collectAsStateWithLifecycle()
    val shizukuStatus by ShizukuBridge.status.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = remember(context) { context.findZayonActivity() }
    val snackbarHostState = remember { SnackbarHostState() }

    DisposableEffect(activity) {
        val prevOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose {
            activity?.requestedOrientation = prevOrientation
        }
    }

    var activeTab by remember { mutableStateOf(ConsoleRailTab.GAMES) }
    var selectedPackage by remember { mutableStateOf("") }
    var clockText by remember { mutableStateOf(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())) }

    LaunchedEffect(Unit) {
        val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        while (true) {
            clockText = fmt.format(Date())
            delay(15_000L)
        }
    }

    LaunchedEffect(state.pinnedGames) {
        if (selectedPackage.isBlank() && state.pinnedGames.isNotEmpty()) {
            selectedPackage = state.pinnedGames.first().packageName
        } else if (state.pinnedGames.isNotEmpty() && state.pinnedGames.none { it.packageName == selectedPackage }) {
            selectedPackage = state.pinnedGames.first().packageName
        }
    }

    LaunchedEffect(state.launchFeedbackMessage) {
        val msg = state.launchFeedbackMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearLaunchFeedback()
        }
    }

    val selectedGame = remember(state.pinnedGames, selectedPackage) {
        state.pinnedGames.firstOrNull { it.packageName == selectedPackage } ?: state.pinnedGames.firstOrNull()
    }

    fun launchWithFloating(profile: GameProfile) {
        if (Settings.canDrawOverlays(context) &&
            (overlayState.autoGameSpaceMode || overlayState.isServiceRunning)
        ) {
            ZayonFloatingService.startForGameLaunch(
                context = context,
                packageName = profile.packageName,
                gameName = profile.appName
            )
        }
        viewModel.launchGame(profile)
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF05070A))
    ) {
        val isCompactPortrait = maxWidth < 540.dp
        val isShortLandscape = maxHeight < 420.dp

        Row(modifier = Modifier.fillMaxSize()) {
            // Left Vertical Sidebar Rail matching Screenshot 2
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .width(if (isCompactPortrait) 62.dp else 76.dp)
                    .fillMaxHeight()
                    .background(Color(0xFF070A0F))
                    .padding(vertical = 14.dp)
            ) {
                ZayonOrbEmblem(size = if (isCompactPortrait) 42.dp else 50.dp)

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ConsoleRailTab.entries.forEach { tab ->
                        val selected = activeTab == tab
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(22.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
                            )
                            Spacer(modifier = Modifier.width(if (isCompactPortrait) 7.dp else 11.dp))
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(if (isCompactPortrait) 40.dp else 46.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        if (selected) Color(0xFF132638) else Color.Transparent
                                    )
                                    .clickable { activeTab = tab }
                                    .testTag("console_rail_${tab.name}")
                            ) {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = tab.label,
                                    tint = if (selected) MaterialTheme.colorScheme.primary else Color(0xFF6B7C90),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }

                // Exit Game Space Power Button
                Surface(
                    onClick = onExitConsole,
                    shape = CircleShape,
                    color = Color(0xFF0E141C),
                    modifier = Modifier
                        .size(if (isCompactPortrait) 40.dp else 46.dp)
                        .border(1.dp, Color(0xFF223042), CircleShape)
                        .testTag("console_exit_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.PowerSettingsNew,
                            contentDescription = "Sair do Game Space",
                            tint = Color(0xFF8B9AB0),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Main Console Content Area
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(
                        horizontal = if (isCompactPortrait) 12.dp else 22.dp,
                        vertical = if (isShortLandscape) 8.dp else 14.dp
                    ),
                verticalArrangement = Arrangement.spacedBy(if (isShortLandscape) 8.dp else 14.dp)
            ) {
                // Top Header Bar matching Screenshot 2
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "ZAYON GAME SPACE",
                            style = ZayonMonoStyles.metricSmall,
                            color = MaterialTheme.colorScheme.primary,
                            letterSpacing = 1.8.sp
                        )
                        Text(
                            text = when (activeTab) {
                                ConsoleRailTab.GAMES -> "Escolher jogo"
                                ConsoleRailTab.TURBO -> "Turbo & Telemetria"
                                ConsoleRailTab.MODES -> "Modos de Energia"
                                ConsoleRailTab.TUNING -> "Mod Menu & Shizuku"
                            },
                            style = if (isCompactPortrait) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            onClick = {
                                if (!shizukuStatus.isReady) {
                                    if (shizukuStatus.isBinderAlive) ShizukuBridge.requestPermission()
                                    else ShizukuBridge.openShizukuApp(context)
                                } else {
                                    viewModel.openAddAppSheet()
                                }
                            },
                            shape = RoundedCornerShape(20.dp),
                            color = Color(0xFF0E141C),
                            modifier = Modifier.border(1.dp, Color(0xFF223042), RoundedCornerShape(20.dp))
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            ) {
                                ZayonOrbEmblem(size = 18.dp)
                                Text(
                                    text = if (shizukuStatus.isReady) "Shizuku-Next 5.0x" else "Add / Shizuku",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (shizukuStatus.isReady) ZayonEmerald else MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        if (!isCompactPortrait) {
                            Text(
                                text = clockText,
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White
                            )
                        }
                    }
                }

                when (activeTab) {
                    ConsoleRailTab.GAMES -> {
                        // Game Cards Carousel (Screenshot 2)
                        Box(modifier = Modifier.weight(1f)) {
                            if (state.pinnedGames.isEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(22.dp),
                                    color = Color(0xFF0C1219),
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .border(1.dp, Color(0xFF203042), RoundedCornerShape(22.dp))
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxSize(),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Text("Nenhum jogo fixado", style = MaterialTheme.typography.titleMedium, color = Color.White)
                                        Spacer(Modifier.height(10.dp))
                                        Button(onClick = viewModel::openAddAppSheet) {
                                            Icon(Icons.Rounded.Add, contentDescription = null)
                                            Spacer(Modifier.width(6.dp))
                                            Text("Adicionar Jogo")
                                        }
                                    }
                                }
                            } else {
                                LazyRow(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    items(state.pinnedGames, key = { it.packageName }) { game ->
                                        val isSelected = selectedGame?.packageName == game.packageName
                                        ConsoleGameShowcaseCard(
                                            profile = game,
                                            isSelected = isSelected,
                                            isCompact = isCompactPortrait,
                                            isShortLandscape = isShortLandscape,
                                            onSelect = { selectedPackage = game.packageName },
                                            onEdit = { viewModel.openProfileEditor(game) }
                                        )
                                    }
                                    item(key = "add_tile") {
                                        Surface(
                                            onClick = viewModel::openAddAppSheet,
                                            shape = RoundedCornerShape(22.dp),
                                            color = Color(0xFF0B1016),
                                            modifier = Modifier
                                                .width(120.dp)
                                                .height(if (isCompactPortrait) 180.dp else if (isShortLandscape) 136.dp else 166.dp)
                                                .border(1.dp, Color(0xFF1D2C3D), RoundedCornerShape(22.dp))
                                        ) {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.Center,
                                                modifier = Modifier.padding(12.dp)
                                            ) {
                                                Icon(Icons.Rounded.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                                Spacer(Modifier.height(6.dp))
                                                Text("Adicionar", style = MaterialTheme.typography.labelLarge, color = Color.White)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Bottom Floating Telemetry & Launch Dock matching Screenshot 2
                        ConsoleBottomTelemetryDock(
                            telemetry = state.telemetry,
                            selectedGame = selectedGame,
                            isCompact = isCompactPortrait,
                            onOpenTexturaLeve = {
                                onOpenTexturaLeve(selectedGame?.packageName.orEmpty())
                            },
                            onLaunch = {
                                selectedGame?.let(::launchWithFloating) ?: viewModel.openAddAppSheet()
                            }
                        )
                    }

                    ConsoleRailTab.TURBO -> {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item {
                                ZayonTelemetryHeroCard(
                                    telemetry = state.telemetry,
                                    isBoosting = state.isBoosting,
                                    lastBoostSummary = state.lastBoostSummary,
                                    onBoostClick = viewModel::runBoost
                                )
                            }
                            item {
                                ShizukuControlCard(
                                    targetPackageName = selectedGame?.packageName.orEmpty(),
                                    showAdvancedControls = true
                                )
                            }
                        }
                    }

                    ConsoleRailTab.MODES -> {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = Color(0xFF0C1219),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, Color(0xFF203042), RoundedCornerShape(20.dp))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Text(
                                            text = "Perfil de Energia para ${selectedGame?.appName ?: "Jogo"}",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                        PerformanceMode.entries.forEach { mode ->
                                            val active = selectedGame?.modeEnum == mode
                                            Surface(
                                                onClick = {
                                                    selectedGame?.let { viewModel.quickSetMode(it, mode) }
                                                },
                                                shape = RoundedCornerShape(14.dp),
                                                color = if (active) Color(0xFF132D44) else Color(0xFF090D12),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .border(
                                                        1.dp,
                                                        if (active) MaterialTheme.colorScheme.primary else Color(0xFF1B2838),
                                                        RoundedCornerShape(14.dp)
                                                    )
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(14.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(mode.label, style = MaterialTheme.typography.titleSmall, color = Color.White)
                                                        Text(mode.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                    }
                                                    if (active) {
                                                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    ConsoleRailTab.TUNING -> {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item { FloatingModMenuControlCard(showCrosshairQuickSetup = true) }
                            item {
                                ShizukuControlCard(
                                    targetPackageName = selectedGame?.packageName.orEmpty(),
                                    showAdvancedControls = true
                                )
                            }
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

    state.selectedProfileForEdit?.let { profile ->
        GameProfileSheet(
            profile = profile,
            supportedRates = state.telemetry.supportedRefreshRatesHz,
            onDismiss = viewModel::closeProfileEditor,
            onSave = viewModel::saveProfile,
            onLaunch = {
                viewModel.saveProfile(it)
                launchWithFloating(it)
            }
        )
    }

    if (state.isAddAppSheetOpen) {
        AddAppSheet(
            installedApps = state.installedApps,
            pinnedPackages = state.pinnedGames.map { it.packageName }.toSet(),
            isLoading = state.isScanningApps,
            onPinApp = viewModel::pinApp,
            onDismiss = viewModel::closeAddAppSheet
        )
    }
}

@Composable
private fun ConsoleGameShowcaseCard(
    profile: GameProfile,
    isSelected: Boolean,
    isCompact: Boolean,
    isShortLandscape: Boolean,
    onSelect: () -> Unit,
    onEdit: () -> Unit
) {
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier = Modifier
            .width(if (isCompact) 220.dp else 265.dp)
            .height(if (isCompact) 180.dp else if (isShortLandscape) 136.dp else 166.dp)
            .clip(shape)
            .background(Color(0xFF0C1219))
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) MaterialTheme.colorScheme.primary else Color(0xFF1D2C3D),
                shape = shape
            )
            .clickable {
                if (isSelected) onEdit() else onSelect()
            }
            .testTag("console_card_${profile.packageName}")
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_zayon_hero_1796507991541),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .matchParentSize()
                .alpha(if (isSelected) 0.28f else 0.14f)
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0x3305080D), Color(0xEB070B10))
                    )
                )
        )

        // Top row: Game Icon + "MODO | ..." Badge
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            GameAppIcon(
                packageName = profile.packageName,
                appName = profile.appName,
                size = 52.dp
            )

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color(0x990D1622),
                modifier = Modifier.border(1.dp, Color(0xFF283C52), RoundedCornerShape(8.dp))
            ) {
                Text(
                    text = "MODO | ${profile.modeEnum.label.uppercase()}",
                    style = ZayonMonoStyles.metricSmall,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        // Bottom info + Checkmark circle
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = profile.appName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${profile.targetFps} FPS • X ${String.format("%.2f", profile.sensiX)} / Y ${String.format("%.2f", profile.sensiY)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (isSelected) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Selecionado",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
    }
}

@Composable
private fun ConsoleBottomTelemetryDock(
    telemetry: com.example.data.model.DeviceTelemetry,
    selectedGame: GameProfile?,
    isCompact: Boolean,
    onOpenTexturaLeve: () -> Unit,
    onLaunch: () -> Unit
) {
    val shape = RoundedCornerShape(22.dp)
    Surface(
        shape = shape,
        color = Color(0xFF0A0F15),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, Color(0xFF1D2C3D), shape)
    ) {
        if (isCompact) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    DockMetric("TEMP", String.format("%.1f°C", telemetry.batteryTempCelsius), Color.White)
                    DockMetric("CPU", "${telemetry.cpuLoadPercent}%", Color.White)
                    DockMetric("PING", telemetry.lastPingMs?.let { "${it} ms" } ?: "--", Color.White)
                    DockMetric("BATERIA", "${telemetry.batteryLevel}%", Color.White)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        onClick = onOpenTexturaLeve,
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF0E151E),
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .border(1.dp, Color(0xFF233549), RoundedCornerShape(16.dp))
                            .testTag("console_textura_leve_btn")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 10.dp)
                        ) {
                            Icon(Icons.Rounded.GridView, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Textura Leve", style = MaterialTheme.typography.labelLarge, color = Color.White, maxLines = 1)
                        }
                    }
                    Button(
                        onClick = onLaunch,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .weight(1.25f)
                            .height(46.dp)
                            .testTag("console_launch_btn")
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(selectedGame?.appName ?: "Jogar", maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DockMetric("TEMP", String.format("%.1f°C", telemetry.batteryTempCelsius), Color.White)
                    DockMetric("CPU", "${telemetry.cpuLoadPercent}%", Color.White)
                    DockMetric("PING", telemetry.lastPingMs?.let { "${it} ms" } ?: "--", Color.White)
                    DockMetric("TELA", "${telemetry.displayRefreshRateHz} Hz", MaterialTheme.colorScheme.primary)
                    DockMetric("BATERIA", "${telemetry.batteryLevel}%", Color.White)
                }

                Surface(
                    onClick = onOpenTexturaLeve,
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF0E151E),
                    modifier = Modifier
                        .height(46.dp)
                        .border(1.dp, Color(0xFF233549), RoundedCornerShape(16.dp))
                        .testTag("console_textura_leve_btn")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 14.dp)
                    ) {
                        Icon(Icons.Rounded.GridView, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Textura Leve", style = MaterialTheme.typography.labelLarge, color = Color.White)
                    }
                }

                Button(
                    onClick = onLaunch,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .height(46.dp)
                        .testTag("console_launch_btn")
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(selectedGame?.appName ?: "Jogar", fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun DockMetric(label: String, value: String, valueColor: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = ZayonMonoStyles.metricSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            letterSpacing = 1.sp
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = valueColor
        )
    }
}

private tailrec fun Context.findZayonActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findZayonActivity()
    else -> null
}
