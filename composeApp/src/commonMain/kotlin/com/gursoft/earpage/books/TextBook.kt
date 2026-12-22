package com.gursoft.earpage.books

import androidx.compose.ui.graphics.ImageBitmap
import com.gursoft.earpage.platform.OutlineEntry
import com.gursoft.earpage.platform.PdfDoc
import com.gursoft.earpage.platform.openPdf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Akışkan (sayfasız) kitapları sabit uzunlukta metin "sayfalarına" böler; uygulamanın geri kalanı
 * (dizin, arama, sesli okuma, yer imleri) PDF sayfası gibi çalışır. Görünüm her zaman metin modudur.
 */
class TextBookDoc(private val book: ParsedBook) : PdfDoc {
    private val pages: List<String>
    private val chapterStarts: List<Pair<Int, String>>
    private var coverImage: ImageBitmap? = null
    private var coverTried = false

    init {
        val ps = ArrayList<String>()
        val starts = ArrayList<Pair<Int, String>>()
        for ((ci, ch) in book.chapters.withIndex()) {
            val text = ch.text.trim()
            if (text.isEmpty()) continue
            val title = ch.title?.trim()?.takeIf { it.isNotEmpty() } ?: firstLine(text) ?: "${ci + 1}"
            starts.add(ps.size to title)
            ps.addAll(paginate(text))
        }
        if (ps.isEmpty()) ps.add("")
        pages = ps
        chapterStarts = starts
    }

    override val reflowable: Boolean get() = true
    override val pageCount: Int get() = pages.size
    override val title: String? get() = book.title
    override val author: String? get() = book.author
    override fun pageAspect(index: Int): Float = 0.7f

    /** Sayfa çizimi yok; 0. sayfa için kapak resmi (varsa) döner. */
    override suspend fun render(index: Int, widthPx: Int): ImageBitmap? {
        if (index != 0) return null
        if (!coverTried) {
            coverTried = true
            coverImage = book.cover?.let { runCatching { decodeImage(it) }.getOrNull() }
        }
        return coverImage
    }

    override suspend fun text(index: Int): String = pages.getOrElse(index) { "" }
    override suspend fun ocr(index: Int): String = text(index)
    override suspend fun outline(): List<OutlineEntry> =
        if (chapterStarts.size <= 1) emptyList() else chapterStarts.map { OutlineEntry(it.second, it.first, 0) }

    override fun close() {}

    companion object {
        const val PAGE_CHARS = 1800

        private fun firstLine(text: String): String? =
            text.substringBefore("\n").trim().takeIf { it.length in 2..80 }

        /** Paragraf, cümle ya da boşluk sınırından ~1800 karakterlik sayfalar. */
        fun paginate(text: String): List<String> {
            val out = ArrayList<String>()
            var rest = text
            while (rest.length > PAGE_CHARS * 1.25) {
                val window = rest.substring(0, PAGE_CHARS + 200)
                var cut = window.lastIndexOf("\n\n").takeIf { it > PAGE_CHARS / 2 }
                if (cut == null) {
                    var best = -1
                    for (i in PAGE_CHARS / 2 until window.length - 1) {
                        val c = window[i]
                        if ((c in ".!?…" && window[i + 1].isWhitespace()) || c in "。！？") best = i + 1
                    }
                    cut = best.takeIf { it > 0 } ?: window.lastIndexOf(' ').takeIf { it > PAGE_CHARS / 2 } ?: PAGE_CHARS
                }
                out.add(rest.substring(0, cut).trim())
                rest = rest.substring(cut).trimStart()
            }
            if (rest.isNotBlank()) out.add(rest.trim())
            return out
        }
    }
}

/** Kitabı biçimine göre açar. PDF dışındaki biçimler bellekte ayrıştırılır. */
suspend fun openDocument(path: String): PdfDoc? {
    val ext = path.substringAfterLast('.', "").lowercase()
    if (ext == "pdf") return openPdf(path)
    var isPdf = false
    val doc = withContext(Dispatchers.Default) {
        val bytes = readFileBytes(path) ?: return@withContext null
        val format = BookFormat.detect(bytes, path) ?: return@withContext null
        if (format == BookFormat.Pdf) { isPdf = true; return@withContext null }
        val parsed = runCatching { parse(format, bytes) }.onFailure { println("EarPage kitap ayrıştırılamadı: $it") }.getOrNull()
            ?: return@withContext null
        if (parsed.chapters.all { it.text.isBlank() }) null else TextBookDoc(parsed)
    }
    return doc ?: if (isPdf) openPdf(path) else null
}

/** Dosyanın gerçek biçimi (içe aktarmada uzantıyı düzeltmek için). */
suspend fun detectFormat(path: String, name: String): BookFormat? = withContext(Dispatchers.Default) {
    val bytes = readFileBytes(path) ?: return@withContext null
    BookFormat.detect(bytes, name)
}

