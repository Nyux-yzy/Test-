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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Slider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.ui.theme.NexoraMonoStyles
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private enum class TouchMode(val label: String) {
    MULTITOUCH("Multitoque & Hz"),
    DEAD_ZONES("Zonas Mortas"),
    GHOST_TOUCH("Toque Fantasma"),
    DRAG_STABLE("Drag & Stable"),
    SENSITIVITY_CURVE("Curva de sensibilidade")
}

private data class ActivePointerSample(
    val id: Long,
    val position: Offset
)

@Composable
fun TouchLabPanel(modifier: Modifier = Modifier) {
    var mode by remember { mutableStateOf(TouchMode.MULTITOUCH) }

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
                    onClick = { mode = m },
                    label = { Text(m.label) },
                    modifier = Modifier.testTag("touch_mode_${m.name}")
                )
            }
        }

        when (mode) {
            TouchMode.MULTITOUCH -> MultiTouchHzCard()
            TouchMode.DEAD_ZONES -> DeadZoneGridCard()
            TouchMode.GHOST_TOUCH -> GhostTouchCard()
            TouchMode.DRAG_STABLE -> DragStableAimCard()
            TouchMode.SENSITIVITY_CURVE -> SensitivityCurveCard()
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


private enum class CurveFilter(val label: String) {
    LINEAR("Linear"), NEAREST("Nearest"), CATMULL_ROM("Catmull–Rom");

    fun evaluate(input: Float, midpoint: Float): Float {
        val x = input.coerceIn(0f, 1f)
        val first = x <= 0.5f
        val t = if (first) x * 2f else (x - 0.5f) * 2f
        val left = if (first) 0f else midpoint
        val right = if (first) midpoint else 5f
        return when (this) {
            LINEAR -> left + (right - left) * t
            NEAREST -> if (t < 0.5f) left else right
            CATMULL_ROM -> {
                val tangentStart = if (first) midpoint else 2.5f
                val tangentEnd = if (first) 2.5f else 5f - midpoint
                val t2 = t * t
                val t3 = t2 * t
                (2f * t3 - 3f * t2 + 1f) * left +
                    (t3 - 2f * t2 + t) * tangentStart +
                    (-2f * t3 + 3f * t2) * right +
                    (t3 - t2) * tangentEnd
            }
        }.coerceIn(0f, 5f)
    }
}

@Composable
private fun SensitivityCurveCard() {
    var filter by remember { mutableStateOf(CurveFilter.LINEAR) }
    var midpointX by remember { mutableFloatStateOf(2.5f) }
    var midpointY by remember { mutableFloatStateOf(2.5f) }
    var inputX by remember { mutableFloatStateOf(0.5f) }
    var inputY by remember { mutableFloatStateOf(0.5f) }
    var rawDelta by remember { mutableStateOf(Offset.Zero) }
    var simulatedDelta by remember { mutableStateOf(Offset.Zero) }
    var marker by remember { mutableStateOf(Offset(0.5f, 0.5f)) }

    val gainX = filter.evaluate(inputX, midpointX)
    val gainY = filter.evaluate(inputY, midpointY)
    val xColor = MaterialTheme.colorScheme.primary
    val yColor = MaterialTheme.colorScheme.secondary
    val gridColor = MaterialTheme.colorScheme.outlineVariant

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Curvas independentes para os eixos X e Y")
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CurveFilter.entries.forEach { option ->
                FilterChip(filter == option, { filter = option }, { Text(option.label) })
            }
        }

        Canvas(Modifier.fillMaxWidth().height(150.dp)) {
            for (step in 0..5) {
                val y = size.height * step / 5f
                drawLine(gridColor, Offset(0f, y), Offset(size.width, y))
            }
            for (step in 1..100) {
                val from = (step - 1) / 100f
                val to = step / 100f
                val xFrom = Offset(from * size.width, size.height * (1f - filter.evaluate(from, midpointX) / 5f))
                val xTo = Offset(to * size.width, size.height * (1f - filter.evaluate(to, midpointX) / 5f))
                val yFrom = Offset(from * size.width, size.height * (1f - filter.evaluate(from, midpointY) / 5f))
                val yTo = Offset(to * size.width, size.height * (1f - filter.evaluate(to, midpointY) / 5f))
                drawLine(xColor, xFrom, xTo, strokeWidth = 2.dp.toPx())
                drawLine(yColor, yFrom, yTo, strokeWidth = 2.dp.toPx())
            }
            drawCircle(xColor, radius = 4.dp.toPx(), center = Offset(inputX * size.width, size.height * (1f - gainX / 5f)))
            drawCircle(yColor, radius = 4.dp.toPx(), center = Offset(inputY * size.width, size.height * (1f - gainY / 5f)))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("X: ${"%.2f".format(gainX)}×", color = xColor)
            Text("Y: ${"%.2f".format(gainY)}×", color = yColor)
        }

        Text("Ponto intermediário de X · ${"%.2f".format(midpointX)}×")
        Slider(value = midpointX, onValueChange = { midpointX = it }, valueRange = 0f..5f)
        Text("Ponto intermediário de Y · ${"%.2f".format(midpointY)}×")
        Slider(value = midpointY, onValueChange = { midpointY = it }, valueRange = 0f..5f)

        Text("Sensibilidade X · entrada ${(inputX * 100).roundToInt()}% → ${"%.2f".format(gainX)}×")
        Slider(value = inputX, onValueChange = { inputX = it })
        Text("Sensibilidade Y · entrada ${(inputY * 100).roundToInt()}% → ${"%.2f".format(gainY)}×")
        Slider(value = inputY, onValueChange = { inputY = it })

        Text(
            "Calibração local: arraste abaixo para comparar o delta real com a resposta simulada.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(1.dp, gridColor, RoundedCornerShape(16.dp))
                .pointerInput(filter, inputX, inputY, midpointX, midpointY) {
                    val previousPositions = mutableMapOf<Long, Offset>()
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            event.changes.forEach { change ->
                                val pointerId = change.id.value
                                if (change.pressed) {
                                    val previous = previousPositions[pointerId]
                                    if (previous != null && event.type == PointerEventType.Move) {
                                        val delta = change.position - previous
                                        val scaled = Offset(delta.x * gainX, delta.y * gainY)
                                        rawDelta = delta
                                        simulatedDelta = scaled
                                        marker = Offset(
                                            (marker.x + scaled.x / size.width).coerceIn(0f, 1f),
                                            (marker.y + scaled.y / size.height).coerceIn(0f, 1f)
                                        )
                                    }
                                    previousPositions[pointerId] = change.position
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
                val point = Offset(marker.x * size.width, marker.y * size.height)
                drawLine(gridColor, Offset(center.x, 0f), Offset(center.x, size.height))
                drawLine(gridColor, Offset(0f, center.y), Offset(size.width, center.y))
                drawLine(xColor.copy(alpha = 0.55f), center, point, strokeWidth = 2.dp.toPx())
                drawCircle(xColor.copy(alpha = 0.2f), radius = 22.dp.toPx(), center = point)
                drawCircle(xColor, radius = 7.dp.toPx(), center = point)
            }
            Column(
                modifier = Modifier.align(Alignment.TopStart).padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text("Bruto  X ${rawDelta.x.roundToInt()} · Y ${rawDelta.y.roundToInt()}", style = MaterialTheme.typography.labelSmall)
                Text("Simulado  X ${simulatedDelta.x.roundToInt()} · Y ${simulatedDelta.y.roundToInt()}", style = MaterialTheme.typography.labelSmall)
            }
        }
        OutlinedButton(
            onClick = {
                rawDelta = Offset.Zero
                simulatedDelta = Offset.Zero
                marker = Offset(0.5f, 0.5f)
            }
        ) {
            Text("Reiniciar calibração")
        }
    }
}

