package com.gursoft.earpage.voice

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import com.gursoft.earpage.voice.core.OnnxLoader
import com.gursoft.earpage.voice.core.OnnxModel
import com.gursoft.earpage.voice.core.Tensor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.FloatBuffer
import java.nio.LongBuffer

private class OrtModel(path: String) : OnnxModel {
    private val env = OrtEnvironment.getEnvironment()
    private val session: OrtSession = env.createSession(path, OrtSession.SessionOptions().apply {
        setIntraOpNumThreads(maxOf(1, minOf(4, Runtime.getRuntime().availableProcessors() - 1)))
        setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
    })

    override fun run(inputs: Map<String, Tensor>, outputs: List<String>): Map<String, Tensor> {
        val created = inputs.mapValues { (_, t) ->
            if (t.floats != null) OnnxTensor.createTensor(env, FloatBuffer.wrap(t.floats), t.shape)
            else OnnxTensor.createTensor(env, LongBuffer.wrap(t.longs), t.shape)
        }
        try {
            session.run(created, outputs.toSet()).use { res ->
                return outputs.associateWith { name ->
                    val v = res.get(name).get() as OnnxTensor
                    val shape = v.info.shape
                    if (v.info.type == ai.onnxruntime.OnnxJavaType.INT64) {
                        val b = v.longBuffer; val a = LongArray(b.remaining()); b.get(a); Tensor.fromLongs(a, shape)
                    } else {
                        val b = v.floatBuffer; val a = FloatArray(b.remaining()); b.get(a); Tensor.fromFloats(a, shape)
                    }
                }
            }
        } finally {
            created.values.forEach { it.close() }
        }
    }

    override fun close() = session.close()
}

actual fun createOnnxLoader(): OnnxLoader = OnnxLoader { OrtModel(it) }

private class AndroidPcmOut : PcmOut {
    private val main = Handler(Looper.getMainLooper())
    private val lock = Any()
    private var track: AudioTrack? = null
    private var token = 0

    override fun play(samples: FloatArray, sampleRate: Int, onDone: () -> Unit) {
        val my: Int
        synchronized(lock) { stopLocked(); my = ++token }
        Thread({
            val min = AudioTrack.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT)
            val t = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                    .setSampleRate(sampleRate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(maxOf(min, sampleRate * 4 / 2))
                .setTransferMode(AudioTrack.MODE_STREAM).build()
            synchronized(lock) {
                if (my != token) { t.release(); return@Thread }
                track = t
            }
            runCatching {
                t.play()
                var off = 0
                while (off < samples.size) {
                    if (my != token) break
                    val n = t.write(samples, off, minOf(4096, samples.size - off), AudioTrack.WRITE_BLOCKING)
                    if (n <= 0) break
                    off += n
                }
                // tampondaki sesin bitmesini bekle
                while (my == token && t.playbackHeadPosition < samples.size) Thread.sleep(15)
            }
            val finished = synchronized(lock) {
                val ok = my == token
                if (ok) { runCatching { t.stop() }; t.release(); track = null }
                ok
            }
            if (finished) main.post(onDone)
        }, "earpage-pcm").start()
    }

    private fun stopLocked() {
        token++
        track?.let { runCatching { it.pause(); it.flush(); it.stop() }; it.release() }
        track = null
    }

    override fun stop() = synchronized(lock) { stopLocked() }
}

actual fun createPcmOut(): PcmOut = AndroidPcmOut()

actual suspend fun downloadWithProgress(url: String, destPath: String, onProgress: (Long, Long) -> Unit): Boolean =
    withContext(Dispatchers.IO) {
        val dest = File(destPath)
        val tmp = File("$destPath.part")
        dest.parentFile?.mkdirs()
        val ok = runCatching {
            var u = URL(url)
            var conn: HttpURLConnection
            var redirects = 0
            while (true) {
                conn = (u.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 20_000; readTimeout = 60_000
                    instanceFollowRedirects = false
                    setRequestProperty("User-Agent", "EarPage/1.0")
                }
                val code = conn.responseCode
                if (code in 300..399 && redirects < 8) {
                    u = URL(u, conn.getHeaderField("Location")); redirects++; conn.disconnect(); continue
                }
                if (code !in 200..299) return@runCatching false
                break
            }
            val total = conn.contentLengthLong
            var got = 0L
            val ctx = currentCoroutineContext()
            conn.inputStream.use { input ->
                tmp.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var last = 0L
                    while (true) {
                        ctx.ensureActive()
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        got += n
                        if (got - last > 256 * 1024) { onProgress(got, total); last = got }
                    }
                }
            }
            conn.disconnect()
            onProgress(got, total)
            (total <= 0 || got == total) && tmp.renameTo(dest)
        }.getOrDefault(false)
        if (!ok) tmp.delete()
        ok
    }

actual fun deleteDirectory(path: String) { File(path).deleteRecursively() }
