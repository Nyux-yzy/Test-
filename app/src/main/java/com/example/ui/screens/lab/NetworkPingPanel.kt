package com.example.ui.screens.lab

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.theme.NexoraMonoStyles

@Composable
fun NetworkPingPanel(
    state: GameLabUiState,
    onSelectServer: (String, Int) -> Unit,
    onRunBurst: () -> Unit,
    onToggleContinuous: () -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary
    val errorColor = MaterialTheme.colorScheme.error

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Servidor de Teste TCP",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = state.selectedHost == "1.1.1.1",
                    onClick = { onSelectServer("1.1.1.1", 443) },
                    label = { Text("Cloudflare (1.1.1.1)") },
                    modifier = Modifier.testTag("ping_server_cloudflare")
                )
                FilterChip(
                    selected = state.selectedHost == "8.8.8.8",
                    onClick = { onSelectServer("8.8.8.8", 53) },
                    label = { Text("Google DNS (8.8.8.8)") },
                    modifier = Modifier.testTag("ping_server_google")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                PingStat("ATUAL", state.latestPingMs?.let { "${it} ms" } ?: "--", primaryColor)
                PingStat("MÉDIA", state.avgPingMs?.let { "${it} ms" } ?: "--", secondaryColor)
                PingStat("JITTER", state.jitterMs?.let { "${it} ms" } ?: "--", tertiaryColor)
                PingStat("PERDA", "${state.packetLossPct}%", if (state.packetLossPct > 0) errorColor else secondaryColor)
            }

            // Ping Bar Chart
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.background)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                    .padding(12.dp)
            ) {
                if (state.pingHistory.isEmpty()) {
                    Text(
                        text = "Toque em Testar Ping para medir a latência real da conexão.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(androidx.compose.ui.Alignment.Center)
                    )
                } else {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val samples = state.pingHistory
                        val maxMs = (samples.mapNotNull { it.latencyMs }.maxOrNull() ?: 100)
                            .coerceAtLeast(80)
                            .toFloat()
                        val slotW = size.width / samples.size.coerceAtLeast(1)
                        val barW = (slotW * 0.62f).coerceAtLeast(6f)

                        samples.forEachIndexed { idx, entry ->
                            val ms = entry.latencyMs
                            if (ms == null) {
                                drawRoundRect(
                                    color = errorColor,
                                    topLeft = Offset(idx * slotW, size.height - 12.dp.toPx()),
                                    size = Size(barW, 12.dp.toPx()),
                                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                                )
                            } else {
                                val ratio = (ms / maxMs).coerceIn(0.08f, 1f)
                                val barH = size.height * ratio
                                val barColor = when {
                                    ms <= 55 -> secondaryColor
                                    ms <= 110 -> primaryColor
                                    else -> tertiaryColor
                                }
                                drawRoundRect(
                                    color = barColor,
                                    topLeft = Offset(idx * slotW, size.height - barH),
                                    size = Size(barW, barH),
                                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onRunBurst,
                    enabled = !state.isSinglePingRunning && !state.isPingingContinuously,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("run_ping_burst_button")
                ) {
                    Text(if (state.isSinglePingRunning) "Medindo…" else "Testar Ping")
                }

                OutlinedButton(
                    onClick = onToggleContinuous,
                    shape = RoundedCornerShape(12.dp),
                    colors = if (state.isPingingContinuously) {
                        ButtonDefaults.outlinedButtonColors(contentColor = errorColor)
                    } else {
                        ButtonDefaults.outlinedButtonColors()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("toggle_continuous_ping_button")
                ) {
                    Text(if (state.isPingingContinuously) "Parar Loop" else "Monitor Contínuo")
                }
            }

            if (state.pingHistory.isNotEmpty()) {
                OutlinedButton(
                    onClick = onClearHistory,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                ) {
                    Text("Limpar Histórico")
                }
            }
        }
    }
}

@Composable
private fun PingStat(label: String, value: String, color: androidx.compose.ui.graphics.Color) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            style = NexoraMonoStyles.metricMedium,
            color = color
        )
    }
}
