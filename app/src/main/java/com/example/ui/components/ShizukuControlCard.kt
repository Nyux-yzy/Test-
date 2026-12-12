package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DisplaySettings
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.PreferencesRepository
import com.example.overlay.FloatingOverlayBus
import com.example.shizuku.ShizukuBridge
import com.example.ui.theme.NexoraMonoStyles
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShizukuControlCard(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val shizukuStatus by ShizukuBridge.status.collectAsStateWithLifecycle()

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                ShizukuBridge.refreshStatus()
                ShizukuBridge.bindIfAuthorized()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val shape = RoundedCornerShape(22.dp)
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary

    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 3.dp,
        modifier = modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = if (shizukuStatus.isReady) secondaryColor.copy(alpha = 0.65f)
                else MaterialTheme.colorScheme.outlineVariant,
                shape = shape
            )
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (shizukuStatus.isReady) secondaryColor.copy(alpha = 0.16f)
                            else tertiaryColor.copy(alpha = 0.15f)
                        )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Security,
                        contentDescription = null,
                        tint = if (shizukuStatus.isReady) secondaryColor else tertiaryColor
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        shizukuStatus.isReady -> secondaryColor
                                        shizukuStatus.isBinderAlive -> primaryColor
                                        else -> tertiaryColor
                                    }
                                )
                        )
                        Text(
                            text = when {
                                shizukuStatus.isReady -> "SHIZUKU-NEXT AUTORIZADO (${shizukuStatus.uidLabel})"
                                shizukuStatus.isBinderAlive -> "SHIZUKU-NEXT ATIVO • AGUARDANDO PERMISSÃO"
                                shizukuStatus.isShizukuInstalled -> "SHIZUKU-NEXT PARADO • INICIE O SERVIÇO"
                                else -> "SHIZUKU-NEXT NÃO INSTALADO"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (shizukuStatus.isReady) secondaryColor else tertiaryColor
                        )
                    }
                    Text(
                        text = "Modo Shizuku-Next",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Ativa o motor nativo de toque. A sensibilidade é configurada apenas dentro do menu flutuante.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (android.os.Build.VERSION.SDK_INT >= 30) {
                OutlinedButton(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
                        }.onFailure {
                            android.widget.Toast.makeText(context, "Abra as Opções do desenvolvedor nos ajustes do Android.", android.widget.Toast.LENGTH_LONG).show()
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Depuração por Wi-Fi") }
                if (!shizukuStatus.isReady) {
                    Text(
                        "Conecte-se ao Wi-Fi e ative a depuração sem fio nas Opções do desenvolvedor. No Shizuku, faça o pareamento com o código do Android e toque em Iniciar. Volte aqui para autorizar o Nexora.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            if (!shizukuStatus.isReady) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            if (shizukuStatus.isBinderAlive) {
                                ShizukuBridge.requestPermission()
                            } else if (shizukuStatus.isShizukuInstalled) {
                                ShizukuBridge.openShizukuApp(context)
                            } else {
                                ShizukuBridge.openShizukuNextDownload(context)
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tertiaryColor,
                            contentColor = MaterialTheme.colorScheme.onTertiary
                        ),
                        modifier = Modifier
                            .weight(1.3f)
                            .height(48.dp)
                            .testTag("shizuku_authorize_button")
                    ) {
                        Icon(Icons.Rounded.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            when {
                                shizukuStatus.isBinderAlive -> "Autorizar Shizuku-Next"
                                shizukuStatus.isShizukuInstalled -> "Abrir Shizuku-Next"
                                else -> "Baixar Shizuku-Next"
                            }
                        )
                    }

                    if (shizukuStatus.isShizukuInstalled) {
                        OutlinedButton(
                            onClick = { ShizukuBridge.openShizukuApp(context) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(0.9f)
                                .height(48.dp)
                        ) {
                            Text("App")
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier
                                    .padding(start = 4.dp)
                                    .size(16.dp)
                            )
                        }
                    }
                }
            }

            shizukuStatus.lastCommandResult?.let { log ->
                Surface(
                    color = MaterialTheme.colorScheme.background,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = log,
                        style = NexoraMonoStyles.metricSmall,
                        color = if (shizukuStatus.isReady) secondaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}
