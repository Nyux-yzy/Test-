package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DisplaySettings
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.PreferencesRepository
import com.example.overlay.FloatingOverlayBus
import com.example.shizuku.ShizukuBridge
import com.example.ui.theme.ZayonMonoStyles
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShizukuControlCard(
    targetPackageName: String = "",
    showAdvancedControls: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val shizukuStatus by ShizukuBridge.status.collectAsStateWithLifecycle()
    val overlayState by FloatingOverlayBus.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val prefs = PreferencesRepository(context.applicationContext)

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                ShizukuBridge.refreshStatus()
                ShizukuBridge.bindIfAuthorized()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val shape = RoundedCornerShape(22.dp)
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary

    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 3.dp,
        modifier = modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = if (shizukuStatus.isReady) secondaryColor.copy(alpha = 0.65f)
                else MaterialTheme.colorScheme.outlineVariant,
                shape = shape
            )
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (shizukuStatus.isReady) secondaryColor.copy(alpha = 0.16f)
                            else tertiaryColor.copy(alpha = 0.15f)
                        )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Security,
                        contentDescription = null,
                        tint = if (shizukuStatus.isReady) secondaryColor else tertiaryColor
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        shizukuStatus.isReady -> secondaryColor
                                        shizukuStatus.isBinderAlive -> primaryColor
                                        else -> tertiaryColor
                                    }
                                )
                        )
                        Text(
                            text = when {
                                shizukuStatus.isReady -> "SHIZUKU AUTORIZADO (${shizukuStatus.uidLabel})"
                                shizukuStatus.isBinderAlive -> "SHIZUKU ATIVO • AGUARDANDO PERMISSÃO"
                                shizukuStatus.isShizukuInstalled -> "SHIZUKU PARADO • INICIE O SERVIÇO"
                                else -> "SHIZUKU NÃO INSTALADO"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (shizukuStatus.isReady) secondaryColor else tertiaryColor
                        )
                    }
                    Text(
                        text = "Modo Shizuku (Sensi 5x & Gráficos)",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Libera Sensi X/Y até 5.00x, ajuste de ponteiro/DPI e gráficos reduzidos reais via sistema.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (!shizukuStatus.isReady) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            if (shizukuStatus.isBinderAlive) {
                                ShizukuBridge.requestPermission()
                            } else if (shizukuStatus.isShizukuInstalled) {
                                ShizukuBridge.openShizukuApp(context)
                            } else {
                                runCatching {
                                    context.startActivity(
                                        Intent(
                                            Intent.ACTION_VIEW,
                                            Uri.parse("https://shizuku.rikka.app/")
                                        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tertiaryColor,
                            contentColor = MaterialTheme.colorScheme.onTertiary
                        ),
                        modifier = Modifier
                            .weight(1.3f)
                            .height(48.dp)
                            .testTag("shizuku_authorize_button")
                    ) {
                        Icon(Icons.Rounded.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            when {
                                shizukuStatus.isBinderAlive -> "Autorizar Shizuku"
                                shizukuStatus.isShizukuInstalled -> "Abrir Shizuku"
                                else -> "Baixar Shizuku"
                            }
                        )
                    }

                    if (shizukuStatus.isShizukuInstalled) {
                        OutlinedButton(
                            onClick = { ShizukuBridge.openShizukuApp(context) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(0.9f)
                                .height(48.dp)
                        ) {
                            Text("App")
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier
                                    .padding(start = 4.dp)
                                    .size(16.dp)
                            )
                        }
                    }
                }
            } else if (showAdvancedControls) {
                // High DPI Boost toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "DPI Elevado + Ponteiro Máximo",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Aumenta responsividade horizontal e vertical no Android",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = overlayState.highDpiBoost,
                        onCheckedChange = { enabled ->
                            FloatingOverlayBus.update { it.copy(highDpiBoost = enabled) }
                            scope.launch {
                                prefs.setShizukuGraphicsConfig(overlayState.reducedGraphicsScale, enabled)
                                ShizukuBridge.applyHighSensitivity(
                                    overlayState.sensiX,
                                    overlayState.sensiY,
                                    enabled
                                )
                            }
                        },
                        modifier = Modifier.testTag("shizuku_dpi_boost_switch")
                    )
                }

                // Reduced Graphics Scale Selector
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DisplaySettings,
                        contentDescription = null,
                        tint = primaryColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Gráficos Reduzidos (Escala de Renderização)",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                val currentPct = (overlayState.reducedGraphicsScale * 100f).roundToInt()
                val pkg = targetPackageName.ifBlank { overlayState.activeGamePackage }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(50 to "50% Ultra FPS", 65 to "65% Leve", 75 to "75%", 100 to "100% Nativo").forEach { (pct, label) ->
                        FilterChip(
                            selected = kotlin.math.abs(currentPct - pct) <= 3,
                            onClick = {
                                val factor = pct / 100f
                                FloatingOverlayBus.update { it.copy(reducedGraphicsScale = factor) }
                                scope.launch {
                                    prefs.setShizukuGraphicsConfig(factor, overlayState.highDpiBoost)
                                    ShizukuBridge.applyReducedGraphics(pkg, factor, true)
                                }
                            },
                            label = { Text(label) },
                            modifier = Modifier.testTag("shizuku_graphics_$pct")
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            scope.launch {
                                ShizukuBridge.applyHighSensitivity(
                                    overlayState.sensiX,
                                    overlayState.sensiY,
                                    overlayState.highDpiBoost
                                )
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1.2f)
                            .height(48.dp)
                            .testTag("apply_shizuku_sensi_button")
                    ) {
                        Text("Aplicar Sensi X/Y")
                    }
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                ShizukuBridge.resetSensitivity()
                                ShizukuBridge.resetReducedGraphics(pkg)
                                FloatingOverlayBus.update {
                                    it.copy(
                                        sensiX = 1.0f,
                                        sensiY = 1.0f,
                                        highDpiBoost = false,
                                        reducedGraphicsScale = 1.0f
                                    )
                                }
                                prefs.setSensiXY(1.0f, 1.0f)
                                prefs.setShizukuGraphicsConfig(1.0f, false)
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("reset_shizuku_button")
                    ) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Restaurar")
                    }
                }
            }

            shizukuStatus.lastCommandResult?.let { log ->
                Surface(
                    color = MaterialTheme.colorScheme.background,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = log,
                        style = ZayonMonoStyles.metricSmall,
                        color = if (shizukuStatus.isReady) secondaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}
