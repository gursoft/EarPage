import Foundation
import UIKit
import PDFKit
import Vision
import AVFoundation
import MediaPlayer
import UniformTypeIdentifiers
import ComposeApp

/// Kotlin'deki `IosNative` arayüzünün Swift uygulaması.
/// PDFKit, Vision (OCR), AVSpeechSynthesizer, belge seçici ve paylaşım burada.
final class NativeBridge: NSObject, IosNative {

    static let shared = NativeBridge()

    private let pdfQueue = DispatchQueue(label: "com.gursoft.earpage.pdf", qos: .userInitiated)
    private var docs: [String: PDFDocument] = [:]          // yalnızca pdfQueue üzerinde
    private let synth = AVSpeechSynthesizer()
    private var events: SpeechEvents?
    private var utteranceIds: [ObjectIdentifier: String] = [:]
    private let idLock = NSLock()
    private var pickerDelegate: PickerDelegate?
    private var originalBrightness: CGFloat?

    override init() {
        super.init()
        synth.delegate = self
        setupRemoteCommands()
    }

    // MARK: - Dosyalar

    func documentsPath() -> String {
        FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0].path
    }

    static var booksDir: URL {
        let url = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0].appendingPathComponent("books")
        try? FileManager.default.createDirectory(at: url, withIntermediateDirectories: true)
        return url
    }

    func readText(path: String) -> String? {
        try? String(contentsOfFile: path, encoding: .utf8)
    }

    func writeText(path: String, text: String) {
        let url = URL(fileURLWithPath: path)
        try? FileManager.default.createDirectory(at: url.deletingLastPathComponent(), withIntermediateDirectories: true)
        try? text.write(to: url, atomically: true, encoding: .utf8)
    }

    func deleteFile(path: String) {
        try? FileManager.default.removeItem(atPath: path)
    }

    func fileExists(path: String) -> Bool {
        FileManager.default.fileExists(atPath: path)
    }

    func fileSize(path: String) -> Int64 {
        let attrs = try? FileManager.default.attributesOfItem(atPath: path)
        return (attrs?[.size] as? NSNumber)?.int64Value ?? 0
    }

    func nowMillis() -> Int64 {
        Int64(Date().timeIntervalSince1970 * 1000)
    }

    func preferredLanguage() -> String {
        let id = Locale.preferredLanguages.first ?? "en"
        return String(id.prefix(2)).lowercased()
    }

    func download(url: String, dest: String, done: BoolCallback) {
        guard let u = URL(string: url) else { done.onResult(ok: false); return }
        URLSession.shared.downloadTask(with: u) { tmp, response, error in
            var ok = false
            if let tmp = tmp, error == nil,
               let http = response as? HTTPURLResponse, (200..<300).contains(http.statusCode) {
                let destURL = URL(fileURLWithPath: dest)
                try? FileManager.default.removeItem(at: destURL)
                if (try? FileManager.default.moveItem(at: tmp, to: destURL)) != nil {
                    // biçim Kotlin tarafında içerikten doğrulanır
                    ok = ((try? FileManager.default.attributesOfItem(atPath: destURL.path)[.size] as? NSNumber)?.int64Value ?? 0) > 0
                    if !ok { try? FileManager.default.removeItem(at: destURL) }
                }
            }
            DispatchQueue.main.async { done.onResult(ok: ok) }
        }.resume()
    }

    // MARK: - PDF

    private func doc(_ path: String) -> PDFDocument? {
        if let d = docs[path] { return d }
        guard let d = PDFDocument(url: URL(fileURLWithPath: path)) else { return nil }
        docs[path] = d
        return d
    }

    private func pageSize(_ page: PDFPage) -> CGSize {
        let b = page.bounds(for: .mediaBox)
        let rotated = abs(page.rotation) % 180 == 90
        return rotated ? CGSize(width: b.height, height: b.width) : b.size
    }

    private func json(_ obj: Any) -> String {
        guard let data = try? JSONSerialization.data(withJSONObject: obj),
              let s = String(data: data, encoding: .utf8) else { return "null" }
        return s
    }

    func pdfOpen(path: String) -> String? {
        pdfQueue.sync {
            guard let d = doc(path), !d.isLocked else { return nil }
            var aspects: [Double] = []
            aspects.reserveCapacity(d.pageCount)
            for i in 0..<d.pageCount {
                if let p = d.page(at: i) {
                    let s = pageSize(p)
                    aspects.append(s.height > 0 ? Double(s.width / s.height) : 0.707)
                } else { aspects.append(0.707) }
            }
            let attrs = d.documentAttributes ?? [:]
            let info: [String: Any] = [
                "pages": d.pageCount,
                "title": (attrs[PDFDocumentAttribute.titleAttribute] as? String) ?? "",
                "author": (attrs[PDFDocumentAttribute.authorAttribute] as? String) ?? "",
                "aspects": aspects,
            ]
            return json(info)
        }
    }

    /// Sayfayı tam olarak `widthPx` piksel genişliğinde çizer (sayfa döndürmesi hesaba katılır).
    private func renderImage(_ page: PDFPage, widthPx: CGFloat) -> UIImage {
        let size = pageSize(page)
        let s = widthPx / max(size.width, 1)
        let target = CGSize(width: widthPx, height: (size.height * s).rounded())
        let format = UIGraphicsImageRendererFormat()
        format.scale = 1
        format.opaque = true
        return UIGraphicsImageRenderer(size: target, format: format).image { ctx in
            UIColor.white.setFill()
            ctx.fill(CGRect(origin: .zero, size: target))
            guard let ref = page.pageRef else { return }
            let cg = ctx.cgContext
            cg.translateBy(x: 0, y: target.height)
            cg.scaleBy(x: s, y: -s)
            // Aynı boyutta dikdörtgen verildiğinde dönüşüm yalnızca döndürme/konumlamayı yapar
            cg.concatenate(ref.getDrawingTransform(.mediaBox, rect: CGRect(origin: .zero, size: size),
                                                   rotate: 0, preserveAspectRatio: true))
            cg.drawPDFPage(ref)
        }
    }

    func pdfRender(path: String, page: Int32, width: Int32, done: DataCallback) {
        pdfQueue.async {
            guard let d = self.doc(path), let p = d.page(at: Int(page)) else {
                done.onResult(data: nil); return
            }
            let img = self.renderImage(p, widthPx: CGFloat(width))
            done.onResult(data: img.jpegData(compressionQuality: 0.88))
        }
    }

    func pdfText(path: String, page: Int32) -> String {
        pdfQueue.sync { doc(path)?.page(at: Int(page))?.string ?? "" }
    }

    func pdfOcr(path: String, page: Int32, done: StringCallback) {
        pdfQueue.async {
            guard let d = self.doc(path), let p = d.page(at: Int(page)) else { done.onResult(value: ""); return }
            let img = self.renderImage(p, widthPx: 1700)
            guard let cg = img.cgImage else { done.onResult(value: ""); return }
            var result = ""
            let request = VNRecognizeTextRequest { req, _ in
                let obs = (req.results as? [VNRecognizedTextObservation]) ?? []
                result = obs.compactMap { $0.topCandidates(1).first?.string }.joined(separator: "\n")
            }
            request.recognitionLevel = .accurate
            request.usesLanguageCorrection = true
            if let supported = try? request.supportedRecognitionLanguages() {
                let wanted = ["tr-TR", "en-US"].filter { supported.contains($0) }
                if !wanted.isEmpty { request.recognitionLanguages = wanted }
            }
            if #available(iOS 16.0, *) { request.automaticallyDetectsLanguage = true }
            try? VNImageRequestHandler(cgImage: cg, options: [:]).perform([request])
            done.onResult(value: result)
        }
    }

    /// Sayfa uzayındaki dikdörtgeni, görünen (döndürülmüş) sayfaya göre 0..1 ve sol üst başlangıçlı dikdörtgene çevirir.
    private func normRect(_ r: CGRect, _ page: PDFPage) -> [String: Double] {
        let b = page.bounds(for: .mediaBox)
        guard b.width > 0, b.height > 0 else { return ["x": 0, "y": 0, "w": 0, "h": 0] }
        let u0 = Double((r.minX - b.minX) / b.width), u1 = Double((r.maxX - b.minX) / b.width)
        let v0 = Double((b.maxY - r.maxY) / b.height), v1 = Double((b.maxY - r.minY) / b.height)
        let rot = ((page.rotation % 360) + 360) % 360
        func map(_ u: Double, _ v: Double) -> (Double, Double) {
            switch rot {
            case 90: return (1 - v, u)
            case 180: return (1 - u, 1 - v)
            case 270: return (v, 1 - u)
            default: return (u, v)
            }
        }
        let a = map(u0, v0), c = map(u1, v1)
        let x = min(a.0, c.0), y = min(a.1, c.1)
        return ["x": x, "y": y, "w": abs(a.0 - c.0), "h": abs(a.1 - c.1)]
    }

    /// JSON: [{"t":"","x":0,"y":0,"w":0,"h":0}] (okuma sırasında satırlar)
    func pdfLines(path: String, page: Int32) -> String {
        pdfQueue.sync {
            guard let d = doc(path), let p = d.page(at: Int(page)),
                  let sel = p.selection(for: p.bounds(for: .mediaBox)) else { return "[]" }
            var out: [[String: Any]] = []
            for line in sel.selectionsByLine() {
                let t = (line.string ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                if t.isEmpty { continue }
                var item: [String: Any] = normRect(line.bounds(for: p), p)
                item["t"] = t
                out.append(item)
            }
            return json(out)
        }
    }

    func pdfOcrLines(path: String, page: Int32, done: StringCallback) {
        pdfQueue.async {
            guard let d = self.doc(path), let p = d.page(at: Int(page)) else { done.onResult(value: "[]"); return }
            let img = self.renderImage(p, widthPx: 1700)
            guard let cg = img.cgImage else { done.onResult(value: "[]"); return }
            var out: [[String: Any]] = []
            let request = VNRecognizeTextRequest { req, _ in
                let obs = (req.results as? [VNRecognizedTextObservation]) ?? []
                for o in obs {
                    guard let t = o.topCandidates(1).first?.string else { continue }
                    let bb = o.boundingBox
                    out.append(["t": t, "x": Double(bb.minX), "y": Double(1 - bb.maxY),
                                "w": Double(bb.width), "h": Double(bb.height)])
                }
            }
            request.recognitionLevel = .accurate
            request.usesLanguageCorrection = true
            if let supported = try? request.supportedRecognitionLanguages() {
                let wanted = ["tr-TR", "en-US"].filter { supported.contains($0) }
                if !wanted.isEmpty { request.recognitionLanguages = wanted }
            }
            if #available(iOS 16.0, *) { request.automaticallyDetectsLanguage = true }
            try? VNImageRequestHandler(cgImage: cg, options: [:]).perform([request])
            done.onResult(value: self.json(out))
        }
    }

    func pdfOutline(path: String) -> String {
        pdfQueue.sync {
            guard let d = doc(path), let root = d.outlineRoot else { return "[]" }
            var items: [[String: Any]] = []
            func walk(_ node: PDFOutline, _ level: Int) {
                for i in 0..<node.numberOfChildren {
                    guard let child = node.child(at: i), items.count < 600 else { continue }
                    let dest = child.destination ?? (child.action as? PDFActionGoTo)?.destination
                    if let label = child.label?.trimmingCharacters(in: .whitespacesAndNewlines), !label.isEmpty,
                       let pg = dest?.page {
                        items.append(["title": label, "page": d.index(for: pg), "level": level])
                    }
                    walk(child, level + 1)
                }
            }
            walk(root, 0)
            return json(items)
        }
    }

    func pdfClose(path: String) {
        pdfQueue.async { self.docs[path] = nil }
    }

    // MARK: - Sesli okuma

    func speechVoices(lang: String) -> String {
        let ui = Locale(identifier: lang)
        let voices = AVSpeechSynthesisVoice.speechVoices().sorted {
            let a = $0.language.hasPrefix(lang), b = $1.language.hasPrefix(lang)
            if a != b { return a }
            if $0.quality != $1.quality { return $0.quality.rawValue > $1.quality.rawValue }
            return $0.language < $1.language
        }
        let list: [[String: String]] = voices.map { v in
            let langName = ui.localizedString(forIdentifier: v.language) ?? v.language
            var quality = ""
            if v.quality == .enhanced { quality = lang == "tr" ? " (gelişmiş)" : " (enhanced)" }
            if #available(iOS 16.0, *), v.quality == .premium { quality = " (premium)" }
            return ["id": v.identifier, "name": "\(v.name) · \(langName)\(quality)", "language": v.language]
        }
        return json(list)
    }

    func speechSetEvents(events: SpeechEvents) {
        self.events = events
    }

    func speechSpeak(text: String, id: String, rate: Float, voiceId: String?, language: String) {
        DispatchQueue.main.async {
            self.activateAudioSession()
            if self.synth.isSpeaking { self.synth.stopSpeaking(at: .immediate) }
            let u = AVSpeechUtterance(string: text)
            // AVSpeech hızı doğrusal değil: 1x ≈ varsayılan (0.5)
            let mapped = AVSpeechUtteranceDefaultSpeechRate + (rate - 1) * 0.16
            u.rate = min(max(mapped, AVSpeechUtteranceMinimumSpeechRate), AVSpeechUtteranceMaximumSpeechRate)
            if let vid = voiceId, let v = AVSpeechSynthesisVoice(identifier: vid) {
                u.voice = v
            } else {
                u.voice = AVSpeechSynthesisVoice(language: language) ?? AVSpeechSynthesisVoice(language: Locale.current.identifier)
            }
            self.idLock.lock(); self.utteranceIds[ObjectIdentifier(u)] = id; self.idLock.unlock()
            self.synth.speak(u)
        }
    }

    func speechStop() {
        DispatchQueue.main.async {
            if self.synth.isSpeaking { self.synth.stopSpeaking(at: .immediate) }
        }
    }

    private func takeId(_ u: AVSpeechUtterance, remove: Bool) -> String? {
        idLock.lock(); defer { idLock.unlock() }
        let key = ObjectIdentifier(u)
        let id = utteranceIds[key]
        if remove { utteranceIds[key] = nil }
        return id
    }

    private func activateAudioSession() {
        let s = AVAudioSession.sharedInstance()
        try? s.setCategory(.playback, mode: .spokenAudio, options: [])
        try? s.setActive(true)
    }

    func nowPlaying(title: String?, subtitle: String?, playing: Bool) {
        DispatchQueue.main.async {
            guard let title = title else {
                MPNowPlayingInfoCenter.default().nowPlayingInfo = nil
                return
            }
            MPNowPlayingInfoCenter.default().nowPlayingInfo = [
                MPMediaItemPropertyTitle: title,
                MPMediaItemPropertyArtist: subtitle ?? "",
                MPNowPlayingInfoPropertyPlaybackRate: playing ? 1.0 : 0.0,
            ]
        }
    }

    private func setupRemoteCommands() {
        let c = MPRemoteCommandCenter.shared()
        c.playCommand.addTarget { _ in MainViewControllerKt.remoteCommand(name: "play"); return .success }
        c.pauseCommand.addTarget { _ in MainViewControllerKt.remoteCommand(name: "pause"); return .success }
        c.togglePlayPauseCommand.addTarget { _ in MainViewControllerKt.remoteCommand(name: "toggle"); return .success }
        c.skipForwardCommand.preferredIntervals = [30]
        c.skipForwardCommand.addTarget { _ in MainViewControllerKt.remoteCommand(name: "forward"); return .success }
        c.skipBackwardCommand.preferredIntervals = [15]
        c.skipBackwardCommand.addTarget { _ in MainViewControllerKt.remoteCommand(name: "back"); return .success }
    }

    // MARK: - Arayüz

    static func topViewController() -> UIViewController? {
        let window = UIApplication.shared.connectedScenes
            .compactMap { $0 as? UIWindowScene }
            .flatMap { $0.windows }
            .first { $0.isKeyWindow }
        var top = window?.rootViewController
        while let presented = top?.presentedViewController { top = presented }
        return top
    }

    static let bookExtensions: Set<String> = ["pdf", "epub", "mobi", "azw", "azw3", "prc", "fb2", "docx", "odt", "rtf",
                                              "html", "htm", "xhtml", "md", "markdown", "txt", "text"]

    /// Seçicide gösterilen türler: PDF, EPUB, metin, HTML, RTF, Word, OpenDocument ve uzantıdan türetilen diğerleri.
    static var bookTypes: [UTType] {
        var t: [UTType] = [.pdf, .epub, .plainText, .html, .rtf, .text]
        for ext in ["docx", "odt", "mobi", "azw", "azw3", "prc", "fb2", "md", "markdown", "xhtml"] {
            if let u = UTType(filenameExtension: ext) { t.append(u) }
        }
        return t
    }

    /// Bir dosyayı books klasörüne kopyalar.
    static func copyToBooks(_ url: URL) -> [String: Any]? {
        let ext = url.pathExtension.lowercased()
        let name = String(UUID().uuidString.replacingOccurrences(of: "-", with: "").lowercased().prefix(16)) +
            "." + (NativeBridge.bookExtensions.contains(ext) ? ext : "pdf")
        let dest = booksDir.appendingPathComponent(name)
        let scoped = url.startAccessingSecurityScopedResource()
        defer { if scoped { url.stopAccessingSecurityScopedResource() } }
        do {
            try FileManager.default.copyItem(at: url, to: dest)
        } catch { return nil }
        let size = (try? FileManager.default.attributesOfItem(atPath: dest.path)[.size] as? NSNumber)?.int64Value ?? 0
        return ["path": dest.path, "name": url.lastPathComponent, "size": size]
    }

    func pickPdfs(done: StringCallback) {
        DispatchQueue.main.async {
            let picker = UIDocumentPickerViewController(forOpeningContentTypes: NativeBridge.bookTypes, asCopy: true)
            picker.allowsMultipleSelection = true
            let delegate = PickerDelegate { urls in
                let files = urls.compactMap { NativeBridge.copyToBooks($0) }
                done.onResult(value: files.isEmpty ? nil : self.json(files))
                self.pickerDelegate = nil
            }
            self.pickerDelegate = delegate
            picker.delegate = delegate
            NativeBridge.topViewController()?.present(picker, animated: true)
        }
    }

    func share(path: String, title: String) {
        DispatchQueue.main.async {
            guard let top = NativeBridge.topViewController() else { return }
            let vc = UIActivityViewController(activityItems: [URL(fileURLWithPath: path)], applicationActivities: nil)
            if let pop = vc.popoverPresentationController {
                pop.sourceView = top.view
                pop.sourceRect = CGRect(x: top.view.bounds.midX, y: top.view.bounds.midY, width: 1, height: 1)
                pop.permittedArrowDirections = []
            }
            top.present(vc, animated: true)
        }
    }

    func setBrightness(value: Float) {
        DispatchQueue.main.async {
            if value < 0 {
                if let o = self.originalBrightness { UIScreen.main.brightness = o }
                self.originalBrightness = nil
            } else {
                if self.originalBrightness == nil { self.originalBrightness = UIScreen.main.brightness }
                UIScreen.main.brightness = CGFloat(max(0.02, min(1, value)))
            }
        }
    }

    func keepScreenOn(on: Bool) {
        DispatchQueue.main.async { UIApplication.shared.isIdleTimerDisabled = on }
    }

    func setLightStatusBar(light: Bool) {
        DispatchQueue.main.async {
            // Info.plist: UIViewControllerBasedStatusBarAppearance = NO
            UIApplication.shared.setStatusBarStyle(light ? .darkContent : .lightContent, animated: true)
        }
    }

    /// "Birlikte aç" / Dosyalar uygulamasından gelen PDF.
    static func importOpened(url: URL) {
        guard bookExtensions.contains(url.pathExtension.lowercased()), let info = copyToBooks(url),
              let path = info["path"] as? String else { return }
        let size = (info["size"] as? Int64) ?? 0
        MainViewControllerKt.handleOpenedFile(path: path, name: url.lastPathComponent, size: size)
    }
}

// MARK: - AVSpeechSynthesizerDelegate

extension NativeBridge: AVSpeechSynthesizerDelegate {
    func speechSynthesizer(_ synthesizer: AVSpeechSynthesizer, didStart utterance: AVSpeechUtterance) {
        if let id = takeId(utterance, remove: false) { events?.onStart(id: id) }
    }

    func speechSynthesizer(_ synthesizer: AVSpeechSynthesizer, didFinish utterance: AVSpeechUtterance) {
        if let id = takeId(utterance, remove: true) { events?.onDone(id: id) }
    }

    func speechSynthesizer(_ synthesizer: AVSpeechSynthesizer, didCancel utterance: AVSpeechUtterance) {
        _ = takeId(utterance, remove: true)
    }
}

// MARK: - Belge seçici

final class PickerDelegate: NSObject, UIDocumentPickerDelegate {
    private let onDone: ([URL]) -> Void
    init(onDone: @escaping ([URL]) -> Void) { self.onDone = onDone }

    func documentPicker(_ controller: UIDocumentPickerViewController, didPickDocumentsAt urls: [URL]) {
        onDone(urls)
    }

    func documentPickerWasCancelled(_ controller: UIDocumentPickerViewController) {
        onDone([])
    }
}
