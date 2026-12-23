package com.gursoft.earpage.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import org.jetbrains.skia.Image
import platform.Foundation.NSData
import platform.posix.memcpy
import kotlin.coroutines.resume
import kotlin.random.Random

private val native get() = IosPlatform.native
internal val iosJson = Json { ignoreUnknownKeys = true }

@OptIn(ExperimentalForeignApi::class)
internal fun NSData.toByteArray(): ByteArray {
    val size = length.toInt()
    val bytes = ByteArray(size)
    if (size > 0) bytes.usePinned { memcpy(it.addressOf(0), this.bytes, length) }
    return bytes
}

/* ---------------- Dosyalar ---------------- */

actual object PlatformFiles {
    actual fun dataDir(): String = native.documentsPath()
    actual fun booksDir(): String = native.documentsPath() + "/books"
    actual fun readText(path: String): String? = native.readText(path)
    actual fun writeText(path: String, text: String) = native.writeText(path, text)
    actual fun delete(path: String) = native.deleteFile(path)
    actual fun exists(path: String): Boolean = native.fileExists(path)
    actual fun size(path: String): Long = native.fileSize(path)
}

actual fun nowMillis(): Long = native.nowMillis()
actual fun systemLanguage(): String = native.preferredLanguage()

actual fun randomId(): String {
    val chars = "0123456789abcdef"
    return buildString { repeat(16) { append(chars[Random.nextInt(16)]) } }
}

actual suspend fun downloadFile(url: String, destPath: String): Boolean = suspendCancellableCoroutine { c ->
    native.download(url, destPath, object : BoolCallback {
        override fun onResult(ok: Boolean) { if (c.isActive) c.resume(ok) }
    })
}

actual fun shareFile(path: String, title: String) = native.share(path, title)
actual fun setScreenBrightness(value: Float?) = native.setBrightness(value ?: -1f)
actual fun keepScreenOn(on: Boolean) = native.keepScreenOn(on)
actual fun setLightSystemBars(light: Boolean) = native.setLightStatusBar(light)

@Serializable
private data class PickedJson(val path: String, val name: String, val size: Long = 0)

@Composable
actual fun rememberPdfPicker(onPicked: (List<PickedFile>) -> Unit): () -> Unit {
    val callback by rememberUpdatedState(onPicked)
    return remember {
        {
            native.pickPdfs(object : StringCallback {
                override fun onResult(value: String?) {
                    val list = value?.let {
                        runCatching { iosJson.decodeFromString<List<PickedJson>>(it) }.getOrNull()
                    }.orEmpty().map { PickedFile(it.path, it.name, it.size) }
                    if (list.isNotEmpty()) callback(list)
                }
            })
        }
    }
}

/* ---------------- PDF ---------------- */

@Serializable
private data class PdfInfoJson(
    val pages: Int,
    val title: String? = null,
    val author: String? = null,
    val aspects: List<Float> = emptyList(),
)

@Serializable
private data class OutlineJson(val title: String, val page: Int, val level: Int = 0)

actual suspend fun openPdf(path: String): PdfDoc? = withContext(Dispatchers.Default) {
    val info = native.pdfOpen(path)?.let {
        runCatching { iosJson.decodeFromString<PdfInfoJson>(it) }.getOrNull()
    } ?: return@withContext null
    IosPdfDoc(path, info)
}

private class IosPdfDoc(private val path: String, private val info: PdfInfoJson) : PdfDoc {
    override val pageCount: Int = info.pages
    override val title: String? = info.title?.takeIf { it.isNotBlank() }
    override val author: String? = info.author?.takeIf { it.isNotBlank() }

    override fun pageAspect(index: Int): Float = info.aspects.getOrNull(index) ?: 0.707f

    override suspend fun render(index: Int, widthPx: Int): ImageBitmap? {
        val data = suspendCancellableCoroutine<NSData?> { c ->
            native.pdfRender(path, index, widthPx.coerceIn(64, 2600), object : DataCallback {
                override fun onResult(data: NSData?) { if (c.isActive) c.resume(data) }
            })
        } ?: return null
        return withContext(Dispatchers.Default) {
            runCatching { Image.makeFromEncoded(data.toByteArray()).toComposeImageBitmap() }.getOrNull()
        }
    }

    override suspend fun text(index: Int): String = withContext(Dispatchers.Default) { native.pdfText(path, index) }

    override suspend fun ocr(index: Int): String = suspendCancellableCoroutine { c ->
        native.pdfOcr(path, index, object : StringCallback {
            override fun onResult(value: String?) { if (c.isActive) c.resume(value.orEmpty()) }
        })
    }

    override suspend fun lines(index: Int): List<TextLine>? = withContext(Dispatchers.Default) {
        runCatching { iosJson.decodeFromString<List<TextLine>>(native.pdfLines(path, index)) }.getOrNull()
    }

    override suspend fun ocrLines(index: Int): List<TextLine>? {
        val raw = suspendCancellableCoroutine<String> { c ->
            native.pdfOcrLines(path, index, object : StringCallback {
                override fun onResult(value: String?) { if (c.isActive) c.resume(value.orEmpty()) }
            })
        }
        return runCatching { iosJson.decodeFromString<List<TextLine>>(raw) }.getOrNull()
    }

    override suspend fun outline(): List<OutlineEntry> = withContext(Dispatchers.Default) {
        runCatching { iosJson.decodeFromString<List<OutlineJson>>(native.pdfOutline(path)) }
            .getOrDefault(emptyList())
            .map { OutlineEntry(it.title, it.page, it.level) }
    }

    override fun close() = native.pdfClose(path)
}

/* ---------------- Sesli okuma ---------------- */

@Serializable
private data class VoiceJson(val id: String, val name: String, val language: String)

actual fun createSpeech(): Speech = IosSpeech()

private class IosSpeech : Speech {
    private var listener: SpeechListener? = null

    init {
        native.speechSetEvents(object : SpeechEvents {
            override fun onStart(id: String) { listener?.onStart(id) }
            override fun onDone(id: String) { listener?.onDone(id) }
            override fun onError(id: String) { listener?.onError(id) }
        })
    }

    override fun setListener(listener: SpeechListener?) { this.listener = listener }

    override suspend fun voices(): List<VoiceInfo> =
        runCatching { iosJson.decodeFromString<List<VoiceJson>>(native.speechVoices(com.gursoft.earpage.i18n.I18n.current.code)) }
            .getOrDefault(emptyList())
            .map { VoiceInfo(it.id, it.name, it.language) }

    override fun speak(text: String, utteranceId: String, rate: Float, voiceId: String?, language: String) =
        native.speechSpeak(text, utteranceId, rate, voiceId, language)

    override fun stop() = native.speechStop()

    override fun setNowPlaying(title: String?, subtitle: String?, playing: Boolean) =
        native.nowPlaying(title, subtitle, playing)

    override fun release() = native.speechStop()
}
