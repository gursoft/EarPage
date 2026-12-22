import Foundation
import NaturalLanguage
import MLKitTranslate
import MLKitCommon
import ComposeApp

/// Google ML Kit Translate ile cihaz üzerinde çeviri; dil algılama Apple NaturalLanguage ile.
final class TranslateRuntime {
    static let shared = TranslateRuntime()
    private var translators: [String: Translator] = [:]
    private let lock = NSLock()

    func identify(_ text: String) -> String? {
        let r = NLLanguageRecognizer()
        r.processString(text)
        guard let lang = r.dominantLanguage, lang != .undetermined else { return nil }
        return lang.rawValue
    }

    private func model(_ code: String) -> TranslateRemoteModel {
        TranslateRemoteModel.translateRemoteModel(language: TranslateLanguage(rawValue: code))
    }

    func isDownloaded(_ code: String) -> Bool {
        ModelManager.modelManager().isModelDownloaded(model(code))
    }

    func download(_ code: String, wifiOnly: Bool, _ done: BoolCallback) {
        if isDownloaded(code) { done.onResult(ok: true); return }
        let conditions = ModelDownloadConditions(allowsCellularAccess: !wifiOnly, allowsBackgroundDownloading: true)
        // İndirme, ilgili dil çiftindeki bir çevirmen üzerinden tetiklenir (İngilizce her zaman yüklüdür)
        let other: TranslateLanguage = code == "en" ? .turkish : .english
        let t = Translator.translator(options: TranslatorOptions(sourceLanguage: TranslateLanguage(rawValue: code), targetLanguage: other))
        lock.lock(); translators["dl-\(code)"] = t; lock.unlock()
        t.downloadModelIfNeeded(with: conditions) { [weak self] error in
            let ok = error == nil && (self?.isDownloaded(code) ?? false)
            self?.lock.lock(); self?.translators["dl-\(code)"] = nil; self?.lock.unlock()
            DispatchQueue.main.async { done.onResult(ok: ok || code == "en") }
        }
    }

    func delete(_ code: String, _ done: BoolCallback) {
        ModelManager.modelManager().deleteDownloadedModel(model(code)) { error in
            DispatchQueue.main.async { done.onResult(ok: error == nil) }
        }
    }

    func translate(_ text: String, _ from: String, _ to: String, _ done: StringCallback) {
        let key = "\(from)>\(to)"
        lock.lock()
        var t = translators[key]
        if t == nil {
            t = Translator.translator(options: TranslatorOptions(sourceLanguage: TranslateLanguage(rawValue: from),
                                                                targetLanguage: TranslateLanguage(rawValue: to)))
            translators[key] = t
        }
        lock.unlock()
        t!.translate(text) { result, error in
            DispatchQueue.main.async { done.onResult(value: error == nil ? result : nil) }
        }
    }
}

extension NativeBridge {
    func languageIdentify(text: String) -> String? { TranslateRuntime.shared.identify(text) }
    func translateIsDownloaded(lang: String) -> Bool { TranslateRuntime.shared.isDownloaded(lang) }
    func translateDownload(lang: String, wifiOnly: Bool, done: BoolCallback) {
        TranslateRuntime.shared.download(lang, wifiOnly: wifiOnly, done)
    }
    func translateDelete(lang: String, done: BoolCallback) { TranslateRuntime.shared.delete(lang, done) }
    func translateText(text: String, from: String, to: String, done: StringCallback) {
        TranslateRuntime.shared.translate(text, from, to, done)
    }
}
