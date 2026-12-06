package com.abinashgogoi.pyforge.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import java.util.Locale

/** Read-mostly access to folders the user picked through the Storage Access Framework. */
class DocumentStore(private val context: Context) {

    fun takePermissions(uri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }
    }

    fun tree(uri: Uri): DocumentFile? = runCatching { DocumentFile.fromTreeUri(context, uri) }.getOrNull()

    fun rootNode(uri: Uri): FileNode? {
        val doc = tree(uri) ?: return null
        return FileNode(
            name = doc.name ?: "Device folder",
            path = uri.toString(),
            isDir = true,
            size = 0,
            modified = doc.lastModified(),
            uri = uri.toString(),
        )
    }

    fun list(dir: DocumentFile): List<FileNode> {
        val children = runCatching { dir.listFiles() }.getOrDefault(emptyArray())
        return children.map { doc ->
            val name = doc.name ?: "Untitled"
            FileNode(
                name = name,
                path = doc.uri.toString(),
                isDir = doc.isDirectory,
                size = doc.length(),
                modified = doc.lastModified(),
                uri = doc.uri.toString(),
            )
        }.sortedWith(compareByDescending<FileNode> { it.isDir }.thenBy { it.name.lowercase(Locale.ROOT) })
    }

    fun child(dir: DocumentFile, name: String): DocumentFile? =
        runCatching { dir.findFile(name) }.getOrNull()

    fun readText(uri: Uri, limit: Int = 8 * 1024 * 1024): String {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val buffer = ByteArray(64 * 1024)
                val out = java.io.ByteArrayOutputStream()
                var total = 0
                while (total < limit) {
                    val n = input.read(buffer, 0, minOf(buffer.size, limit - total))
                    if (n <= 0) break
                    out.write(buffer, 0, n)
                    total += n
                }
                out.toByteArray().toString(Charsets.UTF_8)
            } ?: ""
        }.getOrDefault("")
    }

    fun copyToWorkspace(workspace: Workspace, node: FileNode, dir: java.io.File): java.io.File? {
        val uri = node.uri?.let(Uri::parse) ?: return null
        val stream = context.contentResolver.openInputStream(uri) ?: return null
        return workspace.importStream(dir, node.name, stream)
    }

    fun writeTo(context: Context, target: Uri, text: String): Boolean {
        return runCatching {
            context.contentResolver.openOutputStream(target)?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
            true
        }.getOrDefault(false)
    }

    fun mimeOf(node: FileNode): String {
        val fromResolver = node.uri?.let { uri ->
            runCatching { context.contentResolver.getType(Uri.parse(uri)) }.getOrNull()
        }
        if (!fromResolver.isNullOrBlank()) return fromResolver
        return when (kindOf(node.name)) {
            FileKind.Python -> "text/x-python"
            FileKind.Json -> "application/json"
            FileKind.Markdown -> "text/markdown"
            FileKind.Text -> "text/plain"
            FileKind.Image -> "image/*"
            FileKind.Pdf -> "application/pdf"
            else -> "application/octet-stream"
        }
    }
}
