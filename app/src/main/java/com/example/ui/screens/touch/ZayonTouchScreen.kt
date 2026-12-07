package com.example.ui.screens.touch

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.PreferencesRepository
import com.example.engine.ZayonTouchEngineApi
import com.example.overlay.FloatingOverlayBus
import com.example.overlay.TouchAreaMode
import com.example.overlay.ZayonFloatingService
import com.example.shizuku.ShizukuBridge
import com.example.ui.components.FloatingModMenuControlCard
import com.example.ui.components.ShizukuControlCard
import com.example.ui.theme.ZayonEmerald
import com.example.ui.theme.ZayonMonoStyles
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class TouchOptimizeTab(val label: String) {
    MAPPING("MAPPING"),
    TESTE("TESTE DE TOQUE"),
    FIX("FIX TOUCH")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ZayonTouchScreen(
    activePackageName: String,
    onOpenGameLab: () -> Unit,
    onOpenTexturaLeve: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val prefs = remember(context) { PreferencesRepository(context.applicationContext) }
    val overlayState by FloatingOverlayBus.state.collectAsStateWithLifecycle()
    val shizukuStatus by ShizukuBridge.status.collectAsStateWithLifecycle()
    val touchApiInfo = remember(shizukuStatus.isReady, shizukuStatus.uidLabel) {
        ZayonTouchEngineApi.inspectTouchscreenApi(context)
    }
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var activeTab by remember { mutableStateOf(TouchOptimizeTab.MAPPING) }

    val clampedX = Math.max(0.5f, Math.min(20.0f, overlayState.sensiX))
    val clampedY = Math.max(0.5f, Math.min(20.0f, overlayState.sensiY))
    val dragPercent = overlayState.dragPercent.coerceIn(0, 100)
    val clampedDrag = Math.max(1.0f, Math.min(3.0f, 1.0f + (dragPercent / 100f) * 2.0f))

    fun updateSensi(newX: Float, newY: Float) {
        val sx = Math.max(0.5f, Math.min(20.0f, newX))
        val sy = Math.max(0.5f, Math.min(20.0f, newY))
        FloatingOverlayBus.update { it.copy(sensiX = sx, sensiY = sy) }
        scope.launch {
            prefs.setSensiXY(sx, sy)
            if (shizukuStatus.isReady) {
                ShizukuBridge.applyTouchProfile(
                    sensiX = sx,
                    sensiY = sy,
                    sensiEnabled = overlayState.sensiEnabled,
                    acceleration = overlayState.sensiAcceleration,
                    dragEnabled = overlayState.dragBoostEnabled,
                    dragIntensity = clampedDrag,
                    touchBoost = overlayState.touchBoostEnabled
                )
            }
        }
    }

    fun updateSensiFlags(enabled: Boolean, acceleration: Boolean) {
        FloatingOverlayBus.update { it.copy(sensiEnabled = enabled, sensiAcceleration = acceleration) }
        scope.launch {
            prefs.setSensiFlags(enabled, acceleration)
            if (shizukuStatus.isReady) {
                ShizukuBridge.applyTouchProfile(
                    sensiX = clampedX,
                    sensiY = clampedY,
                    sensiEnabled = enabled,
                    acceleration = acceleration,
                    dragEnabled = overlayState.dragBoostEnabled,
                    dragIntensity = clampedDrag,
                    touchBoost = overlayState.touchBoostEnabled
                )
            }
        }
    }

    fun updateDragPercent(enabled: Boolean, pct: Int) {
        val safePct = pct.coerceIn(0, 100)
        val safeIntensity = 1.0f + (safePct / 100f) * 2.0f
        val curSize = overlayState.dragCircleSizeDp.coerceIn(60, 220)
        val curOpacity = overlayState.dragCircleOpacity.coerceIn(10, 100)
        FloatingOverlayBus.update {
            it.copy(
                dragBoostEnabled = enabled && safePct > 0,
                dragPercent = safePct,
                dragBoostIntensity = safeIntensity
            )
        }
        scope.launch { prefs.setDragPanelConfig(enabled && safePct > 0, safePct, curSize, curOpacity) }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            item(key = "touch_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "GAME OPTIMIZE DO ZAYON",
                            style = ZayonMonoStyles.metricSmall,
                            color = MaterialTheme.colorScheme.primary,
                            letterSpacing = 1.6.sp
                        )
                        Text(
                            text = "Toque & Mapeamento",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (shizukuStatus.isReady) ZayonEmerald.copy(alpha = 0.14f) else Color(0xFF0E141C),
                        modifier = Modifier.border(
                            1.dp,
                            if (shizukuStatus.isReady) ZayonEmerald.copy(alpha = 0.5f) else Color(0xFF223042),
                            RoundedCornerShape(14.dp)
                        )
                    ) {
                        Text(
                            text = if (shizukuStatus.isReady) "SHIZUKU 20.0x" else "0.50x–20.00x",
                            style = ZayonMonoStyles.metricSmall,
                            color = if (shizukuStatus.isReady) ZayonEmerald else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            // 3-tab Switcher: MAPPING | TESTE DE TOQUE | FIX TOUCH
            item(key = "touch_tabs_bar") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF0A1018),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, Color(0xFF1E2D3D), RoundedCornerShape(16.dp))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(5.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TouchOptimizeTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            Surface(
                                onClick = { activeTab = tab },
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                                    .testTag("touch_tab_${tab.name.lowercase()}")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = tab.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimary else Color(0xFF8CA0B5),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }

            when (activeTab) {
                TouchOptimizeTab.MAPPING -> {
                    item(key = "touch_mapping_tab") {
                        TouchMappingTab(
                            preferencesRepository = prefs,
                            onShowMessage = { msg ->
                                scope.launch { snackbarHostState.showSnackbar(msg) }
                            }
                        )
                    }
                }

                TouchOptimizeTab.TESTE -> {
                    item(key = "touch_test_tab") {
                        TouchTestTab(
                            extraSensiPad = {
                                SensiLiveTestPad(
                                    sensiX = clampedX,
                                    sensiY = clampedY,
                                    sensiEnabled = overlayState.sensiEnabled,
                                    sensiAcceleration = overlayState.sensiAcceleration,
                                    dragBoostEnabled = overlayState.dragBoostEnabled,
                                    dragPercent = dragPercent,
                                    dragBoostIntensity = clampedDrag,
                                    touchAreaMode = overlayState.touchAreaMode,
                                    focusCircleXPercent = overlayState.focusCircleXPercent,
                                    focusCircleYPercent = overlayState.focusCircleYPercent
                                )
                            }
                        )
                    }
                }

                TouchOptimizeTab.FIX -> {
                    item(key = "fix_touch_diagnostics") {
                        TouchFixDiagnosticsCard(
                            touchApiInfo = touchApiInfo,
                            shizukuReady = shizukuStatus.isReady
                        )
                    }

                    // Sensi X / Y Calibrator + Live Test Pad
                    item(key = "sensi_calibrator_card") {
                        val shape = RoundedCornerShape(22.dp)
                        Surface(
                            shape = shape,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, Color(0xFF203042), shape)
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.TouchApp,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Calibrador Sensi X e Y",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                        Text(
                                            text = "Curva completa de 0.50x (baixa) até 20.00x (extrema) sem alterar DPI.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color(0xFF0A121C),
                                        modifier = Modifier
                                            .weight(1f)
                                            .border(1.dp, Color(0xFF1E2D3D), RoundedCornerShape(12.dp))
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text("Ativar Sensi", style = MaterialTheme.typography.labelLarge, color = Color.White)
                                            Switch(
                                                checked = overlayState.sensiEnabled,
                                                onCheckedChange = { updateSensiFlags(it, overlayState.sensiAcceleration) },
                                                modifier = Modifier.testTag("touch_sensi_enabled_switch")
                                            )
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color(0xFF0A121C),
                                        modifier = Modifier
                                            .weight(1f)
                                            .border(1.dp, Color(0xFF1E2D3D), RoundedCornerShape(12.dp))
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text("Aceleração", style = MaterialTheme.typography.labelLarge, color = Color.White)
                                            Switch(
                                                checked = overlayState.sensiAcceleration,
                                                onCheckedChange = { updateSensiFlags(overlayState.sensiEnabled, it) },
                                                modifier = Modifier.testTag("touch_sensi_accel_switch")
                                            )
                                        }
                                    }
                                }

                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(
                                        Triple("0.60x Precisão", 0.60f, 0.60f),
                                        Triple("0.85x Baixa", 0.85f, 0.85f),
                                        Triple("1.00x Padrão", 1.0f, 1.0f),
                                        Triple("2.60x Média", 2.61f, 2.30f),
                                        Triple("6.00x Alta", 6.0f, 6.0f),
                                        Triple("12.0x Extrema", 12.0f, 12.0f),
                                        Triple("20.0x Máx", 20.0f, 20.0f)
                                    ).forEach { (label, px, py) ->
                                        val selected = abs(clampedX - px) < 0.15f && abs(clampedY - py) < 0.15f
                                        FilterChip(
                                            selected = selected,
                                            onClick = { updateSensi(px, py) },
                                            label = { Text(label) }
                                        )
                                    }
                                }

                                // Sensi X Slider
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Sensi X (Horizontal)", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                                    Text(
                                        text = String.format("%.2fx", clampedX),
                                        style = ZayonMonoStyles.metricSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Slider(
                                    value = clampedX,
                                    onValueChange = { updateSensi(it, clampedY) },
                                    valueRange = 0.5f..20.0f,
                                    modifier = Modifier.testTag("touch_sensi_x_slider")
                                )

                                // Sensi Y Slider
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Sensi Y (Vertical)", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                                    Text(
                                        text = String.format("%.2fx", clampedY),
                                        style = ZayonMonoStyles.metricSmall,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                                Slider(
                                    value = clampedY,
                                    onValueChange = { updateSensi(clampedX, it) },
                                    valueRange = 0.5f..20.0f,
                                    modifier = Modifier.testTag("touch_sensi_y_slider")
                                )

                                // Área selecionada (Módulo Zayon Touch Engine)
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Área selecionada",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = Color.White
                                        )
                                        Text(
                                            text = overlayState.touchAreaMode.label,
                                            style = ZayonMonoStyles.metricSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TouchAreaMode.entries.forEach { mode ->
                                            FilterChip(
                                                selected = overlayState.touchAreaMode == mode,
                                                onClick = {
                                                    FloatingOverlayBus.update { it.copy(touchAreaMode = mode) }
                                                    scope.launch { prefs.setTouchAreaMode(mode) }
                                                },
                                                label = { Text(mode.label) },
                                                modifier = Modifier.testTag("touch_area_${mode.name.lowercase()}")
                                            )
                                        }
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color(0xFF09131F),
                                        modifier = Modifier.fillMaxWidth().border(1.dp, Color(0xFF1D2D3F), RoundedCornerShape(12.dp))
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text("Borda da área", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)
                                                Text("Mostrar ou ocultar o contorno azul", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            Switch(
                                                checked = overlayState.showTouchZoneBorder,
                                                onCheckedChange = { enabled ->
                                                    FloatingOverlayBus.update { it.copy(showTouchZoneBorder = enabled) }
                                                    scope.launch { prefs.setShowTouchZoneBorder(enabled) }
                                                },
                                                modifier = Modifier.testTag("touch_zone_border_switch")
                                            )
                                        }
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = Color(0xFF09131F),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .border(
                                                1.dp,
                                                if (overlayState.touchZoneApiEnabled && shizukuStatus.isReady) {
                                                    ZayonEmerald.copy(alpha = 0.5f)
                                                } else {
                                                    Color(0xFF1D2D3F)
                                                },
                                                RoundedCornerShape(14.dp)
                                            )
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "Zona Sensi X/Y na Tela (API)",
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color.White
                                                    )
                                                    Text(
                                                        text = "${touchApiInfo.deviceName} • Toque livre (${touchApiInfo.maxXRange}x${touchApiInfo.maxYRange})",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    Text(
                                                        text = touchApiInfo.activeBackendLabel,
                                                        style = ZayonMonoStyles.metricSmall,
                                                        color = if (shizukuStatus.isReady) {
                                                            ZayonEmerald
                                                        } else {
                                                            MaterialTheme.colorScheme.primary
                                                        }
                                                    )
                                                }
                                                Switch(
                                                    checked = overlayState.touchZoneApiEnabled,
                                                    onCheckedChange = { enabled ->
                                                        FloatingOverlayBus.update { it.copy(touchZoneApiEnabled = enabled) }
                                                        scope.launch {
                                                            prefs.setTouchZoneApiEnabled(enabled)
                                                            if (enabled && shizukuStatus.isReady) {
                                                                val msg = ShizukuBridge.applyDragCurve(
                                                                    sensiX = clampedX,
                                                                    sensiY = clampedY,
                                                                    dragEnabled = overlayState.dragBoostEnabled,
                                                                    dragIntensity = clampedDrag,
                                                                    touchBoost = overlayState.touchBoostEnabled
                                                                )
                                                                snackbarHostState.showSnackbar(msg)
                                                            } else if (enabled) {
                                                                snackbarHostState.showSnackbar("Conecte o Shizuku-Next para aplicar a calibração de toque.")
                                                            }
                                                        }
                                                        if (enabled && !Settings.canDrawOverlays(context)) {
                                                            val intent = Intent(
                                                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                                                Uri.parse("package:${context.packageName}")
                                                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                            runCatching { context.startActivity(intent) }
                                                        }
                                                    },
                                                    modifier = Modifier.testTag("touch_zone_api_switch")
                                                )
                                            }
                                            if (overlayState.touchZoneApiEnabled && !shizukuStatus.isReady) {
                                                OutlinedButton(
                                                    onClick = {
                                                        when {
                                                            shizukuStatus.isBinderAlive -> ShizukuBridge.requestPermission()
                                                            shizukuStatus.isShizukuInstalled -> ShizukuBridge.openShizukuApp(context)
                                                            else -> ShizukuBridge.openShizukuNextDownload(context)
                                                        }
                                                    },
                                                    shape = RoundedCornerShape(10.dp),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(42.dp)
                                                        .testTag("touch_zone_enable_api_btn")
                                                ) {
                                                    Text("Conectar Shizuku-Next (API de Toque)")
                                                }
                                            }
                                        }
                                    }
                                }

                                // Modo Drag (Puxar Capa) & Ajustes de Drag
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = Color(0xFF0A121C),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(
                                            1.dp,
                                            if (overlayState.dragBoostEnabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                            else Color(0xFF1E2D3D),
                                            RoundedCornerShape(16.dp)
                                        )
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "Modo Drag (Puxada de Capa)",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White
                                                )
                                                Text(
                                                    text = "Círculo ${overlayState.dragCircleSizeDp}dp • Opacidade ${overlayState.dragCircleOpacity}%",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Switch(
                                                checked = overlayState.dragBoostEnabled,
                                                onCheckedChange = { enabled ->
                                                    val targetPct = if (enabled && dragPercent == 0) 50 else dragPercent
                                                    updateDragPercent(enabled, targetPct)
                                                },
                                                modifier = Modifier.testTag("touch_drag_boost_switch")
                                            )
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text("DRAG (Curva Y)", style = MaterialTheme.typography.bodySmall, color = Color.White)
                                            Text(
                                                text = if (overlayState.dragBoostEnabled) "$dragPercent%" else "OFF",
                                                style = ZayonMonoStyles.metricSmall,
                                                color = if (overlayState.dragBoostEnabled) ZayonEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Slider(
                                            value = dragPercent.toFloat(),
                                            onValueChange = { rawPct -> updateDragPercent(true, rawPct.roundToInt()) },
                                            valueRange = 0f..100f,
                                            enabled = overlayState.dragBoostEnabled,
                                            modifier = Modifier.testTag("touch_drag_intensity_slider")
                                        )

                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            listOf(
                                                "Suave 25%" to 25,
                                                "Padrão 50%" to 50,
                                                "Capa 75%" to 75,
                                                "Máx 100%" to 100
                                            ).forEach { (label, presetPct) ->
                                                FilterChip(
                                                    selected = overlayState.dragBoostEnabled && abs(dragPercent - presetPct) <= 3,
                                                    onClick = { updateDragPercent(true, presetPct) },
                                                    label = { Text(label) }
                                                )
                                            }
                                        }

                                        OutlinedButton(
                                            onClick = {
                                                if (Settings.canDrawOverlays(context)) {
                                                    ZayonFloatingService.openDragAdjustPanel(context)
                                                } else {
                                                    val intent = Intent(
                                                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                                        Uri.parse("package:${context.packageName}")
                                                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                    runCatching { context.startActivity(intent) }
                                                }
                                            },
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(46.dp)
                                                .testTag("touch_open_drag_adjust_btn")
                                        ) {
                                            Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Text("Abrir Ajustes de Drag na Tela")
                                        }

                                        if (shizukuStatus.isReady) {
                                            Text(
                                                text = "✓ Drag ativo via Shizuku-Next (resposta de arrasto sem bloquear o botão)",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = ZayonEmerald
                                            )
                                        } else {
                                            OutlinedButton(
                                                onClick = {
                                                    when {
                                                        shizukuStatus.isBinderAlive -> ShizukuBridge.requestPermission()
                                                        shizukuStatus.isShizukuInstalled -> ShizukuBridge.openShizukuApp(context)
                                                        else -> ShizukuBridge.openShizukuNextDownload(context)
                                                    }
                                                },
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(44.dp)
                                                    .testTag("touch_enable_drag_shizuku_btn")
                                            ) {
                                                Text("Conectar Shizuku-Next para Drag")
                                            }
                                        }
                                    }
                                }

                                // Interactive Sensi X / Y + Drag Test Pad
                                SensiLiveTestPad(
                                    sensiX = clampedX,
                                    sensiY = clampedY,
                                    sensiEnabled = overlayState.sensiEnabled,
                                    sensiAcceleration = overlayState.sensiAcceleration,
                                    dragBoostEnabled = overlayState.dragBoostEnabled,
                                    dragPercent = dragPercent,
                                    dragBoostIntensity = clampedDrag,
                                    touchAreaMode = overlayState.touchAreaMode,
                                    focusCircleXPercent = overlayState.focusCircleXPercent,
                                    focusCircleYPercent = overlayState.focusCircleYPercent
                                )

                                // Apply / Reset buttons
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            scope.launch {
                                                val msg = ShizukuBridge.applyTouchProfile(
                                                    sensiX = clampedX,
                                                    sensiY = clampedY,
                                                    sensiEnabled = overlayState.sensiEnabled,
                                                    acceleration = overlayState.sensiAcceleration,
                                                    dragEnabled = overlayState.dragBoostEnabled,
                                                    dragIntensity = clampedDrag,
                                                    touchBoost = overlayState.touchBoostEnabled
                                                )
                                                snackbarHostState.showSnackbar(msg)
                                            }
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .weight(1.3f)
                                            .height(48.dp)
                                            .testTag("touch_apply_sensi_btn")
                                    ) {
                                        Icon(Icons.Rounded.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Aplicar Drag & Sensi", fontWeight = FontWeight.Bold)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            updateSensi(1.0f, 1.0f)
                                            updateDragPercent(false, 0)
                                            scope.launch {
                                                val msg = ShizukuBridge.resetSensitivity()
                                                snackbarHostState.showSnackbar(msg)
                                            }
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .weight(0.9f)
                                            .height(48.dp)
                                            .testTag("touch_reset_sensi_btn")
                                    ) {
                                        Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("1.00x")
                                    }
                                }
                            }
                        }
                    }

                    // Quick Links to Textura Leve & Game Lab Diagnostics
                    item(key = "touch_quick_tools") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                onClick = { onOpenTexturaLeve(activePackageName) },
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier
                                    .weight(1f)
                                    .border(1.dp, Color(0xFF223446), RoundedCornerShape(18.dp))
                                    .testTag("touch_open_textura_btn")
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(Icons.Rounded.GridView, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Column {
                                        Text("Textura Leve", style = MaterialTheme.typography.titleSmall, color = Color.White)
                                        Text("GPU & Blocos", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }

                            Surface(
                                onClick = onOpenGameLab,
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier
                                    .weight(1f)
                                    .border(1.dp, Color(0xFF223446), RoundedCornerShape(18.dp))
                                    .testTag("touch_open_lab_btn")
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(Icons.Rounded.Speed, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                                    Column {
                                        Text("Game Lab", style = MaterialTheme.typography.titleSmall, color = Color.White)
                                        Text("Hz, FPS & Ping", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }

                    item(key = "touch_floating_menu") {
                        FloatingModMenuControlCard(showCrosshairQuickSetup = true)
                    }

                    item(key = "touch_shizuku_card") {
                        ShizukuControlCard(
                            targetPackageName = activePackageName,
                            showAdvancedControls = true
                        )
                    }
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
}

@Composable
private fun SensiLiveTestPad(
    sensiX: Float,
    sensiY: Float,
    sensiEnabled: Boolean,
    sensiAcceleration: Boolean,
    dragBoostEnabled: Boolean,
    dragPercent: Int,
    dragBoostIntensity: Float,
    touchAreaMode: TouchAreaMode,
    focusCircleXPercent: Float,
    focusCircleYPercent: Float
) {
    var cursorOffsetX by remember { mutableFloatStateOf(0f) }
    var cursorOffsetY by remember { mutableFloatStateOf(0f) }
    var lastScaledDx by remember { mutableFloatStateOf(0f) }
    var lastScaledDy by remember { mutableFloatStateOf(0f) }
    var lastRawDy by remember { mutableFloatStateOf(0f) }
    var insideSelectedArea by remember { mutableStateOf(true) }

    val primary = MaterialTheme.colorScheme.primary
    val focusPink = Color(0xFFFF5FA2)
    val isUpwardDrag = sensiEnabled && insideSelectedArea && dragBoostEnabled && lastRawDy < 0f

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (!sensiEnabled) {
                    "Teste ao Vivo (Sensi OFF)"
                } else if (dragBoostEnabled) {
                    "Teste ao Vivo (${touchAreaMode.label})"
                } else {
                    "Área de Teste (${touchAreaMode.label})"
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = if (!sensiEnabled) {
                    "SENSI DESATIVADA 1.0x"
                } else if (!insideSelectedArea) {
                    "FORA DA ÁREA 1.0x"
                } else if (isUpwardDrag) {
                    String.format("DRAG %.1fx • ΔY %.0f", dragBoostIntensity, lastScaledDy)
                } else {
                    String.format("ΔX %.0f • ΔY %.0f", lastScaledDx, lastScaledDy)
                },
                style = ZayonMonoStyles.metricSmall,
                color = if (isUpwardDrag) ZayonEmerald else if (touchAreaMode == TouchAreaMode.FOCUS_CIRCLE) focusPink else primary
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(118.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF06090D))
                .border(
                    1.dp,
                    when {
                        isUpwardDrag -> ZayonEmerald.copy(alpha = 0.65f)
                        touchAreaMode == TouchAreaMode.FOCUS_CIRCLE -> focusPink.copy(alpha = 0.6f)
                        else -> Color(0xFF223346)
                    },
                    RoundedCornerShape(16.dp)
                )
                .pointerInput(
                    sensiX,
                    sensiY,
                    sensiEnabled,
                    sensiAcceleration,
                    dragBoostEnabled,
                    dragPercent,
                    touchAreaMode,
                    focusCircleXPercent,
                    focusCircleYPercent
                ) {
                    var lastMoveNs = System.nanoTime()
                    detectDragGestures(
                        onDragStart = { startOffset ->
                            lastMoveNs = System.nanoTime()
                            insideSelectedArea = when (touchAreaMode) {
                                TouchAreaMode.FULL_SCREEN -> true
                                TouchAreaMode.LEFT_SIDE -> startOffset.x <= size.width / 2f
                                TouchAreaMode.RIGHT_SIDE -> startOffset.x >= size.width / 2f
                                TouchAreaMode.FOCUS_CIRCLE -> {
                                    val fcX = size.width * focusCircleXPercent.coerceIn(0.15f, 0.85f)
                                    val fcY = size.height * focusCircleYPercent.coerceIn(0.20f, 0.80f)
                                    val radius = (size.height * 0.34f).coerceAtLeast(24f)
                                    val dist = kotlin.math.hypot(startOffset.x - fcX, startOffset.y - fcY)
                                    dist <= radius
                                }
                            }
                        },
                        onDragEnd = {
                            cursorOffsetX = 0f
                            cursorOffsetY = 0f
                            insideSelectedArea = true
                        },
                        onDragCancel = {
                            cursorOffsetX = 0f
                            cursorOffsetY = 0f
                            insideSelectedArea = true
                        }
                    ) { change, dragAmount ->
                        change.consume()
                        val nowNs = System.nanoTime()
                        val dtSec = ((nowNs - lastMoveNs) / 1_000_000_000f).coerceIn(0.004f, 0.25f)
                        lastMoveNs = nowNs
                        val velocityPx = kotlin.math.hypot(dragAmount.x, dragAmount.y) / dtSec
                        lastRawDy = dragAmount.y

                        val scaled = ZayonTouchEngineApi.computeScaledSwipe(
                            startX = size.width / 2f,
                            startY = size.height / 2f,
                            rawDx = dragAmount.x,
                            rawDy = dragAmount.y,
                            sensiX = if (insideSelectedArea) sensiX else 1.0f,
                            sensiY = if (insideSelectedArea) sensiY else 1.0f,
                            dragBoostEnabled = insideSelectedArea && dragBoostEnabled,
                            dragPercent = dragPercent,
                            screenWidthPx = size.width.coerceAtLeast(100),
                            screenHeightPx = size.height.coerceAtLeast(100),
                            density = density,
                            sensiEnabled = sensiEnabled && insideSelectedArea,
                            sensiAcceleration = sensiAcceleration,
                            velocityPxPerSec = velocityPx
                        )
                        val stepDx = scaled.endX - scaled.startX
                        val stepDy = scaled.endY - scaled.startY
                        lastScaledDx = stepDx
                        lastScaledDy = stepDy

                        val halfW = (size.width / 2f) - 18f
                        val halfH = (size.height / 2f) - 18f
                        cursorOffsetX = (cursorOffsetX + stepDx).coerceIn(-halfW, halfW)
                        cursorOffsetY = (cursorOffsetY + stepDy).coerceIn(-halfH, halfH)
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f

                when (touchAreaMode) {
                    TouchAreaMode.LEFT_SIDE -> {
                        drawRect(
                            color = primary.copy(alpha = 0.09f),
                            topLeft = Offset.Zero,
                            size = androidx.compose.ui.geometry.Size(cx, size.height)
                        )
                    }
                    TouchAreaMode.RIGHT_SIDE -> {
                        drawRect(
                            color = primary.copy(alpha = 0.09f),
                            topLeft = Offset(cx, 0f),
                            size = androidx.compose.ui.geometry.Size(cx, size.height)
                        )
                    }
                    TouchAreaMode.FOCUS_CIRCLE -> {
                        val fcCenter = Offset(
                            size.width * focusCircleXPercent.coerceIn(0.15f, 0.85f),
                            size.height * focusCircleYPercent.coerceIn(0.20f, 0.80f)
                        )
                        val radius = (size.height * 0.34f).coerceAtLeast(24f)
                        drawCircle(color = focusPink.copy(alpha = 0.14f), radius = radius, center = fcCenter)
                        drawCircle(
                            color = focusPink.copy(alpha = 0.75f),
                            radius = radius,
                            center = fcCenter,
                            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.6.dp.toPx())
                        )
                    }
                    TouchAreaMode.FULL_SCREEN -> Unit
                }

                drawLine(Color(0xFF172330), Offset(cx, 0f), Offset(cx, size.height), strokeWidth = 1.dp.toPx())
                drawLine(Color(0xFF172330), Offset(0f, cy), Offset(size.width, cy), strokeWidth = 1.dp.toPx())

                val pos = Offset(cx + cursorOffsetX, cy + cursorOffsetY)
                val dotColor = when {
                    isUpwardDrag -> ZayonEmerald
                    touchAreaMode == TouchAreaMode.FOCUS_CIRCLE -> focusPink
                    else -> primary
                }
                drawLine(dotColor.copy(alpha = 0.55f), Offset(cx, cy), pos, strokeWidth = 2.2.dp.toPx())
                drawCircle(dotColor.copy(alpha = 0.25f), radius = 16.dp.toPx(), center = pos)
                drawCircle(dotColor, radius = 6.dp.toPx(), center = pos)
            }
        }
    }
}
