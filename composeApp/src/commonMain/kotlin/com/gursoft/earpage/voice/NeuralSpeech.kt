package com.gursoft.earpage.voice

import com.gursoft.earpage.i18n.I18n
import com.gursoft.earpage.platform.Speech
import com.gursoft.earpage.platform.SpeechListener
import com.gursoft.earpage.platform.VoiceInfo
import com.gursoft.earpage.voice.core.NeuralEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

/**
 * Telefonun kendi sesi ile indirilen sesleri birleştirir. voiceId "neural:<id>" ise cümle ONNX motoruyla
 * sentezlenip çalınır; diğer her durumda istek sistemin sesine gider. Sonraki cümle önceden hazırlanır.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class NeuralSpeech(private val system: Speech) : Speech {
    private val main = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    /** ONNX oturumları tek iş parçacığından kullanılır. */
    private val synthDispatcher = Dispatchers.Default.limitedParallelism(1)
    private val pcm = createPcmOut()
    private var listener: SpeechListener? = null
    private var current: Job? = null
    private val cache = LinkedHashMap<String, Deferred<Pair<FloatArray, Int>?>>()
    /** Motor açılamazsa sistem sesine geçildiğini bir kez bildirmek için. */
    var onFallback: ((String) -> Unit)? = null

    override fun setListener(listener: SpeechListener?) {
        this.listener = listener
        system.setListener(listener)
    }

    override suspend fun voices(): List<VoiceInfo> {
        val t = I18n.current
        val installed = VoiceManager.installed.value
        val mine = VoiceCatalog.all.filter { it.id in installed }.sortedByDescending { it.language.startsWith(t.code) }.map {
            val lang = if (it.language.startsWith("tr")) t.langTurkish else t.langEnglish
            VoiceInfo(it.speechId, "${it.name} · $lang (${t.downloadedVoice})", it.language)
        }
        return mine + system.voices()
    }

    private fun neuralId(voiceId: String?): String? = voiceId?.takeIf { it.startsWith("neural:") }?.removePrefix("neural:")

    private fun key(id: String, text: String, rate: Float) = "$id|$rate|$text"

    private suspend fun engineFor(id: String): NeuralEngine? = VoiceManager.engine(id)

    private fun synth(id: String, text: String, rate: Float): Deferred<Pair<FloatArray, Int>?> {
        val k = key(id, text, rate)
        cache[k]?.let { return it }
        val d = main.async(synthDispatcher) {
            val e = engineFor(id) ?: return@async null
            runCatching { e.synthesize(text, rate) to e.sampleRate }.onFailure { println("EarPage sentez hatası: $it") }.getOrNull()
        }
        cache[k] = d
        while (cache.size > 4) cache.remove(cache.keys.first())?.let { if (!it.isCompleted) it.cancel() }
        return d
    }

    override fun speak(text: String, utteranceId: String, rate: Float, voiceId: String?, language: String) {
        val id = neuralId(voiceId)
        stopNeural()
        if (id == null || !VoiceManager.isInstalled(id)) {
            system.speak(text, utteranceId, rate, if (id != null) null else voiceId, language)
            return
        }
        system.stop()
        current = main.launch {
            listener?.onStart(utteranceId)
            val result = synth(id, text, rate).await()
            cache.remove(key(id, text, rate))
            if (result == null) {
                onFallback?.invoke(I18n.current.voiceLoadFailed)
                system.speak(text, utteranceId, rate, null, language)
                return@launch
            }
            val (samples, sr) = result
            if (samples.isEmpty()) { listener?.onDone(utteranceId); return@launch }
            pcm.play(samples, sr) { listener?.onDone(utteranceId) }
        }
    }

    override fun prefetch(text: String, rate: Float, voiceId: String?) {
        val id = neuralId(voiceId) ?: return
        if (!VoiceManager.isInstalled(id)) return
        synth(id, text, rate)
    }

    private fun stopNeural() {
        current?.cancel()
        current = null
        pcm.stop()
    }

    override fun stop() {
        stopNeural()
        system.stop()
    }

    override fun setNowPlaying(title: String?, subtitle: String?, playing: Boolean) = system.setNowPlaying(title, subtitle, playing)

    override fun release() {
        stop()
        system.release()
    }
}
