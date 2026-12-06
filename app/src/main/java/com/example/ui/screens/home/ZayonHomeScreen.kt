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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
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
import com.example.overlay.ZayonFloatingService
import com.example.shizuku.ShizukuBridge
import com.example.ui.components.GameAppIcon
import com.example.ui.components.WhiteCircleArrowButton
import com.example.ui.components.ZayonHeroBlueSurface
import com.example.ui.components.ZayonOrbEmblem
import com.example.ui.screens.space.AddAppSheet
import com.example.ui.screens.space.GameProfileSheet
import com.example.ui.screens.space.GameSpaceViewModel
import com.example.ui.theme.ZayonEmerald
import com.example.ui.theme.ZayonMonoStyles
import android.provider.Settings

@Composable
fun ZayonHomeScreen(
    viewModel: GameSpaceViewModel,
    onEnterGameSpace: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenTouch: () -> Unit,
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

    val lastPlayedGame = remember(state.pinnedGames) {
        state.pinnedGames.maxByOrNull { it.lastLaunchedAt } ?: state.pinnedGames.firstOrNull()
    }
    val otherGames = remember(state.pinnedGames, lastPlayedGame) {
        state.pinnedGames.filter { it.packageName != lastPlayedGame?.packageName }
    }

    val clampedX = Math.max(1.0f, Math.min(5.0f, overlayState.sensiX))
    val clampedY = Math.max(1.0f, Math.min(5.0f, overlayState.sensiY))
    val sensiProgress = (((clampedX + clampedY) / 2f - 1.0f) / 4.0f).coerceIn(0.08f, 1f)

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
            // Top "Início" Header matching Screenshot 3
            item(key = "home_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Início",
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "SENSI X / Y",
                                style = ZayonMonoStyles.metricSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                letterSpacing = 1.2.sp
                            )
                            Text(
                                text = String.format("%.2fx • %.2fx", clampedX, clampedY),
                                style = ZayonMonoStyles.metricSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Surface(
                            onClick = onOpenProfile,
                            shape = CircleShape,
                            color = Color(0xFF0E141C),
                            modifier = Modifier
                                .size(44.dp)
                                .border(1.dp, Color(0xFF283A4E), CircleShape)
                                .testTag("home_profile_shortcut")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.Person,
                                    contentDescription = "Abrir Perfil",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Zayon Touch Optimize Brand Hero
            item(key = "brand_hero") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp)
                ) {
                    ZayonOrbEmblem(size = 84.dp)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "TOUCH OPTIMIZE",
                            style = ZayonMonoStyles.metricSmall,
                            color = MaterialTheme.colorScheme.primary,
                            letterSpacing = 2.4.sp
                        )
                        Text(
                            text = "Z A Y O N",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onBackground,
                            letterSpacing = 4.sp
                        )
                        Text(
                            text = if (shizukuStatus.isReady) {
                                "Shizuku-Next • ${shizukuStatus.uidLabel}"
                            } else {
                                "Game Space • v2.4"
                            },
                            style = ZayonMonoStyles.metricSmall,
                            color = if (shizukuStatus.isReady) ZayonEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Blue Gradient "Entrar Game Space ->" Card matching Screenshot 3
            item(key = "enter_game_space_card") {
                ZayonHeroBlueSurface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onEnterGameSpace() }
                        .testTag("enter_game_space_card")
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(50.dp)
                                    .clip(RoundedCornerShape(15.dp))
                                    .background(Color(0xFF1A3752))
                                    .border(1.dp, Color(0xFF2D5375), RoundedCornerShape(15.dp))
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.RocketLaunch,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Entrar",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Game Space",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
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

                        HorizontalDivider(color = Color(0xFF1D3B56))

                        // Bottom Sensi X/Y & GPU progress bar inside card
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenTouch() },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            ZayonOrbEmblem(size = 34.dp)
                            Column(modifier = Modifier.weight(0.95f)) {
                                Text(
                                    text = if (overlayState.texturaForceGpu) "Sensi & GPU" else "Sensi X/Y",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = String.format("%.2fx / %.2fx", clampedX, clampedY),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(6.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF172C40))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(sensiProgress)
                                        .height(6.dp)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.horizontalGradient(
                                                listOf(
                                                    MaterialTheme.colorScheme.secondary,
                                                    MaterialTheme.colorScheme.primary
                                                )
                                            )
                                        )
                                )
                            }

                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF16324B))
                                    .border(1.dp, Color(0xFF285073), CircleShape)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Bolt,
                                    contentDescription = "Ajustar Sensi",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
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
                            style = ZayonMonoStyles.metricSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Surface(
                        onClick = viewModel::openAddAppSheet,
                        shape = RoundedCornerShape(18.dp),
                        color = Color(0xFF0E141C),
                        modifier = Modifier
                            .border(1.dp, Color(0xFF223042), RoundedCornerShape(18.dp))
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
                        onEdit = { viewModel.openProfileEditor(lastPlayedGame) },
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
                        style = ZayonMonoStyles.metricSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 2.sp,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                items(otherGames, key = { it.packageName }) { game ->
                    OtherLibraryGameRow(
                        profile = game,
                        onClick = { viewModel.openProfileEditor(game) },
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
            painter = painterResource(id = R.drawable.img_zayon_hero_1796507991541),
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
                    style = ZayonMonoStyles.metricSmall,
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
        color = Color(0xFF0C1118),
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
