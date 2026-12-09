package com.example.ui.screens.home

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
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.TouchApp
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
import androidx.compose.runtime.getValue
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
import com.example.ui.components.WhiteCircleArrowButton
import com.example.ui.components.NexoraHeroBlueSurface
import com.example.ui.components.NexoraOrbEmblem
import com.example.ui.screens.space.AddAppSheet
import com.example.ui.screens.space.GameSpaceViewModel
import com.example.ui.theme.NexoraEmerald
import com.example.ui.theme.NexoraMonoStyles
import android.provider.Settings

@Composable
fun NexoraHomeScreen(
    viewModel: GameSpaceViewModel,
    onEnterGameSpace: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenGameLab: () -> Unit = {},
    onOpenSensitivityEngine: () -> Unit = onOpenGameLab,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val overlayState by FloatingOverlayBus.state.collectAsStateWithLifecycle()
    val shizukuStatus by ShizukuBridge.status.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.launchFeedbackMessage) {
        val msg = state.launchFeedbackMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearLaunchFeedback()
        }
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

    val lastPlayedGame = remember(state.pinnedGames) {
        state.pinnedGames.maxByOrNull { it.lastLaunchedAt } ?: state.pinnedGames.firstOrNull()
    }
    val otherGames = remember(state.pinnedGames, lastPlayedGame) {
        state.pinnedGames.filter { it.packageName != lastPlayedGame?.packageName }
    }

    val clampedX = Math.max(0.5f, Math.min(5.0f, overlayState.sensiX))
    val clampedY = Math.max(0.5f, Math.min(5.0f, overlayState.sensiY))

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Nexora command header
            item(key = "home_header") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "NEXORA  /  GAME CONTROL",
                            style = NexoraMonoStyles.metricSmall,
                            color = MaterialTheme.colorScheme.secondary,
                            letterSpacing = 1.8.sp
                        )
                        Text(
                            text = "Painel de jogo",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Surface(
                        onClick = onOpenProfile,
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .size(48.dp)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                            .testTag("home_profile_shortcut")
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            Icon(
                                imageVector = Icons.Outlined.Person,
                                contentDescription = "Abrir Perfil",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }

            item(key = "brand_hero") {
                NexoraHeroBlueSurface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(26.dp))
                        .clickable { onEnterGameSpace() }
                        .testTag("enter_game_space_card"),
                    cornerRadius = 26.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        NexoraOrbEmblem(size = 64.dp)
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = "SESSÃO NEXORA",
                                style = NexoraMonoStyles.metricSmall,
                                color = MaterialTheme.colorScheme.secondary,
                                letterSpacing = 1.5.sp
                            )
                            Text(
                                text = "Game Space",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = if (shizukuStatus.isReady) "Sistema conectado • pronto para jogar"
                                else "Biblioteca, desempenho e controles em um só lugar",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFC9C5D8)
                            )
                        }
                        WhiteCircleArrowButton(
                            onClick = onEnterGameSpace,
                            contentDescription = "Entrar no Game Space",
                            testTag = "enter_game_space_button"
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }

            item(key = "touch_lab_shortcut") {
                Surface(
                    onClick = onOpenGameLab,
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
                        .testTag("home_touch_lab_shortcut")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.TouchApp,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "TOUCH LAB",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Teste Drag & Stable na área de calibração",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = "Abrir Touch Lab",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            item(key = "sensi_status_strip") {
                Surface(
                    onClick = onOpenSensitivityEngine,
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.dp,
                            if (overlayState.sensiEnabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                            else MaterialTheme.colorScheme.outlineVariant,
                            RoundedCornerShape(16.dp)
                        )
                        .testTag("home_sensi_graphics_engine_card")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "MOTOR GRÁFICO DE SENSI",
                                style = NexoraMonoStyles.metricSmall,
                                color = MaterialTheme.colorScheme.secondary,
                                letterSpacing = 1.0.sp
                            )
                            Text(
                                text = "${overlayState.sensiCurveMode.label} • ${overlayState.touchAreaMode.label}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (overlayState.sensiEnabled) {
                                    String.format("%.2fx • %.2fx", clampedX, clampedY)
                                } else {
                                    "STANDBY"
                                },
                                style = NexoraMonoStyles.metricSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (overlayState.sensiEnabled) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = "Abrir Motor Gráfico de Sensibilidade",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            // "Biblioteca de jogos" Header + "Adicionar +"
            item(key = "library_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Biblioteca de jogos",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "${state.pinnedGames.size} / 10",
                            style = NexoraMonoStyles.metricSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Surface(
                        onClick = viewModel::openAddAppSheet,
                        shape = RoundedCornerShape(18.dp),
                        color = Color(0xFF151827),
                        modifier = Modifier
                            .border(1.dp, Color(0xFF343650), RoundedCornerShape(18.dp))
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

            // "JOGADO POR ÚLTIMO" Featured Card matching Screenshot 3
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
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Text("Adicionar Jogo")
                            }
                        }
                    }
                }
            }

            // "OUTROS" Section matching Screenshot 3
            if (otherGames.isNotEmpty()) {
                item(key = "others_label") {
                    Text(
                        text = "OUTROS",
                        style = NexoraMonoStyles.metricSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 2.sp,
                        modifier = Modifier.padding(top = 4.dp)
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
            .background(Color(0xFF0C1219))
            .border(1.dp, Color(0xFF213142), shape)
            .clickable { onEdit() }
            .testTag("last_played_card_${profile.packageName}")
    ) {
        Image(
            painter = painterResource(id = R.drawable.nexora_hero),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .matchParentSize()
                .alpha(0.24f)
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color(0xEE080C11),
                            Color(0xB80B131D)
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
                    letterSpacing = 1.6.sp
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
                    text = "${profile.targetFps} FPS • Sensi X ${String.format("%.2f", profile.sensiX)} / Y ${String.format("%.2f", profile.sensiY)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    onClick = onPlay,
                    shape = RoundedCornerShape(22.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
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
                    .border(1.dp, Color(0xFF2D435B), RoundedCornerShape(20.dp))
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
        color = Color(0xFF10121C),
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .border(1.dp, Color(0xFF1A2533), shape)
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
                    text = "${profile.modeEnum.label} • ${profile.targetFps} FPS • ${profile.resolutionScale}%",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Surface(
                onClick = onLaunch,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                modifier = Modifier.size(40.dp)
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
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
