import Foundation
import AVFoundation
import onnxruntime_objc
import ComposeApp

/// İndirilebilir ses motorları için: ONNX Runtime oturumları, ham ses çalma ve ilerlemeli indirme.
final class VoiceRuntime: NSObject, URLSessionDownloadDelegate {
    static let shared = VoiceRuntime()

    private var env: ORTEnv?
    private var sessions: [String: ORTSession] = [:]
    private let lock = NSLock()

    // MARK: ONNX

    func load(_ path: String) -> String? {
        do {
            if env == nil { env = try ORTEnv(loggingLevel: .warning) }
            let opts = try ORTSessionOptions()
            try opts.setIntraOpNumThreads(Int32(max(1, min(4, ProcessInfo.processInfo.activeProcessorCount - 1))))
            try opts.setGraphOptimizationLevel(.all)
            let s = try ORTSession(env: env!, modelPath: path, sessionOptions: opts)
            let id = UUID().uuidString
            lock.lock(); sessions[id] = s; lock.unlock()
            return id
        } catch {
            NSLog("EarPage ORT load error: \(error)")
            return nil
        }
    }

    func close(_ id: String) {
        lock.lock(); sessions[id] = nil; lock.unlock()
    }

    func run(_ id: String, _ specJson: String, _ datas: [Data], _ result: OrtResult) {
        lock.lock(); let session = sessions[id]; lock.unlock()
        guard let session = session else { result.onResult(shapesJson: nil, datas: nil, message: "oturum yok"); return }
        do {
            guard let spec = try JSONSerialization.jsonObject(with: Data(specJson.utf8)) as? [String: Any],
                  let ins = spec["inputs"] as? [[String: Any]], let outs = spec["outputs"] as? [String] else {
                result.onResult(shapesJson: nil, datas: nil, message: "geçersiz tanım"); return
            }
            var inputs: [String: ORTValue] = [:]
            for (i, item) in ins.enumerated() {
                let name = item["name"] as! String
                let type = (item["type"] as? Int) ?? 0
                let shape = (item["shape"] as! [NSNumber])
                let data = NSMutableData(data: datas[i])
                inputs[name] = try ORTValue(tensorData: data, elementType: type == 1 ? .int64 : .float, shape: shape)
            }
            let values = try session.run(withInputs: inputs, outputNames: Set(outs), runOptions: nil)
            var shapes: [[String: Any]] = []
            var blobs: [Data] = []
            for name in outs {
                guard let v = values[name] else { throw NSError(domain: "EarPage", code: 1, userInfo: [NSLocalizedDescriptionKey: "çıkış yok: \(name)"]) }
                let info = try v.tensorTypeAndShapeInfo()
                shapes.append(["type": info.elementType == .int64 ? 1 : 0, "shape": info.shape])
                blobs.append(try v.tensorData() as Data)
            }
            let js = String(data: try JSONSerialization.data(withJSONObject: shapes), encoding: .utf8)
            result.onResult(shapesJson: js, datas: blobs, message: nil)
        } catch {
            result.onResult(shapesJson: nil, datas: nil, message: "\(error)")
        }
    }

    // MARK: Ham ses

    private let engine = AVAudioEngine()
    private let player = AVAudioPlayerNode()
    private var attached = false
    private var format: AVAudioFormat?
    private var playToken = 0

    func play(_ data: Data, _ rate: Int32, _ done: BoolCallback) {
        DispatchQueue.main.async {
            self.playToken += 1
            let my = self.playToken
            let s = AVAudioSession.sharedInstance()
            try? s.setCategory(.playback, mode: .spokenAudio, options: [])
            try? s.setActive(true)
            guard let fmt = AVAudioFormat(commonFormat: .pcmFormatFloat32, sampleRate: Double(rate), channels: 1, interleaved: false) else {
                done.onResult(ok: false); return
            }
            if !self.attached {
                self.engine.attach(self.player)
                self.attached = true
            }
            if self.format == nil || self.format!.sampleRate != fmt.sampleRate {
                self.player.stop()
                self.engine.stop()
                self.engine.disconnectNodeOutput(self.player)
                self.engine.connect(self.player, to: self.engine.mainMixerNode, format: fmt)
                self.format = fmt
            }
            if !self.engine.isRunning {
                do { try self.engine.start() } catch { NSLog("EarPage audio: \(error)"); done.onResult(ok: false); return }
            }
            self.player.stop()
            let frames = AVAudioFrameCount(data.count / 4)
            guard frames > 0, let buf = AVAudioPCMBuffer(pcmFormat: fmt, frameCapacity: frames) else {
                done.onResult(ok: true); return
            }
            buf.frameLength = frames
            data.withUnsafeBytes { raw in
                if let src = raw.baseAddress { memcpy(buf.floatChannelData![0], src, Int(frames) * 4) }
            }
            self.player.scheduleBuffer(buf, at: nil, options: [], completionCallbackType: .dataPlayedBack) { _ in
                DispatchQueue.main.async {
                    if my == self.playToken { done.onResult(ok: true) }
                }
            }
            self.player.play()
        }
    }

    func stop() {
        DispatchQueue.main.async {
            self.playToken += 1
            self.player.stop()
        }
    }

    // MARK: İlerlemeli indirme

    private struct Job { let dest: String; let progress: ProgressCallback; let done: BoolCallback }
    private var jobs: [Int: Job] = [:]
    private lazy var session: URLSession = URLSession(configuration: .default, delegate: self, delegateQueue: nil)

    func download(_ url: String, _ dest: String, _ progress: ProgressCallback, _ done: BoolCallback) {
        guard let u = URL(string: url) else { done.onResult(ok: false); return }
        let task = session.downloadTask(with: u)
        lock.lock(); jobs[task.taskIdentifier] = Job(dest: dest, progress: progress, done: done); lock.unlock()
        task.resume()
    }

    private func job(_ task: URLSessionTask, remove: Bool = false) -> Job? {
        lock.lock(); defer { lock.unlock() }
        let j = jobs[task.taskIdentifier]
        if remove { jobs[task.taskIdentifier] = nil }
        return j
    }

    func urlSession(_ session: URLSession, downloadTask: URLSessionDownloadTask, didWriteData bytesWritten: Int64,
                    totalBytesWritten: Int64, totalBytesExpectedToWrite: Int64) {
        job(downloadTask)?.progress.onProgress(got: totalBytesWritten, total: totalBytesExpectedToWrite)
    }

    func urlSession(_ session: URLSession, downloadTask: URLSessionDownloadTask, didFinishDownloadingTo location: URL) {
        guard let j = job(downloadTask, remove: true) else { return }
        var ok = false
        if let http = downloadTask.response as? HTTPURLResponse, (200..<300).contains(http.statusCode) {
            let dest = URL(fileURLWithPath: j.dest)
            try? FileManager.default.createDirectory(at: dest.deletingLastPathComponent(), withIntermediateDirectories: true)
            try? FileManager.default.removeItem(at: dest)
            ok = (try? FileManager.default.moveItem(at: location, to: dest)) != nil
        }
        DispatchQueue.main.async { j.done.onResult(ok: ok) }
    }

    func urlSession(_ session: URLSession, task: URLSessionTask, didCompleteWithError error: Error?) {
        if error != nil, let j = job(task, remove: true) {
            DispatchQueue.main.async { j.done.onResult(ok: false) }
        }
    }
}

extension NativeBridge {
    func ortLoad(path: String) -> String? { VoiceRuntime.shared.load(path) }
    func ortRun(handle: String, specJson: String, datas: [Data], result: OrtResult) {
        VoiceRuntime.shared.run(handle, specJson, datas, result)
    }
    func ortClose(handle: String) { VoiceRuntime.shared.close(handle) }
    func pcmPlay(data: Data, sampleRate: Int32, done: BoolCallback) { VoiceRuntime.shared.play(data, sampleRate, done) }
    func pcmStop() { VoiceRuntime.shared.stop() }
    func downloadProgress(url: String, dest: String, progress: ProgressCallback, done: BoolCallback) {
        VoiceRuntime.shared.download(url, dest, progress, done)
    }
}
