package com.example.ui.screens.space

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AudioPresetType
import com.example.data.model.GameProfile
import com.example.data.model.PerformanceMode
import com.example.shizuku.ShizukuBridge
import com.example.ui.components.GameAppIcon
import com.example.ui.theme.NexoraMonoStyles

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GameProfileSheet(
    profile: GameProfile,
    supportedRates: List<Int>,
    onDismiss: () -> Unit,
    onSave: (GameProfile) -> Unit,
    onLaunch: (GameProfile) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val shizukuStatus by ShizukuBridge.status.collectAsStateWithLifecycle()
    val minSensi = 0.5f
    val maxSensi = 20.0f

    var selectedMode by remember(profile) { mutableStateOf(profile.modeEnum) }
    var targetFps by remember(profile) { mutableIntStateOf(profile.targetFps) }
    var resScale by remember(profile) { mutableIntStateOf(profile.resolutionScale) }
    var sensiX by remember(profile) { mutableFloatStateOf(Math.max(minSensi, Math.min(maxSensi, profile.sensiX))) }
    var sensiY by remember(profile) { mutableFloatStateOf(Math.max(minSensi, Math.min(maxSensi, profile.sensiY))) }
    var aimStability by remember(profile) { mutableStateOf(profile.aimStability) }
    var focusMode by remember(profile) { mutableStateOf(profile.focusModeEnabled) }
    var audioPreset by remember(profile) { mutableStateOf(profile.audioPresetEnum) }

    val fpsOptions = remember(supportedRates) {
        (listOf(30, 60, 90, 120) + supportedRates).distinct().sorted()
    }

    fun buildUpdatedProfile() = profile.copy(
        performanceMode = selectedMode.name,
        targetFps = targetFps,
        resolutionScale = resScale,
        touchSensitivity = ((sensiX + sensiY) / 2f),
        sensiX = Math.max(minSensi, Math.min(maxSensi, sensiX)),
        sensiY = Math.max(minSensi, Math.min(maxSensi, sensiY)),
        aimStability = aimStability,
        focusModeEnabled = focusMode,
        audioPreset = audioPreset.name
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetMaxWidth = 680.dp,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                GameAppIcon(
                    packageName = profile.packageName,
                    appName = profile.appName,
                    size = 54.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = profile.appName,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = profile.packageName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Performance Mode
            Text(
                text = "Modo de Desempenho",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PerformanceMode.entries.forEach { mode ->
                    FilterChip(
                        selected = selectedMode == mode,
                        onClick = { selectedMode = mode },
                        label = { Text(mode.label) },
                        modifier = Modifier.testTag("mode_chip_${mode.name}")
                    )
                }
            }
            Text(
                text = selectedMode.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Target FPS
            Text(
                text = "Taxa de Quadros Alvo (FPS)",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                fpsOptions.forEach { fps ->
                    FilterChip(
                        selected = targetFps == fps,
                        onClick = { targetFps = fps },
                        label = { Text("$fps FPS") },
                        modifier = Modifier.testTag("fps_chip_$fps")
                    )
                }
            }

            // Resolution Scale / Reduced Graphics
            Text(
                text = if (shizukuStatus.isReady) {
                    "Gráficos Reduzidos (Shizuku Ativo)"
                } else {
                    "Qualidade de Renderização"
                },
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    35 to "35% Extremo",
                    50 to "50% Blocos",
                    65 to "65% Retrô",
                    80 to "80% Leve",
                    100 to "100% Original"
                ).forEach { (scale, label) ->
                    FilterChip(
                        selected = resScale == scale,
                        onClick = { resScale = scale },
                        label = { Text(label) }
                    )
                }
            }

            // Sensi X & Sensi Y
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Sensibilidade (Sensi X / Y)",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Perfil salvo • aplicação experimental",
                    style = NexoraMonoStyles.metricSmall,
                    color = if (shizukuStatus.isReady) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary
                )
            }
            Text(
                text = "Os valores X/Y ficam salvos neste perfil. O Shizuku padrão não oferece, sozinho, amplificação global do toque dentro de todos os jogos; estes números não significam que o efeito foi aplicado.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    Triple("Padrão 1.0", 1.0f, 1.0f),
                    Triple("Capa 2.5 / 4.0", 2.5f, 4.0f),
                    Triple("Extrema 8.0 / 12.0", 8.0f, 12.0f),
                    Triple("Ultra 20.0", 20.0f, 20.0f)
                ).forEach { (label, px, py) ->
                    val targetX = Math.max(minSensi, Math.min(maxSensi, px))
                    val targetY = Math.max(minSensi, Math.min(maxSensi, py))
                    FilterChip(
                        selected = kotlin.math.abs(sensiX - targetX) < 0.05f && kotlin.math.abs(sensiY - targetY) < 0.05f,
                        onClick = {
                            sensiX = targetX
                            sensiY = targetY
                        },
                        label = { Text(label) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Sensi X (Horizontal)",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = String.format("%.2fx", sensiX),
                    style = NexoraMonoStyles.metricSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Slider(
                value = Math.max(minSensi, Math.min(maxSensi, sensiX)),
                onValueChange = { sensiX = Math.max(minSensi, Math.min(maxSensi, it)) },
                valueRange = minSensi..maxSensi,
                modifier = Modifier.testTag("sensi_x_slider")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Sensi Y (Vertical)",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = String.format("%.2fx", sensiY),
                    style = NexoraMonoStyles.metricSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
            Slider(
                value = Math.max(minSensi, Math.min(maxSensi, sensiY)),
                onValueChange = { sensiY = Math.max(minSensi, Math.min(maxSensi, it)) },
                valueRange = minSensi..maxSensi,
                modifier = Modifier.testTag("sensi_y_slider")
            )

            // Switches
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Estabilizador de Mira",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Suaviza micro-oscilações de toque contínuo",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = aimStability,
                    onCheckedChange = { aimStability = it },
                    modifier = Modifier.testTag("aim_stability_switch")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Modo Foco (Anti-Distração)",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Prioriza áudio e reduz alertas durante a partida",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = focusMode,
                    onCheckedChange = { focusMode = it },
                    modifier = Modifier.testTag("focus_mode_switch")
                )
            }

            // Audio Preset
            Text(
                text = "Perfil de Áudio do Jogo",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AudioPresetType.entries.filter { it != AudioPresetType.CUSTOM }.forEach { preset ->
                    FilterChip(
                        selected = audioPreset == preset,
                        onClick = { audioPreset = preset },
                        label = { Text(preset.label) }
                    )
                }
            }

            // Actions
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = { onSave(buildUpdatedProfile()) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("save_profile_button")
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Salvar")
                }

                Button(
                    onClick = { onLaunch(buildUpdatedProfile()) },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    ),
                    modifier = Modifier
                        .weight(1.2f)
                        .height(50.dp)
                        .testTag("save_and_launch_button")
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Iniciar Jogo")
                }
            }
        }
    }
}
