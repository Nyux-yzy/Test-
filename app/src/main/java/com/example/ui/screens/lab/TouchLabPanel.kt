package com.example.ui.screens.lab

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.engine.NexoraTouchEngineApi
import com.example.overlay.FloatingOverlayBus
import com.example.overlay.SensiCurveMode
import com.example.overlay.TouchAreaMode
import com.example.shizuku.ShizukuBridge
import com.example.ui.theme.NexoraMonoStyles
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.hypot
import kotlin.math.roundToInt

private data class ActivePointerSample(
    val id: Long,
    val position: Offset
)

@Composable
fun TouchLabPanel(
    viewModel: GameLabViewModel,
    modifier: Modifier = Modifier
) {
    val labState by viewModel.uiState.collectAsStateWithLifecycle()
    val mode = labState.selectedTouchMode

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TouchMode.entries.forEach { m ->
                FilterChip(
                    selected = mode == m,
                    onClick = { viewModel.selectTouchMode(m) },
                    label = { Text(m.label) },
                    modifier = Modifier.testTag("touch_mode_${m.name.lowercase()}")
                )
            }
        }

        when (mode) {
            TouchMode.MULTITOUCH -> MultiTouchHzCard()
            TouchMode.DEAD_ZONES -> DeadZoneGridCard()
            TouchMode.GHOST_TOUCH -> GhostTouchCard()
            TouchMode.DRAG_STABLE -> DragStableAimCard()
            TouchMode.SENSITIVITY_CURVE -> SensitivityGraphicsEnginePanel(viewModel = viewModel)
        }
    }
}

@Composable
private fun DragStableAimCard() {
    var drag by remember { mutableStateOf(true) }
    var dragPower by remember { mutableFloatStateOf(50f) }
    var stablePower by remember { mutableFloatStateOf(50f) }
    var pitch by remember { mutableFloatStateOf(0f) }
    val power = if (drag) dragPower else stablePower
    val ink = MaterialTheme.colorScheme.primary
    val horizon = MaterialTheme.colorScheme.secondary

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = drag, onClick = { drag = true; pitch = 0f }, label = { Text("Drag Aim ↑") })
            FilterChip(selected = !drag, onClick = { drag = false; pitch = 0f }, label = { Text("Stable Aim ↓") })
        }
        Text("Intensidade ${power.roundToInt()}%")
        Slider(value = power, onValueChange = { if (drag) dragPower = it else stablePower = it }, valueRange = 0f..100f)
        Canvas(
            Modifier.fillMaxWidth().height(160.dp)
                .clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainer)
        ) {
            val y = center.y + pitch * size.height * 0.42f
            drawLine(horizon, Offset(0f, y), Offset(size.width, y), 2.dp.toPx())
            drawCircle(horizon, 8.dp.toPx(), Offset(center.x, y), style = Stroke(2.dp.toPx()))
            drawLine(ink, center - Offset(14.dp.toPx(), 0f), center + Offset(14.dp.toPx(), 0f), 2.dp.toPx())
            drawLine(ink, center - Offset(0f, 14.dp.toPx()), center + Offset(0f, 14.dp.toPx()), 2.dp.toPx())
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                val step = power / 300f
                pitch = (pitch + if (drag) step else -step).coerceIn(-1f, 1f)
            }) { Text("Atirar") }
            OutlinedButton(onClick = { pitch = 0f }) { Text("Centralizar") }
        }
    }
}

@Composable
private fun MultiTouchHzCard() {
    val activePointers = remember { mutableStateListOf<ActivePointerSample>() }
    var currentHz by remember { mutableIntStateOf(0) }
    var peakHz by remember { mutableIntStateOf(0) }
    var lastEventNanos by remember { mutableLongStateOf(0L) }
    var maxSimultaneous by remember { mutableIntStateOf(0) }

    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary
    val outlineColor = MaterialTheme.colorScheme.outlineVariant

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MetricCol(label = "DEDOS ATIVOS", value = "${activePointers.size} (Máx $maxSimultaneous)", color = primaryColor)
                MetricCol(label = "TAXA DE TOQUE", value = "$currentHz Hz", color = secondaryColor)
                MetricCol(label = "PICO MÁXIMO", value = "$peakHz Hz", color = tertiaryColor)
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(290.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.background)
                    .border(1.dp, primaryColor.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                val nowNs = System.nanoTime()
                                if (event.type == PointerEventType.Move && lastEventNanos != 0L) {
                                    val dt = nowNs - lastEventNanos
                                    if (dt in 1_000_000L..250_000_000L) {
                                        val hz = (1_000_000_000.0 / dt.toDouble()).roundToInt()
                                            .coerceIn(10, 1000)
                                        currentHz = hz
                                        if (hz > peakHz) peakHz = hz
                                    }
                                }
                                if (event.type == PointerEventType.Move || event.type == PointerEventType.Press) {
                                    lastEventNanos = nowNs
                                }

                                activePointers.clear()
                                event.changes.forEach { change ->
                                    if (change.pressed) {
                                        activePointers.add(
                                            ActivePointerSample(
                                                id = change.id.value,
                                                position = change.position
                                            )
                                        )
                                    }
                                    change.consume()
                                }
                                if (activePointers.size > maxSimultaneous) {
                                    maxSimultaneous = activePointers.size
                                }
                            }
                        }
                    }
                    .testTag("multitouch_canvas")
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cols = 6
                    val rows = 6
                    for (c in 1 until cols) {
                        val x = size.width * (c / cols.toFloat())
                        drawLine(outlineColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                    }
                    for (r in 1 until rows) {
                        val y = size.height * (r / rows.toFloat())
                        drawLine(outlineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                    }

                    val ringColors = listOf(primaryColor, secondaryColor, tertiaryColor)
                    activePointers.forEachIndexed { idx, p ->
                        val color = ringColors[idx % ringColors.size]
                        drawLine(color.copy(alpha = 0.45f), Offset(p.position.x, 0f), Offset(p.position.x, size.height), strokeWidth = 1.5f)
                        drawLine(color.copy(alpha = 0.45f), Offset(0f, p.position.y), Offset(size.width, p.position.y), strokeWidth = 1.5f)
                        drawCircle(color = color.copy(alpha = 0.25f), radius = 48.dp.toPx(), center = p.position)
                        drawCircle(color = color, radius = 26.dp.toPx(), center = p.position, style = Stroke(width = 3.dp.toPx()))
                        drawCircle(color = color, radius = 6.dp.toPx(), center = p.position)
                    }
                }

                if (activePointers.isEmpty()) {
                    Text(
                        text = "Deslize 1 ou mais dedos aqui para medir Hz e multitoque",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun DeadZoneGridCard() {
    val cols = 6
    val rows = 8
    val touchedCells = remember { mutableStateListOf<Boolean>().apply { repeat(cols * rows) { add(false) } } }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    val touchedCount = touchedCells.count { it }
    val percent = ((touchedCount.toFloat() / (cols * rows).toFloat()) * 100f).roundToInt()

    val secondaryColor = MaterialTheme.colorScheme.secondary
    val surfaceColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val outlineColor = MaterialTheme.colorScheme.outlineVariant

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Cobertura do Painel: $percent%",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "$touchedCount de ${cols * rows} células respondendo",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(
                    onClick = {
                        for (i in touchedCells.indices) touchedCells[i] = false
                    },
                    modifier = Modifier.testTag("reset_deadzone_button")
                ) {
                    Text("Reiniciar")
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(290.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .onSizeChanged { canvasSize = it }
                    .pointerInput(canvasSize) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                if (canvasSize.width > 0 && canvasSize.height > 0) {
                                    event.changes.forEach { change ->
                                        if (change.pressed) {
                                            val c = ((change.position.x / canvasSize.width) * cols).toInt().coerceIn(0, cols - 1)
                                            val r = ((change.position.y / canvasSize.height) * rows).toInt().coerceIn(0, rows - 1)
                                            touchedCells[r * cols + c] = true
                                        }
                                        change.consume()
                                    }
                                }
                            }
                        }
                    }
                    .testTag("deadzone_grid_canvas")
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cellW = size.width / cols
                    val cellH = size.height / rows
                    for (r in 0 until rows) {
                        for (c in 0 until cols) {
                            val active = touchedCells[r * cols + c]
                            drawRect(
                                color = if (active) secondaryColor.copy(alpha = 0.72f) else surfaceColor,
                                topLeft = Offset(c * cellW + 2f, r * cellH + 2f),
                                size = Size(cellW - 4f, cellH - 4f)
                            )
                            drawRect(
                                color = outlineColor,
                                topLeft = Offset(c * cellW + 2f, r * cellH + 2f),
                                size = Size(cellW - 4f, cellH - 4f),
                                style = Stroke(width = 1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GhostTouchCard() {
    var isScanning by remember { mutableStateOf(false) }
    var remainingSec by remember { mutableIntStateOf(5) }
    var ghostEventsDetected by remember { mutableIntStateOf(0) }
    var scanFinished by remember { mutableStateOf(false) }

    LaunchedEffect(isScanning) {
        if (isScanning) {
            ghostEventsDetected = 0
            scanFinished = false
            for (sec in 5 downTo 1) {
                remainingSec = sec
                delay(1000L)
            }
            remainingSec = 0
            isScanning = false
            scanFinished = true
        }
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Detector de Toque Fantasma",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Inicie o monitoramento de 5 segundos e evite tocar na área abaixo para verificar se há disparos involuntários no sensor.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.background)
                    .border(
                        width = 1.5.dp,
                        color = when {
                            ghostEventsDetected > 0 -> MaterialTheme.colorScheme.error
                            scanFinished -> MaterialTheme.colorScheme.secondary
                            isScanning -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.outlineVariant
                        },
                        shape = RoundedCornerShape(16.dp)
                    )
                    .pointerInput(isScanning) {
                        if (isScanning) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    if (event.changes.any { it.pressed }) {
                                        ghostEventsDetected++
                                    }
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        }
                    }
                    .testTag("ghost_touch_zone")
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val statusText = when {
                        isScanning -> "Analisando (${remainingSec}s)… NÃO TOQUE"
                        scanFinished && ghostEventsDetected == 0 -> "Painel Íntegro: 0 toques fantasmas"
                        scanFinished && ghostEventsDetected > 0 -> "Alerta: $ghostEventsDetected evento(s) detectado(s)"
                        else -> "Pronto para verificação"
                    }
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.titleMedium,
                        color = when {
                            ghostEventsDetected > 0 -> MaterialTheme.colorScheme.error
                            scanFinished -> MaterialTheme.colorScheme.secondary
                            else -> MaterialTheme.colorScheme.onSurface
                        }
                    )
                }
            }

            Button(
                onClick = { isScanning = true },
                enabled = !isScanning,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("start_ghost_scan_button")
            ) {
                Text(if (isScanning) "Monitorando sensor…" else "Iniciar Teste de 5s")
            }
        }
    }
}

@Composable
private fun MetricCol(label: String, value: String, color: Color) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            style = NexoraMonoStyles.metricSmall,
            color = color
        )
    }
}


@Composable
private fun SensitivityGraphicsEnginePanel(
    viewModel: GameLabViewModel
) {
    val overlayState by FloatingOverlayBus.state.collectAsStateWithLifecycle()
    val shizukuStatus by ShizukuBridge.status.collectAsStateWithLifecycle()

    val curveMode = overlayState.sensiCurveMode
    val sensiX = overlayState.sensiX.coerceIn(0.5f, 5.0f)
    val sensiY = overlayState.sensiY.coerceIn(0.5f, 5.0f)
    val midX = overlayState.sensiCurveMidX.coerceIn(0.5f, 5.0f)
    val midY = overlayState.sensiCurveMidY.coerceIn(0.5f, 5.0f)
    val smoothing = overlayState.sensiCurveSmoothing.coerceIn(0, 100)
    val deadzonePx = overlayState.sensiDeadzonePx.coerceIn(0f, 4f)
    val sensiEnabled = overlayState.sensiEnabled
    val accelEnabled = overlayState.sensiAcceleration
    val touchArea = overlayState.touchAreaMode

    var liveVelocityNorm by remember { mutableFloatStateOf(0.5f) }
    var liveSpeedPxPerMs by remember { mutableFloatStateOf(0f) }
    var rawDelta by remember { mutableStateOf(Offset.Zero) }
    var mappedDelta by remember { mutableStateOf(Offset.Zero) }
    var rawMarker by remember { mutableStateOf(Offset(0.5f, 0.5f)) }
    var mappedMarker by remember { mutableStateOf(Offset(0.5f, 0.5f)) }

    val gainX = if (sensiEnabled) {
        NexoraTouchEngineApi.evaluateSensitivityCurve(curveMode, liveVelocityNorm, midX, sensiX)
    } else 1.0f
    val gainY = if (sensiEnabled) {
        NexoraTouchEngineApi.evaluateSensitivityCurve(curveMode, liveVelocityNorm, midY, sensiY)
    } else 1.0f

    val xColor = MaterialTheme.colorScheme.primary
    val yColor = MaterialTheme.colorScheme.secondary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val graphBg = MaterialTheme.colorScheme.background

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header & Engine activation status
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "MOTOR GRÁFICO DE SENSIBILIDADE",
                        style = NexoraMonoStyles.metricSmall,
                        color = xColor,
                        letterSpacing = 1.1.sp
                    )
                    Text(
                        text = curveMode.label,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (sensiEnabled) {
                            "Ativa apenas durante o jogo • Restaura ao sair"
                        } else {
                            "Desativada • Toque 1.00x padrão"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = sensiEnabled,
                    onCheckedChange = viewModel::setSensiEnabled,
                    modifier = Modifier.testTag("sensi_engine_enable_switch")
                )
            }

            // Curve algorithm selector pills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SensiCurveMode.entries.forEach { option ->
                    FilterChip(
                        selected = curveMode == option,
                        onClick = { viewModel.updateSensitivityCurve(mode = option) },
                        label = { Text(option.shortLabel) },
                        modifier = Modifier.testTag("sensi_curve_mode_${option.name.lowercase()}")
                    )
                }
            }

            // Interactive graphical curve viewport (0.5x..5.0x across velocity 0%..100%)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(graphBg)
                    .border(1.dp, xColor.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                    .pointerInput(curveMode, sensiX, sensiY, midX, midY) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                event.changes.forEach { change ->
                                    if (change.pressed && size.width > 0) {
                                        liveVelocityNorm = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                    }
                                    change.consume()
                                }
                            }
                        }
                    }
                    .testTag("sensi_curve_graph_canvas")
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    fun gainToY(gain: Float): Float {
                        val norm = ((gain - 0.5f) / 4.5f).coerceIn(0f, 1f)
                        return h - (norm * (h - 24f) + 12f)
                    }

                    // Grid vertical & horizontal lines
                    for (step in 1..3) {
                        val x = w * (step / 4f)
                        drawLine(gridColor.copy(alpha = 0.45f), Offset(x, 0f), Offset(x, h), 1f)
                    }
                    for (g in listOf(1.0f, 2.0f, 3.0f, 4.0f, 5.0f)) {
                        val y = gainToY(g)
                        drawLine(
                            color = if (g == 1.0f) gridColor.copy(alpha = 0.85f) else gridColor.copy(alpha = 0.45f),
                            start = Offset(0f, y),
                            end = Offset(w, y),
                            strokeWidth = if (g == 1.0f) 1.5f else 1f,
                            pathEffect = if (g == 1.0f) PathEffect.dashPathEffect(floatArrayOf(8f, 6f)) else null
                        )
                    }

                    // Shaded ribbons & curves for X and Y
                    val steps = 72
                    val yStrokePath = Path()
                    val yFillPath = Path()
                    val xStrokePath = Path()
                    val xFillPath = Path()

                    for (i in 0..steps) {
                        val u = i / steps.toFloat()
                        val px = u * w
                        val gy = NexoraTouchEngineApi.evaluateSensitivityCurve(curveMode, u, midY, sensiY)
                        val gx = NexoraTouchEngineApi.evaluateSensitivityCurve(curveMode, u, midX, sensiX)
                        val pyY = gainToY(gy)
                        val pyX = gainToY(gx)
                        if (i == 0) {
                            yStrokePath.moveTo(px, pyY)
                            yFillPath.moveTo(px, h)
                            yFillPath.lineTo(px, pyY)
                            xStrokePath.moveTo(px, pyX)
                            xFillPath.moveTo(px, h)
                            xFillPath.lineTo(px, pyX)
                        } else {
                            yStrokePath.lineTo(px, pyY)
                            yFillPath.lineTo(px, pyY)
                            xStrokePath.lineTo(px, pyX)
                            xFillPath.lineTo(px, pyX)
                        }
                    }
                    yFillPath.lineTo(w, h)
                    yFillPath.close()
                    xFillPath.lineTo(w, h)
                    xFillPath.close()

                    drawPath(
                        path = yFillPath,
                        brush = Brush.verticalGradient(listOf(yColor.copy(alpha = 0.24f), Color.Transparent))
                    )
                    drawPath(
                        path = xFillPath,
                        brush = Brush.verticalGradient(listOf(xColor.copy(alpha = 0.24f), Color.Transparent))
                    )
                    drawPath(
                        path = yStrokePath,
                        color = yColor.copy(alpha = if (sensiEnabled) 1f else 0.4f),
                        style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
                    )
                    drawPath(
                        path = xStrokePath,
                        color = xColor.copy(alpha = if (sensiEnabled) 1f else 0.4f),
                        style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
                    )

                    // Vertical velocity cursor + live active nodes
                    val cursorX = liveVelocityNorm * w
                    drawLine(
                        color = tertiaryColor.copy(alpha = 0.6f),
                        start = Offset(cursorX, 0f),
                        end = Offset(cursorX, h),
                        strokeWidth = 1.2.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                    )
                    // Midpoint anchors at u = 0.5
                    drawCircle(yColor.copy(alpha = 0.35f), radius = 8.dp.toPx(), center = Offset(w * 0.5f, gainToY(midY)))
                    drawCircle(xColor.copy(alpha = 0.35f), radius = 8.dp.toPx(), center = Offset(w * 0.5f, gainToY(midX)))

                    // Live readout circles
                    drawCircle(yColor, radius = 5.5.dp.toPx(), center = Offset(cursorX, gainToY(gainY)))
                    drawCircle(xColor, radius = 5.5.dp.toPx(), center = Offset(cursorX, gainToY(gainX)))
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = String.format(Locale.US, "X %.2fx", gainX),
                        style = NexoraMonoStyles.metricSmall,
                        color = xColor,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = String.format(Locale.US, "Y %.2fx", gainY),
                        style = NexoraMonoStyles.metricSmall,
                        color = yColor,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Vel ${(liveVelocityNorm * 100f).roundToInt()}%",
                        style = NexoraMonoStyles.metricSmall,
                        color = tertiaryColor
                    )
                }

                Text(
                    text = if (shizukuStatus.isReady) {
                        if (shizukuStatus.isNativeMotorActive) "EVDEV ATIVO" else "SHIZUKU PRONTO"
                    } else {
                        "SIMULAÇÃO LOCAL"
                    },
                    style = NexoraMonoStyles.metricSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                )
            }

            // Quick tactical presets & toggles
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = accelEnabled,
                    onClick = { viewModel.setSensiAcceleration(!accelEnabled) },
                    label = { Text(if (accelEnabled) "Aceleração ON" else "Aceleração OFF") },
                    modifier = Modifier.testTag("sensi_curve_accel_chip")
                )
                OutlinedButton(
                    onClick = { viewModel.applyCurvePreset("CAPA") },
                    modifier = Modifier.testTag("sensi_preset_capa_button")
                ) { Text("Subir Capa") }
                OutlinedButton(
                    onClick = { viewModel.applyCurvePreset("PRECISAO") },
                    modifier = Modifier.testTag("sensi_preset_precisao_button")
                ) { Text("Precisão") }
                OutlinedButton(
                    onClick = { viewModel.applyCurvePreset("EQUILIBRADO") },
                    modifier = Modifier.testTag("sensi_preset_equilibrado_button")
                ) { Text("Equilibrado") }
            }

            // Axis peak & midpoint shaping sliders (0.50x .. 5.00x)
            Text(
                text = String.format(Locale.US, "Pico X (arraste rápido) · %.2fx", sensiX),
                style = MaterialTheme.typography.labelLarge,
                color = xColor
            )
            Slider(
                value = sensiX,
                onValueChange = { viewModel.setSensiXY(it, sensiY) },
                valueRange = 0.5f..5.0f,
                modifier = Modifier.testTag("sensi_peak_x_slider")
            )

            Text(
                text = String.format(Locale.US, "Ponto Médio X (50%% vel.) · %.2fx", midX),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Slider(
                value = midX,
                onValueChange = { viewModel.updateSensitivityCurve(midX = it) },
                valueRange = 0.5f..5.0f,
                modifier = Modifier.testTag("sensi_mid_x_slider")
            )

            Text(
                text = String.format(Locale.US, "Pico Y (arraste vertical) · %.2fx", sensiY),
                style = MaterialTheme.typography.labelLarge,
                color = yColor
            )
            Slider(
                value = sensiY,
                onValueChange = { viewModel.setSensiXY(sensiX, it) },
                valueRange = 0.5f..5.0f,
                modifier = Modifier.testTag("sensi_peak_y_slider")
            )

            Text(
                text = String.format(Locale.US, "Ponto Médio Y (50%% vel.) · %.2fx", midY),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Slider(
                value = midY,
                onValueChange = { viewModel.updateSensitivityCurve(midY = it) },
                valueRange = 0.5f..5.0f,
                modifier = Modifier.testTag("sensi_mid_y_slider")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Suavização · $smoothing%",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Slider(
                        value = smoothing.toFloat(),
                        onValueChange = { viewModel.updateSensitivityCurve(smoothing = it.roundToInt()) },
                        valueRange = 0f..100f,
                        modifier = Modifier.testTag("sensi_smoothing_slider")
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = String.format(Locale.US, "Zona Morta · %.1f px", deadzonePx),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Slider(
                        value = deadzonePx,
                        onValueChange = { viewModel.updateSensitivityCurve(deadzonePx = it) },
                        valueRange = 0f..4f,
                        modifier = Modifier.testTag("sensi_deadzone_slider")
                    )
                }
            }

            // Touch Zone selector
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TouchAreaMode.entries.forEach { area ->
                    FilterChip(
                        selected = touchArea == area,
                        onClick = { viewModel.setTouchAreaMode(area) },
                        label = { Text(area.label) },
                        modifier = Modifier.testTag("sensi_zone_${area.name.lowercase()}")
                    )
                }
            }

            // Live calibration touch pad measuring real velocity -> curve response
            Text(
                text = "Área de Calibração Real: arraste abaixo para testar a curva aplicada no motor.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(graphBg)
                    .border(1.dp, gridColor, RoundedCornerShape(16.dp))
                    .pointerInput(curveMode, sensiX, sensiY, midX, midY, smoothing, deadzonePx, sensiEnabled) {
                        val previousPositions = mutableMapOf<Long, Pair<Offset, Long>>()
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                val nowNs = System.nanoTime()
                                event.changes.forEach { change ->
                                    val pointerId = change.id.value
                                    if (change.pressed) {
                                        val previous = previousPositions[pointerId]
                                        if (previous != null && event.type == PointerEventType.Move) {
                                            val (prevPos, prevTimeNs) = previous
                                            val dtMs = ((nowNs - prevTimeNs) / 1_000_000f).coerceIn(1f, 80f)
                                            val delta = change.position - prevPos
                                            val dist = hypot(delta.x, delta.y)
                                            val rawSpeed = dist / dtMs
                                            val smoothFrac = (smoothing / 100f).coerceIn(0f, 0.92f)
                                            val speedAlpha = 1f - smoothFrac * 0.78f
                                            liveSpeedPxPerMs = if (liveSpeedPxPerMs <= 0.001f) rawSpeed else {
                                                liveSpeedPxPerMs + speedAlpha * (rawSpeed - liveSpeedPxPerMs)
                                            }
                                            val u = (liveSpeedPxPerMs / 2.6f).coerceIn(0f, 1f)
                                            liveVelocityNorm = u

                                            val gx = if (sensiEnabled) {
                                                NexoraTouchEngineApi.evaluateSensitivityCurve(curveMode, u, midX, sensiX)
                                            } else 1.0f
                                            val gy = if (sensiEnabled) {
                                                NexoraTouchEngineApi.evaluateSensitivityCurve(curveMode, u, midY, sensiY)
                                            } else 1.0f

                                            val dzScale = if (sensiEnabled && deadzonePx > 0.05f && dist < deadzonePx) {
                                                (dist / deadzonePx).coerceIn(0f, 1f) * 0.45f
                                            } else 1f
                                            val scaled = Offset(delta.x * gx * dzScale, delta.y * gy * dzScale)
                                            rawDelta = delta
                                            mappedDelta = scaled
                                            rawMarker = Offset(
                                                (rawMarker.x + delta.x / size.width).coerceIn(0.04f, 0.96f),
                                                (rawMarker.y + delta.y / size.height).coerceIn(0.04f, 0.96f)
                                            )
                                            mappedMarker = Offset(
                                                (mappedMarker.x + scaled.x / size.width).coerceIn(0.04f, 0.96f),
                                                (mappedMarker.y + scaled.y / size.height).coerceIn(0.04f, 0.96f)
                                            )
                                        }
                                        previousPositions[pointerId] = change.position to nowNs
                                    } else {
                                        previousPositions.remove(pointerId)
                                    }
                                    change.consume()
                                }
                            }
                        }
                    }
                    .testTag("sensitivity_xy_calibration")
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val rawPt = Offset(rawMarker.x * size.width, rawMarker.y * size.height)
                    val mappedPt = Offset(mappedMarker.x * size.width, mappedMarker.y * size.height)
                    drawLine(gridColor.copy(alpha = 0.55f), Offset(center.x, 0f), Offset(center.x, size.height))
                    drawLine(gridColor.copy(alpha = 0.55f), Offset(0f, center.y), Offset(size.width, center.y))

                    // Raw reference ring
                    drawLine(gridColor, center, rawPt, strokeWidth = 1.2.dp.toPx())
                    drawCircle(gridColor, radius = 6.dp.toPx(), center = rawPt, style = Stroke(1.5.dp.toPx()))

                    // Engine-mapped trajectory & reticle
                    drawLine(xColor.copy(alpha = 0.65f), center, mappedPt, strokeWidth = 2.2.dp.toPx())
                    drawCircle(yColor.copy(alpha = 0.22f), radius = 22.dp.toPx(), center = mappedPt)
                    drawCircle(xColor, radius = 7.dp.toPx(), center = mappedPt)
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = String.format(Locale.US, "Vel %.2f px/ms · Bruto (%d,%d)", liveSpeedPxPerMs, rawDelta.x.roundToInt(), rawDelta.y.roundToInt()),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = String.format(Locale.US, "Motor  X %d · Y %d", mappedDelta.x.roundToInt(), mappedDelta.y.roundToInt()),
                        style = MaterialTheme.typography.labelSmall,
                        color = xColor
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        rawDelta = Offset.Zero
                        mappedDelta = Offset.Zero
                        liveSpeedPxPerMs = 0f
                        rawMarker = Offset(0.5f, 0.5f)
                        mappedMarker = Offset(0.5f, 0.5f)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("reset_calibration_canvas_button")
                ) {
                    Text("Centralizar teste")
                }
                OutlinedButton(
                    onClick = { viewModel.resetSensitivityEngine() },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("reset_sensi_engine_button")
                ) {
                    Text("Restaurar 1.00x")
                }
            }
        }
    }
}

