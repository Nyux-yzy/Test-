package com.example.ui.components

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.DeviceTelemetry
import com.example.data.model.GameProfile
import com.example.data.model.PerformanceMode
import com.example.ui.theme.ZayonMonoStyles
import kotlinx.coroutines.launch

@Composable
fun ZayonConsoleDeck(
    games: List<GameProfile>,
    telemetry: DeviceTelemetry,
    autoFloatingEnabled: Boolean,
    isBoosting: Boolean,
    onSelectQuickMode: (GameProfile, PerformanceMode) -> Unit,
    onEditProfile: (GameProfile) -> Unit,
    onLaunchGame: (GameProfile) -> Unit,
    onBoostNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (games.isEmpty()) return

    val pagerState = rememberPagerState(pageCount = { games.size })
    val scope = rememberCoroutineScope()
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Quick Zayon Console Dock Selector (miniature game icons)
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(horizontal = 2.dp)
        ) {
            itemsIndexed(games, key = { _, g -> g.packageName }) { idx, game ->
                val selected = pagerState.currentPage == idx
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (selected) primaryColor.copy(alpha = 0.18f)
                            else MaterialTheme.colorScheme.surfaceContainer
                        )
                        .border(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) primaryColor else MaterialTheme.colorScheme.outlineVariant,
                            shape = RoundedCornerShape(14.dp)
                        )
                        .clickable {
                            scope.launch { pagerState.animateScrollToPage(idx) }
                        }
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                        .testTag("console_dock_${game.packageName}")
                ) {
                    GameAppIcon(
                        packageName = game.packageName,
                        appName = game.appName,
                        size = 28.dp
                    )
                    Text(
                        text = game.appName,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) primaryColor else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Showcase Console Pager
        HorizontalPager(
            state = pagerState,
            pageSpacing = 12.dp,
            modifier = Modifier.fillMaxWidth()
        ) { pageIdx ->
            val profile = games[pageIdx]
            val shape = RoundedCornerShape(24.dp)
            val modeAccent = when (profile.modeEnum) {
                PerformanceMode.ECO -> secondaryColor
                PerformanceMode.BALANCED -> primaryColor
                PerformanceMode.TURBO -> tertiaryColor
            }

            Surface(
                shape = shape,
                color = MaterialTheme.colorScheme.surfaceContainer,
                tonalElevation = 5.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .border(1.5.dp, modeAccent.copy(alpha = 0.55f), shape)
                    .testTag("console_card_${profile.packageName}")
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Image(
                        painter = painterResource(id = R.drawable.img_zayon_hero_1796507991541),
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
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.94f)
                                    )
                                )
                            )
                    )

                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Top Console Status Strip
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(modeAccent.copy(alpha = 0.16f))
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(modeAccent)
                                )
                                Text(
                                    text = "GAMER SPACE • ${profile.modeEnum.label.uppercase()}",
                                    style = ZayonMonoStyles.metricSmall,
                                    color = modeAccent
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Layers,
                                    contentDescription = null,
                                    tint = if (autoFloatingEnabled) secondaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = if (autoFloatingEnabled) "Flutuante Auto" else "Manual",
                                    style = ZayonMonoStyles.metricSmall,
                                    color = if (autoFloatingEnabled) secondaryColor else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // Game Hero Header
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            GameAppIcon(
                                packageName = profile.packageName,
                                appName = profile.appName,
                                size = 64.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = profile.appName,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${profile.targetFps} FPS • Sensi X ${String.format("%.2f", profile.sensiX)} / Y ${String.format("%.2f", profile.sensiY)} • ${profile.resolutionScale}%",
                                    style = ZayonMonoStyles.metricSmall,
                                    color = primaryColor
                                )
                                Text(
                                    text = if (profile.totalSessions > 0) {
                                        "${profile.totalSessions} partidas iniciadas pelo Zayon"
                                    } else {
                                        "Pronto para iniciar com Mod Menu"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // Compact Telemetry Readout
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.background.copy(alpha = 0.7f))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            ConsoleMetric("TELA", "${telemetry.displayRefreshRateHz} Hz", primaryColor)
                            ConsoleMetric("RAM", "${telemetry.ramAvailableMb} MB", secondaryColor)
                            ConsoleMetric("TEMP", String.format("%.1f°C", telemetry.batteryTempCelsius), tertiaryColor)
                            ConsoleMetric("PING", telemetry.lastPingMs?.let { "${it} ms" } ?: "--", primaryColor)
                        }

                        // Quick Mode Chips
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PerformanceMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = profile.modeEnum == mode,
                                    onClick = { onSelectQuickMode(profile, mode) },
                                    label = {
                                        Text(
                                            text = if (mode == PerformanceMode.BALANCED) "Equil." else mode.label,
                                            maxLines = 1
                                        )
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        // Action Buttons: Tune + Boost + Launch with Floating Mode
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onEditProfile(profile) },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(0.9f)
                                    .height(50.dp)
                                    .testTag("console_edit_${profile.packageName}")
                            ) {
                                Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Ajustar")
                            }

                            OutlinedButton(
                                onClick = onBoostNow,
                                enabled = !isBoosting,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .height(50.dp)
                                    .testTag("console_boost_button")
                            ) {
                                Icon(Icons.Rounded.Bolt, contentDescription = "Otimizar RAM", modifier = Modifier.size(18.dp))
                            }

                            Button(
                                onClick = { onLaunchGame(profile) },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = secondaryColor,
                                    contentColor = MaterialTheme.colorScheme.onSecondary
                                ),
                                modifier = Modifier
                                    .weight(1.4f)
                                    .height(50.dp)
                                    .testTag("console_launch_${profile.packageName}")
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Jogar", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConsoleMetric(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = ZayonMonoStyles.metricSmall,
            color = color
        )
    }
}
