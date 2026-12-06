package com.abinashgogoi.pyforge.core

import android.content.Context
import android.net.Uri
import java.io.File
import java.io.InputStream
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** A single entry shown by the file browser. */
data class FileNode(
    val name: String,
    val path: String,
    val isDir: Boolean,
    val size: Long,
    val modified: Long,
    val uri: String? = null,
) {
    val file: File? get() = if (uri == null) File(path) else null
    val kind: FileKind get() = if (isDir) FileKind.Folder else kindOf(name)
    val displaySize: String get() = if (isDir) "" else humanSize(size)
    val displayDate: String get() = if (modified <= 0) "" else DATE.format(Date(modified))
}

enum class FileKind { Folder, Python, Text, Json, Markdown, Image, Pdf, Binary }

private val TEXT_EXT = setOf(
    "py", "pyw", "txt", "md", "markdown", "json", "jsonl", "csv", "tsv", "xml", "html",
    "htm", "css", "js", "mjs", "ts", "jsx", "tsx", "yaml", "yml", "toml", "ini", "cfg",
    "conf", "log", "sh", "bash", "zsh", "bat", "ps1", "kt", "kts", "java", "c", "h",
    "cpp", "hpp", "cc", "rs", "go", "rb", "php", "sql", "gradle", "properties", "env",
    "gitignore", "dockerfile", "makefile", "r", "lua", "swift", "dart", "vue", "svelte",
    "tex", "bib", "rst", "srt", "vtt", "diff", "patch", "pl", "scala", "clj", "ex",
    "exs", "erl", "hs", "ml", "nim", "zig", "asm", "s", "v", "sv", "vhd", "ino",
)

private val IMAGE_EXT = setOf("png", "jpg", "jpeg", "webp", "gif", "bmp", "heic", "heif", "svg")
private val PDF_EXT = setOf("pdf")

val DATE: SimpleDateFormat = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault())

fun extensionOf(name: String): String =
    name.substringAfterLast('.', "").lowercase(Locale.ROOT)

fun kindOf(name: String): FileKind {
    val ext = extensionOf(name)
    return when {
        ext == "py" || ext == "pyw" -> FileKind.Python
        ext == "json" || ext == "jsonl" -> FileKind.Json
        ext == "md" || ext == "markdown" -> FileKind.Markdown
        ext in IMAGE_EXT -> FileKind.Image
        ext in PDF_EXT -> FileKind.Pdf
        ext in TEXT_EXT -> FileKind.Text
        else -> FileKind.Binary
    }
}

fun isTextName(name: String): Boolean = kindOf(name) !in setOf(FileKind.Image, FileKind.Pdf, FileKind.Binary, FileKind.Folder)

fun humanSize(bytes: Long): String {
    if (bytes < 0) return ""
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return DecimalFormat("0.#").format(kb) + " KB"
    val mb = kb / 1024.0
    if (mb < 1024) return DecimalFormat("0.#").format(mb) + " MB"
    return DecimalFormat("0.##").format(mb / 1024.0) + " GB"
}

fun safeRelativePath(path: String): String =
    path.replace('\\', '/').split('/').filter { it.isNotBlank() && it != "." && it != ".." }
        .joinToString("/")

fun displayName(uri: Uri, fallback: String): String =
    uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':')?.takeIf { it.isNotBlank() }
        ?: fallback

fun readText(context: Context, node: FileNode, limit: Int = 8 * 1024 * 1024): String {
    val bytes = if (node.uri != null) {
        context.contentResolver.openInputStream(Uri.parse(node.uri))?.use { it.readLimited(limit) }
    } else {
        node.file?.inputStream()?.use { it.readLimited(limit) }
    } ?: return ""
    return bytes.toString(Charsets.UTF_8)
}

fun readBytes(context: Context, node: FileNode, limit: Int = 16 * 1024 * 1024): ByteArray {
    return if (node.uri != null) {
        context.contentResolver.openInputStream(Uri.parse(node.uri))?.use { it.readLimited(limit) } ?: ByteArray(0)
    } else {
        node.file?.inputStream()?.use { it.readLimited(limit) } ?: ByteArray(0)
    }
}

private fun InputStream.readLimited(limit: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(64 * 1024)
    var total = 0
    while (total < limit) {
        val n = read(buffer, 0, minOf(buffer.size, limit - total))
        if (n <= 0) break
        out.write(buffer, 0, n)
        total += n
    }
    return out.toByteArray()
}
