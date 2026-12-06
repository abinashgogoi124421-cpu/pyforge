package com.abinashgogoi.pyforge.ui

import java.io.File

/** An editable workspace file with in-memory text. */
class OpenFile(
    var file: File,
    var text: String,
    val mode: String,
) {
    var dirty: Boolean = false
    val name: String get() = file.name
    val path: String get() = file.absolutePath
}

data class ConsoleLine(val text: String, val error: Boolean = false)

enum class Screen { Files, Editor, Packages, Settings }

sealed interface Browser {
    data class Workspace(val dir: File) : Browser
    data class Device(val uri: String, val name: String) : Browser
}

enum class NameKind { NewFile, NewFolder, Rename }

data class NamePrompt(val kind: NameKind, val initial: String = "")

sealed interface ViewerTarget {
    val title: String
    val node: com.abinashgogoi.pyforge.core.FileNode

    data class WorkspaceFile(override val node: com.abinashgogoi.pyforge.core.FileNode) : ViewerTarget {
        override val title: String get() = node.name
    }

    data class DeviceFile(override val node: com.abinashgogoi.pyforge.core.FileNode) : ViewerTarget {
        override val title: String get() = node.name
    }
}

fun editorMode(name: String): String {
    return when (name.substringAfterLast('.', "").lowercase()) {
        "py", "pyw" -> "python"
        "json", "jsonl" -> "javascript"
        "js", "mjs", "ts", "jsx", "tsx" -> "javascript"
        "md", "markdown" -> "markdown"
        "html", "htm", "xml", "svg", "vue", "svelte" -> "xml"
        "css", "scss", "less" -> "css"
        "yaml", "yml", "toml", "ini", "cfg", "conf", "sh", "bash", "kt", "java", "c", "h",
        "cpp", "hpp", "rs", "go", "rb", "php", "sql", "txt", "csv", "tsv", "log", "" -> "text"
        else -> "text"
    }
}

fun splitArgs(raw: String): List<String> {
    if (raw.isBlank()) return emptyList()
    val result = mutableListOf<String>()
    val regex = Regex("\"([^\"]*)\"|'([^']*)'|(\\S+)")
    for (match in regex.findAll(raw)) {
        val value = match.groupValues[1].ifEmpty { match.groupValues[2].ifEmpty { match.groupValues[3] } }
        if (value.isNotEmpty()) result.add(value)
    }
    return result
}
