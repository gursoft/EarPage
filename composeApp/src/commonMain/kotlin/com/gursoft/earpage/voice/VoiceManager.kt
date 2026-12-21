package com.gursoft.earpage.voice

import com.gursoft.earpage.platform.PlatformFiles
import com.gursoft.earpage.voice.core.AntaliaEngine
import com.gursoft.earpage.voice.core.EmaEngine
import com.gursoft.earpage.voice.core.NeuralEngine
import com.gursoft.earpage.voice.core.PiperEngine
import com.gursoft.earpage.voice.core.TextFiles
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** İndirilecek bir dosya: adres ve klasördeki adı. */
data class VoiceFile(val url: String, val name: String, val bytes: Long)

data class VoiceEntry(
    val id: String,
    val name: String,
    val language: String,     // "tr-TR", "en-US", "en-GB"
    val engine: String,       // "piper" | "ema" | "antalia"
    val files: List<VoiceFile>,
    val license: String,
) {
    val totalBytes: Long get() = files.sumOf { it.bytes }
    val speechId: String get() = "neural:$id"
}

object VoiceCatalog {
    private const val PIPER = "https://huggingface.co/rhasspy/piper-voices/resolve/main"
    /** EMA Lightning ve Antalia Mini'nin ONNX sürümleri (scripts/voices/export_voices.py ile üretildi). */
    private const val RELEASE = "https://github.com/gursoft/EarPage/releases/download/voices-v1"

    private fun piper(id: String, name: String, lang: String, path: String, bytes: Long, extra: List<VoiceFile> = emptyList()) =
        VoiceEntry(id, name, lang, "piper", listOf(
            VoiceFile("$PIPER/$path.onnx", "model.onnx", bytes),
            VoiceFile("$PIPER/$path.onnx.json", "model.onnx.json", 7_000),
        ) + extra, "Piper (MIT) · rhasspy/piper-voices")

    private val CMUDICT = VoiceFile("$RELEASE/cmudict.txt", "cmudict.txt", 3_290_000)

    val all: List<VoiceEntry> = listOf(
        VoiceEntry("ema", "EMA Lightning", "tr-TR", "ema", listOf(
            VoiceFile("$RELEASE/ema.json", "ema.json", 2_000),
            VoiceFile("$RELEASE/ema_text.onnx", "ema_text.onnx", 4_810_000),
            VoiceFile("$RELEASE/ema_sound.onnx", "ema_sound.onnx", 18_140_000),
            VoiceFile("$RELEASE/ema_decoder.onnx", "ema_decoder.onnx", 12_030_000),
            VoiceFile("$RELEASE/LICENSE-ema.txt", "LICENSE.txt", 11_000),
        ), "Apache-2.0 · canberk7/ema-lightning"),
        VoiceEntry("antalia", "Antalia Mini", "tr-TR", "antalia", listOf(
            VoiceFile("$RELEASE/antalia.json", "antalia.json", 2_000),
            VoiceFile("$RELEASE/ant_encoder.onnx", "ant_encoder.onnx", 4_050_000),
            VoiceFile("$RELEASE/ant_prep.onnx", "ant_prep.onnx", 610_000),
            VoiceFile("$RELEASE/ant_gen.onnx", "ant_gen.onnx", 10_290_000),
            VoiceFile("$RELEASE/ant_vocoder.onnx", "ant_vocoder.onnx", 15_760_000),
            VoiceFile("$RELEASE/LICENSE-antalia.txt", "LICENSE.txt", 11_000),
            VoiceFile("$RELEASE/NOTICE-antalia.txt", "NOTICE.txt", 1_300),
        ), "Apache-2.0 · cloud0day3/antalia-mini"),
        piper("piper-tr-dfki", "Piper · DFKI", "tr-TR", "tr/tr_TR/dfki/medium/tr_TR-dfki-medium", 63_221_984),
        piper("piper-en-lessac", "Piper · Lessac", "en-US", "en/en_US/lessac/medium/en_US-lessac-medium", 63_201_294, listOf(CMUDICT)),
        piper("piper-en-amy", "Piper · Amy", "en-US", "en/en_US/amy/medium/en_US-amy-medium", 63_221_984, listOf(CMUDICT)),
        piper("piper-en-ryan", "Piper · Ryan", "en-US", "en/en_US/ryan/medium/en_US-ryan-medium", 63_221_984, listOf(CMUDICT)),
        piper("piper-en-alba", "Piper · Alba", "en-GB", "en/en_GB/alba/medium/en_GB-alba-medium", 63_221_984, listOf(CMUDICT)),
    )

    fun find(id: String): VoiceEntry? = all.firstOrNull { it.id == id }
}

data class DownloadState(val bytes: Long, val total: Long, val failed: Boolean = false) {
    val fraction: Float get() = if (total > 0) (bytes.toFloat() / total).coerceIn(0f, 1f) else 0f
}

/** İndirme, silme ve motoru açma. Aynı anda tek motor bellekte tutulur. */
object VoiceManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _installed = MutableStateFlow<Set<String>>(emptySet())
    val installed: StateFlow<Set<String>> = _installed.asStateFlow()
    private val _downloads = MutableStateFlow<Map<String, DownloadState>>(emptyMap())
    val downloads: StateFlow<Map<String, DownloadState>> = _downloads.asStateFlow()
    private val jobs = HashMap<String, Job>()

    private val engineLock = Mutex()
    private var engineId: String? = null
    private var engine: NeuralEngine? = null

    fun root(): String = PlatformFiles.dataDir() + "/voices"
    fun dir(id: String): String = root() + "/" + id
    private fun marker(id: String) = dir(id) + "/.ok"

    init { refresh() }

    fun refresh() {
        _installed.value = VoiceCatalog.all.filter { PlatformFiles.exists(marker(it.id)) }.map { it.id }.toSet()
    }

    fun isInstalled(id: String) = id in _installed.value

    fun download(entry: VoiceEntry) {
        if (jobs[entry.id]?.isActive == true) return
        _downloads.update { it + (entry.id to DownloadState(0, entry.totalBytes)) }
        jobs[entry.id] = scope.launch {
            var done = 0L
            var ok = true
            for (f in entry.files) {
                val dest = dir(entry.id) + "/" + f.name
                if (PlatformFiles.exists(dest) && PlatformFiles.size(dest) > 0 && f.bytes > 0 &&
                    kotlin.math.abs(PlatformFiles.size(dest) - f.bytes) < f.bytes / 20 + 4096) {
                    done += PlatformFiles.size(dest); continue
                }
                val base = done
                ok = downloadWithProgress(f.url, dest) { got, _ ->
                    _downloads.update { it + (entry.id to DownloadState(base + got, entry.totalBytes)) }
                }
                if (!ok) break
                done += PlatformFiles.size(dest)
            }
            if (ok) {
                PlatformFiles.writeText(marker(entry.id), "1")
                _downloads.update { it - entry.id }
            } else {
                _downloads.update { it + (entry.id to DownloadState(done, entry.totalBytes, failed = true)) }
            }
            refresh()
        }
    }

    fun cancel(id: String) {
        jobs.remove(id)?.cancel()
        _downloads.update { it - id }
    }

    fun clearError(id: String) = _downloads.update { if (it[id]?.failed == true) it - id else it }

    fun delete(id: String) {
        cancel(id)
        scope.launch {
            engineLock.withLock {
                if (engineId == id) { runCatching { engine?.close() }; engine = null; engineId = null }
            }
            deleteDirectory(dir(id))
            refresh()
        }
    }

    /** Motoru açar (gerekirse önceki motoru kapatır). Hata olursa null. */
    suspend fun engine(id: String): NeuralEngine? = engineLock.withLock {
        if (engineId == id && engine != null) return@withLock engine
        runCatching { engine?.close() }
        engine = null
        engineId = null
        val entry = VoiceCatalog.find(id) ?: return@withLock null
        if (!isInstalled(id)) return@withLock null
        val d = dir(id)
        val files = TextFiles { PlatformFiles.readText(it) }
        val loader = createOnnxLoader()
        val e = withContext(Dispatchers.Default) {
            runCatching {
                when (entry.engine) {
                    "piper" -> PiperEngine("$d/model.onnx", files, loader, "$d/cmudict.txt".takeIf { PlatformFiles.exists(it) })
                    "ema" -> EmaEngine(d, files, loader)
                    "antalia" -> AntaliaEngine(d, files, loader)
                    else -> null
                }
            }.onFailure { println("EarPage ses motoru açılamadı ($id): $it") }.getOrNull()
        }
        engine = e
        engineId = if (e != null) id else null
        e
    }
}
