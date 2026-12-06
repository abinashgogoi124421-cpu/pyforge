package com.abinashgogoi.pyforge.py

import android.content.Context
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import org.json.JSONArray
import java.io.File

/**
 * Owns the single embedded CPython engine. One user script or REPL snippet may
 * execute at a time; the UI is told about every output chunk.
 */
object PyRuntime {

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var worker: Thread? = null

    @Volatile
    private var activeBridge: PyBridge? = null

    @Synchronized
    fun init(context: Context) {
        appContext = context.applicationContext
        ensureStarted()
    }

    @Synchronized
    fun ensureStarted() {
        if (Python.isStarted()) return
        val context = appContext ?: return
        Python.start(AndroidPlatform(context))
    }

    fun isRunning(): Boolean = worker?.isAlive == true

    fun runScript(
        context: Context,
        script: File,
        args: List<String>,
        cwd: File,
        siteDir: File,
        homeDir: File,
        tmpDir: File,
        listener: (RunEvent) -> Unit,
    ): Boolean = launch(context, listener) { module, bridge ->
        module.callAttr(
            "run_script",
            script.absolutePath,
            JSONArray(args).toString(),
            cwd.absolutePath,
            siteDir.absolutePath,
            homeDir.absolutePath,
            tmpDir.absolutePath,
            bridge,
        )
    }

    fun evalSnippet(
        context: Context,
        code: String,
        cwd: File,
        siteDir: File,
        homeDir: File,
        tmpDir: File,
        listener: (RunEvent) -> Unit,
    ): Boolean = launch(context, listener) { module, bridge ->
        module.callAttr(
            "eval_code",
            code,
            cwd.absolutePath,
            siteDir.absolutePath,
            homeDir.absolutePath,
            tmpDir.absolutePath,
            bridge,
        )
    }

    private fun launch(
        context: Context,
        listener: (RunEvent) -> Unit,
        body: (com.chaquo.python.PyObject, PyBridge) -> Unit,
    ): Boolean {
        appContext = context.applicationContext
        ensureStarted()
        synchronized(this) {
            if (worker?.isAlive == true) return false
            val bridge = PyBridge(listener)
            activeBridge = bridge
            val thread = Thread({
                try {
                    val module = Python.getInstance().getModule("pyforge_runner")
                    body(module, bridge)
                } catch (t: Throwable) {
                    bridge.fatal(t.stackTraceToString())
                }
            }, "pyforge-exec")
            thread.isDaemon = true
            worker = thread
            thread.start()
            return true
        }
    }

    fun stop() {
        activeBridge?.requestStop()
    }

    fun submitInput(value: String?) {
        activeBridge?.submitInput(value)
    }

    fun pythonVersion(): String {
        ensureStarted()
        return runCatching {
            val raw = Python.getInstance().getModule("sys").get("version").toString()
            "Python " + raw.substringBefore(' ').substringBefore('\n').trim()
        }.getOrElse { "Python 3.12" }
    }

    /** Generic JSON-in / JSON-out call into a bundled Python module. */
    fun callJson(moduleName: String, function: String, vararg args: Any?): String {
        ensureStarted()
        return Python.getInstance().getModule(moduleName)
            .callAttr(function, *args)
            .toString()
    }
}
