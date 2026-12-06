package com.abinashgogoi.pyforge.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.abinashgogoi.pyforge.core.humanSize
import com.abinashgogoi.pyforge.ui.components.KeyValueRow
import com.abinashgogoi.pyforge.ui.components.PfTopBar

@Composable
fun SettingsScreen(vm: AppViewModel) {
    var resetDialog by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        PfTopBar(title = "Settings", subtitle = "Editor, runtime, and storage")
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                SettingsCard("Appearance") {
                    Text("Theme", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("system" to "System", "light" to "Light", "dark" to "Dark").forEach { (value, label) ->
                            FilterChip(
                                selected = vm.theme == value,
                                onClick = { vm.updateTheme(value) },
                                label = { Text(label) },
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Editor font size", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Text(
                            "${vm.fontSize} sp",
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Slider(
                        value = vm.fontSize.toFloat(),
                        onValueChange = { vm.updateFontSize(it.toInt()) },
                        valueRange = 10f..24f,
                        steps = 13,
                    )
                }
            }

            item {
                SettingsCard("Editor") {
                    SettingSwitch(
                        "Word wrap",
                        "Wrap long lines instead of scrolling sideways",
                        vm.wrap,
                        vm::updateWrap,
                    )
                    SettingSwitch(
                        "Line numbers",
                        "Show a gutter with line numbers",
                        vm.lineNumbers,
                        vm::updateLineNumbers,
                    )
                    SettingSwitch(
                        "Autosave",
                        "Write changes to disk one second after you stop typing",
                        vm.autosave,
                        vm::updateAutosave,
                    )
                    SettingSwitch(
                        "Symbol bar",
                        "Show the scrollable key strip above the keyboard",
                        vm.softToolbar,
                        vm::updateSoftToolbar,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text("Tab width", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(2, 3, 4, 8).forEach { size ->
                            FilterChip(
                                selected = vm.tabSize == size,
                                onClick = { vm.updateTabSize(size) },
                                label = { Text("$size") },
                            )
                        }
                    }
                }
            }

            item {
                SettingsCard("Runtime") {
                    KeyValueRow("Interpreter", vm.pythonVersion)
                    KeyValueRow("Embedding", "Chaquopy · native CPython")
                    KeyValueRow("Packages", "${vm.installed.size} importable")
                    KeyValueRow("Workspace", "${vm.workspaceFileCount} files · ${humanSize(vm.workspaceBytes)}")
                    KeyValueRow("Location", vm.workspace.root.absolutePath)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { vm.refreshInstalled() }) { Text("Refresh package list") }
                        TextButton(onClick = { vm.clearPipCache() }) { Text("Clear wheel cache") }
                    }
                }
            }

            item {
                SettingsCard("Workspace") {
                    Text(
                        "All projects live in app-private storage. Use Files ▸ Import / Add device folder to bring in files from Downloads without granting broad storage access.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    TextButton(onClick = { resetDialog = true }) {
                        Text("Reset workspace to samples", color = MaterialTheme.colorScheme.error)
                    }
                }
            }

            item {
                SettingsCard("About") {
                    Text("PyForge ${vm.versionName}", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "An offline-first Python editor and runner for Android. No accounts, no telemetry, no analytics. Network is used only when you ask PyPI for a package.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "MIT licensed. Inspired by the idea that a phone should be a real computer.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    if (resetDialog) {
        AlertDialog(
            onDismissRequest = { resetDialog = false },
            title = { Text("Reset workspace?") },
            text = {
                Text("Every file in the PyForge workspace will be deleted and the starter samples restored. This cannot be undone.")
            },
            confirmButton = {
                TextButton(onClick = {
                    resetDialog = false
                    vm.resetWorkspace()
                }) { Text("Reset", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { resetDialog = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                title.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun SettingSwitch(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(10.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
