package com.example.ui.screens.space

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import android.provider.Settings
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material3.FilterChip
import com.example.data.model.GameProfile
import com.example.data.model.PerformanceMode
import com.example.overlay.FloatingOverlayBus
import com.example.overlay.NexoraFloatingService
import com.example.ui.components.FloatingModMenuControlCard
import com.example.ui.components.GameAppIcon
import com.example.ui.components.ShizukuControlCard
import com.example.ui.components.NexoraConsoleDeck
import com.example.ui.components.NexoraTelemetryHeroCard
import com.example.ui.theme.NexoraMonoStyles

@Composable
fun GameSpaceScreen(
    viewModel: GameSpaceViewModel,
    isExpandedWidth: Boolean,
    onOpenTexturaLeve: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    LaunchedEffect(state.launchFeedbackMessage) {
        val msg = state.launchFeedbackMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearLaunchFeedback()
        }
    }

    val overlayState by FloatingOverlayBus.state.collectAsStateWithLifecycle()

    val pendingLaunchProfile = remember { mutableStateOf<GameProfile?>(null) }

    fun launchWithFloating(profile: GameProfile) {
        pendingLaunchProfile.value = profile
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "space_mode_switcher") {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = "GAME SPACE  /  BIBLIOTECA",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${state.pinnedGames.size} jogos configurados",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                IconButton(
                                    onClick = viewModel::refreshInstalledApps,
                                    modifier = Modifier.testTag("refresh_apps_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = "Atualizar aplicativos instalados",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                FilledTonalButton(
                                    onClick = viewModel::openAddAppSheet,
                                    modifier = Modifier.testTag("add_game_button")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Adicionar")
                                }
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(15.dp))
                                .background(MaterialTheme.colorScheme.background)
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf(
                                Triple(true, "Console Nexora", "mode_console_chip"),
                                Triple(false, "Lista", "mode_list_chip")
                            ).forEach { (consoleMode, label, tag) ->
                                val selected = state.isConsoleMode == consoleMode
                                Surface(
                                    onClick = { viewModel.toggleConsoleMode(consoleMode) },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) MaterialTheme.colorScheme.primaryContainer
                                    else Color.Transparent,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag(tag)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(vertical = 11.dp)
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                            else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (state.isConsoleMode && state.pinnedGames.isNotEmpty()) {
                item(key = "nexora_console_deck") {
                    NexoraConsoleDeck(
                        games = state.pinnedGames,
                        telemetry = state.telemetry,
                        autoFloatingEnabled = overlayState.autoGameSpaceMode,
                        isBoosting = state.isBoosting,
                        onSelectQuickMode = viewModel::quickSetMode,
                        onEditProfile = viewModel::openProfileEditor,
                        onLaunchGame = ::launchWithFloating,
                        onBoostNow = viewModel::runBoost
                    )
                }
            } else {
                item(key = "hero_card") {
                    NexoraTelemetryHeroCard(
                        telemetry = state.telemetry,
                        isBoosting = state.isBoosting,
                        lastBoostSummary = state.lastBoostSummary,
                        onBoostClick = viewModel::runBoost
                    )
                }
            }

            item(key = "textura_leve_shortcut") {
                val activePkg = state.pinnedGames.firstOrNull()?.packageName.orEmpty()
                val activeLabel = state.pinnedGames.firstOrNull()?.appName ?: "Jogo ativo"
                val scalePct = kotlin.math.round(overlayState.reducedGraphicsScale * 100f).toInt()
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                            RoundedCornerShape(20.dp)
                        )
                        .clickable { onOpenTexturaLeve(activePkg) }
                        .testTag("open_textura_leve_card")
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Textura Leve (Gráficos Nexora)",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Original, Leve, Retrô, Blocos e Extremo com comparação Antes/Depois para $activeLabel ($scalePct%)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FilledTonalButton(
                            onClick = { onOpenTexturaLeve(activePkg) },
                            modifier = Modifier.testTag("open_textura_leve_button")
                        ) {
                            Text("Configurar")
                        }
                    }
                }
            }

            item(key = "floating_mod_menu_card") {
                FloatingModMenuControlCard(showCrosshairQuickSetup = false)
            }

            item(key = "shizuku_space_card") {
                ShizukuControlCard(
                    targetPackageName = state.pinnedGames.firstOrNull()?.packageName.orEmpty(),
                    showAdvancedControls = true
                )
            }

            if (!state.isConsoleMode || state.pinnedGames.isEmpty()) {
                item(key = "games_header") {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Espaço de Jogos",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "${state.pinnedGames.size} app(s) com perfil dedicado",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (state.pinnedGames.isEmpty()) {
                item(key = "empty_games") {
                    EmptyGamesCard(
                        onAddClick = viewModel::openAddAppSheet,
                        onRescanClick = viewModel::refreshInstalledApps
                    )
                }
            } else if (!state.isConsoleMode) {
                if (isExpandedWidth) {
                    val rows = state.pinnedGames.chunked(2)
                    items(rows, key = { row -> row.joinToString { it.packageName } }) { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            pair.forEach { profile ->
                                GameProfileCard(
                                    profile = profile,
                                    onEditProfile = { viewModel.openProfileEditor(profile) },
                                    onLaunch = { launchWithFloating(profile) },
                                    onUnpin = { viewModel.unpinGame(profile.packageName) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (pair.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                } else {
                    items(state.pinnedGames, key = { it.packageName }) { profile ->
                        GameProfileCard(
                            profile = profile,
                            onEditProfile = { viewModel.openProfileEditor(profile) },
                            onLaunch = { launchWithFloating(profile) },
                            onUnpin = { viewModel.unpinGame(profile.packageName) }
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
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

    pendingLaunchProfile.value?.let { profile ->
        GameSpaceIntroScreen(
            onIntroFinished = {
                pendingLaunchProfile.value = null
                if (Settings.canDrawOverlays(context)) {
                    NexoraFloatingService.startForGameLaunch(
                        context = context,
                        packageName = profile.packageName,
                        gameName = profile.appName
                    )
                }
                viewModel.launchGame(profile)
            },
            onBack = { pendingLaunchProfile.value = null },
            allowSkip = false,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun GameProfileCard(
    profile: GameProfile,
    onEditProfile: () -> Unit,
    onLaunch: () -> Unit,
    onUnpin: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(20.dp)
    val modeColor = when (profile.modeEnum) {
        PerformanceMode.ECO -> MaterialTheme.colorScheme.secondary
        PerformanceMode.BALANCED -> MaterialTheme.colorScheme.primary
        PerformanceMode.TURBO -> MaterialTheme.colorScheme.tertiary
    }

    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 3.dp,
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .clickable(onClick = onEditProfile)
            .testTag("game_card_${profile.packageName}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                GameAppIcon(
                    packageName = profile.packageName,
                    appName = profile.appName,
                    size = 52.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = profile.appName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (profile.totalSessions > 0) {
                            "${profile.totalSessions} sessões iniciadas"
                        } else {
                            "Toque para calibrar perfil"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onUnpin,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("unpin_${profile.packageName}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Remover ${profile.appName}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Profile Parameter Badges
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ProfileTagBadge(
                    text = profile.modeEnum.label,
                    accent = modeColor
                )
                ProfileTagBadge(
                    text = "${profile.targetFps} FPS",
                    accent = MaterialTheme.colorScheme.primary
                )
                ProfileTagBadge(
                    text = "X ${String.format("%.2f", profile.sensiX)} • Y ${String.format("%.2f", profile.sensiY)}",
                    accent = MaterialTheme.colorScheme.secondary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onEditProfile,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("edit_profile_${profile.packageName}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Ajustar")
                }

                Button(
                    onClick = onLaunch,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    ),
                    modifier = Modifier
                        .weight(1.2f)
                        .height(48.dp)
                        .testTag("launch_game_${profile.packageName}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Iniciar",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfileTagBadge(
    text: String,
    accent: androidx.compose.ui.graphics.Color
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(accent.copy(alpha = 0.14f))
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            style = NexoraMonoStyles.metricSmall,
            color = accent
        )
    }
}

@Composable
private fun EmptyGamesCard(
    onAddClick: () -> Unit,
    onRescanClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp))
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f))
            ) {
                Icon(
                    imageVector = Icons.Rounded.SportsEsports,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(34.dp)
                )
            }
            Text(
                text = "Nenhum jogo detectado ainda",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Adicione qualquer jogo ou aplicativo instalado para configurar FPS alvo, resposta tátil e perfil de áudio individual.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(top = 4.dp)
            ) {
                OutlinedButton(
                    onClick = onRescanClick,
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Reescanear")
                }
                Button(
                    onClick = onAddClick,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("empty_add_game_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Adicionar App")
                }
            }
        }
    }
}
