package com.example.ui.screens.setup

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AppShortcut
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.engine.UsageAccessHelper
import com.example.shizuku.ShizukuBridge
import com.example.ui.theme.NexoraMonoStyles

@Composable
fun SetupPermissionsScreen(
    onEnterApp: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val shizukuStatus by ShizukuBridge.status.collectAsStateWithLifecycle()

    var canOverlay by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var hasUsageAccess by remember { mutableStateOf(UsageAccessHelper.hasUsageStatsPermission(context)) }
    var canWriteSettings by remember { mutableStateOf(Settings.System.canWrite(context)) }
    var hasNotifications by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifications = granted
    }

    fun refreshAll() {
        canOverlay = Settings.canDrawOverlays(context)
        hasUsageAccess = UsageAccessHelper.hasUsageStatsPermission(context)
        canWriteSettings = Settings.System.canWrite(context)
        hasNotifications = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        ShizukuBridge.refreshStatus()
        ShizukuBridge.bindIfAuthorized()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshAll()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val activeCount = listOf(
        canOverlay,
        hasUsageAccess,
        shizukuStatus.isReady,
        canWriteSettings,
        hasNotifications
    ).count { it }
    val progress = activeCount / 5f
    val essentialsReady = canOverlay && (hasUsageAccess || shizukuStatus.isReady)

    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "setup_header") {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(primaryColor.copy(alpha = 0.16f))
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SportsEsports,
                                    contentDescription = null,
                                    tint = primaryColor
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "NEXORA • CONFIGURAÇÃO INICIAL",
                                    style = NexoraMonoStyles.metricSmall,
                                    color = primaryColor
                                )
                                Text(
                                    text = "Ativar Funções Necessárias",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (activeCount == 5) secondaryColor.copy(alpha = 0.16f) else primaryColor.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = "$activeCount/5",
                                    style = NexoraMonoStyles.metricSmall,
                                    color = if (activeCount == 5) secondaryColor else primaryColor,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }

                        Text(
                            text = "Ative as permissões abaixo antes de entrar para liberar o Mod Menu pelo Game Space, Sensi 20.00x e a força de GPU nos jogos.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        LinearProgressIndicator(
                            progress = { progress },
                            color = if (activeCount >= 3) secondaryColor else primaryColor,
                            trackColor = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                    }
                }
            }

            item(key = "perm_overlay") {
                SetupPermissionRowCard(
                    icon = Icons.Rounded.Layers,
                    title = "1. Sobrepor a outros apps",
                    description = "Obrigatório para mostrar o Mod Menu flutuante e a mira tática em cima do Free Fire.",
                    isActive = canOverlay,
                    buttonLabel = if (canOverlay) "Ativado" else "Ativar Tela",
                    testTag = "setup_overlay_button",
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:${context.packageName}")
                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    }
                )
            }

            item(key = "perm_usage") {
                SetupPermissionRowCard(
                    icon = Icons.Rounded.AppShortcut,
                    title = "2. Detecção Automática de Jogos",
                    description = "Abre o modo flutuante e aplica a Sensi automaticamente quando você iniciar qualquer jogo.",
                    isActive = hasUsageAccess,
                    buttonLabel = if (hasUsageAccess) "Ativado" else "Permitir Uso",
                    testTag = "setup_usage_button",
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    }
                )
            }

            item(key = "perm_shizuku") {
                val shizukuBtnLabel = when {
                    shizukuStatus.isReady -> "Conectado"
                    shizukuStatus.isBinderAlive -> "Autorizar"
                    shizukuStatus.isShizukuInstalled -> "Abrir Shizuku-Next"
                    else -> "Baixar Shizuku-Next"
                }
                val shizukuDesc = when {
                    shizukuStatus.isReady -> "Shizuku-Next ativo (${shizukuStatus.uidLabel}) — GPU forçada, Resolução e Sensi 20.00x prontos."
                    shizukuStatus.isBinderAlive -> "Serviço Shizuku-Next ativo! Toque em Autorizar para liberar GPU e Sensi 20.00x."
                    shizukuStatus.isShizukuInstalled -> "Abra o Shizuku-Next, inicie o serviço (ADB/Wi-Fi ou Root) e volte aqui."
                    else -> "Necessário para forçar a GPU (ANGLE/Vulkan), Textura Leve, Resolução e Sensi X/Y até 20.00x."
                }
                SetupPermissionRowCard(
                    icon = Icons.Rounded.Security,
                    title = "3. Shizuku-Next (GPU & Sensi 20x)",
                    description = shizukuDesc,
                    isActive = shizukuStatus.isReady,
                    highlightAccent = tertiaryColor,
                    buttonLabel = shizukuBtnLabel,
                    testTag = "setup_shizuku_button",
                    onClick = {
                        when {
                            shizukuStatus.isReady -> Unit
                            shizukuStatus.isBinderAlive -> ShizukuBridge.requestPermission()
                            shizukuStatus.isShizukuInstalled -> ShizukuBridge.openShizukuApp(context)
                            else -> ShizukuBridge.openShizukuNextDownload(context)
                        }
                    }
                )
            }

            item(key = "perm_brightness") {
                SetupPermissionRowCard(
                    icon = Icons.Rounded.Brightness6,
                    title = "4. Controle de Brilho no HUD",
                    description = "Permite alterar o brilho da tela direto pelo slider do painel flutuante.",
                    isActive = canWriteSettings,
                    buttonLabel = if (canWriteSettings) "Ativado" else "Ativar",
                    testTag = "setup_brightness_button",
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_MANAGE_WRITE_SETTINGS,
                                    Uri.parse("package:${context.packageName}")
                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    }
                )
            }

            item(key = "perm_notifications") {
                SetupPermissionRowCard(
                    icon = Icons.Rounded.NotificationsActive,
                    title = "5. Notificação do Game Space",
                    description = "Mantém o detector de jogos rodando sem o sistema fechar em segundo plano.",
                    isActive = hasNotifications,
                    buttonLabel = if (hasNotifications) "Ativado" else "Permitir",
                    testTag = "setup_notifications_button",
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifications) {
                            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                )
            }
        }

        // Bottom CTA Bar
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 4.dp,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!essentialsReady) {
                    OutlinedButton(
                        onClick = onEnterApp,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(0.9f)
                            .height(50.dp)
                            .testTag("setup_skip_button")
                    ) {
                        Text("Entrar depois")
                    }
                }
                Button(
                    onClick = onEnterApp,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (essentialsReady) secondaryColor else primaryColor,
                        contentColor = if (essentialsReady) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .weight(1.35f)
                        .height(50.dp)
                        .testTag("setup_enter_app_button")
                ) {
                    Text(
                        text = if (activeCount == 5) "Tudo Pronto • Entrar" else "Entrar no Nexora",
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.width(8.dp))
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null)
                }
            }
        }
    }
}

@Composable
private fun SetupPermissionRowCard(
    icon: ImageVector,
    title: String,
    description: String,
    isActive: Boolean,
    buttonLabel: String,
    testTag: String,
    highlightAccent: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.primary,
    onClick: () -> Unit
) {
    val accent = if (isActive) MaterialTheme.colorScheme.secondary else highlightAccent
    val shape = RoundedCornerShape(20.dp)

    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = if (isActive) accent.copy(alpha = 0.52f)
                else MaterialTheme.colorScheme.outlineVariant,
                shape = shape
            )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(15.dp))
                        .background(accent.copy(alpha = 0.15f))
                ) {
                    Icon(
                        imageVector = if (isActive) Icons.Rounded.CheckCircle else icon,
                        contentDescription = null,
                        tint = accent
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = if (isActive) "PRONTO" else "AÇÃO",
                    style = NexoraMonoStyles.metricSmall,
                    color = accent
                )
            }
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (isActive) {
                Surface(
                    shape = RoundedCornerShape(13.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = buttonLabel,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            } else {
                Button(
                    onClick = onClick,
                    shape = RoundedCornerShape(13.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .testTag(testTag)
                ) {
                    Text(buttonLabel, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
