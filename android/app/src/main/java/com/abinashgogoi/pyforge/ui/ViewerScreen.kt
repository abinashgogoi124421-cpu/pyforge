package com.abinashgogoi.pyforge.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.abinashgogoi.pyforge.core.FileKind
import com.abinashgogoi.pyforge.core.humanSize
import com.abinashgogoi.pyforge.core.readBytes
import com.abinashgogoi.pyforge.core.readText
import com.abinashgogoi.pyforge.ui.components.IconAction
import com.abinashgogoi.pyforge.ui.components.PfTopBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream

@Composable
fun ViewerScreen(vm: AppViewModel, target: ViewerTarget, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val node = target.node
    val subtitle = buildString {
        if (node.size > 0) append(humanSize(node.size)).append(" · ")
        append(node.kind.name.lowercase())
    }
    val clipboard = LocalClipboardManager.current
    var textForCopy by remember(node.path) { mutableStateOf("") }

    Column(
        modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        PfTopBar(
            title = target.title,
            subtitle = subtitle,
            onBack = { vm.closeViewer() },
            actions = {
                if (node.kind == FileKind.Text || node.kind == FileKind.Markdown ||
                    node.kind == FileKind.Json || node.kind == FileKind.Python
                ) {
                    TextButton(onClick = {
                        if (textForCopy.isNotBlank()) {
                            clipboard.setText(AnnotatedString(textForCopy))
                            vm.notify("Copied to clipboard")
                        }
                    }) { Text("Copy", fontSize = 12.sp) }
                }
                if (node.uri != null && !node.isDir) {
                    TextButton(onClick = {
                        node.uri?.let { vm.importDocument(Uri.parse(it), node.name) }
                    }) { Text("Import", fontSize = 12.sp) }
                }
                IconAction(Icons.Default.Share, "Share or open elsewhere") {
                    shareNode(context, node, vm)
                }
            },
        )

        when (node.kind) {
            FileKind.Image -> ImageViewer(node)
            FileKind.Pdf -> PdfViewer(node)
            FileKind.Python, FileKind.Text, FileKind.Json, FileKind.Markdown -> TextViewer(node) { textForCopy = it }
            else -> HexViewer(node)
        }
    }
}

@Composable
private fun TextViewer(node: com.abinashgogoi.pyforge.core.FileNode, onLoaded: (String) -> Unit) {
    val context = LocalContext.current
    val text by produceState<String?>(null, node.path) {
        value = withContext(Dispatchers.IO) {
            runCatching { readText(context, node, limit = 2 * 1024 * 1024) }.getOrDefault("")
        }
        onLoaded(value ?: "")
    }

    if (text == null) {
        LoadingBox()
        return
    }

    val lines = remember(text) { text!!.lines().take(5000) }
    val truncated = node.size > 2L * 1024 * 1024 || text!!.lines().size > 5000

    Column(Modifier.fillMaxSize()) {
        if (truncated) {
            Surface(color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f)) {
                Text(
                    "Preview limited to the first 5,000 lines / 2 MB.",
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
            }
        }
        SelectionContainer {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp),
                contentPadding = PaddingValues(vertical = 10.dp),
            ) {
                itemsIndexed(lines) { index, line ->
                    Row {
                        Text(
                            "${index + 1}",
                            modifier = Modifier
                                .width(46.dp)
                                .padding(end = 8.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.End,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        )
                        Text(
                            line.ifEmpty { " " },
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HexViewer(node: com.abinashgogoi.pyforge.core.FileNode) {
    val context = LocalContext.current
    val bytes by produceState<ByteArray?>(null, node.path) {
        value = withContext(Dispatchers.IO) {
            runCatching { readBytes(context, node, limit = 4096) }.getOrDefault(ByteArray(0))
        }
    }

    if (bytes == null) {
        LoadingBox()
        return
    }

    val data = bytes!!
    val dump = remember(data) { buildHexDump(data) }
    Column(Modifier.fillMaxSize()) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
            Text(
                "Binary preview · first ${data.size} bytes",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        SelectionContainer {
            Text(
                dump,
                modifier = Modifier
                    .fillMaxSize()
                    .horizontalScroll(rememberScrollState())
                    .padding(12.dp),
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                lineHeight = 16.sp,
            )
        }
    }
}

@Composable
private fun ImageViewer(node: com.abinashgogoi.pyforge.core.FileNode) {
    val context = LocalContext.current
    // first = decode finished, second = bitmap (null when unsupported)
    val state by produceState<Pair<Boolean, Bitmap?>>(false to null, node.path) {
        val decoded = withContext(Dispatchers.IO) {
            runCatching { decodeImage(context, node, 2048) }.getOrNull()
        }
        value = true to decoded
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(androidx.compose.ui.graphics.Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        if (!state.first) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            return@Box
        }
        val image = state.second
        if (image == null) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "Can't preview this image",
                    color = androidx.compose.ui.graphics.Color.White,
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "This Android version may not support the format.",
                    color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.6f),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            return@Box
        }
        var scale by remember { mutableFloatStateOf(1f) }
        var offset by remember { mutableStateOf(Offset.Zero) }
        val transform = rememberTransformableState { zoomChange, panChange, _ ->
            scale = (scale * zoomChange).coerceIn(1f, 7f)
            offset = if (scale > 1f) offset + panChange else Offset.Zero
        }
        Image(
            bitmap = image.asImageBitmap(),
            contentDescription = node.name,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offset.x,
                    translationY = offset.y,
                )
                .pointInputReset { scale = 1f; offset = Offset.Zero }
                .transformable(transform),
        )
        Text(
            if (scale > 1.01f) "double-tap to reset" else "pinch to zoom",
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(14.dp),
            fontSize = 10.sp,
            color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.65f),
        )
    }
}

private fun Modifier.pointInputReset(reset: () -> Unit): Modifier = this.then(
    Modifier.pointerInput(Unit) {
        detectTapGestures(onDoubleTap = { reset() })
    },
)

@Composable
private fun PdfViewer(node: com.abinashgogoi.pyforge.core.FileNode) {
    val context = LocalContext.current
    val pageCount by produceState<Int?>(null, node.path) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                openPfd(context, node)?.use { pfd ->
                    PdfRenderer(pfd).use { it.pageCount }
                }
            }.getOrNull()
        }
    }

    val count = pageCount
    if (count == null) {
        LoadingBox()
        return
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val widthPx = with(density) { maxWidth.toPx() }.toInt().coerceAtLeast(320)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(count) { index ->
                PdfPage(node, index, widthPx)
                Text(
                    "Page ${index + 1} / $count",
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun PdfPage(node: com.abinashgogoi.pyforge.core.FileNode, index: Int, widthPx: Int) {
    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(null, node.path, index, widthPx) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                openPfd(context, node)?.use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        if (index >= renderer.pageCount) return@use null
                        renderer.openPage(index).use { page ->
                            val scale = widthPx.toFloat() / page.width
                            val height = (page.height * scale).toInt().coerceAtLeast(1)
                            val bmp = Bitmap.createBitmap(widthPx, height, Bitmap.Config.RGB_565)
                            bmp.eraseColor(AndroidColor.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            bmp
                        }
                    }
                }
            }.getOrNull()
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shadowElevation = 2.dp,
    ) {
        val image = bitmap
        if (image != null) {
            Image(
                bitmap = image.asImageBitmap(),
                contentDescription = "Page ${index + 1}",
                modifier = Modifier.fillMaxWidth(),
                contentScale = ContentScale.FillWidth,
            )
        } else {
            Box(Modifier.fillMaxWidth().height(420.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
            }
        }
    }
}

@Composable
private fun LoadingBox() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}

// --------------------------------------------------------------------------- #
// Helpers
// --------------------------------------------------------------------------- #

private fun openStream(context: Context, node: com.abinashgogoi.pyforge.core.FileNode): InputStream? {
    return if (node.uri != null) {
        context.contentResolver.openInputStream(Uri.parse(node.uri))
    } else {
        node.file?.inputStream()
    }
}

private fun openPfd(context: Context, node: com.abinashgogoi.pyforge.core.FileNode): ParcelFileDescriptor? {
    return if (node.uri != null) {
        context.contentResolver.openFileDescriptor(Uri.parse(node.uri), "r")
    } else {
        node.file?.let { ParcelFileDescriptor.open(it, ParcelFileDescriptor.MODE_READ_ONLY) }
    }
}

private fun decodeImage(context: Context, node: com.abinashgogoi.pyforge.core.FileNode, maxDim: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    openStream(context, node)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= maxDim || bounds.outHeight / (sample * 2) >= maxDim) {
        sample *= 2
    }
    val options = BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    return openStream(context, node)?.use { BitmapFactory.decodeStream(it, null, options) }
}

private fun buildHexDump(data: ByteArray): String {
    if (data.isEmpty()) return "No bytes to preview."
    val out = StringBuilder()
    var offset = 0
    while (offset < data.size) {
        val length = minOf(16, data.size - offset)
        out.append(String.format("%08x  ", offset))
        for (i in 0 until 16) {
            if (i < length) out.append(String.format("%02x ", data[offset + i])) else out.append("   ")
            if (i == 7) out.append(' ')
        }
        out.append(" |")
        for (i in 0 until length) {
            val value = data[offset + i].toInt() and 0xFF
            out.append(if (value in 32..126) value.toChar() else '.')
        }
        out.append("|\n")
        offset += length
    }
    return out.toString()
}

private fun shareNode(context: Context, node: com.abinashgogoi.pyforge.core.FileNode, vm: AppViewModel) {
    runCatching {
        val uri: Uri = if (node.uri != null) {
            Uri.parse(node.uri)
        } else {
            val file = File(node.path)
            FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        }
        val mime = when (node.kind) {
            FileKind.Python -> "text/x-python"
            FileKind.Json -> "application/json"
            FileKind.Markdown -> "text/markdown"
            FileKind.Text -> "text/plain"
            FileKind.Image -> "image/*"
            FileKind.Pdf -> "application/pdf"
            else -> "application/octet-stream"
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, node.name))
    }.onFailure {
        vm.notify("No app can open this file")
    }
}
