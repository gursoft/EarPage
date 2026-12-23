package com.gursoft.earpage.data

import com.gursoft.earpage.platform.PdfDoc
import com.gursoft.earpage.platform.PlatformFiles
import com.gursoft.earpage.platform.TextLine
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * Her kitabın sayfa metinlerini diskte saklar. Sesli okuma, metin modu ve arama buradan beslenir.
 * Metni olmayan (taranmış) sayfalarda istenirse OCR uygulanır.
 */
class TextIndex {

    companion object {
        fun fileFor(bookId: String) = PlatformFiles.dataDir() + "/text/$bookId.json"
        fun linesFileFor(bookId: String) = PlatformFiles.dataDir() + "/text/$bookId.lines.json"
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = MapSerializer(Int.serializer(), String.serializer())
    private val cache = HashMap<String, MutableMap<Int, String>>()
    private val mutex = Mutex()

    private fun loadBook(bookId: String): MutableMap<Int, String> =
        cache.getOrPut(bookId) {
            PlatformFiles.readText(fileFor(bookId))
                ?.let { runCatching { json.decodeFromString(serializer, it) }.getOrNull() }
                ?.toMutableMap() ?: mutableMapOf()
        }

    private fun persist(bookId: String) {
        val map = cache[bookId] ?: return
        PlatformFiles.writeText(fileFor(bookId), json.encodeToString(serializer, map))
    }

    suspend fun cached(bookId: String, page: Int): String? = mutex.withLock { loadBook(bookId)[page] }

    suspend fun allCached(bookId: String): Map<Int, String> = mutex.withLock { HashMap(loadBook(bookId)) }

    /** Sayfa metnini döndürür; yoksa PDF'ten çıkarır (gerekirse OCR) ve saklar. */
    suspend fun page(bookId: String, doc: PdfDoc, page: Int, allowOcr: Boolean): String {
        cached(bookId, page)?.let { if (it.isNotBlank() || !allowOcr) return it }
        val raw = withContext(Dispatchers.Default) {
            var t = runCatching { doc.text(page) }.getOrDefault("")
            if (t.isBlank() && allowOcr) t = runCatching { doc.ocr(page) }.getOrDefault("")
            clean(t)
        }
        mutex.withLock {
            loadBook(bookId)[page] = raw
            persist(bookId)
        }
        return raw
    }

    /** Tüm sayfaları dizinler. */
    suspend fun indexAll(bookId: String, doc: PdfDoc, allowOcr: Boolean, onProgress: (Int, Int) -> Unit): Boolean {
        var anyText = false
        for (i in 0 until doc.pageCount) {
            val t = page(bookId, doc, i, allowOcr)
            if (t.isNotBlank()) anyText = true
            onProgress(i + 1, doc.pageCount)
        }
        return anyText
    }

    suspend fun forget(bookId: String) = mutex.withLock {
        cache.remove(bookId)
        lineCache.remove(bookId)
        PlatformFiles.delete(fileFor(bookId))
        PlatformFiles.delete(linesFileFor(bookId))
    }

    /* ---------- Satırlar: üst/alt bilgi ayıklama ve Odak Alanı ---------- */

    private val lineSerializer = MapSerializer(Int.serializer(), ListSerializer(TextLine.serializer()))
    private val lineCache = HashMap<String, MutableMap<Int, List<TextLine>>>()
    private val lineMutex = Mutex()
    private var unsaved = 0

    private fun loadLines(bookId: String): MutableMap<Int, List<TextLine>> =
        lineCache.getOrPut(bookId) {
            PlatformFiles.readText(linesFileFor(bookId))
                ?.let { runCatching { json.decodeFromString(lineSerializer, it) }.getOrNull() }
                ?.toMutableMap() ?: mutableMapOf()
        }

    /** Sayfanın konumlu satırları (yoksa çıkarılır ve saklanır). null: bu kitapta konum bilgisi yok. */
    suspend fun lines(bookId: String, doc: PdfDoc, page: Int, allowOcr: Boolean): List<TextLine>? {
        if (doc.reflowable || page !in 0 until doc.pageCount) return null
        lineMutex.withLock { loadLines(bookId)[page] }?.let { if (it.isNotEmpty() || !allowOcr) return it }
        var fromOcr = false
        val found = withContext(Dispatchers.Default) {
            var l = runCatching { doc.lines(page) }.getOrNull()
            if (l.isNullOrEmpty() && allowOcr) {
                runCatching { doc.ocrLines(page) }.getOrNull()?.let { if (it.isNotEmpty()) fromOcr = true; l = it }
            }
            l
        } ?: return null
        lineMutex.withLock {
            loadLines(bookId)[page] = found
            // Metinli sayfalar hızlı çıkarılır; diske arada bir yaz. OCR sonucu pahalı: hemen yaz.
            unsaved++
            if (fromOcr || unsaved >= 12) {
                PlatformFiles.writeText(linesFileFor(bookId), json.encodeToString(lineSerializer, loadLines(bookId)))
                unsaved = 0
            }
        }
        return found
    }

    /**
     * Seslendirilecek metin: istenirse üst/alt bilgiler ve sayfa numaraları atılır,
     * Odak Alanı varsa yalnızca onun içindeki satırlar alınır.
     */
    suspend fun readable(book: Book, doc: PdfDoc, page: Int, allowOcr: Boolean, readHeaders: Boolean): String {
        val area = book.focusArea
        if (doc.reflowable || (readHeaders && area == null)) return page(book.id, doc, page, allowOcr)
        val lines = lines(book.id, doc, page, allowOcr) ?: return page(book.id, doc, page, allowOcr)
        var keep = lines
        if (area != null) keep = keep.filter { area.contains(it.cx, it.cy) }
        if (!readHeaders && keep.isNotEmpty()) {
            val neighbours = listOf(page - 1, page + 1, page - 2, page + 2)
                .filter { it in 0 until doc.pageCount }
                .mapNotNull { lines(book.id, doc, it, allowOcr = false) }
            val drop = HeaderFooter.find(lines, neighbours)
            keep = keep.filterNot { it in drop }
        }
        return cleanPdfText(keep.joinToString("\n") { it.t })
    }

    /** PDF metnindeki satır sonlarını ve heceleme tirelerini düzeltir (Regex kullanmaz: iOS'ta güvenli). */
    private fun clean(t: String): String = cleanPdfText(t)
}

/** Çince, Japonca, Korece karakterleri (kelimeler arasında boşluk kullanmayan yazılar). */
internal fun isCjk(c: Char): Boolean {
    val k = c.code
    return k in 0x3000..0x30FF || k in 0x3400..0x4DBF || k in 0x4E00..0x9FFF || k in 0xAC00..0xD7AF ||
        k in 0xF900..0xFAFF || k in 0xFF00..0xFFEF || k in 0x1100..0x11FF
}

internal fun cleanPdfText(input: String): String {
    val t = input.replace("\r", "")
    val sb = StringBuilder(t.length)
    var i = 0
    while (i < t.length) {
        val c = t[i]
        when {
            // harf-\nharf  -> heceleme tiresini kaldır
            c == '-' && i + 1 < t.length && t[i + 1] == '\n' && i > 0 && t[i - 1].isLetter() &&
                i + 2 < t.length && t[i + 2].isLetter() -> { i += 2; continue }
            c == '\n' -> {
                var j = i
                while (j < t.length && t[j] == '\n') j++
                if (j - i >= 2) sb.append('\n')
                // CJK satır kaymasında boşluk eklenmez
                else if (!(sb.isNotEmpty() && isCjk(sb.last()) && j < t.length && isCjk(t[j]))) sb.append(' ')
                i = j; continue
            }
            c == ' ' || c == '\t' || c == '\u00A0' -> {
                if (sb.isEmpty() || (sb.last() != ' ' && sb.last() != '\n')) sb.append(' ')
            }
            else -> sb.append(c)
        }
        i++
    }
    return sb.toString().trim()
}

/** Metni seslendirmeye uygun cümlelere böler. */
object SentenceSplitter {
    private const val ENDERS = ".!?…:;"
    private const val OPENERS = "\"“‘(«—-"
    /** CJK cümle sonları: ardından boşluk gelmez. */
    private const val CJK_ENDERS = "。！？．｡"
    private const val CJK_CLOSERS = "」』）】〉》\"”’"

    /** Cümle sınırı: noktalama + boşluk + büyük harf/rakam/açılış işareti, ya da satır sonu. */
    private fun rawParts(text: String): List<String> {
        val parts = ArrayList<String>()
        val cur = StringBuilder()
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c == '\n') {
                if (cur.isNotBlank()) parts += cur.toString()
                cur.clear(); i++; continue
            }
            cur.append(c)
            if (c in CJK_ENDERS) {
                var j = i + 1
                while (j < text.length && text[j] in CJK_CLOSERS) { cur.append(text[j]); j++ }
                parts += cur.toString(); cur.clear(); i = j; continue
            }
            if (c in ENDERS && i + 1 < text.length && text[i + 1].isWhitespace() && text[i + 1] != '\n') {
                var j = i + 1
                while (j < text.length && text[j].isWhitespace() && text[j] != '\n') j++
                if (j < text.length) {
                    val n = text[j]
                    if (n.isUpperCase() || n.isDigit() || n in OPENERS) {
                        parts += cur.toString(); cur.clear(); i = j; continue
                    }
                }
            }
            i++
        }
        if (cur.isNotBlank()) parts += cur.toString()
        return parts
    }

    fun split(text: String): List<String> {
        if (text.isBlank()) return emptyList()
        val out = ArrayList<String>()
        var pending: String? = null
        for (part in rawParts(text)) {
            var s = part.trim()
            if (s.isEmpty()) continue
            if (pending != null) { s = "$pending $s"; pending = null }
            // "Dr.", "3.", "vb." gibi kısaltmaları sonraki cümleye bağla
            if (s.length <= 4 && s.endsWith('.')) { pending = s; continue }
            if (s.length <= 350) {
                if (out.isNotEmpty() && s.length < 8) out[out.size - 1] = out.last() + " " + s
                else out += s
            } else {
                // Çok uzun cümleleri virgül / boşluk yerinden böl
                var rest = s
                while (rest.length > 350) {
                    var cut = maxOf(rest.lastIndexOf(", ", 330), rest.lastIndexOf('、', 330))
                    if (cut < 120) cut = rest.lastIndexOf(' ', 330)
                    if (cut < 60) cut = 330
                    out += rest.substring(0, cut + 1).trim()
                    rest = rest.substring(cut + 1)
                }
                if (rest.isNotBlank()) out += rest.trim()
            }
        }
        pending?.let { if (out.isNotEmpty()) out[out.size - 1] = out.last() + " " + it else out += it }
        return out
    }

    /** 1x hızda tahmini okuma süresi (ms): saniyede ~14 karakter. */
    fun estimateMillis(s: String, rate: Float): Long = ((s.length / 14.0) * 1000 / rate).toLong().coerceAtLeast(600)
}
