package com.example.ui.screens.profile

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.PreferencesRepository
import com.example.data.model.AudioPresetType
import com.example.data.model.TexturaLeveConfig
import com.example.data.model.TextureDetailLevel
import com.example.data.model.NexoraProfileExportBundle
import com.example.data.model.NexoraSavedProfile
import com.example.overlay.FloatingOverlayBus
import com.example.overlay.TouchAreaMode
import com.example.shizuku.ShizukuStatus
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ThermalAmber
import com.example.ui.theme.NexoraEmerald
import com.example.ui.theme.NexoraMonoStyles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VisualTokenStatusCard(
    tokenId: String,
    shizukuStatus: ShizukuStatus,
    onRotateToken: () -> Unit
) {
    val pulseTransition = rememberInfiniteTransition(label = "token_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500),
            repeatMode = RepeatMode.Reverse
        ),
        label = "token_pulse_alpha"
    )

    val connectionText = when {
        shizukuStatus.isReady && shizukuStatus.isServiceBound -> "Conectado • Serviço Vinculado"
        shizukuStatus.isReady -> "Autorizado • Shizuku Ativo"
        shizukuStatus.isBinderAlive -> "Binder Ativo • Sem Permissão"
        shizukuStatus.isShizukuInstalled -> "Instalado • Aguardando Início"
        else -> "Desconectado • Modo Local"
    }
    val activityText = if (shizukuStatus.isReady) "Em operação" else "Em espera"
    val accentColor = if (shizukuStatus.isReady) NexoraEmerald else ElectricCyan

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color(0xFF10121C),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, Color(0xFF1E2D3F), RoundedCornerShape(22.dp))
            .testTag("profile_visual_token_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Visual animated indicator ring
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(54.dp)
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val c = Offset(size.width / 2f, size.height / 2f)
                        val r = size.minDimension / 2f
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(accentColor.copy(alpha = pulseAlpha * 0.45f), Color.Transparent),
                                center = c,
                                radius = r
                            ),
                            radius = r,
                            center = c
                        )
                        drawCircle(
                            color = accentColor.copy(alpha = if (shizukuStatus.isReady) 0.9f else 0.45f),
                            radius = r * 0.72f,
                            center = c,
                            style = Stroke(width = 2.dp.toPx())
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.QrCode2,
                        contentDescription = "Token Visual",
                        tint = accentColor,
                        modifier = Modifier.size(24.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "TOKEN VISUAL",
                        style = NexoraMonoStyles.metricSmall,
                        color = MaterialTheme.colorScheme.primary,
                        letterSpacing = 1.6.sp
                    )
                    Text(
                        text = tokenId.ifBlank { "ZYN-0000-0000" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = "Identificador visual local (sem credenciais)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                IconButton(
                    onClick = onRotateToken,
                    modifier = Modifier.testTag("rotate_visual_token_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Atualizar ID visual",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF09131F),
                    modifier = Modifier
                        .weight(1f)
                        .border(1.dp, Color(0xFF1A2B3D), RoundedCornerShape(12.dp))
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Conexão", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(connectionText, style = NexoraMonoStyles.metricSmall, color = accentColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF09131F),
                    modifier = Modifier
                        .weight(0.75f)
                        .border(1.dp, Color(0xFF1A2B3D), RoundedCornerShape(12.dp))
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Atividade", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(activityText, style = NexoraMonoStyles.metricSmall, color = if (shizukuStatus.isReady) NexoraEmerald else ThermalAmber)
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IntegrationChip("Shizuku Binder", shizukuStatus.isBinderAlive)
                IntegrationChip("Permissão API", shizukuStatus.hasPermission)
                IntegrationChip("Serviço Priv.", shizukuStatus.isServiceBound)
                IntegrationChip(shizukuStatus.uidLabel, shizukuStatus.isReady)
            }
        }
    }
}

@Composable
private fun IntegrationChip(label: String, active: Boolean) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (active) NexoraEmerald.copy(alpha = 0.14f) else Color(0xFF111923),
        modifier = Modifier.border(
            1.dp,
            if (active) NexoraEmerald.copy(alpha = 0.45f) else Color(0xFF343650),
            RoundedCornerShape(10.dp)
        )
    ) {
        Text(
            text = if (active) "● $label" else "○ $label",
            style = NexoraMonoStyles.metricSmall,
            color = if (active) NexoraEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
        )
    }
}

@Composable
fun SavedProfilesManagerCard(
    savedProfiles: List<NexoraSavedProfile>,
    activeProfileId: String,
    prefs: PreferencesRepository,
    onFeedback: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showCreateDialog by remember { mutableStateOf(false) }
    var newProfileName by remember { mutableStateOf("") }

    val json = remember {
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            prettyPrint = true
        }
    }

    suspend fun snapshotCurrentAsProfile(id: String, name: String): NexoraSavedProfile {
        val bus = FloatingOverlayBus.state.value
        val gpuCfg = prefs.gpuOptimizationConfig.first()
        return NexoraSavedProfile(
            id = id,
            name = name.trim(),
            createdAt = System.currentTimeMillis(),
            sensiX = bus.sensiX,
            sensiY = bus.sensiY,
            touchBoost = bus.touchBoostEnabled,
            dragBoostEnabled = bus.dragBoostEnabled,
            dragPercent = bus.dragPercent,
            dragCircleSizeDp = bus.dragCircleSizeDp,
            dragCircleOpacity = bus.dragCircleOpacity,
            touchAreaMode = bus.touchAreaMode.name,
            performanceMode = bus.performanceMode,
            reducedGraphicsScale = bus.reducedGraphicsScale,
            texturaCrispPixels = bus.texturaCrispPixels,
            texturaSteppedDistance = bus.texturaSteppedDistance,
            texturaPreserveSensiAndHud = bus.texturaPreserveSensiAndHud,
            texturaForceGpu = bus.texturaForceGpu,
            gpuTextureQuality = gpuCfg.textureQuality,
            audioPresetLabel = bus.audioPresetLabel
        )
    }

    suspend fun applySavedProfile(profile: NexoraSavedProfile) {
        val areaMode = runCatching { TouchAreaMode.valueOf(profile.touchAreaMode) }.getOrDefault(TouchAreaMode.FULL_SCREEN)
        val detail = TextureDetailLevel.fromScalePct((profile.reducedGraphicsScale * 100f).roundToInt())
        val audioPreset = AudioPresetType.entries.firstOrNull { it.label == profile.audioPresetLabel }
            ?: AudioPresetType.FOOTSTEPS

        FloatingOverlayBus.update { cur ->
            cur.copy(
                sensiX = profile.sensiX,
                sensiY = profile.sensiY,
                touchBoostEnabled = profile.touchBoost,
                dragBoostEnabled = profile.dragBoostEnabled,
                dragPercent = profile.dragPercent,
                dragBoostIntensity = 1.0f + (profile.dragPercent.coerceIn(0, 100) / 100f) * 2.0f,
                dragCircleSizeDp = profile.dragCircleSizeDp,
                dragCircleOpacity = profile.dragCircleOpacity,
                touchAreaMode = areaMode,
                performanceMode = profile.performanceMode,
                reducedGraphicsScale = profile.reducedGraphicsScale,
                texturaCrispPixels = profile.texturaCrispPixels,
                texturaSteppedDistance = profile.texturaSteppedDistance,
                texturaPreserveSensiAndHud = profile.texturaPreserveSensiAndHud,
                texturaForceGpu = profile.texturaForceGpu,
                audioPresetLabel = audioPreset.label
            )
        }
        prefs.setSensiXY(profile.sensiX, profile.sensiY)
        prefs.setDragPanelConfig(
            enabled = profile.dragBoostEnabled,
            dragPercent = profile.dragPercent,
            circleSizeDp = profile.dragCircleSizeDp,
            circleOpacity = profile.dragCircleOpacity
        )
        prefs.setTouchAreaMode(areaMode)
        prefs.setTexturaLeveConfig(
            TexturaLeveConfig(
                enabled = detail != TextureDetailLevel.ORIGINAL || profile.texturaForceGpu,
                detailLevel = detail,
                crispPixels = profile.texturaCrispPixels,
                steppedDistance = profile.texturaSteppedDistance,
                preserveSensiAndHud = profile.texturaPreserveSensiAndHud,
                forceGpuDriver = profile.texturaForceGpu
            )
        )
        val gpuCur = prefs.gpuOptimizationConfig.first()
        prefs.setGpuOptimizationConfig(gpuCur.copy(textureQuality = profile.gpuTextureQuality, performanceMode = profile.performanceMode))
        prefs.setAudioPreset(audioPreset, audioPreset.bandLevels)
        prefs.setActiveSavedProfileId(profile.id)
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        val bundle = NexoraProfileExportBundle(
                            exportedAt = System.currentTimeMillis(),
                            profiles = savedProfiles
                        )
                        val text = json.encodeToString(bundle)
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(text.toByteArray(Charsets.UTF_8))
                        } ?: return@runCatching false
                        true
                    }.getOrDefault(false)
                }
                onFeedback(if (ok) "Perfis exportados com sucesso." else "Falha ao exportar perfis.")
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val imported = withContext(Dispatchers.IO) {
                    runCatching {
                        val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                            ?: return@runCatching emptyList()
                        runCatching {
                            json.decodeFromString<NexoraProfileExportBundle>(raw).profiles
                        }.getOrElse {
                            json.decodeFromString<List<NexoraSavedProfile>>(raw)
                        }
                    }.getOrDefault(emptyList())
                }
                if (imported.isNotEmpty()) {
                    prefs.mergeImportedProfiles(imported)
                    onFeedback("${imported.size} perfil(is) importado(s).")
                } else {
                    onFeedback("Arquivo JSON inválido ou sem perfis.")
                }
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color(0xFF10121C),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, Color(0xFF1E2D3F), RoundedCornerShape(22.dp))
            .testTag("profile_saved_profiles_card")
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "PERFIS SALVOS",
                        style = NexoraMonoStyles.metricSmall,
                        color = MaterialTheme.colorScheme.primary,
                        letterSpacing = 1.6.sp
                    )
                    Text(
                        text = "Configurações individuais por perfil",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
                Button(
                    onClick = {
                        newProfileName = "Perfil ${savedProfiles.size + 1}"
                        showCreateDialog = true
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.testTag("create_profile_btn")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Criar")
                }
            }

            if (savedProfiles.isEmpty()) {
                Text(
                    text = "Nenhum perfil criado ainda. Toque em Criar para salvar suas configurações atuais de Sensi, Drag, GPU e Toque.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    savedProfiles.forEach { prof ->
                        val isActive = prof.id == activeProfileId
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (isActive) Color(0xFF11263B) else Color(0xFF090E14),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .border(
                                    1.dp,
                                    if (isActive) MaterialTheme.colorScheme.primary else Color(0xFF1B2838),
                                    RoundedCornerShape(16.dp)
                                )
                                .clickable {
                                    scope.launch {
                                        applySavedProfile(prof)
                                        onFeedback("Perfil \"${prof.name}\" aplicado.")
                                    }
                                }
                                .testTag("saved_profile_item_${prof.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (isActive) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = "Perfil ativo",
                                        tint = NexoraEmerald,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = prof.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Sensi X:${String.format("%.2f", prof.sensiX)} Y:${String.format("%.2f", prof.sensiY)} • Drag ${prof.dragPercent}% • ${prof.performanceMode}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        scope.launch {
                                            val updated = snapshotCurrentAsProfile(prof.id, prof.name)
                                            prefs.upsertSavedProfile(updated, setActive = true)
                                            onFeedback("Configurações salvas em \"${prof.name}\".")
                                        }
                                    },
                                    modifier = Modifier.testTag("update_profile_${prof.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Save,
                                        contentDescription = "Atualizar perfil ${prof.name}",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        scope.launch {
                                            prefs.deleteSavedProfile(prof.id)
                                            onFeedback("Perfil \"${prof.name}\" removido.")
                                        }
                                    },
                                    modifier = Modifier.testTag("delete_profile_${prof.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Excluir perfil ${prof.name}",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("import_profiles_btn")
                ) {
                    Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Importar")
                }
                OutlinedButton(
                    onClick = {
                        if (savedProfiles.isEmpty()) {
                            onFeedback("Crie pelo menos um perfil antes de exportar.")
                        } else {
                            exportLauncher.launch("nexora-perfis.json")
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("export_profiles_btn")
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Exportar")
                }
            }
        }
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("Novo Perfil Nexora") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Salva suas configurações atuais de Sensi X/Y, Drag, GPU, Textura e Áudio de forma individual.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = newProfileName,
                        onValueChange = { newProfileName = it },
                        label = { Text("Nome do perfil") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("new_profile_name_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cleanName = newProfileName.trim().ifBlank { "Perfil Nexora" }
                        showCreateDialog = false
                        scope.launch {
                            val profile = snapshotCurrentAsProfile(UUID.randomUUID().toString(), cleanName)
                            prefs.upsertSavedProfile(profile, setActive = true)
                            onFeedback("Perfil \"$cleanName\" criado e salvo.")
                        }
                    }
                ) {
                    Text("Salvar Perfil")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}
