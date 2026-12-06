package com.abinashgogoi.pyforge.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.documentfile.provider.DocumentFile
import com.abinashgogoi.pyforge.core.FileNode
import com.abinashgogoi.pyforge.core.humanSize
import com.abinashgogoi.pyforge.ui.components.EmptyState
import com.abinashgogoi.pyforge.ui.components.FileBadge
import com.abinashgogoi.pyforge.ui.components.IconAction
import com.abinashgogoi.pyforge.ui.components.PfTopBar

@Composable
fun FilesScreen(vm: AppViewModel) {
    val context = LocalContext.current
    var showSearch by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var addMenu by remember { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<String?>(null) }

    val treePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) vm.addDeviceRoot(uri)
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val name = DocumentFile.fromSingleUri(context, uri)?.name ?: "imported"
            vm.importDocument(uri, name)
            showSearch = false
        }
    }

    val browser = vm.browser
    val canGoBack = when (browser) {
        is Browser.Workspace -> browser.dir.canonicalPath != vm.workspace.root.canonicalPath
        is Browser.Device -> true
    }
    val title = when (browser) {
        is Browser.Workspace -> "Workspace"
        is Browser.Device -> browser.name
    }
    val subtitle = when (browser) {
        is Browser.Workspace -> {
            val rel = vm.workspace.relativePath(browser.dir)
            if (rel.isBlank()) "${vm.workspaceFileCount} files · ${humanSize(vm.workspaceBytes)}" else "Workspace / $rel"
        }
        is Browser.Device -> "Device folder · read-only preview"
    }

    val filtered = if (query.isBlank()) vm.entries
    else vm.entries.filter { it.name.contains(query, ignoreCase = true) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            PfTopBar(
                title = title,
                subtitle = subtitle,
                onBack = if (canGoBack) {
                    { vm.goUp() }
                } else null,
                actions = {
                    IconAction(Icons.Default.Search, "Search") {
                        showSearch = !showSearch
                        if (!showSearch) query = ""
                    }
                    IconAction(Icons.Default.Refresh, "Refresh") { vm.refreshFiles() }
                    Box {
                        IconAction(Icons.Default.Add, "New") { addMenu = true }
                        DropdownMenu(expanded = addMenu, onDismissRequest = { addMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("New file") },
                                onClick = {
                                    addMenu = false
                                    vm.beginNewFile()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("New folder") },
                                onClick = {
                                    addMenu = false
                                    vm.beginNewFolder()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Import file") },
                                onClick = {
                                    addMenu = false
                                    filePicker.launch(arrayOf("*/*"))
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Add device folder") },
                                onClick = {
                                    addMenu = false
                                    treePicker.launch(null)
                                },
                            )
                        }
                    }
                },
            )

            if (showSearch) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    singleLine = true,
                    placeholder = { Text("Filter this folder") },
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                )
            }

            if (browser is Browser.Device) {
                val trail = vm.deviceTrail
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    trail.forEachIndexed { index, node ->
                        if (index > 0) {
                            Text(
                                "›",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp),
                            )
                        }
                        Text(
                            node.name,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (index == trail.lastIndex) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }

            when {
                vm.filesLoading && vm.entries.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                vm.filesError != null -> {
                    EmptyState(
                        title = "Can't read this folder",
                        body = vm.filesError ?: "",
                        modifier = Modifier.fillMaxSize(),
                        icon = Icons.Default.Refresh,
                    )
                }
                filtered.isEmpty() -> {
                    EmptyState(
                        title = if (query.isBlank()) "Nothing here yet" else "No matches",
                        body = if (query.isBlank()) {
                            if (browser is Browser.Workspace) {
                                "Create a Python file, import one from your device, or add a device folder."
                            } else {
                                "This folder is empty, or the file types are not visible to PyForge."
                            }
                        } else {
                            "Try a different filter."
                        },
                        modifier = Modifier.fillMaxSize(),
                        icon = Icons.Default.Add,
                    )
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 96.dp),
                    ) {
                        if (browser is Browser.Workspace &&
                            browser.dir.canonicalPath == vm.workspace.root.canonicalPath
                        ) {
                            item {
                                WorkspaceCard(vm)
                            }
                            if (vm.deviceRoots.isNotEmpty()) {
                                item {
                                    SectionHeader("Device folders")
                                }
                                items(vm.deviceRoots, key = { "root-${it.uri}" }) { root ->
                                    DeviceRootRow(
                                        root = root,
                                        onOpen = { vm.openDeviceRoot(root) },
                                        onRemove = { vm.removeDeviceRoot(root) },
                                    )
                                }
                                item {
                                    SectionHeader("Workspace files")
                                }
                            }
                        }
                        items(filtered, key = { it.path + (it.uri ?: "") }) { node ->
                            FileRow(
                                node = node,
                                menuOpen = menuFor == node.path,
                                onOpen = { vm.navigate(node) },
                                onMenu = { menuFor = node.path },
                                onDismissMenu = { menuFor = null },
                                onRename = {
                                    menuFor = null
                                    vm.beginRename(node)
                                },
                                onDelete = {
                                    menuFor = null
                                    vm.deleteTarget = node
                                },
                                onImport = {
                                    menuFor = null
                                    node.uri?.let { uri ->
                                        vm.importDocument(Uri.parse(uri), node.name)
                                    }
                                },
                            )
                            androidx.compose.material3.HorizontalDivider(
                                modifier = Modifier.padding(start = 72.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                            )
                        }
                    }
                }
            }
        }

        if (vm.currentWorkspaceDir() != null) {
            FloatingActionButton(
                onClick = { vm.beginNewFile() },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(20.dp),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                Icon(Icons.Default.Add, contentDescription = "New file")
            }
        }
    }
}

@Composable
private fun WorkspaceCard(vm: AppViewModel) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Local workspace", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    "${vm.workspaceFileCount} files · ${humanSize(vm.workspaceBytes)} · ${vm.pythonVersion}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "Files live inside the app. Import from Downloads anytime — no storage permission needed.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                "py",
                fontFamily = FontFamily.Monospace,
                fontSize = 30.sp,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text.uppercase(),
        modifier = Modifier.padding(start = 20.dp, end = 16.dp, top = 18.dp, bottom = 6.dp),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun DeviceRootRow(root: FileNode, onOpen: () -> Unit, onRemove: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FileBadge(root.name, com.abinashgogoi.pyforge.core.FileKind.Folder)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(root.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
            Text(
                "Granted through Android's file picker",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onRemove) {
            Icon(Icons.Default.MoreVert, contentDescription = "Remove folder", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun FileRow(
    node: FileNode,
    menuOpen: Boolean,
    onOpen: () -> Unit,
    onMenu: () -> Unit,
    onDismissMenu: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onImport: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FileBadge(node.name, node.kind)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                node.name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium,
            )
            val detail = when {
                node.isDir -> "Folder"
                node.displayDate.isNotBlank() -> "${node.displaySize} · ${node.displayDate}"
                else -> node.displaySize
            }
            if (detail.isNotBlank()) {
                Text(
                    detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
        if (node.isDir) {
            Icon(
                Icons.Default.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box {
            IconButton(onClick = onMenu) {
                Icon(Icons.Default.MoreVert, contentDescription = "Actions", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = onDismissMenu) {
                if (node.uri != null && !node.isDir) {
                    DropdownMenuItem(text = { Text("Import to workspace") }, onClick = onImport)
                }
                if (node.uri == null) {
                    DropdownMenuItem(text = { Text("Rename") }, onClick = onRename)
                    DropdownMenuItem(text = { Text("Delete") }, onClick = onDelete)
                }
                DropdownMenuItem(
                    text = { Text(if (node.isDir) "Open folder" else "Open") },
                    onClick = {
                        onDismissMenu()
                        onOpen()
                    },
                )
            }
        }
    }
}
