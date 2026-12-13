package com.example.ui.screens.home

import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import com.example.overlay.FloatingOverlayBus
import com.example.overlay.NexoraFloatingService
import com.example.shizuku.ShizukuBridge
import com.example.ui.components.GameAppIcon
import com.example.ui.components.NexoraActionRowCard
import com.example.ui.components.NexoraHeroBlueSurface
import com.example.ui.components.NexoraMetricTile
import com.example.ui.components.NexoraOrbEmblem
import com.example.ui.components.NexoraTopBar
import com.example.ui.screens.space.AddAppSheet
import com.example.ui.screens.space.GameSpaceViewModel
import com.example.ui.theme.NexoraMonoStyles
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlin.math.roundToInt

@Composable
fun NexoraHomeScreen(
    viewModel: GameSpaceViewModel,
    onEnterGameSpace: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenGameLab: () -> Unit = {},
    onOpenSensitivityEngine: () -> Unit = onOpenGameLab,
    onOpenSystemSettings: () -> Unit = onOpenProfile,
    modifier: Modifier = Modifier
) {
    val state = viewModel.uiState
    val pinnedGames = viewModel.pinnedGames.collectAsStateWithLifecycle().value
    val feedback = state.collectSelection { it.launchFeedbackMessage }
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(feedback) {
        val msg = feedback
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearLaunchFeedback()
        }
    }

    val graphicsGame = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<GameProfile?>(null) }
    graphicsGame.value?.let { game ->
        com.example.ui.screens.space.GraphicsDialog(game) { graphicsGame.value = null }
    }

    fun launchWithFloating(profile: GameProfile) {
        viewModel.launchGame(profile, graphicsContext = context.applicationContext) {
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

    val lastPlayedGame = remember(pinnedGames) {
        pinnedGames.maxByOrNull { it.lastLaunchedAt } ?: pinnedGames.firstOrNull()
    }
    val otherGames = remember(pinnedGames, lastPlayedGame) {
        pinnedGames.filter { it.packageName != lastPlayedGame?.packageName }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            item(key = "home_topbar") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    NexoraTopBar(onSettingsClick = onOpenSystemSettings)
                    Text(
                        text = "Painel de jogo",
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            item(key = "brand_hero") {
                val shizukuReady = ShizukuBridge.status.collectSelection { it.isReady }
                NexoraHeroBlueSurface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .clickable { onEnterGameSpace() }
                        .testTag("enter_game_space_card"),
                    cornerRadius = 24.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Status do Game Space",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFFBACDF0)
                            )
                            Text(
                                text = if (shizukuReady) "Pronto para jogar" else "Equilibrado",
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontSize = 26.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(4.dp))
                            Button(
                                onClick = onEnterGameSpace,
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                contentPadding = PaddingValues(horizontal = 22.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .height(44.dp)
                                    .testTag("enter_game_space_button")
                            ) {
                                Text(
                                    text = "Entrar agora",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                )
                            }
                        }

                        NexoraOrbEmblem(size = 96.dp)
                    }
                }
            }

            item(key = "live_metrics_row") {
                val metrics = state.collectSelection {
                    Triple(
                        it.telemetry.ramUsagePercent,
                        it.telemetry.batteryLevel,
                        it.telemetry.storageFreeGb.roundToInt()
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    NexoraMetricTile(
                        icon = Icons.Outlined.Memory,
                        label = "Memória",
                        value = "${metrics.first}%",
                        modifier = Modifier.weight(1f)
                    )
                    NexoraMetricTile(
                        icon = Icons.Outlined.BatteryChargingFull,
                        label = "Bateria",
                        value = "${metrics.second}%",
                        modifier = Modifier.weight(1f)
                    )
                    NexoraMetricTile(
                        icon = Icons.Outlined.Storage,
                        label = "Espaço livre",
                        value = "${metrics.third} GB",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item(key = "tools_header") {
                Text(
                    text = "Ferramentas",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 23.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }

            item(key = "touch_lab_shortcut") {
                NexoraActionRowCard(
                    icon = Icons.Outlined.TouchApp,
                    title = "Touch Lab",
                    subtitle = "Teste Drag & Stable na calibração",
                    onClick = onOpenGameLab,
                    testTag = "home_touch_lab_shortcut"
                )
            }

            item(key = "sensi_status_strip") {
                val (curveLabel, x, y) = FloatingOverlayBus.state.collectSelection { overlay ->
                    Triple(
                        overlay.sensiCurveMode.label,
                        overlay.sensiX.coerceIn(0.5f, 20.0f).takeIf { overlay.sensiEnabled },
                        overlay.sensiY.coerceIn(0.5f, 20.0f).takeIf { overlay.sensiEnabled }
                    )
                }
                val sensiValue = remember(x, y) {
                    if (x != null && y != null) String.format("%.2fx • %.2fx", x, y)
                    else "STANDBY"
                }
                NexoraActionRowCard(
                    icon = Icons.Outlined.Tune,
                    title = "Sensi no Flutuante",
                    subtitle = "$curveLabel • $sensiValue",
                    onClick = onOpenSensitivityEngine,
                    testTag = "home_sensi_graphics_engine_card"
                )
            }

            item(key = "library_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Biblioteca de jogos",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "${pinnedGames.size}/10",
                            style = NexoraMonoStyles.metricSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Surface(
                        onClick = viewModel::openAddAppSheet,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .border(1.dp, Color(0xFF1E4380), CircleShape)
                            .testTag("add_game_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                        ) {
                            Text(
                                text = "Adicionar",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            if (lastPlayedGame != null) {
                item(key = "last_played_${lastPlayedGame.packageName}") {
                    LastPlayedHeroCard(
                        profile = lastPlayedGame,
                        onEdit = { launchWithFloating(lastPlayedGame) },
                        onPlay = { launchWithFloating(lastPlayedGame) }
                    )
                }
            } else {
                item(key = "empty_library") {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SportsEsports,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = "Sua biblioteca está vazia",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Toque em Adicionar + para fixar Free Fire ou outros jogos e ativar o HUD automático.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = viewModel::openAddAppSheet,
                                shape = CircleShape
                            ) {
                                Text("Adicionar Jogo", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            if (otherGames.isNotEmpty()) {
                item(key = "others_label") {
                    Text(
                        text = "OUTROS JOGOS",
                        style = NexoraMonoStyles.metricSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 1.8.sp,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }

                items(otherGames, key = { it.packageName }) { game ->
                    OtherLibraryGameRow(
                        profile = game,
                        onClick = { launchWithFloating(game) },
                        onLaunch = { launchWithFloating(game) }
                    )
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 96.dp, start = 16.dp, end = 16.dp)
        )
    }

    if (state.collectSelection { it.isAddAppSheetOpen }) {
        AddAppSheet(
            installedApps = state.collectSelection { it.installedApps },
            pinnedPackages = pinnedGames.map { it.packageName }.toSet(),
            isLoading = state.collectSelection { it.isScanningApps },
            onPinApp = viewModel::pinApp,
            onDismiss = viewModel::closeAddAppSheet
        )
    }
}

@Composable
private fun <T, R> StateFlow<T>.collectSelection(select: (T) -> R): R {
    val selection = remember(this, select) { map(select).distinctUntilChanged() }
    return selection.collectAsStateWithLifecycle(initialValue = select(value)).value
}

@Composable
private fun LastPlayedHeroCard(
    profile: GameProfile,
    onEdit: () -> Unit,
    onPlay: () -> Unit
) {
    val shape = RoundedCornerShape(24.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color(0xFF07112A))
            .border(1.dp, Color(0xFF1E4380), shape)
            .clickable { onEdit() }
            .testTag("last_played_card_${profile.packageName}")
    ) {
        Image(
            painter = painterResource(id = R.drawable.nexora_hero),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .matchParentSize()
                .alpha(0.18f)
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color(0xF0071129),
                            Color(0xCC0A193E)
                        )
                    )
                )
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "JOGADO POR ÚLTIMO",
                    style = NexoraMonoStyles.metricSmall,
                    color = MaterialTheme.colorScheme.primary,
                    letterSpacing = 1.5.sp
                )
                Text(
                    text = profile.appName,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${profile.targetFps} FPS • ${profile.modeEnum.label}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    onClick = onPlay,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    contentPadding = PaddingValues(horizontal = 22.dp, vertical = 10.dp),
                    modifier = Modifier
                        .height(44.dp)
                        .testTag("launch_game_${profile.packageName}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Jogar", fontWeight = FontWeight.Bold)
                }
            }

            Box(
                modifier = Modifier
                    .size(86.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .border(1.dp, Color(0xFF2858A3), RoundedCornerShape(20.dp))
            ) {
                GameAppIcon(
                    packageName = profile.packageName,
                    appName = profile.appName,
                    size = 86.dp
                )
            }
        }
    }
}

@Composable
private fun OtherLibraryGameRow(
    profile: GameProfile,
    onClick: () -> Unit,
    onLaunch: () -> Unit
) {
    val shape = RoundedCornerShape(20.dp)
    Surface(
        shape = shape,
        color = Color(0xFF091430),
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .border(1.dp, Color(0xFF1A3A75), shape)
            .clickable { onClick() }
            .testTag("other_game_row_${profile.packageName}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            GameAppIcon(
                packageName = profile.packageName,
                appName = profile.appName,
                size = 50.dp
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = profile.appName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${profile.modeEnum.label} • ${profile.targetFps} FPS",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Surface(
                onClick = onLaunch,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Iniciar ${profile.appName}",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = "Configurar ${profile.appName}",
                tint = Color(0xFFB3C7EC)
            )
        }
    }
}
