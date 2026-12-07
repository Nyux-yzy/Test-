package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.data.model.DeviceTelemetry
import com.example.data.model.HudConfig
import com.example.ui.theme.NexoraMonoStyles
import kotlin.math.roundToInt

@Composable
fun FloatingHudPreview(
    hudConfig: HudConfig,
    telemetry: DeviceTelemetry,
    liveFps: Int,
    modifier: Modifier = Modifier
) {
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    val shape = RoundedCornerShape(999.dp)
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        modifier = modifier
            .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    offsetX = (offsetX + dragAmount.x).coerceIn(-180f, 180f)
                    offsetY = (offsetY + dragAmount.y).coerceIn(-90f, 90f)
                }
            }
            .border(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f), shape)
            .testTag("floating_hud_preview")
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (hudConfig.compactMode) 12.dp else 16.dp,
                vertical = if (hudConfig.compactMode) 8.dp else 10.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
            ) {
                Icon(
                    imageVector = Icons.Rounded.Bolt,
                    contentDescription = "Nexora HUD",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
            }

            if (hudConfig.showFps) {
                HudDatum(
                    label = if (hudConfig.compactMode) "" else "FPS ",
                    value = "$liveFps",
                    accent = MaterialTheme.colorScheme.secondary
                )
            }
            if (hudConfig.showTemp) {
                HudDatum(
                    label = "",
                    value = String.format("%.1f°C", telemetry.batteryTempCelsius),
                    accent = MaterialTheme.colorScheme.tertiary
                )
            }
            if (hudConfig.showPing) {
                HudDatum(
                    label = "",
                    value = telemetry.lastPingMs?.let { "${it}ms" } ?: "--ms",
                    accent = MaterialTheme.colorScheme.primary
                )
            }
            if (hudConfig.showBattery) {
                HudDatum(
                    label = "",
                    value = "${telemetry.batteryLevel}%",
                    accent = MaterialTheme.colorScheme.onSurface
                )
            }
            if (hudConfig.showRam) {
                HudDatum(
                    label = "RAM ",
                    value = "${telemetry.ramUsagePercent}%",
                    accent = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun HudDatum(
    label: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (label.isNotEmpty()) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            text = value,
            style = NexoraMonoStyles.metricSmall,
            color = accent
        )
    }
}
