package com.example.ui.screens.touch

import android.content.Context
import android.hardware.input.InputManager
import android.os.Build
import android.view.InputDevice
import android.view.MotionEvent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.PreferencesRepository
import com.example.data.model.TouchMappingControl
import com.example.data.model.TouchMappingExportBundle
import com.example.data.model.TouchMappingProfile
import com.example.engine.DeviceTelemetryEngine
import com.example.engine.TouchDeviceApiInfo
import com.example.ui.theme.ZayonEmerald
import com.example.ui.theme.ZayonMonoStyles
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID
import kotlin.math.roundToInt

private val mappingJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    prettyPrint = true
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TouchMappingTab(
    preferencesRepository: PreferencesRepository,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val profiles by preferencesRepository.touchMappingProfiles
        .collectAsStateWithLifecycle(initialValue = listOf(TouchMappingProfile.defaultProfile()))
    val activeId by preferencesRepository.activeTouchMappingId
        .collectAsStateWithLifecycle(initialValue = TouchMappingProfile.defaultProfile().id)

    val activeProfile = remember(profiles, activeId) {
        profiles.firstOrNull { it.id == activeId } ?: profiles.firstOrNull() ?: TouchMappingProfile.defaultProfile()
    }

    var workingControls by remember(activeProfile.id) {
        mutableStateOf(activeProfile.controls)
    }
    var selectedControlId by remember(activeProfile.id) {
        mutableStateOf(activeProfile.controls.firstOrNull()?.id.orEmpty())
    }
    LaunchedEffect(activeProfile) {
        workingControls = activeProfile.controls
        if (workingControls.none { it.id == selectedControlId }) {
            selectedControlId = workingControls.firstOrNull()?.id.orEmpty()
        }
    }

    var showNewProfileDialog by remember { mutableStateOf(false) }
    var newProfileName by remember { mutableStateOf("") }
    var showAddControlDialog by remember { mutableStateOf(false) }
    var newControlLabel by remember { mutableStateOf("") }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val currentSnapshot = activeProfile.copy(controls = workingControls)
                val allExport = (profiles.filterNot { it.id == currentSnapshot.id } + currentSnapshot)
                val bundle = TouchMappingExportBundle(profiles = allExport)
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(mappingJson.encodeToString(bundle).toByteArray(Charsets.UTF_8))
                }
                onShowMessage("Mapeamentos exportados (${allExport.size}).")
            }.onFailure {
                onShowMessage("Falha ao exportar mapeamento.")
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: error("Arquivo vazio")
                    val importedList = runCatching {
                        mappingJson.decodeFromString<TouchMappingExportBundle>(raw).profiles
                    }.getOrElse {
                        runCatching { mappingJson.decodeFromString<List<TouchMappingProfile>>(raw) }
                            .getOrElse { listOf(mappingJson.decodeFromString<TouchMappingProfile>(raw)) }
                    }
                    if (importedList.isEmpty()) {
                        onShowMessage("Nenhum mapeamento válido encontrado.")
                    } else {
                        preferencesRepository.mergeImportedTouchMappings(importedList)
                        preferencesRepository.setActiveTouchMappingId(importedList.first().id)
                        onShowMessage("${importedList.size} mapeamento(s) importado(s).")
                    }
                }.onFailure {
                    onShowMessage("Arquivo JSON de mapeamento inválido.")
                }
            }
        }
    }

    val selectedControl = workingControls.firstOrNull { it.id == selectedControlId }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Profile selector & import/export card
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, Color(0xFF203042), RoundedCornerShape(22.dp))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Gamepad, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text(
                                text = "Perfis de Mapeamento",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = "Posições salvas em % da tela (compatível com qualquer resolução)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = ZayonEmerald.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = "${workingControls.size} BOTÕES",
                            style = ZayonMonoStyles.metricSmall,
                            color = ZayonEmerald,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    profiles.forEach { prof ->
                        FilterChip(
                            selected = prof.id == activeProfile.id,
                            onClick = {
                                scope.launch {
                                    preferencesRepository.setActiveTouchMappingId(prof.id)
                                }
                            },
                            label = { Text(prof.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { showNewProfileDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .testTag("mapping_new_profile_btn")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Novo Perfil", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .testTag("mapping_import_btn")
                    ) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Importar", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { exportLauncher.launch("zayon_mapping_${activeProfile.name.lowercase().replace(" ", "_")}.json") },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .testTag("mapping_export_btn")
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Exportar", maxLines = 1)
                    }
                }
            }
        }

        // Interactive Drag & Drop Canvas (16:9 normalized screen %)
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, Color(0xFF203042), RoundedCornerShape(22.dp))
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
                    Text(
                        text = "Editor Visual (Arraste e Solte)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = { showAddControlDialog = true },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.height(36.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Botão", style = MaterialTheme.typography.labelMedium)
                        }
                        if (profiles.size > 1) {
                            IconButton(
                                onClick = {
                                    scope.launch {
                                        preferencesRepository.deleteTouchMappingProfile(activeProfile.id)
                                        onShowMessage("Perfil '${activeProfile.name}' removido.")
                                    }
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "Remover perfil de mapeamento",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF060A10))
                        .border(1.dp, Color(0xFF1F3347), RoundedCornerShape(16.dp))
                        .testTag("mapping_drag_canvas")
                ) {
                    val density = LocalDensity.current
                    val canvasW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
                    val canvasH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val stepX = size.width / 8f
                        val stepY = size.height / 4f
                        for (i in 1..7) {
                            drawLine(
                                color = Color(0xFF121E2B),
                                start = Offset(stepX * i, 0f),
                                end = Offset(stepX * i, size.height),
                                strokeWidth = 1.dp.toPx()
                            )
                        }
                        for (j in 1..3) {
                            drawLine(
                                color = Color(0xFF121E2B),
                                start = Offset(0f, stepY * j),
                                end = Offset(size.width, stepY * j),
                                strokeWidth = 1.dp.toPx()
                            )
                        }
                    }

                    workingControls.forEach { ctrl ->
                        val isSelected = ctrl.id == selectedControlId
                        val diameterPx = (ctrl.sizePercent.coerceIn(0.06f, 0.24f) * canvasW)
                        val diameterDp = with(density) { diameterPx.toDp() }
                        val xPx = (ctrl.xPercent.coerceIn(0.05f, 0.95f) * canvasW - diameterPx / 2f)
                            .roundToInt()
                        val yPx = (ctrl.yPercent.coerceIn(0.06f, 0.94f) * canvasH - diameterPx / 2f)
                            .roundToInt()
                        val ctrlColor = Color(ctrl.colorHex)

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .offset { IntOffset(xPx, yPx) }
                                .size(diameterDp)
                                .clip(CircleShape)
                                .background(ctrlColor.copy(alpha = if (isSelected) 0.32f else 0.18f))
                                .border(
                                    width = if (isSelected) 2.5.dp else 1.5.dp,
                                    color = if (isSelected) Color.White else ctrlColor,
                                    shape = CircleShape
                                )
                                .clickable { selectedControlId = ctrl.id }
                                .pointerInput(ctrl.id, canvasW, canvasH) {
                                    detectDragGestures(
                                        onDragStart = { selectedControlId = ctrl.id }
                                    ) { change, dragAmount ->
                                        change.consume()
                                        workingControls = workingControls.map { item ->
                                            if (item.id == ctrl.id) {
                                                val nx = (item.xPercent + dragAmount.x / canvasW).coerceIn(0.05f, 0.95f)
                                                val ny = (item.yPercent + dragAmount.y / canvasH).coerceIn(0.06f, 0.94f)
                                                item.copy(xPercent = nx, yPercent = ny)
                                            } else {
                                                item
                                            }
                                        }
                                    }
                                }
                                .testTag("mapping_node_${ctrl.id}")
                        ) {
                            Text(
                                text = ctrl.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Clip
                            )
                        }
                    }
                }

                if (selectedControl != null) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF0A111A),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, Color(0xFF1E2D3D), RoundedCornerShape(14.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "Controle: ${selectedControl.label}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                    Text(
                                        text = "Posição X: ${(selectedControl.xPercent * 100f).roundToInt()}% • Y: ${(selectedControl.yPercent * 100f).roundToInt()}% • Tam: ${(selectedControl.sizePercent * 100f).roundToInt()}%",
                                        style = ZayonMonoStyles.metricSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                if (workingControls.size > 1) {
                                    IconButton(
                                        onClick = {
                                            workingControls = workingControls.filterNot { it.id == selectedControl.id }
                                            selectedControlId = workingControls.firstOrNull()?.id.orEmpty()
                                        }
                                    ) {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = "Remover controle",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Tamanho do controle", style = MaterialTheme.typography.bodySmall, color = Color.White)
                                Text(
                                    text = "${(selectedControl.sizePercent * 100f).roundToInt()}%",
                                    style = ZayonMonoStyles.metricSmall,
                                    color = ZayonEmerald
                                )
                            }
                            Slider(
                                value = selectedControl.sizePercent.coerceIn(0.06f, 0.24f),
                                onValueChange = { newSize ->
                                    workingControls = workingControls.map {
                                        if (it.id == selectedControl.id) it.copy(sizePercent = newSize.coerceIn(0.06f, 0.24f)) else it
                                    }
                                },
                                valueRange = 0.06f..0.24f,
                                modifier = Modifier.testTag("mapping_control_size_slider")
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            scope.launch {
                                val updated = activeProfile.copy(controls = workingControls)
                                preferencesRepository.upsertTouchMappingProfile(updated, setActive = true)
                                onShowMessage("Mapeamento '${updated.name}' salvo em % da tela.")
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1.3f)
                            .height(48.dp)
                            .testTag("mapping_save_btn")
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Salvar Ajustes", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = {
                            workingControls = TouchMappingProfile.defaultControls()
                            selectedControlId = workingControls.first().id
                            onShowMessage("Posições restauradas para o padrão (salve para confirmar).")
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(0.9f)
                            .height(48.dp)
                            .testTag("mapping_reset_btn")
                    ) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Padrão")
                    }
                }
            }
        }
    }

    if (showNewProfileDialog) {
        AlertDialog(
            onDismissRequest = { showNewProfileDialog = false },
            title = { Text("Novo Perfil de Mapeamento") },
            text = {
                OutlinedTextField(
                    value = newProfileName,
                    onValueChange = { newProfileName = it },
                    label = { Text("Nome do mapeamento") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = newProfileName.trim().ifBlank { "HUD #${profiles.size + 1}" }
                        val created = TouchMappingProfile(
                            id = "map_${UUID.randomUUID().toString().take(8)}",
                            name = trimmed,
                            controls = workingControls
                        )
                        newProfileName = ""
                        showNewProfileDialog = false
                        scope.launch {
                            preferencesRepository.upsertTouchMappingProfile(created, setActive = true)
                            onShowMessage("Perfil '$trimmed' criado.")
                        }
                    }
                ) {
                    Text("Criar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewProfileDialog = false }) { Text("Cancelar") }
            }
        )
    }

    if (showAddControlDialog) {
        AlertDialog(
            onDismissRequest = { showAddControlDialog = false },
            title = { Text("Adicionar Botão ao HUD") },
            text = {
                OutlinedTextField(
                    value = newControlLabel,
                    onValueChange = { newControlLabel = it },
                    label = { Text("Nome (ex: Granada, Trocar, Kit)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val label = newControlLabel.trim().ifBlank { "Botão ${workingControls.size + 1}" }
                        val node = TouchMappingControl(
                            id = "btn_${UUID.randomUUID().toString().take(6)}",
                            label = label,
                            xPercent = 0.50f,
                            yPercent = 0.50f,
                            sizePercent = 0.11f,
                            colorHex = 0xFF38BDF8L
                        )
                        workingControls = workingControls + node
                        selectedControlId = node.id
                        newControlLabel = ""
                        showAddControlDialog = false
                    }
                ) {
                    Text("Adicionar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddControlDialog = false }) { Text("Cancelar") }
            }
        )
    }
}

private data class LiveTouchPointer(
    val id: Long,
    val x: Float,
    val y: Float,
    val normX: Float,
    val normY: Float
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TouchTestTab(
    extraSensiPad: @Composable () -> Unit
) {
    val activePointers = remember { mutableStateMapOf<Long, LiveTouchPointer>() }
    val trailPoints = remember { mutableStateListOf<Offset>() }
    var lastX by remember { mutableStateOf(0f) }
    var lastY by remember { mutableStateOf(0f) }
    var lastNormX by remember { mutableStateOf(0f) }
    var lastNormY by remember { mutableStateOf(0f) }
    var peakTouches by remember { mutableIntStateOf(0) }
    var lastEventMs by remember { mutableLongStateOf(0L) }
    var estimatedHz by remember { mutableIntStateOf(0) }
    var eventCount by remember { mutableIntStateOf(0) }

    val primary = MaterialTheme.colorScheme.primary

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, Color(0xFF203042), RoundedCornerShape(22.dp))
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.TouchApp, contentDescription = null, tint = primary)
                        Column {
                            Text(
                                text = "Teste de Toque Multitouch",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = "Toque com um ou mais dedos para medir coordenadas e resposta",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            activePointers.clear()
                            trailPoints.clear()
                            peakTouches = 0
                            estimatedHz = 0
                            eventCount = 0
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.height(36.dp)
                    ) {
                        Text("Limpar", style = MaterialTheme.typography.labelMedium)
                    }
                }

                // Live readout badges
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TouchMetricChip("X / Y", "${lastX.roundToInt()} / ${lastY.roundToInt()} px", Modifier.weight(1f))
                    TouchMetricChip("% TELA", "${(lastNormX * 100).roundToInt()}% / ${(lastNormY * 100).roundToInt()}%", Modifier.weight(1f))
                    TouchMetricChip("DEDOS", "${activePointers.size} (Máx $peakTouches)", Modifier.weight(1f))
                    TouchMetricChip("RESPOSTA", if (estimatedHz > 0) "$estimatedHz Hz" else "--", Modifier.weight(1f))
                }

                // Interactive Multitouch Area
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(250.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF05080D))
                        .border(
                            1.dp,
                            if (activePointers.isNotEmpty()) ZayonEmerald.copy(alpha = 0.65f) else Color(0xFF1F3347),
                            RoundedCornerShape(16.dp)
                        )
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val nowNs = System.nanoTime()
                                    val nowMs = nowNs / 1_000_000L
                                    if (lastEventMs > 0L) {
                                        val deltaMs = (nowMs - lastEventMs).coerceAtLeast(1L)
                                        if (deltaMs <= 120L) {
                                            estimatedHz = (1000L / deltaMs).toInt().coerceIn(30, 1000)
                                        }
                                    }
                                    lastEventMs = nowMs
                                    eventCount++

                                    val w = size.width.toFloat().coerceAtLeast(1f)
                                    val h = size.height.toFloat().coerceAtLeast(1f)

                                    event.changes.forEach { change ->
                                        val pid = change.id.value
                                        if (change.pressed) {
                                            val px = change.position.x.coerceIn(0f, w)
                                            val py = change.position.y.coerceIn(0f, h)
                                            val pt = LiveTouchPointer(
                                                id = pid,
                                                x = px,
                                                y = py,
                                                normX = px / w,
                                                normY = py / h
                                            )
                                            activePointers[pid] = pt
                                            lastX = px
                                            lastY = py
                                            lastNormX = pt.normX
                                            lastNormY = pt.normY
                                            trailPoints.add(Offset(px, py))
                                            if (trailPoints.size > 90) {
                                                trailPoints.removeAt(0)
                                            }
                                        } else {
                                            activePointers.remove(pid)
                                        }
                                        change.consume()
                                    }
                                    if (activePointers.size > peakTouches) {
                                        peakTouches = activePointers.size
                                    }
                                    if (event.changes.none { it.pressed }) break
                                }
                            }
                        }
                        .testTag("touch_multitouch_test_pad")
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val gridStep = 40.dp.toPx()
                        var gx = gridStep
                        while (gx < size.width) {
                            drawLine(Color(0xFF101A24), Offset(gx, 0f), Offset(gx, size.height), strokeWidth = 1f)
                            gx += gridStep
                        }
                        var gy = gridStep
                        while (gy < size.height) {
                            drawLine(Color(0xFF101A24), Offset(0f, gy), Offset(size.width, gy), strokeWidth = 1f)
                            gy += gridStep
                        }

                        if (trailPoints.size > 1) {
                            for (i in 1 until trailPoints.size) {
                                val p1 = trailPoints[i - 1]
                                val p2 = trailPoints[i]
                                if (kotlin.math.hypot(p2.x - p1.x, p2.y - p1.y) < 180f) {
                                    drawLine(
                                        color = primary.copy(alpha = 0.45f),
                                        start = p1,
                                        end = p2,
                                        strokeWidth = 2.5.dp.toPx()
                                    )
                                }
                            }
                        }

                        val colors = listOf(Color(0xFF38BDF8), Color(0xFF00FF9D), Color(0xFFFBBF24), Color(0xFFF472B6), Color(0xFF818CF8))
                        activePointers.values.forEachIndexed { idx, pointer ->
                            val color = colors[idx % colors.size]
                            drawLine(color.copy(alpha = 0.35f), Offset(pointer.x, 0f), Offset(pointer.x, size.height), strokeWidth = 1.dp.toPx())
                            drawLine(color.copy(alpha = 0.35f), Offset(0f, pointer.y), Offset(size.width, pointer.y), strokeWidth = 1.dp.toPx())
                            drawCircle(color.copy(alpha = 0.24f), radius = 26.dp.toPx(), center = Offset(pointer.x, pointer.y))
                            drawCircle(color, radius = 8.dp.toPx(), center = Offset(pointer.x, pointer.y))
                        }
                    }

                    if (activePointers.isEmpty()) {
                        Text(
                            text = "Toque ou arraste aqui para testar múltiplos pontos",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }
                }

                if (activePointers.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        activePointers.values.forEach { pt ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFF0B141E),
                                modifier = Modifier.border(1.dp, ZayonEmerald.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                            ) {
                                Text(
                                    text = "ID#${pt.id}: (${pt.x.roundToInt()}, ${pt.y.roundToInt()})",
                                    style = ZayonMonoStyles.metricSmall,
                                    color = ZayonEmerald,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Keep existing Sensi + Drag curve test pad inside Teste de Toque
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, Color(0xFF203042), RoundedCornerShape(22.dp))
        ) {
            Box(modifier = Modifier.padding(16.dp)) {
                extraSensiPad()
            }
        }
    }
}

@Composable
private fun TouchMetricChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFF0A111A),
        modifier = modifier.border(1.dp, Color(0xFF1D2C3D), RoundedCornerShape(10.dp))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = ZayonMonoStyles.metricSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 10.sp
            )
            Text(
                text = value,
                style = ZayonMonoStyles.metricSmall,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

data class TouchscreenDiagnosticSnapshot(
    val deviceName: String,
    val deviceId: Int,
    val axisXMax: Float,
    val axisYMax: Float,
    val supportsPressure: Boolean,
    val supportsTouchMajor: Boolean,
    val supportsMultiTouch: Boolean,
    val screenWidthPx: Int,
    val screenHeightPx: Int,
    val densityDpi: Int,
    val densityScale: Float,
    val refreshRateHz: Int,
    val supportedRatesHz: List<Int>
)

fun collectTouchDiagnostic(context: Context): TouchscreenDiagnosticSnapshot {
    val metrics = context.resources.displayMetrics
    val telemetry = DeviceTelemetryEngine(context).snapshot()
    val inputManager = context.getSystemService(InputManager::class.java)
    var name = "Touchscreen Padrão"
    var devId = -1
    var xMax = metrics.widthPixels.toFloat()
    var yMax = metrics.heightPixels.toFloat()
    var hasPressure = false
    var hasMajor = false
    val hasMultiTouch = context.packageManager.hasSystemFeature("android.hardware.touchscreen.multitouch")

    if (inputManager != null) {
        for (id in inputManager.inputDeviceIds) {
            val dev = runCatching { inputManager.getInputDevice(id) }.getOrNull() ?: continue
            if (dev.supportsSource(InputDevice.SOURCE_TOUCHSCREEN)) {
                name = dev.name.ifBlank { "Touchscreen #$id" }
                devId = dev.id
                dev.getMotionRange(MotionEvent.AXIS_X, InputDevice.SOURCE_TOUCHSCREEN)?.let { xMax = it.max }
                dev.getMotionRange(MotionEvent.AXIS_Y, InputDevice.SOURCE_TOUCHSCREEN)?.let { yMax = it.max }
                hasPressure = dev.getMotionRange(MotionEvent.AXIS_PRESSURE, InputDevice.SOURCE_TOUCHSCREEN) != null
                hasMajor = dev.getMotionRange(MotionEvent.AXIS_TOUCH_MAJOR, InputDevice.SOURCE_TOUCHSCREEN) != null
                break
            }
        }
    }

    return TouchscreenDiagnosticSnapshot(
        deviceName = name,
        deviceId = devId,
        axisXMax = xMax,
        axisYMax = yMax,
        supportsPressure = hasPressure,
        supportsTouchMajor = hasMajor,
        supportsMultiTouch = hasMultiTouch,
        screenWidthPx = metrics.widthPixels,
        screenHeightPx = metrics.heightPixels,
        densityDpi = metrics.densityDpi,
        densityScale = metrics.density,
        refreshRateHz = telemetry.displayRefreshRateHz,
        supportedRatesHz = telemetry.supportedRefreshRatesHz
    )
}

@Composable
fun TouchFixDiagnosticsCard(
    touchApiInfo: TouchDeviceApiInfo,
    shizukuReady: Boolean,
    accessibilityReady: Boolean
) {
    val context = LocalContext.current
    var snapshot by remember { mutableStateOf(collectTouchDiagnostic(context)) }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, Color(0xFF203042), RoundedCornerShape(22.dp))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Sensors, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text(
                            text = "Diagnóstico & Tela (Fix Touch)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "Verificação real de entrada touchscreen e métricas do painel",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                TextButton(
                    onClick = { snapshot = collectTouchDiagnostic(context) },
                    modifier = Modifier.testTag("fix_touch_recheck_btn")
                ) {
                    Text("Verificar")
                }
            }

            // Verification rows
            DiagnosticCheckRow("Controlador Touchscreen", "${snapshot.deviceName} (#${snapshot.deviceId})", snapshot.deviceId >= 0)
            DiagnosticCheckRow("Multitouch Hardware", if (snapshot.supportsMultiTouch) "Suportado" else "Básico", snapshot.supportsMultiTouch)
            DiagnosticCheckRow("Eixos X/Y & Pressão", "${snapshot.axisXMax.roundToInt()}×${snapshot.axisYMax.roundToInt()} • Pressão: ${if (snapshot.supportsPressure) "Sim" else "Não"}", true)
            DiagnosticCheckRow("Via de Calibração (API)", touchApiInfo.activeBackendLabel, shizukuReady || accessibilityReady)

            // Display information panel
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF09111A),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, Color(0xFF1E2D3D), RoundedCornerShape(14.dp))
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.Smartphone, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(16.dp))
                        Text("Informações sobre a Tela", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TouchMetricChip("RESOLUÇÃO", "${snapshot.screenWidthPx}×${snapshot.screenHeightPx}", Modifier.weight(1f))
                        TouchMetricChip("DPI", "${snapshot.densityDpi} (${String.format("%.2fx", snapshot.densityScale)})", Modifier.weight(1f))
                        TouchMetricChip("TAXA ATUAL", "${snapshot.refreshRateHz} Hz", Modifier.weight(0.9f))
                    }
                    if (snapshot.supportedRatesHz.isNotEmpty()) {
                        Text(
                            text = "Modos suportados: ${snapshot.supportedRatesHz.joinToString(" / ") { "${it}Hz" }}",
                            style = ZayonMonoStyles.metricSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagnosticCheckRow(
    title: String,
    detail: String,
    ok: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = Color.White)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(
            imageVector = Icons.Rounded.CheckCircle,
            contentDescription = if (ok) "OK" else "Pendente",
            tint = if (ok) ZayonEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
    }
}
