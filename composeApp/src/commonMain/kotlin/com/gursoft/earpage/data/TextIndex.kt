package com.gursoft.earpage.data

import com.gursoft.earpage.platform.PdfDoc
import com.gursoft.earpage.platform.PlatformFiles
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
        PlatformFiles.delete(fileFor(bookId))
    }

    /** PDF metnindeki satır sonlarını ve heceleme tirelerini düzeltir. */
    private fun clean(t: String): String = t
        .replace("\r", "")
        .replace(Regex("(\\p{L})-\\n(\\p{L})"), "$1$2")
        .replace(Regex("\\n{2,}"), "\u2029")
        .replace('\n', ' ')
        .replace('\u2029', '\n')
        .replace(Regex("[ \\t\\u00A0]{2,}"), " ")
        .trim()
}

/** Metni seslendirmeye uygun cümlelere böler. */
object SentenceSplitter {
    private val boundary = Regex("(?<=[.!?…:;])\\s+(?=[\\p{Lu}\\p{N}\"“‘(«—-])|\\n+")

    fun split(text: String): List<String> {
        if (text.isBlank()) return emptyList()
        val out = ArrayList<String>()
        var pending: String? = null
        for (part in text.split(boundary)) {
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
                    var cut = rest.lastIndexOf(", ", 330)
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
