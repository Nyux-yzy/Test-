package com.example.ui.screens.lab

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.example.shizuku.SessionTouchProfile
import com.example.shizuku.SessionTouchProfiles
import java.io.IOException

private val commandGroups = listOf("Mira Clean", "Touch", "AIM_SUPER", "TouchIosLite")
private const val commandAssetDirectory = "touch_commands"

@Composable
internal fun TouchCommandLibrary(
    groups: List<String> = commandGroups,
    profiles: List<SessionTouchProfile> = listOf(SessionTouchProfile.OFF, SessionTouchProfile.MIRA_CLEAN, SessionTouchProfile.TOUCH)
) {
    val context = LocalContext.current
    var profileName by rememberSaveable { mutableStateOf(SessionTouchProfiles.selected(context).name) }
    var group by rememberSaveable(groups) { mutableStateOf(groups.first()) }
    var selectedFile by rememberSaveable(groups) { mutableStateOf<String?>(null) }
    val listedGroup by produceState<Pair<String, List<String>>?>(null, group) {
        value = group to withContext(Dispatchers.IO) {
            try {
                context.assets.list("$commandAssetDirectory/$group").orEmpty().sorted()
            } catch (_: IOException) {
                emptyList()
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (profiles.isNotEmpty()) {
            Text("Perfil ao abrir um jogo", style = MaterialTheme.typography.titleMedium)
            Text("Aplica tempo de toque longo e animações via Shizuku. Restaura os valores ao sair.")
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                profiles.forEach { profile ->
                    FilterChip(
                        selected = profileName == profile.name,
                        onClick = {
                            SessionTouchProfiles.select(context, profile)
                            profileName = profile.name
                        },
                        label = { Text(profile.label) }
                    )
                }
            }

        }
        Text("Selecionado: ${SessionTouchProfile.valueOf(profileName).label}")
        if (profiles.isEmpty() && profileName != SessionTouchProfile.OFF.name) {
            TextButton(onClick = {
                SessionTouchProfiles.select(context, SessionTouchProfile.OFF)
                profileName = SessionTouchProfile.OFF.name
            }) { Text("Desativar perfil") }
        }
        if (groups.size > 1) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                groups.forEach { name ->
                    FilterChip(
                        selected = group == name,
                        onClick = { group = name },
                        label = { Text(name) }
                    )
                }
            }
        }

        val availableFiles = listedGroup?.takeIf { it.first == group }?.second
        when {
            availableFiles == null -> Text("Carregando arquivos…")
            availableFiles.isEmpty() -> Text("Nenhum arquivo disponível.")
            else -> availableFiles.forEach { file ->
                OutlinedButton(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { selectedFile = file }
                ) { Text(file) }
            }
        }
    }

    selectedFile?.let { file ->
        TouchCommandDialog(
            group = group,
            file = file,
            onExecute = { profile ->
                SessionTouchProfiles.select(context, profile)
                profileName = profile.name
                selectedFile = null
            },
            onDismiss = { selectedFile = null }
        )
    }
}

@Composable
private fun TouchCommandDialog(
    group: String,
    file: String,
    onExecute: (SessionTouchProfile) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val result by produceState<Result<String>?>(null, group, file) {
        value = withContext(Dispatchers.IO) {
            try {
                context.assets.open("$commandAssetDirectory/$group/$file")
                    .bufferedReader(Charsets.UTF_8).use { Result.success(it.readText()) }
            } catch (error: IOException) {
                Result.failure(error)
            }
        }
    }
    val content = result?.getOrNull()
    val profile = SessionTouchProfile.fromAsset(group, file)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(file) },
        text = {
            val text = content
            when {
                text != null -> Column(
                    Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())
                ) {
                    Text(
                        if (profile == null) "Este arquivo está disponível para consulta."
                        else "Executa os ajustes disponíveis ao abrir um jogo com Shizuku. Ao sair, o Nexora restaura os valores anteriores."
                    )
                    SelectionContainer {
                        Text(text, fontFamily = FontFamily.Monospace)
                    }
                }
                result?.isFailure == true -> Text("Não foi possível abrir o arquivo.")
                else -> Text("Carregando código…")
            }
        },
        confirmButton = {
            if (profile != null && content != null) {
                TextButton(onClick = { onExecute(profile) }) { Text("Executar no jogo") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Fechar") } }
    )
}
