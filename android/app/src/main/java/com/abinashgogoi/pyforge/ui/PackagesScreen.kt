package com.abinashgogoi.pyforge.ui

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abinashgogoi.pyforge.core.humanSize
import com.abinashgogoi.pyforge.py.ExtrasInfo
import com.abinashgogoi.pyforge.py.InstalledPackage
import com.abinashgogoi.pyforge.py.LookupResult
import com.abinashgogoi.pyforge.ui.components.EmptyState
import com.abinashgogoi.pyforge.ui.components.IconAction
import com.abinashgogoi.pyforge.ui.components.PfTopBar
import com.abinashgogoi.pyforge.ui.theme.PfAmber
import com.abinashgogoi.pyforge.ui.theme.PfBlue
import com.abinashgogoi.pyforge.ui.theme.PfGreen

@Composable
fun PackagesScreen(vm: AppViewModel) {
    var tab by remember { mutableIntStateOf(0) }
    var uninstallTarget by remember { mutableStateOf<InstalledPackage?>(null) }

    Column(Modifier.fillMaxSize()) {
        PfTopBar(
            title = "Packages",
            subtitle = "${vm.installed.size} importable packages · pure-Python + ML extras",
            actions = {
                IconAction(Icons.Default.Refresh, "Refresh") { vm.refreshInstalled() }
            },
        )

        TabRow(
            selectedTabIndex = tab,
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.primary,
        ) {
            Tab(
                selected = tab == 0,
                onClick = { tab = 0 },
                text = { Text("Installed") },
                icon = { Text("${vm.installed.size}", fontSize = 11.sp) },
            )
            Tab(
                selected = tab == 1,
                onClick = { tab = 1 },
                text = { Text("PyPI") },
                icon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp)) },
            )
        }

        if (vm.pipBusy || vm.installLog.isNotEmpty()) {
            InstallStatus(vm)
        }

        if (tab == 0) {
            InstalledTab(vm, onUninstall = { uninstallTarget = it })
        } else {
            PypiTab(vm)
        }
    }

    uninstallTarget?.let { pkg ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { uninstallTarget = null },
            title = { Text("Remove ${pkg.name}?") },
            text = {
                Text("The package directory will be deleted from PyForge. Your files stay untouched.")
            },
            confirmButton = {
                TextButton(onClick = {
                    uninstallTarget = null
                    vm.uninstallPackage(pkg.name)
                }) { Text("Remove") }
            },
            dismissButton = {
                TextButton(onClick = { uninstallTarget = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun InstallStatus(vm: AppViewModel) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (vm.pipBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                } else {
                    Icon(Icons.Default.ShoppingCart, contentDescription = null, tint = PfGreen, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(10.dp))
                }
                Text(
                    vm.pipStatus.ifBlank { "Package manager" },
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f),
                )
                if (!vm.pipBusy) {
                    IconButton(onClick = { vm.dismissInstallLog() }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Dismiss", modifier = Modifier.size(16.dp))
                    }
                }
            }
            if (vm.installLog.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                LazyColumn(modifier = Modifier.heightIn(max = 96.dp)) {
                    items(vm.installLog.takeLast(8)) { line ->
                        Text(
                            line,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InstalledTab(vm: AppViewModel, onUninstall: (InstalledPackage) -> Unit) {
    if (vm.packagesLoading && vm.installed.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    if (vm.installed.isEmpty() && vm.extras.isEmpty()) {
        EmptyState(
            title = "No packages yet",
            body = "Built-in batteries appear here after the first launch. Add pure-Python packages from the PyPI tab.",
            modifier = Modifier.fillMaxSize(),
            icon = Icons.Default.ShoppingCart,
        )
        return
    }

    val userPackages = vm.installed.filter { !it.bundled }
    val bundled = vm.installed.filter { it.bundled }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        if (vm.extras.isNotEmpty()) {
            item { PackageHeader("Optional ML extras") }
            items(vm.extras, key = { "extra-${it.name}" }) { extra ->
                ExtrasRow(vm, extra)
                HorizontalDivider(
                    modifier = Modifier.padding(start = 18.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                )
            }
        }
        if (userPackages.isNotEmpty()) {
            item { PackageHeader("Installed by you") }
            items(userPackages, key = { "user-${it.name}" }) { pkg ->
                PackageRow(pkg) { onUninstall(pkg) }
                HorizontalDivider(
                    modifier = Modifier.padding(start = 18.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                )
            }
        }
        if (bundled.isNotEmpty()) {
            item { PackageHeader("Built into the app") }
            items(bundled, key = { "bundled-${it.name}" }) { pkg ->
                PackageRow(pkg) { onUninstall(pkg) }
                HorizontalDivider(
                    modifier = Modifier.padding(start = 18.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                )
            }
        }
    }
}

@Composable
private fun ExtrasRow(vm: AppViewModel, extra: ExtrasInfo) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = PfBlue.copy(alpha = 0.15f),
            modifier = Modifier.size(38.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    "ML",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = PfBlue,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(extra.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Spacer(Modifier.width(8.dp))
                Text(
                    if (extra.installed) extra.installedVersion.ifBlank { extra.version } else extra.version,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                extra.summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                when {
                    !extra.supported -> "Not available for ${extra.abi}"
                    extra.installed -> "Installed on this device"
                    else -> "One-time download · ${humanSize(extra.size)}"
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (extra.supported) MaterialTheme.colorScheme.onSurfaceVariant
                else MaterialTheme.colorScheme.error,
            )
        }
        Spacer(Modifier.width(8.dp))
        when {
            vm.extrasBusy -> CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
            extra.installed -> OutlinedButton(
                onClick = { vm.removeExtras(extra.name) },
                shape = RoundedCornerShape(12.dp),
            ) { Text("Remove") }
            else -> Button(
                onClick = { vm.installExtras(extra.name) },
                enabled = extra.supported,
                shape = RoundedCornerShape(12.dp),
            ) { Text("Install") }
        }
    }
}

@Composable
private fun PackageHeader(text: String) {
    Text(
        text.uppercase(),
        modifier = Modifier.padding(start = 20.dp, end = 16.dp, top = 16.dp, bottom = 6.dp),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun PackageRow(pkg: InstalledPackage, onUninstall: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = (if (pkg.bundled) PfAmber else PfGreen).copy(alpha = 0.15f),
            modifier = Modifier.size(38.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    pkg.name.take(1).uppercase(),
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = if (pkg.bundled) PfAmber else PfGreen,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(pkg.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Spacer(Modifier.width(8.dp))
                Text(
                    pkg.version,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (pkg.summary.isNotBlank()) {
                Text(
                    pkg.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (!pkg.bundled) {
            IconButton(onClick = onUninstall) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = "Remove ${pkg.name}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private val SUGGESTIONS = listOf(
    "requests", "rich", "openpyxl", "python-docx", "tabulate", "faker",
    "tqdm", "pyperclip", "markdown", "pyyaml", "beautifulsoup4", "pytz",
)

@Composable
private fun PypiTab(vm: AppViewModel) {
    val keyboard = LocalSoftwareKeyboardController.current
    var versionMenu by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf(vm.pypiQuery) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 28.dp),
    ) {
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Column(Modifier.padding(14.dp)) {
                    Text("Find a package on PyPI", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Runtime installs are limited to pure-Python wheels. Native packages are baked into the APK at build time.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            placeholder = { Text("package name") },
                            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                            shape = RoundedCornerShape(12.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = {
                                keyboard?.hide()
                                vm.lookupPackage(query)
                            }),
                        )
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = {
                                keyboard?.hide()
                                vm.lookupPackage(query)
                            },
                            enabled = !vm.lookupBusy && query.isNotBlank(),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text("Look up")
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        SUGGESTIONS.forEach { name ->
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.clickable {
                                    query = name
                                    vm.lookupPackage(name)
                                },
                            ) {
                                Text(
                                    name,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (vm.lookupBusy) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(12.dp))
                    Text("Resolving on PyPI…", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        vm.lookupResult?.let { result ->
            item {
                LookupCard(vm, result) { versionMenu = true }
            }
            if (versionMenu && result.versions.isNotEmpty()) {
                item { VersionList(vm, result) { versionMenu = false } }
            }
        }

        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.6f),
            ) {
                Column(Modifier.padding(14.dp)) {
                    Text("How installs work", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "PyForge downloads the wheel, checks its SHA-256, and unpacks it into a private site-packages folder. The embedded interpreter puts that folder first on sys.path, so user installs win over bundled versions.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "No pip binary is required, and nothing is written outside the app sandbox.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    if (versionMenu) {
        // Rendered inside the list above.
    }
}

@Composable
private fun LookupCard(vm: AppViewModel, result: LookupResult, onVersions: () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(result.name, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                SourcePill(if (result.installable) "pure wheel" else "not installable", result.installable)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "v${result.version}${if (result.size > 0) " · ${humanSize(result.size)}" else ""}",
                style = MaterialTheme.typography.labelMedium,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (result.summary.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(result.summary, style = MaterialTheme.typography.bodySmall)
            }
            if (result.license.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "License: ${result.license.take(80)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (result.requiresPython.isNotBlank()) {
                Text(
                    "Requires Python: ${result.requiresPython}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (result.note.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                ) {
                    Text(
                        result.note,
                        modifier = Modifier.padding(10.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = { vm.planInstall(result) },
                    enabled = result.installable && !vm.pipBusy,
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(if (result.installable) "Install ${result.name}" else "Unavailable")
                }
                Spacer(Modifier.width(8.dp))
                OutlinedButton(
                    onClick = onVersions,
                    enabled = result.versions.isNotEmpty(),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Versions")
                }
            }
        }
    }
}

@Composable
private fun VersionList(vm: AppViewModel, result: LookupResult, onPick: () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 2.dp),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(Modifier.padding(10.dp)) {
            Text(
                "Choose a version",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
            )
            LazyColumn(modifier = Modifier.heightIn(max = 210.dp)) {
                items(result.versions.take(30)) { version ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = version.installable && !vm.lookupBusy) {
                                onPick()
                                vm.lookupPackageVersion(result.name, version.version)
                            }
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            version.version,
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            if (version.installable) "pure" else "needs build",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (version.installable) PfGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SourcePill(text: String, positive: Boolean) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (positive) PfGreen.copy(alpha = 0.16f) else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
    ) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            color = if (positive) PfGreen else MaterialTheme.colorScheme.onErrorContainer,
        )
    }
}
