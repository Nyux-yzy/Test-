package com.example.ui.components

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.PreferencesRepository
import com.example.engine.UsageAccessHelper
import com.example.overlay.CrosshairColorOption
import com.example.overlay.CrosshairStyle
import com.example.overlay.FloatingOverlayBus
import com.example.overlay.NexoraFloatingService
import com.example.shizuku.ShizukuBridge
import com.example.ui.theme.NexoraMonoStyles
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FloatingModMenuControlCard(
    showCrosshairQuickSetup: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val overlayState by FloatingOverlayBus.state.collectAsStateWithLifecycle()
    val prefs = remember(context) { PreferencesRepository(context.applicationContext) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        val sx = prefs.sensiX.first()
        val sy = prefs.sensiY.first()
        val dragOn = prefs.dragBoostEnabled.first()
        val dragVal = prefs.dragBoostIntensity.first()
        val dragPct = prefs.dragPercent.first()
        val circleSize = prefs.dragCircleSizeDp.first()
        val circleOpacity = prefs.dragCircleOpacity.first()
        FloatingOverlayBus.update {
            it.copy(
                sensiX = sx,
                sensiY = sy,
                dragBoostEnabled = dragOn,
                dragBoostIntensity = dragVal,
                dragPercent = dragPct,
                dragCircleSizeDp = circleSize,
                dragCircleOpacity = circleOpacity
            )
        }
    }

    var canDrawOverlays by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var hasUsageAccess by remember { mutableStateOf(UsageAccessHelper.hasUsageStatsPermission(context)) }
    val shizukuStatus by ShizukuBridge.status.collectAsStateWithLifecycle()
    var pendingStartAfterNotif by remember { mutableStateOf(false) }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        if (pendingStartAfterNotif && Settings.canDrawOverlays(context)) {
            pendingStartAfterNotif = false
            NexoraFloatingService.start(context, startExpanded = true)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                canDrawOverlays = Settings.canDrawOverlays(context)
                hasUsageAccess = UsageAccessHelper.hasUsageStatsPermission(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun launchOverlayOrRequestPermission() {
        if (!Settings.canDrawOverlays(context)) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                pendingStartAfterNotif = true
                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }

        NexoraFloatingService.start(context, startExpanded = true)
    }

    val shape = RoundedCornerShape(22.dp)
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary

    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 3.dp,
        modifier = modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = if (overlayState.isServiceRunning) secondaryColor.copy(alpha = 0.6f)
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
                            if (overlayState.isServiceRunning) secondaryColor.copy(alpha = 0.16f)
                            else primaryColor.copy(alpha = 0.14f)
                        )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Layers,
                        contentDescription = null,
                        tint = if (overlayState.isServiceRunning) secondaryColor else primaryColor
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
                                        overlayState.isServiceRunning -> secondaryColor
                                        canDrawOverlays -> primaryColor
                                        else -> MaterialTheme.colorScheme.tertiary
                                    }
                                )
                        )
                        Text(
                            text = when {
                                overlayState.isServiceRunning -> "MOD MENU ATIVO SOBRE JOGOS"
                                canDrawOverlays -> "PERMISSÃO DE SOBREPOSIÇÃO OK"
                                else -> "REQUER SOBREPOSIÇÃO DE TELA"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (overlayState.isServiceRunning) secondaryColor else primaryColor
                        )
                    }
                    Text(
                        text = "Mod Menu Flutuante Nexora",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Bolha arrastável com FPS, Temp, Ping, Boost RAM, Equalizador e Mira Tática em cima de qualquer jogo.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            val isBubbleShowing = overlayState.isServiceRunning &&
                (overlayState.isBubbleVisible || overlayState.alwaysShowBubble)
            if (isBubbleShowing) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { NexoraFloatingService.start(context, startExpanded = true) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("expand_floating_menu_button")
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Abrir Painel")
                    }

                    OutlinedButton(
                        onClick = { NexoraFloatingService.stop(context) },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("stop_floating_menu_button")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Encerrar")
                    }
                }
            } else {
                Button(
                    onClick = { launchOverlayOrRequestPermission() },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (canDrawOverlays) secondaryColor else primaryColor,
                        contentColor = if (canDrawOverlays) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("activate_floating_menu_button")
                ) {
                    Icon(
                        imageVector = if (canDrawOverlays) Icons.Rounded.Layers else Icons.Rounded.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (canDrawOverlays) "Ativar Menu Flutuante" else "Permitir Sobrepor Outros Apps"
                    )
                }
            }

            // Launch-only behavior info + Auto-expand option
            val canDetectExternal = hasUsageAccess || shizukuStatus.isReady
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Ativar Flutuante ao Entrar pelo Game Space",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Abre apenas quando você inicia o jogo pelo Nexora e fecha ao sair",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = overlayState.autoGameSpaceMode,
                    onCheckedChange = { enabled ->
                        FloatingOverlayBus.update { it.copy(autoGameSpaceMode = enabled) }
                        scope.launch {
                            prefs.setAutoGameSpaceConfig(enabled, overlayState.autoExpandOnGameOpen)
                        }
                    },
                    modifier = Modifier.testTag("auto_game_space_switch")
                )
            }

            if (overlayState.autoGameSpaceMode) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Expandir Painel Completo ao Abrir",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Desativado: abre apenas a bolha discreta no canto",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = overlayState.autoExpandOnGameOpen,
                        onCheckedChange = { expand ->
                            FloatingOverlayBus.update { it.copy(autoExpandOnGameOpen = expand) }
                            scope.launch {
                                prefs.setAutoGameSpaceConfig(overlayState.autoGameSpaceMode, expand)
                            }
                        },
                        modifier = Modifier.testTag("auto_expand_game_switch")
                    )
                }

                if (!canDetectExternal) {
                    OutlinedButton(
                        onClick = { UsageAccessHelper.openUsageAccessSettings(context) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .testTag("grant_usage_access_button")
                    ) {
                        Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Permitir Detectar Jogos no Celular")
                    }
                }
            }

            if (showCrosshairQuickSetup) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Sensi X (Horizontal)",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = String.format("%.2fx", Math.max(0.5f, Math.min(20.0f, overlayState.sensiX))),
                        style = NexoraMonoStyles.metricSmall,
                        color = primaryColor
                    )
                }
                Slider(
                    value = Math.max(0.5f, Math.min(20.0f, overlayState.sensiX)),
                    onValueChange = { rawX ->
                        val newX = Math.max(0.5f, Math.min(20.0f, rawX))
                        FloatingOverlayBus.update { it.copy(sensiX = newX) }
                        scope.launch {
                            prefs.setSensiXY(newX, overlayState.sensiY)
                            if (shizukuStatus.isReady) {
                                ShizukuBridge.applyDragCurve(
                                    sensiX = newX,
                                    sensiY = overlayState.sensiY,
                                    dragEnabled = overlayState.dragBoostEnabled,
                                    dragIntensity = overlayState.dragBoostIntensity,
                                    touchBoost = true
                                )
                            }
                        }
                    },
                    valueRange = 0.5f..20.0f,
                    modifier = Modifier.testTag("card_sensi_x_slider")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Sensi Y (Vertical)",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = String.format("%.2fx", Math.max(0.5f, Math.min(20.0f, overlayState.sensiY))),
                        style = NexoraMonoStyles.metricSmall,
                        color = secondaryColor
                    )
                }
                Slider(
                    value = Math.max(0.5f, Math.min(20.0f, overlayState.sensiY)),
                    onValueChange = { rawY ->
                        val newY = Math.max(0.5f, Math.min(20.0f, rawY))
                        FloatingOverlayBus.update { it.copy(sensiY = newY) }
                        scope.launch {
                            prefs.setSensiXY(overlayState.sensiX, newY)
                            if (shizukuStatus.isReady) {
                                ShizukuBridge.applyDragCurve(
                                    sensiX = overlayState.sensiX,
                                    sensiY = newY,
                                    dragEnabled = overlayState.dragBoostEnabled,
                                    dragIntensity = overlayState.dragBoostIntensity,
                                    touchBoost = true
                                )
                            }
                        }
                    },
                    valueRange = 0.5f..20.0f,
                    modifier = Modifier.testTag("card_sensi_y_slider")
                )

                val safeDragPct = overlayState.dragPercent.coerceIn(0, 100)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Drag (Puxar Capa)",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "DRAG: $safeDragPct% • Círculo ${overlayState.dragCircleSizeDp}dp",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = overlayState.dragBoostEnabled,
                        onCheckedChange = { enabled ->
                            val pct = if (enabled && safeDragPct == 0) 50 else safeDragPct
                            val intensity = 1.0f + (pct / 100f) * 2.0f
                            val sizeDp = overlayState.dragCircleSizeDp.coerceIn(60, 220)
                            val opacityPct = overlayState.dragCircleOpacity.coerceIn(10, 100)
                            FloatingOverlayBus.update {
                                it.copy(
                                    dragBoostEnabled = enabled && pct > 0,
                                    dragPercent = pct,
                                    dragBoostIntensity = intensity
                                )
                            }
                            scope.launch {
                                prefs.setDragPanelConfig(enabled && pct > 0, pct, sizeDp, opacityPct)
                            }
                        },
                        modifier = Modifier.testTag("card_drag_boost_switch")
                    )
                }
                Slider(
                    value = safeDragPct.toFloat(),
                    onValueChange = { rawPct ->
                        val pct = rawPct.roundToInt().coerceIn(0, 100)
                        val intensity = 1.0f + (pct / 100f) * 2.0f
                        val sizeDp = overlayState.dragCircleSizeDp.coerceIn(60, 220)
                        val opacityPct = overlayState.dragCircleOpacity.coerceIn(10, 100)
                        FloatingOverlayBus.update {
                            it.copy(
                                dragBoostEnabled = pct > 0,
                                dragPercent = pct,
                                dragBoostIntensity = intensity
                            )
                        }
                        scope.launch { prefs.setDragPanelConfig(pct > 0, pct, sizeDp, opacityPct) }
                    },
                    valueRange = 0f..100f,
                    enabled = overlayState.dragBoostEnabled,
                    modifier = Modifier.testTag("card_drag_intensity_slider")
                )

                if (canDrawOverlays) {
                    OutlinedButton(
                        onClick = { NexoraFloatingService.openDragAdjustPanel(context) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .testTag("card_open_drag_panel_button")
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Abrir Ajustes de Drag")
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Mira Tática Centralizada",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Exibe retículo sem bloquear os toques no jogo",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = overlayState.crosshairEnabled,
                        onCheckedChange = { enabled ->
                            FloatingOverlayBus.update { it.copy(crosshairEnabled = enabled) }
                            if (enabled && !overlayState.isServiceRunning && Settings.canDrawOverlays(context)) {
                                NexoraFloatingService.start(context, startExpanded = false)
                            }
                        },
                        modifier = Modifier.testTag("crosshair_toggle_switch")
                    )
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CrosshairStyle.entries.forEach { style ->
                        FilterChip(
                            selected = overlayState.crosshairStyle == style,
                            onClick = { FloatingOverlayBus.update { it.copy(crosshairStyle = style) } },
                            label = { Text(style.label) }
                        )
                    }
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CrosshairColorOption.entries.forEach { opt ->
                        FilterChip(
                            selected = overlayState.crosshairColor == opt,
                            onClick = { FloatingOverlayBus.update { it.copy(crosshairColor = opt) } },
                            label = { Text(opt.label) }
                        )
                    }
                }
            }
        }
    }
}
