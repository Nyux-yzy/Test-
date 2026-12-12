package com.example.ui.screens.profile

import android.os.Build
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
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.PreferencesRepository
import com.example.shizuku.ShizukuBridge
import com.example.ui.components.NexoraActionRowCard
import com.example.ui.components.NexoraHeroBlueSurface
import com.example.ui.components.NexoraOrbEmblem
import com.example.ui.components.NexoraTopBar
import com.example.ui.components.WhiteCircleArrowButton
import com.example.ui.screens.system.SystemViewModel
import com.example.ui.theme.NexoraEmerald
import com.example.ui.theme.NexoraMonoStyles
import com.example.ui.theme.ThermalAmber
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
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            item(key = "profile_header") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    NexoraTopBar(onSettingsClick = onOpenSystemSettings)
                    Text(
                        text = "Meu perfil",
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            item(key = "profile_orb_hero") {
                NexoraHeroBlueSurface(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 24.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = if (shizukuStatus.isReady) "Acesso avançado" else "Perfil local",
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontSize = 26.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (shizukuStatus.isReady) {
                                    "Shizuku conectado • ${shizukuStatus.uidLabel}"
                                } else {
                                    "Nível $level • $perfScore/100 de desempenho"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFFBACDF0)
                            )
                            Spacer(Modifier.height(4.dp))
                            Button(
                                onClick = onOpenSetup,
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                contentPadding = PaddingValues(horizontal = 22.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .height(44.dp)
                                    .testTag("profile_permissions_cta")
                            ) {
                                Text(
                                    text = "Permissões",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                )
                            }
                        }

                        NexoraOrbEmblem(
                            size = 96.dp,
                            showProfileGlyph = true
                        )
                    }
                }
            }

            item(key = "preferences_header") {
                Text(
                    text = "Conta e preferências",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 23.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }

            item(key = "profile_quick_links") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    NexoraActionRowCard(
                        icon = Icons.Outlined.GraphicEq,
                        title = "Áudio EQ & HUD",
                        subtitle = "Equalizador de passos e HUD flutuante",
                        onClick = onOpenAudioHud,
                        testTag = "profile_audio_hud_btn"
                    )
                    NexoraActionRowCard(
                        icon = Icons.Outlined.Settings,
                        title = "Sistema & Aparência",
                        subtitle = "Especificações do aparelho, FPS e tema",
                        onClick = onOpenSystemSettings,
                        testTag = "profile_system_btn"
                    )
                    NexoraActionRowCard(
                        icon = Icons.Outlined.VerifiedUser,
                        title = "Permissões & Shizuku",
                        subtitle = if (shizukuStatus.isReady) "Ativo (${shizukuStatus.uidLabel})"
                        else "Configurar sobreposição e acesso",
                        onClick = onOpenSetup,
                        testTag = "profile_setup_shortcut"
                    )
                }
            }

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
                                    .background(Color(0xFF0E2B57))
                                    .border(1.dp, Color(0xFF23529B), RoundedCornerShape(14.dp))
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
                                    text = if (shizukuStatus.isReady) "Shizuku Ativo • contando em tempo real"
                                    else "Shizuku Inativo • contador pausado",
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
                                                else Color(0xFF193568)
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
                                    .background(Color(0xFF142D59))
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
                        color = Color(0xFF091430),
                        modifier = Modifier.border(1.dp, Color(0xFF1A3A75), RoundedCornerShape(14.dp))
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
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = Color(0xFF091430),
                        modifier = Modifier
                            .weight(0.95f)
                            .fillMaxHeight()
                            .border(1.dp, Color(0xFF1A3A75), RoundedCornerShape(22.dp))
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

                            Box(
                                contentAlignment = Alignment.BottomCenter,
                                modifier = Modifier
                                    .width(14.dp)
                                    .fillMaxHeight()
                                    .clip(CircleShape)
                                    .background(Color(0xFF122652))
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
                                                    Color(0xFF1E5CD9)
                                                )
                                            )
                                        )
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1.05f),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = Color(0xFF091430),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, Color(0xFF1A3A75), RoundedCornerShape(22.dp))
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
                                        .background(Color(0xFF152D5D))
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
                            color = Color(0xFF091430),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, Color(0xFF1A3A75), RoundedCornerShape(22.dp))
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
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 96.dp, start = 16.dp, end = 16.dp)
        )
    }
}
