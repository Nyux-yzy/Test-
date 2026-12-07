package com.example.ui.screens.profile

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.PreferencesRepository
import com.example.shizuku.ShizukuBridge
import com.example.ui.components.WhiteCircleArrowButton
import com.example.ui.components.NexoraHeroBlueSurface
import com.example.ui.screens.system.SystemViewModel
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ThermalAmber
import com.example.ui.theme.NexoraEmerald
import com.example.ui.theme.NexoraMonoStyles
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun NexoraProfileScreen(
    viewModel: SystemViewModel,
    onOpenSystemSettings: () -> Unit,
    onOpenSetup: () -> Unit,
    onOpenAudioHud: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val shizukuStatus by ShizukuBridge.status.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val prefs = remember(context) { PreferencesRepository(context.applicationContext) }
    val savedProfiles by prefs.savedProfiles.collectAsStateWithLifecycle(initialValue = emptyList())
    val activeSavedProfileId by prefs.activeSavedProfileId.collectAsStateWithLifecycle(initialValue = "")
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val sessionSeconds = state.shizukuActiveSeconds
    val sessionFormatted = remember(sessionSeconds) {
        val h = sessionSeconds / 3600
        val m = (sessionSeconds % 3600) / 60
        val s = sessionSeconds % 60
        String.format("%02d:%02d:%02d", h, m, s)
    }

    val telemetry = state.telemetry
    val freeRamRatio = if (telemetry.ramTotalMb > 0) {
        telemetry.ramAvailableMb.toFloat() / telemetry.ramTotalMb.toFloat()
    } else 0.5f

    val perfScore = remember(telemetry, shizukuStatus.isReady, state.isIgnoringBatteryOptimization) {
        var score = 58
        if (shizukuStatus.isReady) score += 20
        if (state.isIgnoringBatteryOptimization) score += 8
        if (telemetry.batteryTempCelsius < 38f) score += 6
        if (freeRamRatio >= 0.35f) score += 8 else if (freeRamRatio >= 0.22f) score += 4
        score.coerceIn(35, 100)
    }
    val level = when {
        perfScore >= 88 -> 3
        perfScore >= 72 -> 2
        else -> 1
    }
    val storageUsedPct = if (telemetry.storageTotalGb > 0f) {
        (((telemetry.storageTotalGb - telemetry.storageFreeGb) / telemetry.storageTotalGb) * 100f)
            .roundToInt()
            .coerceIn(1, 99)
    } else 16

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Header: "Perfil" + Settings Gear
        item(key = "profile_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Perfil",
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )

                Surface(
                    onClick = onOpenSystemSettings,
                    shape = CircleShape,
                    color = Color(0xFF151827),
                    modifier = Modifier
                        .size(46.dp)
                        .border(1.dp, Color(0xFF343650), CircleShape)
                        .testTag("profile_settings_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Configurações do Sistema",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        // Centered Glowing Avatar Orb + Status Badge + Configure Permissions Pill
        item(key = "profile_orb_status") {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(116.dp)
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val r = size.minDimension / 2f
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    ElectricCyan.copy(alpha = 0.25f),
                                    Color.Transparent
                                ),
                                center = center,
                                radius = r
                            ),
                            radius = r,
                            center = center
                        )
                        drawCircle(
                            color = Color(0xFF151827),
                            radius = r * 0.80f,
                            center = center
                        )
                        drawCircle(
                            color = Color(0xFF2B4157),
                            radius = r * 0.80f,
                            center = center,
                            style = Stroke(width = 1.5.dp.toPx())
                        )
                        drawCircle(
                            color = ElectricCyan.copy(alpha = 0.45f),
                            radius = r * 0.60f,
                            center = center,
                            style = Stroke(
                                width = 1.2.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                            )
                        )
                    }
                    Icon(
                        imageVector = Icons.Outlined.Person,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(34.dp)
                    )
                }

                // Segmented ticks under orb
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(7) { idx ->
                        Box(
                            modifier = Modifier
                                .width(14.dp)
                                .height(3.dp)
                                .clip(CircleShape)
                                .background(
                                    if (idx < (perfScore / 15)) MaterialTheme.colorScheme.primary
                                    else Color(0xFF263344)
                                )
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF0E1F2D),
                        modifier = Modifier.border(
                            1.dp,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                            RoundedCornerShape(14.dp)
                        )
                    ) {
                        Text(
                            text = if (shizukuStatus.isReady) "SHIZUKU-NEXT" else "MODO PADRÃO",
                            style = NexoraMonoStyles.metricSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                    Text(
                        text = if (shizukuStatus.isReady) "Shizuku: Ativo" else "Shizuku: Inativo",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (shizukuStatus.isReady) NexoraEmerald else ThermalAmber
                    )
                }

                Surface(
                    onClick = onOpenSetup,
                    shape = RoundedCornerShape(24.dp),
                    color = Color(0xFF1A150E),
                    modifier = Modifier
                        .border(1.dp, ThermalAmber.copy(alpha = 0.45f), RoundedCornerShape(24.dp))
                        .testTag("profile_permissions_cta")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VerifiedUser,
                            contentDescription = null,
                            tint = ThermalAmber,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "PERMISSÕES & SHIZUKU-NEXT",
                            style = NexoraMonoStyles.metricSmall,
                            color = ThermalAmber,
                            letterSpacing = 1.2.sp
                        )
                    }
                }
            }
        }

        // Blue Gradient "Acesso Nexora" Card matching Screenshot 1
        item(key = "acesso_nexora_card") {
            NexoraHeroBlueSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        when {
                            shizukuStatus.isReady -> onOpenSetup()
                            shizukuStatus.isBinderAlive -> ShizukuBridge.requestPermission()
                            shizukuStatus.isShizukuInstalled -> ShizukuBridge.openShizukuApp(context)
                            else -> ShizukuBridge.openShizukuNextDownload(context)
                        }
                    }
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF1A3852))
                                .border(1.dp, Color(0xFF2D5375), RoundedCornerShape(14.dp))
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Security,
                                contentDescription = null,
                                tint = if (shizukuStatus.isReady) NexoraEmerald else MaterialTheme.colorScheme.primary
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Acesso Nexora",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = when {
                                    shizukuStatus.isReady -> "Ativo • Shizuku-Next • ${telemetry.networkTypeLabel}"
                                    shizukuStatus.isBinderAlive -> "Shizuku-Next pronto • Toque para autorizar"
                                    shizukuStatus.isShizukuInstalled -> "Inicie o Shizuku-Next para Sensi 5x & GPU"
                                    else -> "Instalar Shizuku-Next • ${telemetry.networkTypeLabel}"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (shizukuStatus.isReady) NexoraEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        WhiteCircleArrowButton(
                            onClick = {
                                when {
                                    shizukuStatus.isReady -> onOpenSetup()
                                    shizukuStatus.isBinderAlive -> ShizukuBridge.requestPermission()
                                    shizukuStatus.isShizukuInstalled -> ShizukuBridge.openShizukuApp(context)
                                    else -> ShizukuBridge.openShizukuNextDownload(context)
                                }
                            },
                            contentDescription = "Gerenciar Shizuku-Next",
                            testTag = "profile_acesso_arrow"
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Sessão de acesso (Shizuku)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = if (shizukuStatus.isReady) "Shizuku Ativo • contando em tempo real" else "Shizuku Inativo • contador pausado",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (shizukuStatus.isReady) NexoraEmerald else ThermalAmber
                            )
                        }
                        Text(
                            text = sessionFormatted,
                            style = NexoraMonoStyles.metricSmall,
                            color = if (shizukuStatus.isReady) NexoraEmerald else Color.White,
                            modifier = Modifier.testTag("profile_shizuku_session_timer")
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Nível",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "LV $level",
                                style = NexoraMonoStyles.metricSmall,
                                color = Color.White
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            (1..3).forEach { idx ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(4.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (idx <= level) MaterialTheme.colorScheme.primary
                                            else Color(0xFF1F364C)
                                        )
                                )
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Pontuação de desempenho",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "$perfScore / 100",
                                style = NexoraMonoStyles.metricSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF1A3044))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(perfScore / 100f)
                                    .height(6.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(
                                                MaterialTheme.colorScheme.secondary,
                                                MaterialTheme.colorScheme.primary
                                            )
                                        )
                                    )
                            )
                        }
                    }
                }
            }
        }

        // Token Visual & Perfis Salvos (Áreas 1 e 3)
        item(key = "profile_visual_token") {
            VisualTokenStatusCard(
                tokenId = state.visualTokenId,
                shizukuStatus = shizukuStatus,
                onRotateToken = {
                    viewModel.rotateVisualToken()
                    scope.launch { snackbarHostState.showSnackbar("Identificador visual atualizado.") }
                }
            )
        }

        item(key = "profile_saved_profiles") {
            SavedProfilesManagerCard(
                savedProfiles = savedProfiles,
                activeProfileId = activeSavedProfileId,
                prefs = prefs,
                onFeedback = { msg ->
                    scope.launch { snackbarHostState.showSnackbar(msg) }
                }
            )
        }

        // "Monitoramento em tempo real" + Bento Cards matching Screenshot 1
        item(key = "realtime_monitoring_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Monitoramento em tempo real",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF151827),
                    modifier = Modifier.border(1.dp, Color(0xFF1E2B3B), RoundedCornerShape(14.dp))
                ) {
                    Text(
                        text = Build.MODEL.take(14),
                        style = NexoraMonoStyles.metricSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }

        item(key = "bento_monitoring_grid") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Tall Left RAM + CPU Capsule Bar Card
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = Color(0xFF10121C),
                    modifier = Modifier
                        .weight(0.95f)
                        .fillMaxHeight()
                        .border(1.dp, Color(0xFF1A2533), RoundedCornerShape(22.dp))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.fillMaxHeight(),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Memory,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column {
                                Text(
                                    text = "RAM",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "${telemetry.ramUsagePercent}%",
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Text(
                                    text = "CPU ${telemetry.cpuLoadPercent}%",
                                    style = NexoraMonoStyles.metricSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        // Vertical capsule fill meter
                        Box(
                            contentAlignment = Alignment.BottomCenter,
                            modifier = Modifier
                                .width(14.dp)
                                .fillMaxHeight()
                                .clip(CircleShape)
                                .background(Color(0xFF16202C))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .fillMaxHeight((telemetry.ramUsagePercent / 100f).coerceIn(0.15f, 1f))
                                    .clip(CircleShape)
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(
                                                MaterialTheme.colorScheme.primary,
                                                Color(0xFF1D4D70)
                                            )
                                        )
                                    )
                            )
                        }
                    }
                }

                // Right Column: Storage + Display/Battery
                Column(
                    modifier = Modifier.weight(1.05f),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = Color(0xFF10121C),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, Color(0xFF1A2533), RoundedCornerShape(22.dp))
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
                                Text(
                                    text = "Armazenamento",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Icon(
                                    imageVector = Icons.Rounded.Storage,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Text(
                                text = "$storageUsedPct %",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF24263B))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(storageUsedPct / 100f)
                                        .height(5.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = Color(0xFF10121C),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, Color(0xFF1A2533), RoundedCornerShape(22.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Tela & Bateria",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Icon(
                                    imageVector = Icons.Rounded.Speed,
                                    contentDescription = null,
                                    tint = NexoraEmerald,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Text(
                                text = "${telemetry.displayRefreshRateHz} Hz • ${telemetry.batteryLevel}%",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = String.format("%.1f°C • %s", telemetry.batteryTempCelsius, telemetry.batteryHealthLabel),
                                style = NexoraMonoStyles.metricSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }

        // Quick Shortcut to Audio & Floating HUD / System Settings
        item(key = "profile_extra_tools") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    onClick = onOpenAudioHud,
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xFF10121C),
                    modifier = Modifier
                        .weight(1f)
                        .border(1.dp, Color(0xFF1A2533), RoundedCornerShape(20.dp))
                        .testTag("profile_audio_hud_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = "Áudio EQ",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White
                            )
                            Text(
                                text = "Passos & HUD",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Surface(
                    onClick = onOpenSystemSettings,
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xFF10121C),
                    modifier = Modifier
                        .weight(1f)
                        .border(1.dp, Color(0xFF1A2533), RoundedCornerShape(20.dp))
                        .testTag("profile_system_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = "Sistema",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White
                            )
                            Text(
                                text = "Specs & Tema",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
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
