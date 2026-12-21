package voicetest

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OnnxJavaType
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import com.gursoft.earpage.voice.core.AntaliaEngine
import com.gursoft.earpage.voice.core.EmaEngine
import com.gursoft.earpage.voice.core.EnglishG2P
import com.gursoft.earpage.voice.core.FixedGauss
import com.gursoft.earpage.voice.core.NeuralEngine
import com.gursoft.earpage.voice.core.OnnxLoader
import com.gursoft.earpage.voice.core.OnnxModel
import com.gursoft.earpage.voice.core.PiperEngine
import com.gursoft.earpage.voice.core.Tensor
import com.gursoft.earpage.voice.core.TextFiles
import com.gursoft.earpage.voice.core.TextNorm
import com.gursoft.earpage.voice.core.TurkishG2P
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.LongBuffer
import kotlin.system.exitProcess

private class JvmModel(path: String) : OnnxModel {
    private val env = OrtEnvironment.getEnvironment()
    private val s = env.createSession(path, OrtSession.SessionOptions())
    override fun run(inputs: Map<String, Tensor>, outputs: List<String>): Map<String, Tensor> {
        val c = inputs.mapValues { (_, t) ->
            if (t.floats != null) OnnxTensor.createTensor(env, FloatBuffer.wrap(t.floats), t.shape)
            else OnnxTensor.createTensor(env, LongBuffer.wrap(t.longs), t.shape)
        }
        try {
            s.run(c, outputs.toSet()).use { r ->
                return outputs.associateWith { n ->
                    val v = r.get(n).get() as OnnxTensor
                    if (v.info.type == OnnxJavaType.INT64) { val b = v.longBuffer; val a = LongArray(b.remaining()); b.get(a); Tensor.fromLongs(a, v.info.shape) }
                    else { val b = v.floatBuffer; val a = FloatArray(b.remaining()); b.get(a); Tensor.fromFloats(a, v.info.shape) }
                }
            }
        } finally { c.values.forEach { it.close() } }
    }
    override fun close() = s.close()
}

private val loader = OnnxLoader { JvmModel(it) }
private val files = TextFiles { p -> File(p).takeIf { it.exists() }?.readText() }
private var failures = 0

private fun readF32(f: File): FloatArray {
    val b = ByteBuffer.wrap(f.readBytes()).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
    return FloatArray(b.remaining()).also { b.get(it) }
}

private fun compare(label: String, got: FloatArray, want: FloatArray, tol: Float) {
    if (got.size != want.size) { println("✗ $label: uzunluk ${got.size} != ${want.size}"); failures++; return }
    var m = 0f
    for (i in got.indices) m = maxOf(m, kotlin.math.abs(got[i] - want[i]))
    val ok = m <= tol
    println("${if (ok) "✓" else "✗"} $label: en büyük fark $m (sınır $tol)")
    if (!ok) failures++
}

fun writeWav(f: File, x: FloatArray, sr: Int) {
    val data = ByteBuffer.allocate(44 + x.size * 2).order(ByteOrder.LITTLE_ENDIAN)
    data.put("RIFF".toByteArray()).putInt(36 + x.size * 2).put("WAVE".toByteArray()).put("fmt ".toByteArray())
        .putInt(16).putShort(1).putShort(1).putInt(sr).putInt(sr * 2).putShort(2).putShort(16)
        .put("data".toByteArray()).putInt(x.size * 2)
    for (v in x) data.putShort((v.coerceIn(-1f, 1f) * 32767).toInt().toShort())
    f.writeBytes(data.array())
}

private fun timed(label: String, e: NeuralEngine, text: String, out: File) {
    val t0 = System.nanoTime()
    val a = e.synthesize(text, 1f)
    val ms = (System.nanoTime() - t0) / 1e6
    val sec = a.size.toDouble() / e.sampleRate
    println("  $label: ${"%.2f".format(sec)} s ses, ${"%.0f".format(ms)} ms (gerçek zamanın ${"%.2f".format(ms / 1000 / sec)} katı)")
    writeWav(out, a, e.sampleRate)
}

/** Kullanım: voicetest <ses klasörü> <piper klasörü> <çıktı klasörü> */
fun main(args: Array<String>) {
    val dir = File(args[0])
    val piper = File(args[1])
    val out = File(args[2]).apply { mkdirs() }
    val samplesTr = listOf(
        "Merhaba, bugün hava çok güzel.",
        "Kitabın ilk sayfasını okudum ve çok beğendim!",
        "Öğretmenimiz 3. bölümü 14:30'da anlatacak; sınıfın %85'i hazır.",
        "Yağmur yağacakmış, şemsiyeni almayı unutma.",
    )
    val samplesEn = listOf(
        "Hello, this is a test of the reading voice.",
        "The quick brown fox jumps over the lazy dog.",
        "In 1984, about 25% of the 3,000 copies were sold.",
    )

    println("=== EMA Lightning (Kotlin = Python referansı) ===")
    run {
        val tv = File(dir, "testvec/ema")
        val text = File(tv, "text.txt").readText()
        val e = EmaEngine(dir.path, files, loader, FixedGauss(readF32(File(tv, "noise.bin"))))
        compare("EMA tüm hat", e.synthesizeSpoken(text, 1f), readF32(File(tv, "expected.bin")), 2e-3f)
        e.close()
        val e2 = EmaEngine(dir.path, files, loader)
        println("  spoken: " + e2.spoken(samplesTr[2]))
        samplesTr.forEachIndexed { i, s -> timed("ema $i", e2, s, File(out, "ema_$i.wav")) }
        e2.close()
    }

    println("=== Antalia Mini (Kotlin = Python referansı) ===")
    run {
        val tv = File(dir, "testvec/antalia")
        val chunks = File(tv, "text.txt").readLines().filter { it.isNotBlank() }
        val e = AntaliaEngine(dir.path, files, loader, FixedGauss(readF32(File(tv, "noise.bin"))), eq = false)
        val got = chunks.map { e.chunk(it, e.defaultSpeed) }
        compare("Antalia tüm hat", got.reduce { a, b -> a + b }, readF32(File(tv, "expected.bin")), 2e-3f)
        e.close()
        val e2 = AntaliaEngine(dir.path, files, loader)
        println("  model metni: " + e2.modelText(samplesTr[2]))
        samplesTr.forEachIndexed { i, s -> timed("antalia $i", e2, s, File(out, "antalia_$i.wav")) }
        e2.close()
    }

    println("=== Piper ===")
    val tr = File(piper, "tr_TR-dfki-medium.onnx")
    if (tr.exists()) {
        val e = PiperEngine(tr.path, files, loader, null)
        samplesTr.forEachIndexed { i, s ->
            println("  [$i] ${e.phonemes(s)}")
            timed("piper-tr $i", e, s, File(out, "piper_tr_$i.wav"))
        }
        e.close()
    }
    val en = File(piper, "en_US-lessac-medium.onnx")
    if (en.exists()) {
        val e = PiperEngine(en.path, files, loader, File(dir, "cmudict.txt").path)
        samplesEn.forEachIndexed { i, s ->
            println("  [$i] ${e.phonemes(s)}")
            timed("piper-en $i", e, s, File(out, "piper_en_$i.wav"))
        }
        e.close()
    }
    // espeak karşılaştırması için düz liste
    File(out, "g2p_tr.txt").writeText(samplesTr.joinToString("\n") { TurkishG2P.phonemize(TextNorm.normalizeTr(it)) })
    File(out, "texts_tr.txt").writeText(samplesTr.joinToString("\n") { TextNorm.normalizeTr(it) })
    File(out, "g2p_en.txt").writeText(samplesEn.joinToString("\n") {
        EnglishG2P(File(dir, "cmudict.txt").takeIf { f -> f.exists() }?.readText()).phonemize(TextNorm.normalizeEn(it)) })
    File(out, "texts_en.txt").writeText(samplesEn.joinToString("\n") { TextNorm.normalizeEn(it) })
    if (failures > 0) { println("HATA: $failures karşılaştırma başarısız"); exitProcess(1) }
}
