package com.abinashgogoi.pyforge.core

import android.content.Context
import java.io.File
import java.io.InputStream
import java.util.Locale

/**
 * App-private workspace. Everything here survives backups and updates, and is
 * reachable by the embedded interpreter without any storage permission.
 */
class Workspace(private val context: Context) {

    val root: File = File(context.filesDir, "workspace")
    val siteDir: File = File(context.filesDir, "python-site")
    val homeDir: File = File(context.filesDir, "home")
    val tmpDir: File = File(context.cacheDir, "tmp")
    val wheelCache: File = File(context.cacheDir, "wheels")

    private val seedMarker: File = File(context.filesDir, ".pyforge-seeded")

    init {
        listOf(root, siteDir, homeDir, tmpDir, wheelCache).forEach { it.mkdirs() }
    }

    fun seedIfNeeded() {
        if (seedMarker.exists()) return
        if (root.listFiles()?.isEmpty() != false) {
            runCatching { copyAssetTree("samples", root) }
        }
        runCatching { seedMarker.writeText("1") }
    }

    private fun copyAssetTree(assetPath: String, target: File) {
        val children = context.assets.list(assetPath) ?: return
        if (children.isEmpty()) {
            target.parentFile?.mkdirs()
            context.assets.open(assetPath).use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            }
            return
        }
        target.mkdirs()
        for (child in children) copyAssetTree("$assetPath/$child", File(target, child))
    }

    fun list(dir: File): List<FileNode> {
        if (!dir.exists() || !dir.isDirectory) return emptyList()
        return dir.listFiles()
            ?.map {
                FileNode(
                    name = it.name,
                    path = it.absolutePath,
                    isDir = it.isDirectory,
                    size = if (it.isFile) it.length() else 0,
                    modified = it.lastModified(),
                )
            }
            ?.sortedWith(compareByDescending<FileNode> { it.isDir }.thenBy { it.name.lowercase(Locale.ROOT) })
            ?: emptyList()
    }

    fun read(file: File, limit: Int = 8 * 1024 * 1024): String {
        if (!file.exists() || file.length() > limit) return ""
        return runCatching { file.readText(Charsets.UTF_8) }.getOrDefault("")
    }

    fun write(file: File, text: String): Boolean {
        return runCatching {
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, ".${file.name}.tmp")
            tmp.writeText(text, Charsets.UTF_8)
            if (!tmp.renameTo(file)) {
                file.writeText(text, Charsets.UTF_8)
                tmp.delete()
            }
            true
        }.getOrDefault(false)
    }

    fun createFile(dir: File, rawName: String): File? {
        val name = sanitize(rawName) ?: return null
        var target = File(dir, name)
        if (target.exists()) target = unique(dir, name)
        return runCatching {
            target.parentFile?.mkdirs()
            target.createNewFile()
            target
        }.getOrNull()
    }

    fun createDir(dir: File, rawName: String): File? {
        val name = sanitize(rawName) ?: return null
        var target = File(dir, name)
        if (target.exists()) target = unique(dir, name)
        return if (target.mkdirs()) target else null
    }

    fun rename(file: File, rawName: String): File? {
        val name = sanitize(rawName) ?: return null
        val target = File(file.parentFile, name)
        if (target.absolutePath == file.absolutePath) return file
        if (target.exists()) return null
        return if (file.renameTo(target)) target else null
    }

    fun delete(file: File): Boolean {
        if (!file.exists()) return true
        return file.deleteRecursively()
    }

    fun importStream(dir: File, rawName: String, input: InputStream): File? {
        val name = sanitize(rawName) ?: return null
        var target = File(dir, name)
        if (target.exists()) target = unique(dir, name)
        return runCatching {
            target.parentFile?.mkdirs()
            target.outputStream().use { out -> input.use { it.copyTo(out) } }
            target
        }.getOrNull()
    }

    fun unique(dir: File, name: String): File {
        val ext = name.substringAfterLast('.', "")
        val base = if (ext.isEmpty()) name else name.dropLast(ext.length + 1)
        var i = 1
        while (true) {
            val candidate = File(dir, if (ext.isEmpty()) "$base ($i)" else "$base ($i).$ext")
            if (!candidate.exists()) return candidate
            i++
        }
    }

    fun sanitize(raw: String): String? {
        val name = raw.trim().replace('/', '_').replace('\\', '_')
        if (name.isEmpty() || name == "." || name == "..") return null
        if (name.length > 120) return null
        return name
    }

    fun isInsideRoot(file: File): Boolean =
        runCatching { file.canonicalPath.startsWith(root.canonicalPath + File.separator) || file.canonicalPath == root.canonicalPath }
            .getOrDefault(false)

    fun relativePath(file: File): String =
        runCatching { file.canonicalPath.removePrefix(root.canonicalPath).trimStart(File.separatorChar) }
            .getOrDefault(file.name)

    fun stats(): Pair<Int, Long> {
        var count = 0
        var bytes = 0L
        root.walkTopDown().forEach {
            if (it.isFile) {
                count++
                bytes += it.length()
            }
        }
        return count to bytes
    }

    fun clearWorkspace() {
        root.listFiles()?.forEach { it.deleteRecursively() }
        seedMarker.delete()
    }
}
