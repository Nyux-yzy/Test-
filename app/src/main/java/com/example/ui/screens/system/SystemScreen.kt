package com.example.ui.screens.system

import android.Manifest
import android.app.LocaleManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.LocaleList
import android.provider.Settings
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DeveloperMode
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.data.model.AppLanguageOption
import com.example.overlay.ZayonDragAccessibilityService
import com.example.ui.components.ShizukuControlCard
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.ZayonMonoStyles
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SystemScreen(
    viewModel: SystemViewModel,
    onOpenSetup: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var showAboutDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshPermissions()
        viewModel.setNotificationsEnabled(granted)
        scope.launch {
            snackbarHostState.showSnackbar(
                if (granted) "Notificações ativadas." else "Permissão de notificação recusada."
            )
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val outlineColor = MaterialTheme.colorScheme.outlineVariant

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Device & Version Information
            item(key = "hardware_card") {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    tonalElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, outlineColor, RoundedCornerShape(22.dp))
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
                                imageVector = Icons.Rounded.Memory,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Dispositivo e Versão",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        SpecRow("Aparelho", state.deviceModel)
                        SpecRow("Sistema", state.androidVersion)
                        SpecRow("Arquitetura", state.primaryAbi)
                        SpecRow("GPU", "${state.gpuInfo.renderer} (${state.gpuInfo.vendor})")
                        SpecRow(
                            "Tela & Taxas",
                            "${state.telemetry.screenWidthPx}×${state.telemetry.screenHeightPx} (${state.telemetry.supportedRefreshRatesHz.joinToString("/") { "${it}Hz" }})"
                        )
                        SpecRow(
                            "Memória RAM Total",
                            "${state.telemetry.ramTotalMb} MB (${state.telemetry.ramAvailableMb} MB livres)"
                        )
                        SpecRow(
                            "Armazenamento",
                            String.format("%.1f GB livres de %.1f GB", state.telemetry.storageFreeGb, state.telemetry.storageTotalGb)
                        )
                        SpecRow("Versão do App", "v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})")
                        SpecRow("Identificador", BuildConfig.APPLICATION_ID)
                        SpecRow("Otimizações realizadas", "${state.boostCount}x")
                    }
                }
            }

            item(key = "shizuku_card") {
                ShizukuControlCard(showAdvancedControls = true)
            }

            // Permissions Management (requested only when necessary)
            item(key = "permissions_card") {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    tonalElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, outlineColor, RoundedCornerShape(22.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = "Gerenciamento de Permissões",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "As permissões são solicitadas apenas quando você decide ativar o recurso correspondente.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        SystemShortcutItem(
                            icon = Icons.Rounded.Layers,
                            title = "Sobreposição na Tela (Mod Menu)",
                            statusText = if (state.hasOverlayPermission) "Concedido" else "Necessário apenas para janela flutuante",
                            isActive = state.hasOverlayPermission,
                            buttonLabel = if (state.hasOverlayPermission) "Gerenciar" else "Permitir",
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

                        HorizontalDivider(color = outlineColor)

                        SystemShortcutItem(
                            icon = Icons.Rounded.QueryStats,
                            title = "Acesso de Uso de Apps",
                            statusText = if (state.hasUsagePermission) "Concedido" else "Opcional (apps pesados e saída do jogo)",
                            isActive = state.hasUsagePermission,
                            buttonLabel = "Configurar",
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                            }
                        )

                        HorizontalDivider(color = outlineColor)

                        SystemShortcutItem(
                            icon = Icons.Rounded.AccessibilityNew,
                            title = "Acessibilidade (Motor Drag)",
                            statusText = if (state.hasAccessibilityDragPermission) "Ativo" else "Opcional para gestos assistidos",
                            isActive = state.hasAccessibilityDragPermission,
                            buttonLabel = "Abrir",
                            onClick = { ZayonDragAccessibilityService.openAccessibilitySettings(context) }
                        )

                        HorizontalDivider(color = outlineColor)

                        SystemShortcutItem(
                            icon = Icons.Rounded.NotificationsActive,
                            title = "Notificações",
                            statusText = if (state.hasNotificationPermission) "Permitido" else "Desativado",
                            isActive = state.hasNotificationPermission,
                            buttonLabel = if (state.hasNotificationPermission) "Canal" else "Solicitar",
                            onClick = {
                                if (!state.hasNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    openAppNotificationSettings(context)
                                }
                            }
                        )

                        HorizontalDivider(color = outlineColor)

                        SystemShortcutItem(
                            icon = Icons.Rounded.DoNotDisturbOn,
                            title = "Acesso ao Não Perturbe",
                            statusText = if (state.hasDndPermission) "Concedido" else "Não configurado",
                            isActive = state.hasDndPermission,
                            buttonLabel = "Configurar",
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                            }
                        )

                        HorizontalDivider(color = outlineColor)

                        SystemShortcutItem(
                            icon = Icons.Rounded.BatterySaver,
                            title = "Otimização de Bateria",
                            statusText = if (state.isIgnoringBatteryOptimization) "Sem restrições" else "Padrão do Android",
                            isActive = state.isIgnoringBatteryOptimization,
                            buttonLabel = "Ajustar",
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                            }
                        )

                        HorizontalDivider(color = outlineColor)

                        SystemShortcutItem(
                            icon = Icons.Rounded.DeveloperMode,
                            title = "Opções do Desenvolvedor",
                            statusText = "Depuração Wi-Fi e métricas avançadas",
                            isActive = false,
                            buttonLabel = "Abrir",
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                            }
                        )

                        HorizontalDivider(color = outlineColor)

                        SystemShortcutItem(
                            icon = Icons.Rounded.VerifiedUser,
                            title = "Tela de Ativação Inicial",
                            statusText = "Reabrir checklist de permissões e Shizuku-Next",
                            isActive = false,
                            buttonLabel = "Reabrir",
                            onClick = onOpenSetup
                        )
                    }
                }
            }

            // Notifications Settings
            item(key = "notifications_card") {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    tonalElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, outlineColor, RoundedCornerShape(22.dp))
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
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Notificações",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Alertas de Game Space e Status",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (state.hasNotificationPermission) {
                                        "Exibe resumo do painel flutuante e confirmações"
                                    } else {
                                        "Permissão será solicitada ao ativar"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = state.notificationsEnabled && state.hasNotificationPermission,
                                onCheckedChange = { wantEnable ->
                                    if (wantEnable && !state.hasNotificationPermission &&
                                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                                    ) {
                                        notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        viewModel.setNotificationsEnabled(wantEnable)
                                    }
                                },
                                modifier = Modifier.testTag("system_notifications_switch")
                            )
                        }

                        OutlinedButton(
                            onClick = { openAppNotificationSettings(context) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("system_notification_channels_btn")
                        ) {
                            Text("Gerenciar Canais no Android")
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.padding(start = 6.dp)
                            )
                        }
                    }
                }
            }

            // Storage & Cache Management
            item(key = "storage_card") {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    tonalElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, outlineColor, RoundedCornerShape(22.dp))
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
                                imageVector = Icons.Rounded.SdStorage,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary
                            )
                            Text(
                                text = "Armazenamento",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        SpecRow(
                            "Espaço livre no aparelho",
                            String.format("%.1f GB / %.1f GB", state.telemetry.storageFreeGb, state.telemetry.storageTotalGb)
                        )
                        SpecRow(
                            "Cache do Zayon",
                            Formatter.formatShortFileSize(context, state.cacheSizeBytes)
                        )

                        Button(
                            onClick = {
                                viewModel.clearAppCache { freed ->
                                    scope.launch {
                                        val freedLabel = Formatter.formatShortFileSize(context, freed)
                                        snackbarHostState.showSnackbar("Cache limpo ($freedLabel liberados).")
                                    }
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("system_clear_cache_btn")
                        ) {
                            Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Limpar Cache do Aplicativo")
                        }
                    }
                }
            }

            // Language & General Settings
            item(key = "language_general_card") {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    tonalElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, outlineColor, RoundedCornerShape(22.dp))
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
                                imageVector = Icons.Rounded.Language,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Idioma & Configurações Gerais",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Text(
                            text = "Idioma preferido",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AppLanguageOption.entries.forEach { opt ->
                                FilterChip(
                                    selected = state.appLanguage == opt,
                                    onClick = {
                                        viewModel.setAppLanguage(opt)
                                        applyAppLocale(context, opt)
                                        scope.launch {
                                            snackbarHostState.showSnackbar("Idioma definido: ${opt.label}")
                                        }
                                    },
                                    label = { Text(opt.label) },
                                    modifier = Modifier.testTag("lang_chip_${opt.name}")
                                )
                            }
                        }

                        HorizontalDivider(color = outlineColor)

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp))
                            Text(
                                text = "Comportamento Geral",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Flutuante ao entrar pelo Game Space", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                                Text("Ativa apenas ao abrir jogos pelo Zayon Space e fecha ao sair", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = state.autoGameSpaceMode,
                                onCheckedChange = { checked ->
                                    viewModel.setAutoGameSpaceConfig(checked, state.autoExpandOnGameOpen)
                                },
                                modifier = Modifier.testTag("system_auto_gamespace_switch")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Expandir Mod Menu ao abrir jogo", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                                Text("Mostra o painel completo automaticamente", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = state.autoExpandOnGameOpen,
                                onCheckedChange = { checked ->
                                    viewModel.setAutoGameSpaceConfig(state.autoGameSpaceMode, checked)
                                },
                                modifier = Modifier.testTag("system_auto_expand_switch")
                            )
                        }
                    }
                }
            }

            // Appearance Card (preserved)
            item(key = "appearance_card") {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    tonalElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, outlineColor, RoundedCornerShape(22.dp))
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
                                imageVector = Icons.Rounded.Palette,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary
                            )
                            Text(
                                text = "Aparência do App",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                ThemeMode.DARK to "Escuro (Zayon)",
                                ThemeMode.LIGHT to "Claro",
                                ThemeMode.SYSTEM to "Sistema"
                            ).forEach { (mode, label) ->
                                FilterChip(
                                    selected = state.themeMode == mode,
                                    onClick = { viewModel.setThemeMode(mode) },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag("theme_chip_${mode.name}")
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Cores Dinâmicas (Material You)",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Adapta a paleta às cores do papel de parede (Android 12+)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = state.dynamicColor,
                                onCheckedChange = viewModel::setDynamicColor,
                                modifier = Modifier.testTag("dynamic_color_switch")
                            )
                        }
                    }
                }
            }

            // About & Privacy Policy
            item(key = "about_privacy_card") {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    tonalElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, outlineColor, RoundedCornerShape(22.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Sobre e Privacidade",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showAboutDialog = true },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("system_about_btn")
                            ) {
                                Icon(Icons.Rounded.Info, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Sobre o App")
                            }
                            OutlinedButton(
                                onClick = { showPrivacyDialog = true },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("system_privacy_btn")
                            ) {
                                Icon(Icons.Rounded.PrivacyTip, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Privacidade")
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(16.dp)
        )
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            title = { Text("Sobre o Zayon Game Space") },
            text = {
                Text(
                    "Versão ${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})\n" +
                        "Pacote: ${BuildConfig.APPLICATION_ID}\n\n" +
                        "Otimizador de jogos com Game Space horizontal, perfis individuais, calibrador de sensibilidade X/Y, mapeamento de toque em porcentagens, diagnóstico de GPU/tela, Mod Menu flutuante com escala de resolução e integração opcional com Shizuku-Next."
                )
            },
            confirmButton = {
                TextButton(onClick = { showAboutDialog = false }) { Text("Fechar") }
            }
        )
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text("Política de Privacidade") },
            text = {
                Text(
                    "• Processamento local: perfis, mapeamentos de toque, preferências de sensibilidade, GPU e escala de resolução são armazenados localmente no seu aparelho.\n" +
                        "• Sem coleta externa de credenciais: o Token Visual exibido no perfil é apenas um identificador de sessão local e não expõe dados sensíveis.\n" +
                        "• Permissões sob demanda: Sobreposição, Acesso de Uso, Acessibilidade e Notificações são solicitadas somente quando você ativa a função correspondente."
                )
            },
            confirmButton = {
                TextButton(onClick = { showPrivacyDialog = false }) { Text("Entendi") }
            }
        )
    }
}

private fun openAppNotificationSettings(context: Context) {
    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
    } else {
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
    }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

private fun applyAppLocale(context: Context, option: AppLanguageOption) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val localeManager = context.getSystemService(LocaleManager::class.java)
        localeManager?.applicationLocales = LocaleList.forLanguageTags(option.tag)
    } else {
        val locale = Locale.forLanguageTag(option.tag)
        Locale.setDefault(locale)
        @Suppress("DEPRECATION")
        val config = context.resources.configuration
        @Suppress("DEPRECATION")
        config.setLocale(locale)
        @Suppress("DEPRECATION")
        context.resources.updateConfiguration(config, context.resources.displayMetrics)
    }
}

@Composable
private fun SpecRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.45f)
        )
        Text(
            text = value,
            style = ZayonMonoStyles.metricSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(0.55f)
        )
    }
}

@Composable
private fun SystemShortcutItem(
    icon: ImageVector,
    title: String,
    statusText: String,
    isActive: Boolean,
    buttonLabel: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (isActive) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = statusText,
                style = MaterialTheme.typography.bodySmall,
                color = if (isActive) {
                    MaterialTheme.colorScheme.secondary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
        OutlinedButton(
            onClick = onClick,
            shape = RoundedCornerShape(12.dp)
        ) {
            Text(buttonLabel)
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                contentDescription = null,
                modifier = Modifier.padding(start = 4.dp)
            )
        }
    }
}
