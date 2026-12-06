package com.abinashgogoi.pyforge.ui

import android.annotation.SuppressLint
import android.graphics.Color
import android.view.View
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun EditorWebView(
    file: OpenFile?,
    loadKey: Int,
    dark: Boolean,
    fontSize: Int,
    tabSize: Int,
    wrap: Boolean,
    lineNumbers: Boolean,
    onController: (EditorController?) -> Unit,
    onChange: (String) -> Unit,
    onCursor: (Int, Int) -> Unit,
    onSave: () -> Unit,
    onRun: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val webView = remember(context) { WebView(context) }
    val bridge = remember { EditorJsBridge() }
    var ready by remember { mutableStateOf(false) }

    val latestChange by rememberUpdatedState(onChange)
    val latestCursor by rememberUpdatedState(onCursor)
    val latestSave by rememberUpdatedState(onSave)
    val latestRun by rememberUpdatedState(onRun)
    val latestController by rememberUpdatedState(onController)

    bridge.onReady = { ready = true }
    bridge.onChange = { text, _, _ -> latestChange(text) }
    bridge.onCursor = { line, column -> latestCursor(line, column) }
    bridge.onSave = { latestSave() }
    bridge.onRun = { latestRun() }

    DisposableEffect(webView) {
        webView.apply {
            setBackgroundColor(Color.TRANSPARENT)
            overScrollMode = View.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = true
            settings.allowContentAccess = false
            settings.cacheMode = WebSettings.LOAD_NO_CACHE
            settings.setSupportZoom(false)
            settings.builtInZoomControls = false
            settings.displayZoomControls = false
            settings.textZoom = 100
            settings.mediaPlaybackRequiresUserGesture = true
            addJavascriptInterface(bridge, "Android")
            loadUrl("file:///android_asset/editor/index.html")
        }
        latestController(EditorController(webView))
        onDispose {
            latestController(null)
            webView.removeJavascriptInterface("Android")
            webView.destroy()
        }
    }

    LaunchedEffect(ready, file?.path, loadKey) {
        if (!ready || file == null) return@LaunchedEffect
        val controller = EditorController(webView)
        controller.setDoc(file.text, file.mode, false, dark)
        controller.setOptions(fontSize, tabSize, wrap, lineNumbers, dark)
    }

    LaunchedEffect(ready, dark, fontSize, tabSize, wrap, lineNumbers) {
        if (!ready) return@LaunchedEffect
        EditorController(webView).setOptions(fontSize, tabSize, wrap, lineNumbers, dark)
    }

    AndroidView(
        factory = { webView },
        modifier = modifier.fillMaxSize(),
    )
}
