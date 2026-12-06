package com.abinashgogoi.pyforge.py

import android.os.Handler
import android.os.Looper
import java.util.concurrent.LinkedBlockingQueue

/**
 * The object Python sees as `bridge`. Method names are called verbatim from
 * Python, so keep them stable and Java-friendly.
 */
class PyBridge(private val listener: (RunEvent) -> Unit) {

    private val main = Handler(Looper.getMainLooper())
    private val out = StringBuilder()
    private val err = StringBuilder()
    private var scheduled = false
    private val inputs = LinkedBlockingQueue<String?>()

    @Volatile
    private var stopRequested = false

    private val flushRunnable = Runnable { flushNow() }

    fun stdout(text: String) = append(text, false)

    fun stderr(text: String) = append(text, true)

    @Synchronized
    private fun append(text: String, error: Boolean) {
        if (text.isEmpty()) return
        (if (error) err else out).append(text)
        if (!scheduled) {
            scheduled = true
            main.postDelayed(flushRunnable, 40)
        }
    }

    private fun flushNow() {
        val pendingOut: String
        val pendingErr: String
        synchronized(this) {
            pendingOut = out.toString()
            pendingErr = err.toString()
            out.setLength(0)
            err.setLength(0)
            scheduled = false
        }
        if (pendingOut.isNotEmpty()) listener(RunEvent.Output(pendingOut, false))
        if (pendingErr.isNotEmpty()) listener(RunEvent.Output(pendingErr, true))
    }

    /** Blocks the Python thread until the user answers (or cancels). */
    fun requestInput(prompt: String): String? {
        main.post { listener(RunEvent.InputRequested(prompt)) }
        return inputs.take()
    }

    fun shouldStop(): Boolean = stopRequested

    fun requestStop() {
        stopRequested = true
        inputs.offer(null)
    }

    fun submitInput(value: String?) {
        inputs.offer(value)
    }

    fun finish(exitCode: Int, seconds: Double) {
        main.removeCallbacks(flushRunnable)
        main.post {
            flushNow()
            listener(RunEvent.Finished(exitCode, seconds))
        }
    }

    fun fatal(message: String) {
        main.removeCallbacks(flushRunnable)
        main.post {
            flushNow()
            listener(RunEvent.Crashed(message))
        }
    }
}
