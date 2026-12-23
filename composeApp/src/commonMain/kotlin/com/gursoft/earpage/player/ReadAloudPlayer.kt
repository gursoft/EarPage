package com.gursoft.earpage.player

import com.gursoft.earpage.data.Book
import com.gursoft.earpage.data.LibraryRepository
import com.gursoft.earpage.data.SentenceSplitter
import com.gursoft.earpage.data.TextIndex
import com.gursoft.earpage.i18n.I18n
import com.gursoft.earpage.platform.PdfDoc
import com.gursoft.earpage.platform.Speech
import com.gursoft.earpage.platform.SpeechListener
import com.gursoft.earpage.platform.VoiceInfo
import com.gursoft.earpage.platform.createSpeech
import com.gursoft.earpage.platform.nowMillis
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** -1 = sayfa sonunda dur */
const val SLEEP_END_OF_PAGE = -1

data class PlayerState(
    val bookId: String? = null,
    val bookTitle: String = "",
    val page: Int = 0,
    val pageCount: Int = 0,
    val sentences: List<String> = emptyList(),
    val sentenceIndex: Int = 0,
    val playing: Boolean = false,
    val loading: Boolean = false,
    val rate: Float = 1f,
    val voiceId: String? = null,
    val sleepMinutes: Int = 0,
    val sleepEndsAt: Long = 0,
    val message: String? = null,
    /** Bu sayfada çevrilen cümleler (cümle sırası -> çeviri). */
    val translations: Map<Int, String> = emptyMap(),
    /** Çeviri etkinse "Japonca → Türkçe" gibi bilgi. */
    val translationInfo: String? = null,
) {
    val currentSentence: String? get() = sentences.getOrNull(sentenceIndex)
    /** Sayfa içi ilerleme 0..1 */
    val pageProgress: Float get() = if (sentences.isEmpty()) 0f else sentenceIndex / sentences.size.toFloat()
    fun elapsedMillis(): Long = sentences.take(sentenceIndex).sumOf { SentenceSplitter.estimateMillis(it, rate) }
    fun remainingMillis(): Long = sentences.drop(sentenceIndex).sumOf { SentenceSplitter.estimateMillis(it, rate) }
}

/**
 * Sayfa metnini cümlelere bölüp sırayla seslendirir.
 * Her cümle ayrı bir konuşma isteğidir; böylece okunan cümle ekranda vurgulanabilir.
 */
class ReadAloudPlayer(
    private val scope: CoroutineScope,
    private val repo: LibraryRepository,
    private val textIndex: TextIndex,
    private val docProvider: suspend (Book) -> PdfDoc?,
) {
    private val speech: Speech = com.gursoft.earpage.voice.NeuralSpeech(createSpeech()).also { ns ->
        ns.onFallback = { msg -> _state.update { it.copy(message = msg) } }
    }
    private val _state = MutableStateFlow(PlayerState(rate = repo.settings.speechRate, voiceId = repo.settings.voiceId))
    val state: StateFlow<PlayerState> = _state.asStateFlow()

    private val translator by lazy { com.gursoft.earpage.translate.createTranslator() }
    /** Sayfanın algılanan dili (otomatik algılamada). */
    private var pageLang: String? = null
    private var pageText: String = ""
    private var translateJob: Job? = null
    private var systemVoiceLangs: Map<String, String>? = null

    private var sleepJob: Job? = null
    private var timeJob: Job? = null
    private var generation = 0

    init {
        com.gursoft.earpage.platform.RemoteCommands.handler = { cmd ->
            scope.launch(Dispatchers.Main) {
                when (cmd) {
                    com.gursoft.earpage.platform.RemoteCommand.Play -> play()
                    com.gursoft.earpage.platform.RemoteCommand.Pause -> pause()
                    com.gursoft.earpage.platform.RemoteCommand.Toggle -> toggle()
                    com.gursoft.earpage.platform.RemoteCommand.Forward -> skipBy(30)
                    com.gursoft.earpage.platform.RemoteCommand.Back -> skipBy(-15)
                    com.gursoft.earpage.platform.RemoteCommand.Stop -> pause()
                }
            }
        }
        speech.setListener(object : SpeechListener {
            override fun onStart(utteranceId: String) {}
            override fun onDone(utteranceId: String) {
                scope.launch(Dispatchers.Main) { onUtteranceDone(utteranceId) }
            }
            override fun onError(utteranceId: String) {
                scope.launch(Dispatchers.Main) { onUtteranceDone(utteranceId) }
            }
        })
    }

    suspend fun voices(): List<VoiceInfo> = speech.voices()

    /** Bir kitabı verilen sayfa ve cümleden yükler. autoplay true ise okumaya başlar. */
    fun open(book: Book, page: Int = book.currentPage, sentence: Int = book.currentSentence, autoplay: Boolean = true) {
        val same = _state.value.bookId == book.id && _state.value.page == page && _state.value.sentences.isNotEmpty()
        if (same) {
            _state.update { it.copy(sentenceIndex = sentence.coerceIn(0, maxOf(0, it.sentences.size - 1))) }
            if (autoplay) play()
            return
        }
        stopSpeaking()
        _state.update {
            it.copy(bookId = book.id, bookTitle = book.title, page = page, pageCount = book.pageCount,
                sentences = emptyList(), sentenceIndex = 0, loading = true, message = null)
        }
        scope.launch { loadPage(book, page, sentence, autoplay) }
    }

    private suspend fun loadPage(book: Book, page: Int, sentence: Int, autoplay: Boolean) {
        val gen = ++generation
        _state.update { it.copy(loading = true, page = page) }
        val doc = docProvider(book)
        if (doc == null) {
            _state.update { it.copy(loading = false, playing = false, message = I18n.current.pdfOpenFailed) }
            return
        }
        val fresh = repo.book(book.id) ?: book
        val text = textIndex.readable(fresh, doc, page, allowOcr = repo.settings.ocrOnImport, readHeaders = repo.settings.readHeaders)
        if (gen != generation) return
        val sentences = SentenceSplitter.split(text)
        pageText = text
        pageLang = null
        _state.update {
            it.copy(page = page, pageCount = doc.pageCount, sentences = sentences, loading = false,
                translations = emptyMap(), translationInfo = null,
                sentenceIndex = sentence.coerceIn(0, maxOf(0, sentences.size - 1)),
                message = if (sentences.isEmpty()) I18n.current.noTextOnPage else null)
        }
        repo.setPosition(book.id, page, _state.value.sentenceIndex)
        if (sentences.isEmpty()) {
            // Boş sayfayı atla (ör. resim sayfası)
            if (autoplay && page + 1 < doc.pageCount) loadPage(book, page + 1, 0, true)
            else if (autoplay) finishBook(book.id)
            return
        }
        if (autoplay) play()
    }

    fun play() {
        val s = _state.value
        if (s.bookId == null || s.loading) return
        if (s.sentences.isEmpty()) return
        _state.update { it.copy(playing = true, message = null) }
        speakCurrent()
        startClock()
        updateNowPlaying()
    }

    fun pause() {
        _state.update { it.copy(playing = false) }
        stopSpeaking()
        timeJob?.cancel()
        updateNowPlaying()
        _state.value.bookId?.let { repo.setPosition(it, _state.value.page, _state.value.sentenceIndex) }
    }

    fun toggle() = if (_state.value.playing) pause() else play()

    private fun speakCurrent() {
        val s = _state.value
        val text = s.currentSentence ?: return
        translateJob?.cancel()
        if (!repo.settings.translateEnabled) {
            if (s.translationInfo != null) _state.update { it.copy(translationInfo = null) }
            speech.speak(text, utteranceId(s), s.rate, s.voiceId, I18n.current.ttsLanguage)
            s.sentences.getOrNull(s.sentenceIndex + 1)?.let { speech.prefetch(it, s.rate, s.voiceId) }
            return
        }
        val gen = generation
        val idx = s.sentenceIndex
        val id = utteranceId(s)
        translateJob = scope.launch(Dispatchers.Main) {
            val r = translated(idx)
            val now = _state.value
            if (gen != generation || now.sentenceIndex != idx || !now.playing) return@launch
            if (r == null) {
                speech.speak(text, id, now.rate, now.voiceId, I18n.current.ttsLanguage)
                return@launch
            }
            val voice = voiceFor(r.second)
            speech.speak(r.first, id, now.rate, voice, com.gursoft.earpage.translate.TranslationLanguages.ttsLocale(r.second))
            // sıradaki cümleyi önceden çevir ve sesini hazırla
            if (idx + 1 < now.sentences.size) {
                translated(idx + 1)?.let { n -> if (gen == generation) speech.prefetch(n.first, now.rate, voice) }
            }
        }
    }

    private fun targetLang(): String = repo.settings.translateTo.ifEmpty { I18n.current.code }

    /** Sayfanın kaynak dili (ayar ya da otomatik algılama). */
    private suspend fun sourceLang(): String? {
        val from = repo.settings.translateFrom
        if (from != "auto") return from
        pageLang?.let { return it }
        val sample = pageText.ifBlank { _state.value.sentences.joinToString(" ") }
        if (sample.isBlank()) return null
        pageLang = translator.identify(sample)
        return pageLang
    }

    /**
     * idx'teki cümlenin çevirisi ve hedef dili. null: çeviri gerekmiyor ya da yapılamadı (asıl metin okunur).
     * Gerekirse dil modelleri indirilir.
     */
    private suspend fun translated(idx: Int): Pair<String, String>? {
        val s = _state.value
        val sentence = s.sentences.getOrNull(idx) ?: return null
        val to = targetLang()
        val from = sourceLang()
        val names = com.gursoft.earpage.translate.TranslationLanguages
        val tr = I18n.current.code == "tr"
        if (from == null || from == to || !names.isSupported(from) || !names.isSupported(to)) {
            _state.update { it.copy(translationInfo = if (from == to && from != null) null else I18n.current.translateNoSource) }
            return null
        }
        _state.update { it.copy(translationInfo = "${names.name(from, tr)} → ${names.name(to, tr)}") }
        s.translations[idx]?.let { return it to to }
        for (lang in listOf(from, to)) {
            if (!translator.isDownloaded(lang)) {
                _state.update { it.copy(message = I18n.current.translateModelDownloading(names.name(lang, tr))) }
                val ok = translator.download(lang, wifiOnly = false)
                _state.update { it.copy(message = if (ok) null else I18n.current.translateModelFailed) }
                if (!ok) return null
            }
        }
        val out = translator.translate(sentence, from, to)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (_state.value.page == s.page && _state.value.bookId == s.bookId) {
            _state.update { it.copy(translations = it.translations + (idx to out)) }
        }
        return out to to
    }

    /** Seçili ses hedef dile uymuyorsa null (sistem o dilin varsayılan sesini seçer). */
    private suspend fun voiceFor(lang: String): String? {
        val id = _state.value.voiceId ?: return null
        val voiceLang = if (id.startsWith("neural:")) {
            com.gursoft.earpage.voice.VoiceCatalog.find(id.removePrefix("neural:"))?.language
        } else {
            val map = systemVoiceLangs ?: speech.voices().associate { it.id to it.language }.also { systemVoiceLangs = it }
            map[id]
        }
        return if (voiceLang != null && voiceLang.lowercase().startsWith(lang)) id else null
    }

    /** Çeviri ayarı değişince okunan cümleyi yeniden başlatır. */
    /** Üst/alt bilgi ayarı ya da Odak Alanı değişti: sayfa metnini yeniden hazırla. */
    fun onReadingAreaChanged() {
        val s = _state.value
        val id = s.bookId ?: return
        val book = repo.book(id) ?: return
        val wasPlaying = s.playing
        stopSpeaking()
        _state.update { it.copy(playing = false, sentences = emptyList(), loading = true) }
        scope.launch { loadPage(book, s.page, 0, wasPlaying) }
    }

    fun onTranslationSettingsChanged() {
        pageLang = null
        _state.update { it.copy(translations = emptyMap(), translationInfo = null) }
        restartIfPlaying()
    }

    private fun utteranceId(s: PlayerState) = "${s.bookId}|${s.page}|${s.sentenceIndex}|$generation"

    private fun stopSpeaking() {
        generation++
        translateJob?.cancel()
        speech.stop()
    }

    private fun onUtteranceDone(id: String) {
        val s = _state.value
        if (!s.playing || id != utteranceId(s)) return
        val next = s.sentenceIndex + 1
        if (next < s.sentences.size) {
            _state.update { it.copy(sentenceIndex = next) }
            if (next % 4 == 0) s.bookId?.let { repo.setPosition(it, s.page, next) }
            speakCurrent()
        } else {
            if (s.sleepMinutes == SLEEP_END_OF_PAGE) {
                pause(); setSleep(0)
                return
            }
            goToPage(s.page + 1, keepPlaying = true)
        }
    }

    fun goToPage(page: Int, keepPlaying: Boolean = _state.value.playing, sentence: Int = 0) {
        val s = _state.value
        val book = s.bookId?.let { repo.book(it) } ?: return
        if (page >= book.pageCount) { finishBook(book.id); return }
        stopSpeaking()
        _state.update { it.copy(playing = keepPlaying) }
        scope.launch { loadPage(book, page.coerceAtLeast(0), sentence, keepPlaying) }
    }

    fun seekSentence(index: Int) {
        val s = _state.value
        if (s.sentences.isEmpty()) return
        val wasPlaying = s.playing
        stopSpeaking()
        _state.update { it.copy(sentenceIndex = index.coerceIn(0, s.sentences.size - 1)) }
        s.bookId?.let { repo.setPosition(it, s.page, _state.value.sentenceIndex) }
        if (wasPlaying) speakCurrent()
    }

    /** Tahmini süreye göre geri / ileri sar (cümle sınırlarında). */
    fun skipBy(seconds: Int) {
        val s = _state.value
        if (s.sentences.isEmpty()) return
        var budget = kotlin.math.abs(seconds) * 1000L
        var i = s.sentenceIndex
        if (seconds < 0) {
            while (i > 0 && budget > 0) { i--; budget -= SentenceSplitter.estimateMillis(s.sentences[i], s.rate) }
            if (i == 0 && budget > 0 && s.page > 0) { goToPage(s.page - 1, s.playing); return }
        } else {
            while (i < s.sentences.size - 1 && budget > 0) { budget -= SentenceSplitter.estimateMillis(s.sentences[i], s.rate); i++ }
            if (budget > 0 && i >= s.sentences.size - 1) { goToPage(s.page + 1, s.playing); return }
        }
        seekSentence(i)
    }

    fun setRate(rate: Float) {
        _state.update { it.copy(rate = rate) }
        repo.updateSettings { it.copy(speechRate = rate) }
        restartIfPlaying()
    }

    fun setVoice(id: String?) {
        _state.update { it.copy(voiceId = id) }
        repo.updateSettings { it.copy(voiceId = id) }
        restartIfPlaying()
    }

    private fun restartIfPlaying() {
        if (_state.value.playing) { stopSpeaking(); speakCurrent() }
    }

    /** 0: kapalı, -1: sayfa sonunda, >0: dakika */
    fun setSleep(minutes: Int) {
        sleepJob?.cancel()
        val ends = if (minutes > 0) nowMillis() + minutes * 60_000L else 0L
        _state.update { it.copy(sleepMinutes = minutes, sleepEndsAt = ends) }
        if (minutes > 0) {
            sleepJob = scope.launch {
                delay(minutes * 60_000L)
                pause()
                _state.update { it.copy(sleepMinutes = 0, sleepEndsAt = 0, message = I18n.current.sleepStopped) }
            }
        }
    }

    private fun startClock() {
        timeJob?.cancel()
        timeJob = scope.launch {
            while (isActive) {
                delay(15_000)
                val s = _state.value
                if (s.playing) s.bookId?.let { repo.addTime(it, 15_000, listening = true) }
            }
        }
    }

    private fun finishBook(bookId: String) {
        pause()
        repo.markFinished(bookId, true)
        _state.update { it.copy(message = I18n.current.bookFinished) }
    }

    private fun updateNowPlaying() {
        val s = _state.value
        speech.setNowPlaying(
            if (s.bookId == null) null else s.bookTitle,
            if (s.bookId == null) null else I18n.current.pageOf(s.page + 1, s.pageCount),
            s.playing,
        )
    }

    fun closeBook(bookId: String) {
        if (_state.value.bookId == bookId) {
            pause()
            _state.value = PlayerState(rate = _state.value.rate, voiceId = _state.value.voiceId)
            speech.setNowPlaying(null, null, false)
        }
    }

    fun clearMessage() = _state.update { it.copy(message = null) }
}
