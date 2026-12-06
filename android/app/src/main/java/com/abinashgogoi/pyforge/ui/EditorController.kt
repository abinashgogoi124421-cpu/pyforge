package com.abinashgogoi.pyforge.ui

import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebView
import org.json.JSONObject

/** Thin, string-safe wrapper around the JavaScript editor API. */
class EditorController(private val web: WebView) {

    private fun js(code: String) {
        web.evaluateJavascript(code, null)
    }

    fun setDoc(text: String, mode: String, readOnly: Boolean, dark: Boolean) {
        js("PyForge.setDoc(${JSONObject.quote(text)}, ${JSONObject.quote(mode)}, $readOnly, $dark);")
    }

    fun setOptions(fontSize: Int, tabSize: Int, wrap: Boolean, lineNumbers: Boolean, dark: Boolean) {
        js("PyForge.setOptions($fontSize, $tabSize, $wrap, $lineNumbers, $dark);")
    }

    fun insert(text: String) = js("PyForge.insert(${JSONObject.quote(text)});")

    fun newline() = js("PyForge.newline();")

    fun tab() = js("PyForge.tab();")

    fun indent() = js("PyForge.indent();")

    fun dedent() = js("PyForge.dedent();")

    fun move(direction: String) = js("PyForge.move(${JSONObject.quote(direction)});")

    fun undo() = js("PyForge.undo();")

    fun redo() = js("PyForge.redo();")

    fun find() = js("PyForge.find();")

    fun findNext() = js("PyForge.findNext();")

    fun selectAll() = js("PyForge.selectAll();")

    fun focus() = js("PyForge.focus();")

    fun refresh() = js("PyForge.refresh();")

    fun getDoc(callback: (String) -> Unit) {
        web.evaluateJavascript("PyForge.getValue();") { value ->
            callback(decodeJsString(value))
        }
    }

    private fun decodeJsString(raw: String?): String {
        if (raw.isNullOrBlank() || raw == "null") return ""
        return runCatching { JSONObject("{\"v\":$raw}").getString("v") }.getOrDefault("")
    }
}

class EditorJsBridge {
    private val main = Handler(Looper.getMainLooper())

    var onReady: () -> Unit = {}
    var onChange: (String, Int, Int) -> Unit = { _, _, _ -> }
    var onCursor: (Int, Int) -> Unit = { _, _ -> }
    var onSave: () -> Unit = {}
    var onRun: () -> Unit = {}

    @JavascriptInterface
    fun ready() {
        main.post { onReady() }
    }

    @JavascriptInterface
    fun change(text: String, line: Int, column: Int) {
        main.post { onChange(text, line, column) }
    }

    @JavascriptInterface
    fun cursor(line: Int, column: Int) {
        main.post { onCursor(line, column) }
    }

    @JavascriptInterface
    fun saveRequested() {
        main.post { onSave() }
    }

    @JavascriptInterface
    fun runRequested() {
        main.post { onRun() }
    }

    @JavascriptInterface
    fun log(message: String) {
        android.util.Log.d("PyForgeEditor", message)
    }
}
