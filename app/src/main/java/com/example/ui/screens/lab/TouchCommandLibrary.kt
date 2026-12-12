package com.example.ui.screens.lab

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.shizuku.SessionTouchProfiles
import com.example.shizuku.SessionTouchSetting

@Composable
internal fun TouchCommandLibrary() {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            "Os ajustes são aplicados via Shizuku ao abrir um jogo pelo Nexora. Ao sair, os valores anteriores voltam.",
            style = MaterialTheme.typography.bodyMedium
        )
        SessionTouchSetting.entries.forEach { setting ->
            var selected by remember(setting) { mutableStateOf(SessionTouchProfiles.selected(context, setting)) }
            SessionTouchSettingCard(setting, selected) { value ->
                SessionTouchProfiles.select(context, setting, value)
                selected = value
            }
        }
    }
}

@Composable
private fun SessionTouchSettingCard(
    setting: SessionTouchSetting,
    selected: String?,
    onSelect: (String?) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(setting.title, style = MaterialTheme.typography.titleMedium)
            if (setting == SessionTouchSetting.POINTER) {
                Text("Para mouse e trackpad", style = MaterialTheme.typography.bodySmall)
            }
            Box(modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(selected?.let { setting.options[it] } ?: "Manter valor do sistema")
                }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    DropdownMenuItem(
                        text = { Text("Manter valor do sistema") },
                        onClick = {
                            onSelect(null)
                            expanded = false
                        }
                    )
                    setting.options.forEach { (value, label) ->
                        DropdownMenuItem(
                            text = { Text(label) },
                            onClick = {
                                onSelect(value)
                                expanded = false
                            }
                        )
                    }
                }
            }
        }
    }
}
