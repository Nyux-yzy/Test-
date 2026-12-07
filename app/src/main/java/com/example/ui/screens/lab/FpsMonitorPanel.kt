package com.example.ui.screens.lab

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.theme.NexoraMonoStyles
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun FpsMonitorPanel(
    stressLevel: StressLevel,
    onSelectStress: (StressLevel) -> Unit,
    modifier: Modifier = Modifier
) {
    var currentFps by remember { mutableIntStateOf(60) }
    var frameTimeMs by remember { mutableFloatStateOf(16.6f) }
    var animTime by remember { mutableFloatStateOf(0f) }
    val frameTimeHistory = remember { mutableStateListOf<Float>() }

    LaunchedEffect(Unit) {
        var lastNs = 0L
        var accumNs = 0L
        var frames = 0
        while (true) {
            withFrameNanos { frameNs ->
                if (lastNs != 0L) {
                    val deltaNs = (frameNs - lastNs).coerceAtLeast(1L)
                    val dtMs = deltaNs / 1_000_000f
                    frameTimeMs = dtMs
                    animTime += dtMs * 0.002f
                    frameTimeHistory.add(dtMs.coerceIn(4f, 45f))
                    if (frameTimeHistory.size > 48) {
                        frameTimeHistory.removeAt(0)
                    }
                    accumNs += deltaNs
                    frames++
                    if (accumNs >= 400_000_000L) {
                        currentFps = ((frames * 1_000_000_000.0) / accumNs).roundToInt()
                        accumNs = 0L
                        frames = 0
                    }
                }
                lastNs = frameNs
            }
        }
    }

    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "FPS EM TEMPO REAL",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "$currentFps FPS",
                        style = NexoraMonoStyles.metricHero,
                        color = secondaryColor
                    )
                }
                Column(horizontalAlignment = androidx.compose.ui.Alignment.End) {
                    Text(
                        text = "FRAME TIME",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = String.format("%.1f ms", frameTimeMs),
                        style = NexoraMonoStyles.metricHero,
                        color = primaryColor
                    )
                }
            }

            // Stress Load Selector
            Text(
                text = "Carga Gráfica (Canvas Particle Stress)",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StressLevel.entries.forEach { level ->
                    FilterChip(
                        selected = stressLevel == level,
                        onClick = { onSelectStress(level) },
                        label = { Text("${level.label} (${level.particleCount})") },
                        modifier = Modifier.testTag("stress_chip_${level.name}")
                    )
                }
            }

            // Live GPU Stress + Frame Time Waveform Canvas
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.background)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    // Orbital particles simulating GPU load
                    val count = stressLevel.particleCount
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    for (i in 0 until count) {
                        val angle = animTime * (1f + (i % 5) * 0.25f) + i * 0.42f
                        val radiusX = (size.width * 0.38f) * (0.25f + (i % 7) / 8f)
                        val radiusY = (size.height * 0.38f) * (0.25f + (i % 5) / 6f)
                        val px = cx + cos(angle) * radiusX
                        val py = cy + sin(angle * 1.3f) * radiusY
                        val pColor = when (i % 3) {
                            0 -> primaryColor
                            1 -> secondaryColor
                            else -> tertiaryColor
                        }
                        drawCircle(
                            color = pColor.copy(alpha = 0.55f),
                            radius = (3 + (i % 4)).dp.toPx(),
                            center = Offset(px, py)
                        )
                    }

                    // Frame time waveform overlay at bottom
                    if (frameTimeHistory.size > 1) {
                        val path = Path()
                        val stepX = size.width / (frameTimeHistory.size - 1).coerceAtLeast(1)
                        frameTimeHistory.forEachIndexed { idx, ms ->
                            val norm = (ms / 40f).coerceIn(0f, 1f)
                            val y = size.height - (norm * size.height * 0.45f) - 12f
                            val x = idx * stepX
                            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        drawPath(
                            path = path,
                            color = secondaryColor,
                            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                }
            }
        }
    }
}
