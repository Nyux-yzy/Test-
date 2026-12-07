package com.example.ui.screens.audio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AudioPresetType
import com.example.ui.components.FloatingHudPreview
import com.example.ui.components.FloatingModMenuControlCard
import com.example.ui.theme.NexoraMonoStyles
import kotlin.math.roundToInt

private val BAND_LABELS = listOf("60 Hz", "230 Hz", "910 Hz", "3.6 kHz", "14 kHz")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AudioHudScreen(
    viewModel: AudioHudViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    var liveFps by remember { mutableIntStateOf(60) }
    LaunchedEffect(Unit) {
        var lastNs = 0L
        var accumNs = 0L
        var frames = 0
        while (true) {
            withFrameNanos { ns ->
                if (lastNs != 0L) {
                    accumNs += (ns - lastNs)
                    frames++
                    if (accumNs >= 500_000_000L) {
                        liveFps = ((frames * 1_000_000_000.0) / accumNs).roundToInt()
                        accumNs = 0L
                        frames = 0
                    }
                }
                lastNs = ns
            }
        }
    }

    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val outlineColor = MaterialTheme.colorScheme.outlineVariant

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "eq_card") {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                tonalElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, outlineColor, RoundedCornerShape(22.dp))
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = primaryColor
                        )
                        Column {
                            Text(
                                text = "Equalizador Tático",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Realce passos, recargas e clareza espacial",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AudioPresetType.entries.forEach { preset ->
                            FilterChip(
                                selected = state.selectedPreset == preset,
                                onClick = { viewModel.selectPreset(preset) },
                                label = { Text(preset.label) },
                                modifier = Modifier.testTag("audio_preset_${preset.name}")
                            )
                        }
                    }

                    // Live EQ Curve Canvas
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.background)
                            .border(1.dp, outlineColor, RoundedCornerShape(14.dp))
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val midY = size.height / 2f
                            drawLine(
                                color = outlineColor,
                                start = Offset(0f, midY),
                                end = Offset(size.width, midY),
                                strokeWidth = 1.dp.toPx()
                            )

                            val pts = state.bandLevels.mapIndexed { idx, mb ->
                                val x = if (state.bandLevels.size > 1) {
                                    (idx.toFloat() / (state.bandLevels.size - 1)) * size.width
                                } else 0f
                                val norm = ((mb + 900f) / 1800f).coerceIn(0f, 1f)
                                val y = size.height - (norm * size.height)
                                Offset(x, y)
                            }

                            if (pts.size >= 2) {
                                val path = Path().apply {
                                    moveTo(pts.first().x, pts.first().y)
                                    for (i in 0 until pts.size - 1) {
                                        val p0 = pts[i]
                                        val p1 = pts[i + 1]
                                        val ctrlX = (p0.x + p1.x) / 2f
                                        cubicTo(ctrlX, p0.y, ctrlX, p1.y, p1.x, p1.y)
                                    }
                                }
                                drawPath(
                                    path = path,
                                    brush = Brush.horizontalGradient(listOf(primaryColor, secondaryColor)),
                                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                                )
                            }

                            pts.forEach { pt ->
                                drawCircle(color = secondaryColor, radius = 5.dp.toPx(), center = pt)
                            }
                        }
                    }

                    // 5 Frequency Band Sliders
                    state.bandLevels.forEachIndexed { idx, millibels ->
                        val db = millibels / 100f
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = BAND_LABELS.getOrElse(idx) { "Banda $idx" },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = String.format("%+.1f dB", db),
                                    style = NexoraMonoStyles.metricSmall,
                                    color = if (db >= 0f) secondaryColor else primaryColor
                                )
                            }
                            Slider(
                                value = millibels.toFloat(),
                                onValueChange = { viewModel.updateBand(idx, it.roundToInt()) },
                                valueRange = -900f..900f,
                                modifier = Modifier.testTag("eq_band_slider_$idx")
                            )
                        }
                    }

                    // System Media Volume
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = "Volume de mídia",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Slider(
                            value = state.mediaVolumeRatio,
                            onValueChange = viewModel::setVolumeRatio,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("media_volume_slider")
                        )
                        Text(
                            text = "${(state.mediaVolumeRatio * 100).roundToInt()}%",
                            style = NexoraMonoStyles.metricSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Button(
                        onClick = viewModel::playTestAudioCue,
                        enabled = !state.isPlayingTestCue,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = secondaryColor,
                            contentColor = MaterialTheme.colorScheme.onSecondary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("test_audio_cue_button")
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (state.isPlayingTestCue) "Reproduzindo passos…" else "Testar Áudio (Som de Passos)"
                        )
                    }
                }
            }
        }

        item(key = "floating_mod_menu_full") {
            FloatingModMenuControlCard(showCrosshairQuickSetup = true)
        }

        item(key = "hud_config_card") {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                tonalElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, outlineColor, RoundedCornerShape(22.dp))
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "Painel Flutuante (HUD)",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Arraste a barra abaixo para testar a posição e personalize os indicadores exibidos.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.background)
                            .border(1.dp, outlineColor, RoundedCornerShape(16.dp))
                    ) {
                        FloatingHudPreview(
                            hudConfig = state.hudConfig,
                            telemetry = state.telemetry,
                            liveFps = liveFps
                        )
                    }

                    val cfg = state.hudConfig
                    HudSwitchRow("Mostrar FPS ao vivo", cfg.showFps) {
                        viewModel.updateHudConfig(cfg.copy(showFps = it))
                    }
                    HudSwitchRow("Mostrar Temperatura (°C)", cfg.showTemp) {
                        viewModel.updateHudConfig(cfg.copy(showTemp = it))
                    }
                    HudSwitchRow("Mostrar Ping (ms)", cfg.showPing) {
                        viewModel.updateHudConfig(cfg.copy(showPing = it))
                    }
                    HudSwitchRow("Mostrar Bateria (%)", cfg.showBattery) {
                        viewModel.updateHudConfig(cfg.copy(showBattery = it))
                    }
                    HudSwitchRow("Mostrar Uso de RAM", cfg.showRam) {
                        viewModel.updateHudConfig(cfg.copy(showRam = it))
                    }
                    HudSwitchRow("Modo Compacto", cfg.compactMode) {
                        viewModel.updateHudConfig(cfg.copy(compactMode = it))
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun HudSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
