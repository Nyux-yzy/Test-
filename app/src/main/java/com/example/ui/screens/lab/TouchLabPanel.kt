package com.example.ui.screens.lab

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.engine.NexoraTouchEngineApi
import com.example.ui.theme.NexoraMonoStyles
import kotlinx.coroutines.delay
import kotlin.math.hypot
import kotlin.math.roundToInt

private enum class TouchMode(val label: String) {
    MULTITOUCH("Multitoque & Hz"),
    DEAD_ZONES("Zonas Mortas"),
    GHOST_TOUCH("Toque Fantasma"),
    DRAG_STABLE("Drag & Stable")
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
        }
    }
}

private data class AimGesturePreview(
    val start: Offset,
    val rawEnd: Offset,
    val adjustedEnd: Offset
)

@Composable
private fun DragStableAimCard() {
    val density = LocalDensity.current.density
    var dragEnabled by remember { mutableStateOf(true) }
    var stableEnabled by remember { mutableStateOf(true) }
    var dragPercent by remember { mutableFloatStateOf(50f) }
    var stablePercent by remember { mutableFloatStateOf(50f) }
    var padSize by remember { mutableStateOf(IntSize.Zero) }
    var gestureStart by remember { mutableStateOf<Offset?>(null) }
    var preview by remember { mutableStateOf<AimGesturePreview?>(null) }

    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val outline = MaterialTheme.colorScheme.outlineVariant
    val surface = MaterialTheme.colorScheme.surfaceContainer
    val text = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = surface,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, outline, RoundedCornerShape(20.dp))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Calibração manual do toque",
                style = MaterialTheme.typography.titleMedium,
                color = text
            )
            Text(
                text = "Arraste na área para comparar o gesto original com a resposta calculada.",
                style = MaterialTheme.typography.bodySmall,
                color = muted
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Drag Aim", style = MaterialTheme.typography.labelLarge, color = text)
                Switch(
                    checked = dragEnabled,
                    onCheckedChange = {
                        dragEnabled = it
                        preview = null
                    },
                    modifier = Modifier.testTag("drag_aim_test_switch")
                )
            }
            Slider(
                value = dragPercent,
                onValueChange = {
                    dragPercent = it
                    preview = null
                },
                valueRange = 0f..100f,
                steps = 19,
                enabled = dragEnabled,
                modifier = Modifier.testTag("drag_aim_test_slider")
            )
            Text(
                text = "Intensidade do arrasto: ${dragPercent.roundToInt()}%",
                style = MaterialTheme.typography.labelSmall,
                color = muted
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Stable Aim", style = MaterialTheme.typography.labelLarge, color = text)
                Switch(
                    checked = stableEnabled,
                    onCheckedChange = {
                        stableEnabled = it
                        preview = null
                    },
                    modifier = Modifier.testTag("stable_aim_test_switch")
                )
            }
            Slider(
                value = stablePercent,
                onValueChange = {
                    stablePercent = it
                    preview = null
                },
                valueRange = 0f..100f,
                steps = 19,
                enabled = stableEnabled,
                modifier = Modifier.testTag("stable_aim_test_slider")
            )
            Text(
                text = "Estabilização: ${stablePercent.roundToInt()}%",
                style = MaterialTheme.typography.labelSmall,
                color = muted
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.background)
                    .border(1.dp, primary.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                    .onSizeChanged { padSize = it }
                    .pointerInput(padSize, dragEnabled, stableEnabled, dragPercent, stablePercent, density) {
                        detectDragGestures(
                            onDragStart = { start ->
                                gestureStart = start
                                preview = AimGesturePreview(start, start, start)
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                val start = gestureStart ?: change.position
                                val end = change.position
                                val scaled = NexoraTouchEngineApi.computeScaledSwipe(
                                    startX = start.x,
                                    startY = start.y,
                                    rawDx = end.x - start.x,
                                    rawDy = end.y - start.y,
                                    sensiX = 1f,
                                    sensiY = 1f,
                                    dragBoostEnabled = dragEnabled,
                                    dragPercent = dragPercent.roundToInt(),
                                    screenWidthPx = padSize.width.coerceAtLeast(1),
                                    screenHeightPx = padSize.height.coerceAtLeast(1),
                                    density = density,
                                    stableAimEnabled = stableEnabled,
                                    stableAimPercent = stablePercent.roundToInt()
                                )
                                preview = AimGesturePreview(
                                    start = start,
                                    rawEnd = end,
                                    adjustedEnd = Offset(scaled.endX, scaled.endY)
                                )
                            },
                            onDragEnd = { gestureStart = null },
                            onDragCancel = { gestureStart = null }
                        )
                    }
                    .testTag("drag_stable_test_pad")
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val sample = preview ?: return@Canvas
                    drawLine(
                        color = secondary.copy(alpha = 0.72f),
                        start = sample.start,
                        end = sample.rawEnd,
                        strokeWidth = 3.dp.toPx()
                    )
                    drawLine(
                        color = primary,
                        start = sample.start,
                        end = sample.adjustedEnd,
                        strokeWidth = 5.dp.toPx()
                    )
                    drawCircle(secondary, radius = 8.dp.toPx(), center = sample.rawEnd)
                    drawCircle(primary, radius = 9.dp.toPx(), center = sample.adjustedEnd)
                    drawCircle(outline, radius = 5.dp.toPx(), center = sample.start, style = Stroke(2.dp.toPx()))
                }
                if (preview == null) {
                    Text(
                        text = "Toque e arraste para testar",
                        color = muted,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("● Original", style = MaterialTheme.typography.labelSmall, color = secondary)
                Text("● Com ajustes", style = MaterialTheme.typography.labelSmall, color = primary)
            }

            val measured = preview?.let { sample ->
                val raw = hypot(
                    (sample.rawEnd.x - sample.start.x).toDouble(),
                    (sample.rawEnd.y - sample.start.y).toDouble()
                )
                val adjusted = hypot(
                    (sample.adjustedEnd.x - sample.start.x).toDouble(),
                    (sample.adjustedEnd.y - sample.start.y).toDouble()
                )
                "Gesto: ${raw.roundToInt()} px  •  Simulado: ${adjusted.roundToInt()} px"
            } ?: "A prévia não envia toques para outros apps."
            Text(
                text = measured,
                style = MaterialTheme.typography.labelMedium,
                color = muted,
                modifier = Modifier.testTag("drag_stable_test_result")
            )
            OutlinedButton(
                onClick = {
                    gestureStart = null
                    preview = null
                },
                modifier = Modifier.fillMaxWidth().testTag("reset_drag_stable_test")
            ) {
                Text("Limpar teste")
            }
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
