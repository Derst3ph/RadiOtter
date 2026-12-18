package com.ounben.amaradio.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ounben.amaradio.R

/** The language choice, opened from the top row. It also says where the app comes from. */
@Composable
fun LanguageDialog(viewModel: SettingsViewModel, onDismiss: () -> Unit) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val entries = stringArrayResource(R.array.language_entries)
    val values = stringArrayResource(R.array.language_values)

        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.settings_language)) },
            text = {
                Column {
                LazyColumn(Modifier.weight(1f, fill = false)) {
                    items(values.indices.toList()) { index ->
                        val select = {
                            onDismiss()
                            viewModel.updateString("settings_language", values[index])
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().clickable(onClick = select)
                        ) {
                            RadioButton(selected = values[index] == uiState.language, onClick = select)
                            Text(entries[index])
                        }
                    }
                }
                Text(
                    "${stringResource(R.string.app_name)} ${stringResource(R.string.version_name)}\n" +
                        "Freie Software · GPL-3.0\nBasiert auf AMARadio und RadioDroid",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
                )
                }
            },
            confirmButton = {
                TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) }
            }
        )
}
