package com.gursoft.earpage.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap

/* ---------------- PDF ---------------- */

data class OutlineEntry(val title: String, val page: Int, val level: Int)

/** Sayfadaki bir metin satırı. Konum ve boyut sayfaya göre 0..1, sol üst köşe başlangıç. */
@kotlinx.serialization.Serializable
data class TextLine(val t: String, val x: Float, val y: Float, val w: Float, val h: Float) {
    val cx: Float get() = x + w / 2
    val cy: Float get() = y + h / 2
}

/** Kelime parçalarını (aynı taban çizgisindekileri) satırlara toplar; okuma sırasına dizer. */
fun groupIntoLines(parts: List<TextLine>): List<TextLine> {
    if (parts.isEmpty()) return emptyList()
    val sorted = parts.filter { it.t.isNotBlank() }.sortedWith(compareBy<TextLine> { it.y + it.h }.thenBy { it.x })
    val lines = ArrayList<MutableList<TextLine>>()
    for (p in sorted) {
        val base = p.y + p.h
        val line = lines.lastOrNull()
        val lb = line?.let { l -> l.sumOf { (it.y + it.h).toDouble() } / l.size }
        val lh = line?.maxOf { it.h } ?: 0f
        if (line != null && lb != null && kotlin.math.abs(base - lb) < maxOf(lh, p.h) * 0.5f) line += p
        else lines += mutableListOf(p)
    }
    return lines.map { l ->
        val ws = l.sortedBy { it.x }
        val sb = StringBuilder()
        for ((i, w) in ws.withIndex()) {
            if (i > 0) {
                val prev = ws[i - 1]
                val gap = w.x - (prev.x + prev.w)
                if (gap > prev.h * 0.15f && !sb.endsWith(" ") && !w.t.startsWith(" ")) sb.append(' ')
            }
            sb.append(w.t)
        }
        val x0 = ws.minOf { it.x }; val y0 = ws.minOf { it.y }
        val x1 = ws.maxOf { it.x + it.w }; val y1 = ws.maxOf { it.y + it.h }
        TextLine(sb.toString().trim(), x0, y0, x1 - x0, y1 - y0)
    }.filter { it.t.isNotEmpty() }
}

/** Açık bir PDF belgesi. Tüm fonksiyonlar iş parçacığı güvenlidir. */
interface PdfDoc {
    /** PDF dışı (EPUB, TXT ...) kitaplar: sayfa çizimi yok, her zaman metin görünümü. */
    val reflowable: Boolean get() = false
    val pageCount: Int
    val title: String?
    val author: String?

    /** Sayfanın genişlik / yükseklik oranı. */
    fun pageAspect(index: Int): Float

    /** Sayfayı verilen piksel genişliğinde çizer. */
    suspend fun render(index: Int, widthPx: Int): ImageBitmap?

    /** Sayfadaki seçilebilir metin (taranmış sayfalarda boş olabilir). */
    suspend fun text(index: Int): String

    /** Sayfayı görüntü olarak çizip metin tanıma (OCR) uygular. */
    suspend fun ocr(index: Int): String

    /** Sayfadaki metin satırları ve konumları. null: konum bilgisi yok (o zaman [text] kullanılır). */
    suspend fun lines(index: Int): List<TextLine>? = null

    /** Taranmış sayfada OCR ile bulunan satırlar ve konumları. */
    suspend fun ocrLines(index: Int): List<TextLine>? = null

    /** PDF'in kendi içindekiler tablosu. */
    suspend fun outline(): List<OutlineEntry>

    fun close()
}

expect suspend fun openPdf(path: String): PdfDoc?

/* ---------------- Dosyalar ---------------- */

expect object PlatformFiles {
    fun dataDir(): String
    fun booksDir(): String
    fun readText(path: String): String?
    fun writeText(path: String, text: String)
    fun delete(path: String)
    fun exists(path: String): Boolean
    fun size(path: String): Long
}

expect fun nowMillis(): Long

/** Telefonun dil kodu (ör. "tr", "en", "de"). */
expect fun systemLanguage(): String
expect fun randomId(): String

/** Herkese açık bir adresten PDF indirir. */
expect suspend fun downloadFile(url: String, destPath: String): Boolean

expect fun shareFile(path: String, title: String)

/** null: sistem parlaklığı. */
expect fun setScreenBrightness(value: Float?)
expect fun keepScreenOn(on: Boolean)

data class PickedFile(val path: String, val name: String, val size: Long)

/** Belge seçiciyi açan bir fonksiyon döndürür. Seçilen dosyalar uygulama klasörüne kopyalanır. */
@Composable
expect fun rememberPdfPicker(onPicked: (List<PickedFile>) -> Unit): () -> Unit

/* ---------------- Sesli okuma (TTS) ---------------- */

data class VoiceInfo(val id: String, val name: String, val language: String)

interface SpeechListener {
    fun onStart(utteranceId: String)
    fun onDone(utteranceId: String)
    fun onError(utteranceId: String)
}

interface Speech {
    fun setListener(listener: SpeechListener?)
    suspend fun voices(): List<VoiceInfo>
    /** rate: 1.0 = normal hız. */
    /** voiceId null ise [language] dilindeki varsayılan ses kullanılır (ör. "tr-TR"). */
    fun speak(text: String, utteranceId: String, rate: Float, voiceId: String?, language: String)
    fun stop()
    /** Sıradaki cümleyi önceden hazırlar (yalnızca indirilen seslerde işe yarar). */
    fun prefetch(text: String, rate: Float, voiceId: String?) {}
    /** Bildirim / kilit ekranı bilgisi. */
    fun setNowPlaying(title: String?, subtitle: String?, playing: Boolean)
    fun release()
}

expect fun createSpeech(): Speech

/* ---------------- Uzaktan kontrol (bildirim, kilit ekranı, kulaklık) ---------------- */

enum class RemoteCommand { Play, Pause, Toggle, Forward, Back, Stop }

object RemoteCommands {
    var handler: ((RemoteCommand) -> Unit)? = null
    fun send(cmd: RemoteCommand) { handler?.invoke(cmd) }
}

/* ---------------- Dışarıdan açılan dosyalar ("Birlikte aç", paylaş) ---------------- */

object IncomingFiles {
    val flow = kotlinx.coroutines.flow.MutableSharedFlow<PickedFile>(replay = 4, extraBufferCapacity = 8)
    fun offer(file: PickedFile) { flow.tryEmit(file) }
}

/** Durum çubuğu simgeleri koyu mu açık mı olsun (açık zemin = true). */
expect fun setLightSystemBars(light: Boolean)
