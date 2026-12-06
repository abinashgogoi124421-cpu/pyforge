package com.abinashgogoi.pyforge.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abinashgogoi.pyforge.core.humanSize

@Composable
fun PfDialogs(vm: AppViewModel) {
    vm.inputPrompt?.let { prompt ->
        var value by remember(prompt) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { vm.answerInput(null) },
            title = { Text("Program input") },
            text = {
                Column {
                    if (prompt.isNotBlank()) {
                        Text(
                            prompt,
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    OutlinedTextField(
                        value = value,
                        onValueChange = { value = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { vm.answerInput(value) }),
                        shape = RoundedCornerShape(12.dp),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.answerInput(value) }) { Text("Send") }
            },
            dismissButton = {
                TextButton(onClick = { vm.answerInput(null) }) { Text("Cancel") }
            },
        )
    }

    vm.namePrompt?.let { prompt ->
        var value by remember(prompt) { mutableStateOf(prompt.initial) }
        val focus = remember { FocusRequester() }
        LaunchedEffect(prompt) { runCatching { focus.requestFocus() } }
        val title = when (prompt.kind) {
            NameKind.NewFile -> "New file"
            NameKind.NewFolder -> "New folder"
            NameKind.Rename -> "Rename"
        }
        AlertDialog(
            onDismissRequest = { vm.namePrompt = null },
            title = { Text(title) },
            text = {
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focus),
                    singleLine = true,
                    label = { Text("Name") },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = {
                        if (value.isNotBlank()) vm.submitName(value)
                    }),
                    shape = RoundedCornerShape(12.dp),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { vm.submitName(value) },
                    enabled = value.isNotBlank(),
                ) {
                    Text(if (prompt.kind == NameKind.Rename) "Rename" else "Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { vm.namePrompt = null }) { Text("Cancel") }
            },
        )
    }

    vm.deleteTarget?.let { node ->
        AlertDialog(
            onDismissRequest = { vm.deleteTarget = null },
            title = { Text("Delete ${node.name}?") },
            text = {
                Text(
                    if (node.isDir) "This folder and everything inside it will be permanently deleted."
                    else "This file will be permanently deleted from the workspace.",
                )
            },
            confirmButton = {
                TextButton(onClick = { vm.confirmDelete() }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { vm.deleteTarget = null }) { Text("Cancel") }
            },
        )
    }

    if (vm.runArgsPrompt) {
        var args by remember { mutableStateOf(vm.runArgs) }
        AlertDialog(
            onDismissRequest = { vm.runArgsPrompt = false },
            title = { Text("Run with arguments") },
            text = {
                Column {
                    Text(
                        "Whitespace separates arguments. Use quotes for spaces.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = args,
                        onValueChange = { args = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = { Text("--name Alice data.csv") },
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                        shape = RoundedCornerShape(12.dp),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.runArgs = args
                    vm.runArgsPrompt = false
                    vm.executeActive(splitArgs(args))
                }) { Text("Run") }
            },
            dismissButton = {
                TextButton(onClick = { vm.runArgsPrompt = false }) { Text("Cancel") }
            },
        )
    }

    vm.pendingPlan?.let { plan ->
        AlertDialog(
            onDismissRequest = { vm.pendingPlan = null },
            title = { Text("Install ${plan.packages.size} package(s)?") },
            text = {
                Column {
                    Text(
                        "Total download ${humanSize(plan.totalSize)}. Wheels are cached so reinstalling works offline.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    LazyColumn(modifier = Modifier.heightIn(max = 240.dp)) {
                        items(plan.packages) { pkg ->
                            Row(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    pkg.name,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    pkg.version,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    humanSize(pkg.size),
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.confirmInstall() }) { Text("Install") }
            },
            dismissButton = {
                TextButton(onClick = { vm.pendingPlan = null }) { Text("Cancel") }
            },
        )
    }
}
