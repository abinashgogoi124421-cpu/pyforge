package com.abinashgogoi.pyforge.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
fun PyForgeRoot(vm: AppViewModel) {
    val context = LocalContext.current
    val activity = context.findActivity()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(vm.messageId) {
        val text = vm.message ?: return@LaunchedEffect
        snackbar.showSnackbar(text)
        vm.consumeMessage()
    }

    BackHandler {
        when {
            vm.viewer != null -> vm.closeViewer()
            vm.screen == Screen.Editor -> vm.screen = Screen.Files
            vm.screen == Screen.Packages || vm.screen == Screen.Settings -> vm.screen = Screen.Files
            else -> if (!vm.goUp()) activity?.finish()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                if (vm.viewer == null) {
                    PfBottomBar(vm)
                }
            },
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .imePadding(),
            ) {
                when (vm.screen) {
                    Screen.Files -> FilesScreen(vm)
                    Screen.Packages -> PackagesScreen(vm)
                    Screen.Settings -> SettingsScreen(vm)
                    // The editor is hosted below so its WebView survives tab switches.
                    Screen.Editor -> Unit
                }

                val editorVisible = vm.screen == Screen.Editor
                Box(
                    modifier = if (editorVisible) {
                        Modifier.fillMaxSize()
                    } else {
                        Modifier.size(0.dp)
                    },
                ) {
                    EditorScreen(vm, visible = editorVisible)
                }
            }
        }

        vm.viewer?.let { target ->
            ViewerScreen(vm, target, modifier = Modifier.fillMaxSize())
        }

        PfDialogs(vm)
    }
}

@Composable
private fun PfBottomBar(vm: AppViewModel) {
    val items = listOf(
        Triple(Screen.Files, "Files", Icons.Default.List),
        Triple(Screen.Editor, "Editor", Icons.Default.Edit),
        Triple(Screen.Packages, "Packages", Icons.Default.ShoppingCart),
        Triple(Screen.Settings, "Settings", Icons.Default.Settings),
    )
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = androidx.compose.ui.unit.Dp.Hairline,
    ) {
        items.forEach { (screen, label, icon) ->
            NavigationBarItem(
                selected = vm.screen == screen,
                onClick = { vm.screen = screen },
                icon = { Icon(icon, contentDescription = label) },
                label = { Text(label) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    selectedTextColor = MaterialTheme.colorScheme.onSurface,
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
        }
    }
}

fun Context.findActivity(): Activity? {
    var current: Context = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return current as? Activity
}
