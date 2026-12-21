package com.gursoft.earpage.platform

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineNode
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume

actual suspend fun openPdf(path: String): PdfDoc? = withContext(Dispatchers.IO) {
    runCatching {
        val file = File(path)
        val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        AndroidPdfDoc(file, pfd, PdfRenderer(pfd))
    }.getOrNull()
}

/**
 * Sayfa çizimi Android'in yerleşik PdfRenderer'ı ile,
 * metin çıkarma ve içindekiler PdfBox-Android ile, OCR ML Kit ile yapılır.
 */
private class AndroidPdfDoc(
    private val file: File,
    private val pfd: ParcelFileDescriptor,
    private val renderer: PdfRenderer,
) : PdfDoc {

    private val renderLock = Any()
    private val boxLock = Any()
    private var box: PDDocument? = null
    private var closed = false

    override val pageCount: Int = renderer.pageCount
    private val aspects = FloatArray(pageCount) { -1f }

    private fun pdfBox(): PDDocument? = synchronized(boxLock) {
        if (box == null && !closed) {
            box = runCatching { PDDocument.load(file, MemoryUsageSetting.setupTempFileOnly()) }.getOrNull()
        }
        box
    }

    override val title: String? by lazy { pdfBox()?.documentInformation?.title?.takeIf { it.isNotBlank() } }
    override val author: String? by lazy { pdfBox()?.documentInformation?.author?.takeIf { it.isNotBlank() } }

    override fun pageAspect(index: Int): Float {
        if (index !in 0 until pageCount) return 0.707f
        if (aspects[index] > 0) return aspects[index]
        synchronized(renderLock) {
            if (closed) return 0.707f
            renderer.openPage(index).use { aspects[index] = it.width / it.height.toFloat() }
        }
        return aspects[index]
    }

    private fun renderBitmap(index: Int, widthPx: Int): Bitmap? = synchronized(renderLock) {
        if (closed || index !in 0 until pageCount) return null
        renderer.openPage(index).use { page ->
            aspects[index] = page.width / page.height.toFloat()
            val w = widthPx.coerceIn(64, 2600)
            val h = (w * page.height / page.width.toFloat()).toInt().coerceAtLeast(1)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            bmp.eraseColor(Color.WHITE)
            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            bmp
        }
    }

    override suspend fun render(index: Int, widthPx: Int): ImageBitmap? = withContext(Dispatchers.IO) {
        runCatching { renderBitmap(index, widthPx)?.asImageBitmap() }.getOrNull()
    }

    override suspend fun text(index: Int): String = withContext(Dispatchers.IO) {
        val doc = pdfBox() ?: return@withContext ""
        synchronized(boxLock) {
            runCatching {
                PDFTextStripper().apply {
                    sortByPosition = true
                    startPage = index + 1
                    endPage = index + 1
                }.getText(doc)
            }.getOrDefault("")
        }
    }

    override suspend fun ocr(index: Int): String {
        val bmp = withContext(Dispatchers.IO) { renderBitmap(index, 1700) } ?: return ""
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        return try {
            suspendCancellableCoroutine { cont ->
                recognizer.process(InputImage.fromBitmap(bmp, 0))
                    .addOnSuccessListener { result ->
                        cont.resume(result.textBlocks.joinToString("\n\n") { b -> b.lines.joinToString("\n") { it.text } })
                    }
                    .addOnFailureListener { cont.resume("") }
            }
        } finally {
            recognizer.close()
            bmp.recycle()
        }
    }

    override suspend fun outline(): List<OutlineEntry> = withContext(Dispatchers.IO) {
        val doc = pdfBox() ?: return@withContext emptyList()
        synchronized(boxLock) {
            val out = ArrayList<OutlineEntry>()
            fun walk(node: PDOutlineNode, level: Int) {
                for (item in node.children()) {
                    if (out.size > 600) return
                    val page = runCatching { item.findDestinationPage(doc)?.let { doc.pages.indexOf(it) } }.getOrNull() ?: -1
                    val t = item.title?.trim().orEmpty()
                    if (t.isNotEmpty() && page >= 0) out += OutlineEntry(t, page, level)
                    walk(item, level + 1)
                }
            }
            runCatching { doc.documentCatalog.documentOutline?.let { walk(it, 0) } }
            out
        }
    }

    override fun close() {
        synchronized(renderLock) {
            if (closed) return
            closed = true
            runCatching { renderer.close() }
            runCatching { pfd.close() }
        }
        synchronized(boxLock) { runCatching { box?.close() }; box = null }
    }
}
