package com.gursoft.earpage.platform

import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.gursoft.earpage.AndroidContext
import com.gursoft.earpage.MainActivity
import com.gursoft.earpage.i18n.I18n
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.Locale

actual fun createSpeech(): Speech = AndroidSpeech()

private class AndroidSpeech : Speech {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val ready = CompletableDeferred<Boolean>()
    private var listener: SpeechListener? = null
    private var appliedVoice: String? = "__none__"
    private var appliedLang: String? = null

    private val tts: TextToSpeech = TextToSpeech(AndroidContext.app) { status ->
        if (status == TextToSpeech.SUCCESS) {
            setup()
            ready.complete(true)
        } else ready.complete(false)
    }

    private fun setup() {
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String) { listener?.onStart(utteranceId) }
            override fun onDone(utteranceId: String) { listener?.onDone(utteranceId) }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String) { listener?.onError(utteranceId) }
            override fun onError(utteranceId: String, errorCode: Int) { listener?.onError(utteranceId) }
            override fun onStop(utteranceId: String, interrupted: Boolean) {}
        })
    }

    override fun setListener(listener: SpeechListener?) { this.listener = listener }

    override suspend fun voices(): List<VoiceInfo> {
        if (!ready.await()) return emptyList()
        val all: Set<Voice> = runCatching { tts.voices }.getOrNull() ?: return emptyList()
        val usable = all.filter { !it.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) }
        val t = I18n.current
        val uiLocale = Locale(t.code)
        val byLang = usable.sortedWith(
            compareByDescending<Voice> { it.locale.language == t.code }
                .thenBy { it.isNetworkConnectionRequired }
                .thenBy { it.locale.toLanguageTag() }
                .thenBy { it.name }
        )
        val counters = HashMap<String, Int>()
        return byLang.map { v ->
            val lang = v.locale.getDisplayName(uiLocale).replaceFirstChar { it.uppercase() }
            val n = (counters[lang] ?: 0) + 1
            counters[lang] = n
            val kind = if (v.isNetworkConnectionRequired) t.voiceOnline else t.voiceOnDevice
            VoiceInfo(v.name, t.voiceN(lang, n, kind), v.locale.toLanguageTag())
        }
    }

    override fun speak(text: String, utteranceId: String, rate: Float, voiceId: String?, language: String) {
        scope.launch {
            if (!ready.await()) { listener?.onError(utteranceId); return@launch }
            if (voiceId != appliedVoice || (voiceId == null && language != appliedLang)) {
                appliedVoice = voiceId
                appliedLang = language
                if (voiceId == null) {
                    val r = tts.setLanguage(Locale.forLanguageTag(language))
                    if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) tts.setLanguage(Locale.getDefault())
                } else tts.voices?.firstOrNull { it.name == voiceId }?.let { tts.setVoice(it) }
            }
            tts.setSpeechRate(rate)
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, Bundle(), utteranceId)
        }
    }

    override fun stop() {
        scope.launch { if (ready.isCompleted) tts.stop() }
    }

    override fun setNowPlaying(title: String?, subtitle: String?, playing: Boolean) {
        val ctx = AndroidContext.app
        if (title == null) { PlaybackService.stop(ctx); return }
        if (playing) (AndroidContext.activity as? MainActivity)?.requestNotificationPermissionIfNeeded()
        PlaybackService.update(ctx, title, subtitle.orEmpty(), playing)
    }

    override fun release() {
        tts.stop()
        tts.shutdown()
    }
}
