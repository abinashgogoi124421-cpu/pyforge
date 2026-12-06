package com.abinashgogoi.pyforge.py

/** Events emitted by the embedded interpreter back to the UI. */
sealed interface RunEvent {
    data class Output(val text: String, val error: Boolean) : RunEvent
    data class InputRequested(val prompt: String) : RunEvent
    data class Finished(val exitCode: Int, val seconds: Double) : RunEvent
    data class Crashed(val message: String) : RunEvent
}
