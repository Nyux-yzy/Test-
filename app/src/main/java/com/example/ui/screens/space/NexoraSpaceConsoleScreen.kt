package com.example.ui.screens.space

import android.os.BatteryManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.example.data.model.BackgroundAppMemoryItem
import com.example.data.model.DeviceTelemetry
import com.example.data.model.GameProfile
import com.example.data.model.GraphicsConsoleConfig
import com.example.overlay.NexoraFloatingService
import com.example.shizuku.ShizukuBridge
import com.example.ui.components.GameAppIcon
import com.example.ui.components.NexoraOrbEmblem
import com.example.ui.theme.NexoraEmerald
import com.example.ui.theme.NexoraMonoStyles
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class ConsoleRailTab(val icon: ImageVector, val label: String) {
    GAMES(Icons.Rounded.SportsEsports, "Jogos"),
    PERFORMANCE(Icons.Rounded.Speed, "Desempenho"),
    BATTERY(Icons.Rounded.BatteryChargingFull, "Bateria"),
    GRAPHICS(Icons.Rounded.Tune, "Gráficos")
}

private val CONSOLE_CYAN = Color(0xFF5EEAD4)
private val CONSOLE_BG = Color(0xFF080711)
private val CONSOLE_PANEL = Color(0xFF11101C)
private val CONSOLE_BORDER = Color(0xFF302A43)
private val CONSOLE_GREEN = Color(0xFF22C55E)
private val CONSOLE_AMBER = Color(0xFFF59E0B)

@Composable
fun NexoraSpaceConsoleScreen(
    viewModel: GameSpaceViewModel,
    onOpenTexturaLeve: (String) -> Unit,
    onExitConsole: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onExitConsole() }

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val shizukuStatus by ShizukuBridge.status.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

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

    LaunchedEffect(state.lastBoostSummary) {
        val msg = state.lastBoostSummary
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
        }
    }

    val selectedGame = remember(state.pinnedGames, selectedPackage) {
        state.pinnedGames.firstOrNull { it.packageName == selectedPackage } ?: state.pinnedGames.firstOrNull()
    }

    fun launchWithFloating(profile: GameProfile) {
        viewModel.launchGame(profile) {
            if (Settings.canDrawOverlays(context)) {
                NexoraFloatingService.startForGameLaunch(
                    context = context,
                    packageName = profile.packageName,
                    gameName = profile.appName
                )
                true
            } else false
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(CONSOLE_BG)
    ) {
        val isCompactPortrait = maxWidth < 540.dp
        val isShortLandscape = maxHeight < 420.dp

        Row(modifier = Modifier.fillMaxSize()) {
            // Left Vertical Sidebar Rail matching video 00:03-00:12
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .width(if (isCompactPortrait) 58.dp else 164.dp)
                    .fillMaxHeight()
                    .background(Color(0xFF0D0B17))
                    .padding(vertical = 12.dp)
            ) {
                NexoraOrbEmblem(size = if (isCompactPortrait) 40.dp else 46.dp)

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ConsoleRailTab.entries.forEach { tab ->
                        val selected = activeTab == tab
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (selected) Color(0xFF241C3A) else Color.Transparent)
                                .clickable { activeTab = tab }
                                .testTag("console_rail_${tab.name}")
                                .padding(horizontal = if (isCompactPortrait) 0.dp else 10.dp, vertical = 8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(30.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(if (selected) CONSOLE_CYAN else Color.Transparent)
                            )
                            Spacer(modifier = Modifier.width(if (isCompactPortrait) 5.dp else 10.dp))
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.label,
                                tint = if (selected) CONSOLE_CYAN else Color(0xFF7C7891),
                                modifier = Modifier.size(22.dp)
                            )
                            if (!isCompactPortrait) {
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) Color.White else Color(0xFF9C97AF)
                                )
                            }
                        }
                    }
                }

                Surface(
                    onClick = onExitConsole,
                    shape = CircleShape,
                    color = Color(0xFF151827),
                    modifier = Modifier
                        .size(if (isCompactPortrait) 38.dp else 44.dp)
                        .border(1.dp, CONSOLE_BORDER, CircleShape)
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

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(
                        horizontal = if (isCompactPortrait) 12.dp else 20.dp,
                        vertical = if (isShortLandscape) 8.dp else 12.dp
                    ),
                verticalArrangement = Arrangement.spacedBy(if (isShortLandscape) 8.dp else 12.dp)
            ) {
                // Header Bar matching active tab in video
                ConsoleHeaderBar(
                    activeTab = activeTab,
                    telemetry = state.telemetry,
                    pinnedCount = state.pinnedGames.size,
                    installedCount = state.installedApps.size.coerceAtLeast(state.pinnedGames.size),
                    selectedGame = selectedGame,
                    clockText = clockText,
                    shizukuReady = shizukuStatus.isReady,
                    isCompact = isCompactPortrait,
                    onResetGraphics = {
                        viewModel.resetGraphicsConfig(selectedGame?.packageName.orEmpty())
                    },
                    onOpenAdd = viewModel::openAddAppSheet
                )

                when (activeTab) {
                    ConsoleRailTab.GAMES -> {
                        EscolherJogoTab(
                            state = state,
                            selectedGame = selectedGame,
                            isCompact = isCompactPortrait,
                            isShortLandscape = isShortLandscape,
                            onSelectGame = { selectedPackage = it.packageName },
                            onEditGame = viewModel::openProfileEditor,
                            onAddGame = viewModel::openAddAppSheet,
                            onOpenTexturaLeve = { onOpenTexturaLeve(selectedGame?.packageName.orEmpty()) },
                            onLaunchGame = {
                                selectedGame?.let(::launchWithFloating) ?: viewModel.openAddAppSheet()
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    ConsoleRailTab.PERFORMANCE -> {
                        DesempenhoConsoleTab(
                            state = state,
                            onCleanRam = viewModel::runBoost,
                            onStopApp = viewModel::stopBackgroundApp,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    ConsoleRailTab.BATTERY -> {
                        BateriaConsoleTab(
                            state = state,
                            onToggleBatterySaver = { enabled ->
                                val next = state.graphicsConfig.copy(batterySaver = enabled)
                                viewModel.updateGraphicsConfig(next, selectedGame?.packageName.orEmpty())
                            },
                            onToggleFastChargeBoost = { enabled ->
                                val next = state.graphicsConfig.copy(fastChargingBoost = enabled)
                                viewModel.updateGraphicsConfig(next, selectedGame?.packageName.orEmpty())
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    ConsoleRailTab.GRAPHICS -> {
                        GraficosConsoleTab(
                            telemetry = state.telemetry,
                            config = state.graphicsConfig,
                            nativeGpuHardware = state.nativeGpuHardware,
                            onApplyPreset = { presetKey ->
                                viewModel.applyGraphicsPreset(presetKey, selectedGame?.packageName.orEmpty())
                            },
                            onUpdateConfig = { next ->
                                viewModel.updateGraphicsConfig(next, selectedGame?.packageName.orEmpty())
                            },
                            modifier = Modifier.weight(1f)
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
private fun ConsoleHeaderBar(
    activeTab: ConsoleRailTab,
    telemetry: DeviceTelemetry,
    pinnedCount: Int,
    installedCount: Int,
    selectedGame: GameProfile?,
    clockText: String,
    shizukuReady: Boolean,
    isCompact: Boolean,
    onResetGraphics: () -> Unit,
    onOpenAdd: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = when (activeTab) {
                ConsoleRailTab.GAMES -> "Escolher jogo"
                ConsoleRailTab.PERFORMANCE -> "Desempenho"
                ConsoleRailTab.BATTERY -> "Bateria"
                ConsoleRailTab.GRAPHICS -> "Gráficos"
            },
            style = if (isCompact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (activeTab) {
                ConsoleRailTab.GAMES -> {
                    Surface(
                        onClick = onOpenAdd,
                        shape = RoundedCornerShape(18.dp),
                        color = CONSOLE_PANEL,
                        modifier = Modifier.border(1.dp, CONSOLE_BORDER, RoundedCornerShape(18.dp))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Rounded.GridView, contentDescription = null, tint = CONSOLE_CYAN, modifier = Modifier.size(16.dp))
                            Text(
                                text = "$pinnedCount / $installedCount",
                                style = NexoraMonoStyles.metricSmall,
                                color = Color.White
                            )
                        }
                    }
                }
                ConsoleRailTab.PERFORMANCE -> {
                    val isHot = telemetry.batteryTempCelsius >= 43f
                    val pillCol = if (isHot) Color(0xFFEF4444) else CONSOLE_GREEN
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = pillCol.copy(alpha = 0.14f),
                        modifier = Modifier.border(1.dp, pillCol.copy(alpha = 0.4f), RoundedCornerShape(18.dp))
                    ) {
                        Text(
                            text = if (isHot) "● ${telemetry.batteryTempCelsius.roundToInt()}°C Quente" else "● Normal",
                            style = MaterialTheme.typography.labelLarge,
                            color = pillCol,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
                ConsoleRailTab.BATTERY -> {
                    val statusLabel = if (telemetry.isCharging) "● Carregando" else "● Na bateria"
                    val statusCol = if (telemetry.isCharging) CONSOLE_GREEN else Color(0xFF94A3B8)
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = CONSOLE_PANEL,
                        modifier = Modifier.border(1.dp, CONSOLE_BORDER, RoundedCornerShape(18.dp))
                    ) {
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = statusCol,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
                ConsoleRailTab.GRAPHICS -> {
                    if (selectedGame != null) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = CONSOLE_PANEL,
                            modifier = Modifier.border(1.dp, CONSOLE_BORDER, RoundedCornerShape(18.dp))
                        ) {
                            Text(
                                text = "${selectedGame.appName} · Ajustes por jogo",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFB6C2D2),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                    Surface(
                        onClick = onResetGraphics,
                        shape = RoundedCornerShape(18.dp),
                        color = CONSOLE_PANEL,
                        modifier = Modifier
                            .border(1.dp, CONSOLE_BORDER, RoundedCornerShape(18.dp))
                            .testTag("console_reset_graphics_btn")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Rounded.RestartAlt, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Text("Restaurar padrão", style = MaterialTheme.typography.labelMedium, color = Color.White)
                        }
                    }
                }
            }

            if (!isCompact && shizukuReady) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = NexoraEmerald.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = "SHIZUKU",
                        style = NexoraMonoStyles.metricSmall,
                        color = NexoraEmerald,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            if (!isCompact) {
                Text(
                    text = clockText,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
            }
        }
    }
}

@Composable
private fun EscolherJogoTab(
    state: GameSpaceUiState,
    selectedGame: GameProfile?,
    isCompact: Boolean,
    isShortLandscape: Boolean,
    onSelectGame: (GameProfile) -> Unit,
    onEditGame: (GameProfile) -> Unit,
    onAddGame: () -> Unit,
    onOpenTexturaLeve: () -> Unit,
    onLaunchGame: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(modifier = Modifier.weight(1f)) {
            if (state.pinnedGames.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = CONSOLE_PANEL,
                    modifier = Modifier
                        .fillMaxSize()
                        .border(1.dp, CONSOLE_BORDER, RoundedCornerShape(22.dp))
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text("Nenhum jogo fixado", style = MaterialTheme.typography.titleMedium, color = Color.White)
                        Spacer(Modifier.height(10.dp))
                        Button(onClick = onAddGame) {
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
                            modoLeveEnabled = state.modoLeveEnabled,
                            modoLeveScalePct = state.modoLeveScalePct,
                            isSelected = isSelected,
                            isCompact = isCompact,
                            isShortLandscape = isShortLandscape,
                            onSelect = { onSelectGame(game) },
                            onEdit = { onEditGame(game) }
                        )
                    }
                    item(key = "add_tile") {
                        Surface(
                            onClick = onAddGame,
                            shape = RoundedCornerShape(22.dp),
                            color = CONSOLE_PANEL,
                            modifier = Modifier
                                .width(120.dp)
                                .height(if (isCompact) 180.dp else if (isShortLandscape) 136.dp else 166.dp)
                                .border(1.dp, CONSOLE_BORDER, RoundedCornerShape(22.dp))
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(12.dp)
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, tint = CONSOLE_CYAN)
                                Spacer(Modifier.height(6.dp))
                                Text("Adicionar", style = MaterialTheme.typography.labelLarge, color = Color.White)
                            }
                        }
                    }
                }
            }
        }

        ConsoleBottomTelemetryDock(
            telemetry = state.telemetry,
            selectedGame = selectedGame,
            isCompact = isCompact,
            onOpenTexturaLeve = onOpenTexturaLeve,
            onLaunch = onLaunchGame
        )
    }
}

@Composable
private fun DesempenhoConsoleTab(
    state: GameSpaceUiState,
    onCleanRam: () -> Unit,
    onStopApp: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val telemetry = state.telemetry
    val totalGb = telemetry.ramTotalMb / 1024f
    val usedGb = telemetry.ramUsedMb / 1024f

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Left column: 4 metric tiles + 60s rolling line chart
        Column(
            modifier = Modifier
                .weight(1.25f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PerfMetricBox("CPU", "${telemetry.cpuLoadPercent}%", "—", CONSOLE_CYAN, Modifier.weight(1f))
                PerfMetricBox("GPU", "${telemetry.gpuLoadPercent}%", "—", Color(0xFFD0C3FF), Modifier.weight(1f))
                PerfMetricBox("RAM", "${telemetry.ramUsagePercent}%", String.format("%.1fG livres", telemetry.ramAvailableMb / 1024f), CONSOLE_GREEN, Modifier.weight(1f))
                PerfMetricBox("FPS", "${telemetry.displayRefreshRateHz}", "Tela ${telemetry.displayRefreshRateHz} Hz", CONSOLE_AMBER, Modifier.weight(1f))
            }

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = CONSOLE_PANEL,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .border(1.dp, CONSOLE_BORDER, RoundedCornerShape(18.dp))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("HISTÓRICO EM TEMPO REAL", style = NexoraMonoStyles.metricSmall, color = Color(0xFF7D8FA3))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("● CPU", style = NexoraMonoStyles.metricSmall, color = CONSOLE_CYAN)
                            Text("● GPU", style = NexoraMonoStyles.metricSmall, color = Color(0xFFD0C3FF))
                            Text("● RAM", style = NexoraMonoStyles.metricSmall, color = CONSOLE_GREEN)
                        }
                    }

                    RollingMultiSeriesChart(
                        cpuHistory = state.cpuHistory,
                        gpuHistory = state.gpuHistory,
                        ramHistory = state.ramHistory,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(vertical = 8.dp)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("60 SEG", style = NexoraMonoStyles.metricSmall, color = Color(0xFF6B7C90))
                        Text("AGORA", style = NexoraMonoStyles.metricSmall, color = Color(0xFF6B7C90))
                    }
                }
            }
        }

        // Right column: Limpar RAM card + APPS PESADOS EM SEGUNDO PLANO
        Column(
            modifier = Modifier
                .weight(0.95f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = CONSOLE_PANEL,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, CONSOLE_BORDER, RoundedCornerShape(18.dp))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Limpar RAM", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
                            Text("${telemetry.ramUsagePercent}%", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = CONSOLE_CYAN)
                        }
                        Button(
                            onClick = onCleanRam,
                            enabled = !state.isBoosting,
                            shape = RoundedCornerShape(20.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CONSOLE_CYAN,
                                contentColor = Color(0xFF04131E)
                            ),
                            modifier = Modifier.testTag("console_clean_ram_btn")
                        ) {
                            Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (state.isBoosting) "Limpando..." else "Limpar RAM", fontWeight = FontWeight.Bold)
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF1A2431))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth((telemetry.ramUsagePercent / 100f).coerceIn(0.05f, 1f))
                                .fillMaxHeight()
                                .background(CONSOLE_CYAN)
                        )
                    }

                    Text(
                        text = String.format("%.1f / %.1f GB em uso", usedGb, totalGb),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF8C9BB0)
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = CONSOLE_PANEL,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .border(1.dp, CONSOLE_BORDER, RoundedCornerShape(18.dp))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "APPS PESADOS EM SEGUNDO PLANO",
                        style = NexoraMonoStyles.metricSmall,
                        color = Color(0xFF7D8FA3)
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (state.heavyBackgroundApps.isEmpty()) {
                            Text(
                                text = "Nenhum app pesado em segundo plano.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF8C9BB0),
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        } else {
                            state.heavyBackgroundApps.forEach { app ->
                                BackgroundAppRow(app = app, onStop = { onStopApp(app.packageName) })
                            }
                        }
                    }

                    Text(
                        text = "Jogos e apps do sistema não aparecem",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF6B7C90)
                    )
                }
            }
        }
    }
}

@Composable
private fun PerfMetricBox(
    label: String,
    value: String,
    sub: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = CONSOLE_PANEL,
        modifier = modifier.border(1.dp, CONSOLE_BORDER, RoundedCornerShape(16.dp))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(label, style = NexoraMonoStyles.metricSmall, color = Color(0xFF7D8FA3))
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Color.White)
            Text(sub, style = MaterialTheme.typography.labelSmall, color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun RollingMultiSeriesChart(
    cpuHistory: List<Int>,
    gpuHistory: List<Int>,
    ramHistory: List<Int>,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val padLeft = 8.dp.toPx()

        for (i in 0..3) {
            val y = h * (i / 3f)
            drawLine(
                color = Color(0xFF1D2836),
                start = Offset(padLeft, y),
                end = Offset(w, y),
                strokeWidth = 1.dp.toPx()
            )
        }

        fun drawSeries(values: List<Int>, color: Color) {
            if (values.size < 2) return
            val path = Path()
            val stepX = (w - padLeft) / (values.size - 1).coerceAtLeast(1)
            values.forEachIndexed { idx, v ->
                val x = padLeft + idx * stepX
                val y = h - (v.coerceIn(0, 100) / 100f) * h
                if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path = path, color = color, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
        }

        drawSeries(cpuHistory, CONSOLE_CYAN)
        drawSeries(gpuHistory, Color(0xFFD0C3FF))
        drawSeries(ramHistory, CONSOLE_GREEN)
    }
}

@Composable
private fun BackgroundAppRow(
    app: BackgroundAppMemoryItem,
    onStop: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF101722))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        GameAppIcon(packageName = app.packageName, appName = app.appName, size = 30.dp)
        Column(modifier = Modifier.weight(1f)) {
            Text(app.appName, style = MaterialTheme.typography.labelLarge, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("~${app.estimatedRamMb} MB", style = NexoraMonoStyles.metricSmall, color = Color(0xFF8C9BB0))
        }
        Surface(
            onClick = onStop,
            shape = RoundedCornerShape(10.dp),
            color = Color(0xFF192434),
            modifier = Modifier.border(1.dp, Color(0xFF28394F), RoundedCornerShape(10.dp))
        ) {
            Text(
                text = "Parar",
                style = MaterialTheme.typography.labelMedium,
                color = CONSOLE_CYAN,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }
    }
}

@Composable
private fun BateriaConsoleTab(
    state: GameSpaceUiState,
    onToggleBatterySaver: (Boolean) -> Unit,
    onToggleFastChargeBoost: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val telemetry = state.telemetry
    val currentMa = abs(telemetry.batteryCurrentMa)
    val etaLabel = when {
        telemetry.isCharging && telemetry.batteryChargeTimeRemainingMs > 0 -> {
            val mins = (telemetry.batteryChargeTimeRemainingMs / 60_000L).coerceAtLeast(1L)
            val h = mins / 60
            val m = mins % 60
            if (h > 0) "${h}h ${m}min até 100%" else "${m}min até 100%"
        }
        !telemetry.isCharging && currentMa > 40 -> {
            val estHours = ((telemetry.batteryLevel / 100f) * 4500f) / currentMa.toFloat()
            val totalMins = (estHours * 60f).roundToInt().coerceIn(10, 999)
            val h = totalMins / 60
            val m = totalMins % 60
            "${h}h ${m}min"
        }
        else -> if (telemetry.isCharging) "Carregando" else "Calculando"
    }
    val wattage = if (telemetry.batteryVoltageMv > 0 && currentMa > 0) {
        (telemetry.batteryVoltageMv / 1000f) * (currentMa / 1000f)
    } else 0f
    val minT = state.tempHistory.minOrNull() ?: telemetry.batteryTempCelsius
    val avgT = if (state.tempHistory.isNotEmpty()) state.tempHistory.average().toFloat() else telemetry.batteryTempCelsius
    val maxT = state.tempHistory.maxOrNull() ?: telemetry.batteryTempCelsius

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Left column: large %, stats, temperature graph
        Column(
            modifier = Modifier
                .weight(1.25f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = CONSOLE_PANEL,
                    modifier = Modifier
                        .weight(0.7f)
                        .border(1.dp, CONSOLE_BORDER, RoundedCornerShape(18.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("${telemetry.batteryLevel}%", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, color = Color.White)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF1A2431))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth((telemetry.batteryLevel / 100f).coerceIn(0.04f, 1f))
                                    .fillMaxHeight()
                                    .background(if (telemetry.isCharging) CONSOLE_GREEN else CONSOLE_CYAN)
                            )
                        }
                        Text("TEMPO RESTANTE", style = NexoraMonoStyles.metricSmall, color = Color(0xFF7D8FA3))
                        Text(etaLabel, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }

                Column(
                    modifier = Modifier.weight(1.3f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PerfMetricBox("TEMP", "${telemetry.batteryTempCelsius.roundToInt()}°C", if (telemetry.batteryTempCelsius < 40f) "Normal" else "Alta", CONSOLE_GREEN, Modifier.weight(1f))
                        PerfMetricBox("TENSÃO", String.format("%.2fV", telemetry.batteryVoltageMv / 1000f), "Estável", CONSOLE_CYAN, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PerfMetricBox(
                            if (telemetry.isCharging) "ENTRANDO" else "SAINDO",
                            if (currentMa > 0) "${currentMa}mA" else "--",
                            if (telemetry.isCharging) "Carga" else "Descarga",
                            CONSOLE_AMBER,
                            Modifier.weight(1f)
                        )
                        PerfMetricBox("SAÚDE", telemetry.batteryHealthLabel, "Célula OK", CONSOLE_GREEN, Modifier.weight(1f))
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = CONSOLE_PANEL,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .border(1.dp, CONSOLE_BORDER, RoundedCornerShape(18.dp))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("TEMPERATURA DA SESSÃO", style = NexoraMonoStyles.metricSmall, color = Color(0xFF7D8FA3))
                        Text(
                            text = String.format("MÍN %.0f°  •  MÉD %.0f°  •  MÁX %.0f°", minT, avgT, maxT),
                            style = NexoraMonoStyles.metricSmall,
                            color = Color(0xFF94A3B8)
                        )
                    }
                    RollingTempChart(
                        temps = state.tempHistory,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(vertical = 8.dp)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("INÍCIO", style = NexoraMonoStyles.metricSmall, color = Color(0xFF6B7C90))
                        Text("MÉD", style = NexoraMonoStyles.metricSmall, color = Color(0xFF6B7C90))
                        Text("AGORA", style = NexoraMonoStyles.metricSmall, color = Color(0xFF6B7C90))
                    }
                }
            }
        }

        // Right column: Economia de bateria + Carregamento rápido
        Column(
            modifier = Modifier
                .weight(0.85f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = CONSOLE_PANEL,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, CONSOLE_BORDER, RoundedCornerShape(18.dp))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Economia de bateria", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
                            Text("Limita CPU em segundo plano e ativa modo econômico.", style = MaterialTheme.typography.bodySmall, color = Color(0xFF8C9BB0))
                        }
                        Switch(
                            checked = state.graphicsConfig.batterySaver,
                            onCheckedChange = onToggleBatterySaver,
                            modifier = Modifier.testTag("console_battery_saver_switch")
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = CONSOLE_PANEL,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, CONSOLE_BORDER, RoundedCornerShape(18.dp))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Carregamento rápido", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
                            Text(
                                text = when (telemetry.batteryPluggedType) {
                                    BatteryManager.BATTERY_PLUGGED_AC -> String.format("Carregador AC • %.1f W", wattage)
                                    BatteryManager.BATTERY_PLUGGED_USB -> String.format("USB conectado • %.1f W", wattage)
                                    BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Sem fio ativo"
                                    else -> "Sem carregador no momento"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (telemetry.isCharging) CONSOLE_GREEN else Color(0xFF8C9BB0)
                            )
                        }
                        Switch(
                            checked = state.graphicsConfig.fastChargingBoost,
                            onCheckedChange = onToggleFastChargeBoost
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RollingTempChart(
    temps: List<Float>,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        for (i in 0..3) {
            val y = h * (i / 3f)
            drawLine(color = Color(0xFF1D2836), start = Offset(0f, y), end = Offset(w, y), strokeWidth = 1.dp.toPx())
        }
        if (temps.size < 2) return@Canvas
        val path = Path()
        val stepX = w / (temps.size - 1).coerceAtLeast(1)
        temps.forEachIndexed { idx, t ->
            val norm = ((t - 25f) / 30f).coerceIn(0f, 1f)
            val x = idx * stepX
            val y = h - norm * h
            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path = path, color = CONSOLE_AMBER, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GraficosConsoleTab(
    telemetry: DeviceTelemetry,
    config: GraphicsConsoleConfig,
    nativeGpuHardware: String,
    onApplyPreset: (String) -> Unit,
    onUpdateConfig: (GraphicsConsoleConfig) -> Unit,
    modifier: Modifier = Modifier
) {
    val rates = telemetry.supportedRefreshRatesHz.ifEmpty { listOf(60, 90, 120) }
    val shizukuStatus by ShizukuBridge.status.collectAsStateWithLifecycle()
    val gpuSummary = remember(nativeGpuHardware) {
        parseNativeGpuHardwareSummary(nativeGpuHardware)
    }
    var showAdvanced by remember { mutableStateOf(false) }

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Left Card: GRÁFICOS
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = CONSOLE_PANEL,
            modifier = Modifier
                .weight(if (showAdvanced) 1.1f else 1f)
                .fillMaxHeight()
                .border(1.dp, CONSOLE_BORDER, RoundedCornerShape(18.dp))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("GRÁFICOS", style = NexoraMonoStyles.metricSmall, color = Color(0xFF7D8FA3))

                Text("Escolha o visual", style = MaterialTheme.typography.titleSmall, color = Color.White)
                Text(
                    "O Nexora aplica escala e textura automaticamente.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF8C9BB0)
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        "EQUILIBRADO" to "Padrão",
                        "BAIXO" to "Leve",
                        "ULTRA_BAIXO" to "Massinha"
                    ).forEach { (presetKey, label) ->
                        ConsolePillOption(
                            label = label,
                            selected = config.graphicsPreset == presetKey,
                            onClick = { onApplyPreset(presetKey) },
                            modifier = Modifier.testTag("console_gfx_preset_${presetKey.lowercase()}")
                        )
                    }
                }
                OutlinedButton(
                    onClick = { showAdvanced = !showAdvanced },
                    modifier = Modifier.fillMaxWidth().testTag("console_gfx_advanced_toggle")
                ) {
                    Text(if (showAdvanced) "Ocultar ajustes avançados" else "Mais ajustes")
                }

                if (showAdvanced) {
                HorizontalDivider(color = CONSOLE_BORDER)

                Text("Taxa de atualização", style = MaterialTheme.typography.titleSmall, color = Color.White)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (listOf(0) + rates).forEach { hz ->
                        val active = config.refreshRateHz == hz
                        ConsolePillOption(
                            label = if (hz == 0) "Padrão" else "$hz",
                            selected = active,
                            onClick = { onUpdateConfig(config.copy(refreshRateHz = hz)) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Saturação de cor", style = MaterialTheme.typography.titleSmall, color = Color.White)
                    Text(String.format("%.1fx", config.colorSaturation), style = NexoraMonoStyles.metricSmall, color = CONSOLE_CYAN)
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xFF475569), CONSOLE_CYAN, CONSOLE_GREEN, Color(0xFFFBBF24), Color(0xFFF43F5E))
                            )
                        )
                )
                Slider(
                    value = config.colorSaturation,
                    onValueChange = { onUpdateConfig(config.copy(colorSaturation = (it * 10f).roundToInt() / 10f)) },
                    valueRange = 0.8f..2.0f,
                    colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = CONSOLE_CYAN)
                )

                Text("Modo de cor", style = MaterialTheme.typography.titleSmall, color = Color.White)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("NATURAL" to "Natural", "VIVID" to "Vívido", "HIGH_CONTRAST" to "Alto contraste").forEach { (key, label) ->
                        ConsolePillOption(
                            label = label,
                            selected = config.colorMode == key,
                            onClick = { onUpdateConfig(config.copy(colorMode = key)) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Resolução do jogo (Android 12+)", style = MaterialTheme.typography.titleSmall, color = Color.White)
                    Text("${config.gameScalePct}%", style = NexoraMonoStyles.metricSmall, color = CONSOLE_CYAN)
                }
                Slider(
                    value = config.gameScalePct.toFloat().coerceIn(30f, 100f),
                    onValueChange = { raw ->
                        val stepped = ((raw / 5f).roundToInt() * 5).coerceIn(30, 100)
                        onUpdateConfig(config.copy(gameScalePct = stepped))
                    },
                    valueRange = 30f..100f,
                    modifier = Modifier.testTag("console_gfx_scale_slider")
                )

                Text("Textura / LOD Bias", style = MaterialTheme.typography.titleSmall, color = Color.White)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        4.0f to "+4.0 Massinha",
                        2.0f to "+2.0 Baixo",
                        0.0f to "0.0 Padrão",
                        -1.0f to "-1.0 Nítido",
                        -2.0f to "-2.0 Ultra"
                    ).forEach { (lodVal, label) ->
                        ConsolePillOption(
                            label = label,
                            selected = abs(config.textureLodBias - lodVal) < 0.25f,
                            onClick = { onUpdateConfig(config.copy(textureLodBias = lodVal)) },
                            modifier = Modifier.testTag("console_gfx_lod_${lodVal.toInt()}")
                        )
                    }
                }

                Text("Limite de FPS", style = MaterialTheme.typography.titleSmall, color = Color.White)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(30 to "30", 60 to "60", 90 to "90", 120 to "120", 0 to "Máx").forEach { (fps, label) ->
                        ConsolePillOption(
                            label = label,
                            selected = config.fpsLimit == fps,
                            onClick = { onUpdateConfig(config.copy(fpsLimit = fps)) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Anti-aliasing 4x MSAA", style = MaterialTheme.typography.titleSmall, color = Color.White)
                        Text("Bordas mais suaves em 3D (usa mais GPU)", style = MaterialTheme.typography.bodySmall, color = Color(0xFF8C9BB0))
                    }
                    Switch(
                        checked = config.msaa4x,
                        onCheckedChange = { onUpdateConfig(config.copy(msaa4x = it)) },
                        modifier = Modifier.testTag("console_gfx_msaa_switch")
                    )
                }
                }
            }
        }

        if (showAdvanced) {
        // Right Card: DESEMPENHO & DRIVER GPU
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = CONSOLE_PANEL,
            modifier = Modifier
                .weight(0.9f)
                .fillMaxHeight()
                .border(1.dp, CONSOLE_BORDER, RoundedCornerShape(18.dp))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("DESEMPENHO & GPU", style = NexoraMonoStyles.metricSmall, color = Color(0xFF7D8FA3))

                Text("Modo de jogo", style = MaterialTheme.typography.titleSmall, color = Color.White)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("STANDARD" to "Padrão", "PERFORMANCE" to "Desempenho", "BATTERY" to "Economia").forEach { (key, label) ->
                        ConsolePillOption(
                            label = label,
                            selected = config.gameMode == key,
                            onClick = { onUpdateConfig(config.copy(gameMode = key)) }
                        )
                    }
                }

                HorizontalDivider(color = CONSOLE_BORDER)

                Text("Driver GPU", style = MaterialTheme.typography.titleSmall, color = Color.White)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        "DEFAULT" to "Padrão",
                        "ANGLE_VULKAN" to "ANGLE Vulkan",
                        "GAME_DRIVER" to "Game Driver",
                        "SKIAVK" to "SkiaVK"
                    ).forEach { (driverKey, label) ->
                        ConsolePillOption(
                            label = label,
                            selected = config.driverMode == driverKey,
                            onClick = { onUpdateConfig(config.copy(driverMode = driverKey)) },
                            modifier = Modifier.testTag("console_gfx_driver_${driverKey.lowercase()}")
                        )
                    }
                }

                HorizontalDivider(color = CONSOLE_BORDER)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Desativar VSync (Menor Input Lag)", style = MaterialTheme.typography.titleSmall, color = Color.White)
                        Text("Libera quadros e reduz atraso entre toque e tela", style = MaterialTheme.typography.bodySmall, color = Color(0xFF8C9BB0))
                    }
                    Switch(
                        checked = config.disableVsync,
                        onCheckedChange = { onUpdateConfig(config.copy(disableVsync = it)) },
                        modifier = Modifier.testTag("console_gfx_vsync_switch")
                    )
                }

                HorizontalDivider(color = CONSOLE_BORDER)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Modo de desempenho fixo", style = MaterialTheme.typography.titleSmall, color = Color.White)
                        Text("Trava o clock para manter FPS estável", style = MaterialTheme.typography.bodySmall, color = Color(0xFF8C9BB0))
                    }
                    Switch(
                        checked = config.fixedPerfMode,
                        onCheckedChange = { onUpdateConfig(config.copy(fixedPerfMode = it)) }
                    )
                }

                HorizontalDivider(color = CONSOLE_BORDER)

                Text("Animação do sistema", style = MaterialTheme.typography.titleSmall, color = Color.White)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("NORMAL" to "Normal", "FAST" to "Rápida", "OFF" to "Desligada").forEach { (key, label) ->
                        ConsolePillOption(
                            label = label,
                            selected = config.systemAnimScale == key,
                            onClick = { onUpdateConfig(config.copy(systemAnimScale = key)) }
                        )
                    }
                }

                HorizontalDivider(color = CONSOLE_BORDER)

                // Motor Gráfico Nativo (C++) Status Card
                val engineActive = shizukuStatus.isReady && shizukuStatus.isGraphicsMotorActive
                val accentColor = when {
                    !shizukuStatus.isReady -> CONSOLE_AMBER
                    engineActive -> CONSOLE_GREEN
                    else -> CONSOLE_CYAN
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = accentColor.copy(alpha = 0.08f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, accentColor.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                        .testTag("console_native_gfx_motor_card")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "MOTOR GRÁFICO NATIVO (C++)",
                                style = NexoraMonoStyles.metricSmall,
                                color = accentColor
                            )
                            Text(
                                text = when {
                                    !shizukuStatus.isReady -> "SHIZUKU OFF"
                                    engineActive -> "ATIVO"
                                    else -> "ESPERA"
                                },
                                style = NexoraMonoStyles.metricSmall,
                                color = accentColor
                            )
                        }
                        if (gpuSummary.isNotBlank()) {
                            Text(
                                text = gpuSummary,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = if (shizukuStatus.isReady) shizukuStatus.nativeGraphicsMotorStatus
                            else "Autorize o Shizuku-Next para travar driver GPU e pipeline Vulkan/EGL.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF9FB0C4),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(Modifier.weight(1f))

                Text(
                    text = "Todos os ajustes voltam ao normal quando você sai do jogo.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF8C9BB0)
                )
            }
        }
        }
    }
}

private fun parseNativeGpuHardwareSummary(raw: String): String {
    if (raw.isBlank()) return ""
    val parts = raw.split("|").mapNotNull { entry ->
        val idx = entry.indexOf(':')
        if (idx > 0) entry.substring(0, idx) to entry.substring(idx + 1) else null
    }.toMap()
    val gpu = parts["GPU"]?.takeIf { it.isNotBlank() && it != "Indisponível" } ?: return ""
    val vk = parts["VK"]?.takeIf { it != "0.0" && it.isNotBlank() }
    val clk = parts["CLK"]?.toIntOrNull()?.takeIf { it > 0 }
    return buildString {
        append(gpu)
        if (vk != null) append(" · Vulkan ").append(vk)
        if (clk != null) append(" · ").append(clk).append(" MHz")
    }
}

@Composable
private fun ConsolePillOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) CONSOLE_CYAN else Color(0xFF141B24),
        modifier = modifier.border(
            1.dp,
            if (selected) CONSOLE_CYAN else CONSOLE_BORDER,
            RoundedCornerShape(14.dp)
        )
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) Color(0xFF04131E) else Color.White,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun ConsoleGameShowcaseCard(
    profile: GameProfile,
    modoLeveEnabled: Boolean,
    modoLeveScalePct: Int,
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
            .background(CONSOLE_PANEL)
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) CONSOLE_CYAN else CONSOLE_BORDER,
                shape = shape
            )
            .clickable {
                if (isSelected) onEdit() else onSelect()
            }
            .testTag("console_card_${profile.packageName}")
    ) {
        Image(
            painter = painterResource(id = R.drawable.nexora_hero),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .matchParentSize()
                .alpha(if (isSelected) 0.28f else 0.14f)
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(Brush.verticalGradient(listOf(Color(0x3305080D), Color(0xEB070B10))))
        )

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
                val badgeText = if (modoLeveEnabled) {
                    "MODO | LEVE ${modoLeveScalePct}%"
                } else {
                    "MODO | ${profile.modeEnum.label.uppercase()}"
                }
                Text(
                    text = badgeText,
                    style = NexoraMonoStyles.metricSmall,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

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
                    color = Color(0xFF8C9BB0)
                )
            }

            if (isSelected) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Selecionado",
                    tint = CONSOLE_CYAN,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
    }
}

@Composable
private fun ConsoleBottomTelemetryDock(
    telemetry: DeviceTelemetry,
    selectedGame: GameProfile?,
    isCompact: Boolean,
    onOpenTexturaLeve: () -> Unit,
    onLaunch: () -> Unit
) {
    val shape = RoundedCornerShape(22.dp)
    Surface(
        shape = shape,
        color = CONSOLE_PANEL,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, CONSOLE_BORDER, shape)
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
                        colors = ButtonDefaults.buttonColors(containerColor = CONSOLE_CYAN, contentColor = Color(0xFF04131E)),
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
                    DockMetric("DESEMPENHO", selectedGame?.modeEnum?.label ?: "Normal", CONSOLE_CYAN)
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
                    colors = ButtonDefaults.buttonColors(containerColor = CONSOLE_CYAN, contentColor = Color(0xFF04131E)),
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
            style = NexoraMonoStyles.metricSmall,
            color = Color(0xFF7D8FA3),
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
