package com.gursoft.earpage.platform

import platform.Foundation.NSData

/*
 * iOS tarafındaki yerel işler (PDFKit, Vision OCR, AVSpeechSynthesizer, belge seçici, paylaşım)
 * Swift'te yazılmıştır: iosApp/iosApp/NativeBridge.swift. Swift bu arayüzü uygular ve
 * uygulama açılırken MainViewController(native:) ile Kotlin'e verir.
 */

interface DataCallback { fun onResult(data: NSData?) }
interface StringCallback { fun onResult(value: String?) }
interface BoolCallback { fun onResult(ok: Boolean) }

interface ProgressCallback { fun onProgress(got: Long, total: Long) }

/** ortRun sonucu: shapesJson = [{"type":0|1,"shape":[..]}] (çıkış sırasıyla), datas = ham veriler; hata varsa message. */
interface OrtResult { fun onResult(shapesJson: String?, datas: List<NSData>?, message: String?) }

interface SpeechEvents {
    fun onStart(id: String)
    fun onDone(id: String)
    fun onError(id: String)
}

interface IosNative {
    /* Dosyalar */
    fun documentsPath(): String
    fun readText(path: String): String?
    fun writeText(path: String, text: String)
    fun deleteFile(path: String)
    fun fileExists(path: String): Boolean
    fun fileSize(path: String): Long
    fun nowMillis(): Long
    /** Telefonun tercih ettiği dil kodu, ör. "tr", "en", "de" */
    fun preferredLanguage(): String
    fun download(url: String, dest: String, done: BoolCallback)

    /* PDF: pdfOpen JSON döner: {"pages":n,"title":"","author":"","aspects":[0.7,...]} */
    fun pdfOpen(path: String): String?
    fun pdfRender(path: String, page: Int, width: Int, done: DataCallback)
    fun pdfText(path: String, page: Int): String
    fun pdfOcr(path: String, page: Int, done: StringCallback)
    /** JSON: [{"t":"","x":0,"y":0,"w":0,"h":0}] sayfaya göre 0..1, sol üst başlangıç */
    fun pdfLines(path: String, page: Int): String
    fun pdfOcrLines(path: String, page: Int, done: StringCallback)
    /** JSON: [{"title":"","page":0,"level":0}] */
    fun pdfOutline(path: String): String
    fun pdfClose(path: String)

    /* Sesli okuma: speechVoices JSON: [{"id":"","name":"","language":""}] */
    /** lang: arayüz dili ("tr"/"en"); bu dildeki sesler önce, adlar bu dilde */
    fun speechVoices(lang: String): String
    fun speechSetEvents(events: SpeechEvents)
    fun speechSpeak(text: String, id: String, rate: Float, voiceId: String?, language: String)
    fun speechStop()
    fun nowPlaying(title: String?, subtitle: String?, playing: Boolean)

    /* Yerel ses motorları (ONNX Runtime) ve ham ses çalma */
    /** Modeli açar, tutamaç döndürür (hata: null). */
    fun ortLoad(path: String): String?
    /** specJson: {"inputs":[{"name":"","type":0 (float) | 1 (int64),"shape":[..]}],"outputs":["",..]}; eşzamanlı. */
    fun ortRun(handle: String, specJson: String, datas: List<NSData>, result: OrtResult)
    fun ortClose(handle: String)
    /** float32 mono örnekler; çalma bitince done(true), durdurulursa done(false). */
    fun pcmPlay(data: NSData, sampleRate: Int, done: BoolCallback)
    fun pcmStop()
    /** İlerlemeli indirme (doğrulama yok); hata olursa yarım dosya silinir. */
    fun downloadProgress(url: String, dest: String, progress: ProgressCallback, done: BoolCallback)

    /* Cihaz üzerinde çeviri (Google ML Kit Translate) ve dil algılama (NaturalLanguage) */
    /** Baskın dilin kodu ("ja", "zh-Hans" ...) ya da null. */
    fun languageIdentify(text: String): String?
    fun translateIsDownloaded(lang: String): Boolean
    fun translateDownload(lang: String, wifiOnly: Boolean, done: BoolCallback)
    fun translateDelete(lang: String, done: BoolCallback)
    fun translateText(text: String, from: String, to: String, done: StringCallback)

    /* Arayüz */
    /** JSON: [{"path":"","name":"","size":0}] (dosyalar books klasörüne kopyalanmış olur) */
    fun pickPdfs(done: StringCallback)
    fun share(path: String, title: String)
    /** < 0: sistem parlaklığına dön */
    fun setBrightness(value: Float)
    fun keepScreenOn(on: Boolean)
    fun setLightStatusBar(light: Boolean)
}

object IosPlatform {
    lateinit var native: IosNative
}
