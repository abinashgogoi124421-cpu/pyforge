package com.abinashgogoi.pyforge.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abinashgogoi.pyforge.ui.components.EmptyState
import com.abinashgogoi.pyforge.ui.components.PfTopBar
import com.abinashgogoi.pyforge.ui.theme.MonoStyle

@Composable
fun EditorScreen(vm: AppViewModel, visible: Boolean = true) {
    var editor by remember { mutableStateOf<EditorController?>(null) }
    var cursorLine by remember { mutableIntStateOf(1) }
    var cursorColumn by remember { mutableIntStateOf(1) }
    var moreMenu by remember { mutableStateOf(false) }

    // The WebView is kept alive while other tabs are shown; refresh its layout
    // when it becomes visible again.
    LaunchedEffect(visible) {
        if (visible) editor?.refresh()
    }

    val file = vm.activeFile

    if (file == null) {
        Column(Modifier.fillMaxSize()) {
            PfTopBar(title = "Editor", subtitle = "Nothing open")
            WelcomePanel(vm)
        }
        return
    }

    val dark = when (vm.theme) {
        "dark" -> true
        "light" -> false
        else -> androidx.compose.foundation.isSystemInDarkTheme()
    }

    Column(Modifier.fillMaxSize()) {
        PfTopBar(
            title = file.name,
            subtitle = buildString {
                append(file.mode.uppercase())
                append(" · Ln ").append(cursorLine).append(", Col ").append(cursorColumn)
                if (file.dirty) append(" · unsaved")
            },
            onBack = { vm.screen = Screen.Files },
            actions = {
                IconButton(onClick = { editor?.selectAll() }) {
                    Text("⌘", fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { flushDoc(editor, vm) { vm.saveActive() } }) {
                    Icon(Icons.Default.Check, contentDescription = "Save", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(
                    onClick = {
                        if (vm.running) vm.stopRun() else flushDoc(editor, vm) { vm.requestRun(false) }
                    },
                ) {
                    if (vm.running) {
                        Icon(Icons.Default.Close, contentDescription = "Stop", tint = MaterialTheme.colorScheme.error)
                    } else {
                        Icon(Icons.Default.PlayArrow, contentDescription = "Run", tint = MaterialTheme.colorScheme.primary)
                    }
                }
                Box {
                    IconButton(onClick = { moreMenu = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "More")
                    }
                    DropdownMenu(expanded = moreMenu, onDismissRequest = { moreMenu = false }) {
                        DropdownMenuItem(
                            text = { Text("Run with arguments…") },
                            onClick = {
                                moreMenu = false
                                flushDoc(editor, vm) { vm.requestRun(true) }
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(if (vm.consoleVisible) "Hide output" else "Show output") },
                            onClick = {
                                moreMenu = false
                                vm.consoleVisible = !vm.consoleVisible
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Reload from disk") },
                            onClick = {
                                moreMenu = false
                                vm.reloadActive()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Close tab") },
                            onClick = {
                                moreMenu = false
                                vm.closeActiveTab()
                            },
                        )
                    }
                }
            },
        )

        TabStrip(vm)

        Box(Modifier.weight(1f)) {
            EditorWebView(
                file = file,
                loadKey = vm.editorLoadKey,
                dark = dark,
                fontSize = vm.fontSize,
                tabSize = vm.tabSize,
                wrap = vm.wrap,
                lineNumbers = vm.lineNumbers,
                onController = { editor = it },
                onChange = { vm.onEditorChange(it) },
                onCursor = { line, column ->
                    cursorLine = line
                    cursorColumn = column
                },
                onSave = { flushDoc(editor, vm) { vm.saveActive() } },
                onRun = { flushDoc(editor, vm) { vm.requestRun(false) } },
            )
            if (vm.openingFile) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background.copy(alpha = 0.6f)),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }
        }

        if (vm.softToolbar) {
            KeyBar(editor, vm.tabSize)
        }

        if (vm.consoleVisible) {
            ConsolePanel(vm, Modifier.height(218.dp))
        }
    }
}

/** Pull the live document out of CodeMirror before saving or running. */
private fun flushDoc(editor: EditorController?, vm: AppViewModel, then: () -> Unit) {
    if (editor == null) {
        then()
        return
    }
    editor.getDoc { text ->
        vm.onEditorChange(text)
        then()
    }
}

@Composable
private fun WelcomePanel(vm: AppViewModel) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            ">>>",
            fontFamily = FontFamily.Monospace,
            fontSize = 34.sp,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(10.dp))
        Text("A pocket Python workstation", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        Text(
            "Edit, run, and package Python without a terminal. Everything runs on-device.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Spacer(Modifier.height(22.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Surface(
                onClick = { vm.beginNewFile() },
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primary,
            ) {
                Text(
                    "New file",
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 11.dp),
                    color = MaterialTheme.colorScheme.onPrimary,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            OutlinedButton(onClick = { vm.screen = Screen.Files }) {
                Text("Browse files")
            }
        }
        Spacer(Modifier.height(26.dp))
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Column(Modifier.padding(16.dp)) {
                Text("Quick keys", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text("▶ runs the current file", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("✓ saves · the ⟨⟩ bar adds symbols", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("input() opens a native Android dialog", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Packages ▸ install pure-Python wheels from PyPI", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun TabStrip(vm: AppViewModel) {
    // Reading the counter makes dirty dots and renames recompose immediately.
    val revision = vm.tabVersion
    if (vm.openFiles.isEmpty()) return
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        itemsIndexed(vm.openFiles, key = { index, item -> item.path + index }) { index, item ->
            val active = index == vm.activeIndex
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (active) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.clickable { vm.switchTab(index) },
            ) {
                Row(
                    modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (item.dirty) {
                        Box(
                            Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.tertiary),
                        )
                        Spacer(Modifier.width(5.dp))
                    }
                    Text(
                        item.name,
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 132.dp),
                    )
                    Box(
                        Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .clickable { vm.closeTab(index) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Close ${item.name}",
                            modifier = Modifier.size(13.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun KeyBar(editor: EditorController?, tabSize: Int) {
    val keyboard = LocalSoftwareKeyboardController.current
    val keys = listOf(
        "Tab" to { editor?.tab() },
        "()" to { editor?.insert("()") },
        "[]" to { editor?.insert("[]") },
        "{}" to { editor?.insert("{}") },
        "\"" to { editor?.insert("\"") },
        "'" to { editor?.insert("'") },
        ":" to { editor?.insert(": ") },
        "=" to { editor?.insert(" = ") },
        "_" to { editor?.insert("_") },
        "#" to { editor?.insert("# ") },
        "←" to { editor?.move("left") },
        "↑" to { editor?.move("up") },
        "↓" to { editor?.move("down") },
        "→" to { editor?.move("right") },
        "↹" to { editor?.indent() },
        "⇤" to { editor?.dedent() },
        "↶" to { editor?.undo() },
        "↷" to { editor?.redo() },
        "⏎" to { editor?.newline() },
        "Find" to { editor?.find() },
        "⌨" to { keyboard?.hide() },
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 6.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        keys.forEach { (label, action) ->
            Surface(
                shape = RoundedCornerShape(7.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.clickable { action() },
            ) {
                Text(
                    label,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
fun ConsolePanel(vm: AppViewModel, modifier: Modifier = Modifier) {
    val clipboard = LocalClipboardManager.current
    val listState = rememberLazyListState()
    var input by remember { mutableStateOf("") }

    LaunchedEffect(vm.console.size) {
        if (vm.console.isNotEmpty()) {
            listState.scrollToItem(vm.console.lastIndex)
        }
    }

    Surface(modifier = modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(start = 12.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "OUTPUT",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (vm.running) {
                    Spacer(Modifier.width(8.dp))
                    CircularProgressIndicator(modifier = Modifier.size(11.dp), strokeWidth = 1.5.dp)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        vm.runLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { vm.consoleInputVisible = !vm.consoleInputVisible }) {
                    Text(">>>", fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                }
                TextButton(
                    onClick = {
                        val text = vm.console.joinToString("\n") { it.text }
                        clipboard.setText(AnnotatedString(text))
                    },
                ) {
                    Text("copy", fontSize = 11.sp)
                }
                TextButton(onClick = { vm.clearConsole() }) {
                    Text("clear", fontSize = 11.sp)
                }
                IconButton(onClick = { vm.consoleVisible = false }, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Hide output", modifier = Modifier.size(16.dp))
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp),
            ) {
                if (vm.console.isEmpty()) {
                    item {
                        Text(
                            "Run a file to see its output here.",
                            modifier = Modifier.padding(8.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                itemsIndexed(vm.console) { _, line ->
                    Text(
                        text = line.text.ifEmpty { " " },
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        color = if (line.error) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            if (vm.consoleInputVisible) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(">>>", fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.primary)
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp),
                        textStyle = MonoStyle.copy(fontSize = 12.sp),
                        singleLine = true,
                        placeholder = { Text("Python expression", fontSize = 12.sp) },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = {
                            if (input.isNotBlank()) {
                                vm.runSnippet(input)
                                input = ""
                            }
                        }),
                        shape = RoundedCornerShape(10.dp),
                    )
                    TextButton(
                        onClick = {
                            if (input.isNotBlank()) {
                                vm.runSnippet(input)
                                input = ""
                            }
                        },
                    ) {
                        Text("Run")
                    }
                }
            }
        }
    }
}
