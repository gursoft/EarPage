package com.gursoft.earpage.voice.core

/*
 * Bu klasördeki dosyalar yalnızca Kotlin standart kitaplığını ve kotlinx.serialization'ı kullanır;
 * böylece aynı kod hem uygulamada (Android/iOS) hem masaüstü JVM testinde (tools/voicetest) çalışır.
 */

/** float32 ya da int64 tensör. */
class Tensor private constructor(val shape: LongArray, val floats: FloatArray?, val longs: LongArray?) {
    val size: Int get() = floats?.size ?: longs!!.size

    companion object {
        fun f(data: FloatArray, vararg shape: Long) = Tensor(shape, data, null)
        fun l(data: LongArray, vararg shape: Long) = Tensor(shape, null, data)
        fun fromFloats(data: FloatArray, shape: LongArray) = Tensor(shape, data, null)
        fun fromLongs(data: LongArray, shape: LongArray) = Tensor(shape, null, data)
    }
}

/** Açık bir ONNX modeli. run aynı anda tek iş parçacığından çağrılır. */
interface OnnxModel {
    fun run(inputs: Map<String, Tensor>, outputs: List<String>): Map<String, Tensor>
    fun close()
}

fun interface OnnxLoader {
    fun load(path: String): OnnxModel
}

/** Dosya okuma (JSON, sözlük). Yoksa null. */
fun interface TextFiles {
    fun read(path: String): String?
}

/** Standart normal dağılımlı sayılar (Box-Muller). Testte sabit gürültü verilebilir. */
interface Gauss {
    fun fill(out: FloatArray, scale: Float = 1f)
}

class RandomGauss(seed: Long? = null) : Gauss {
    private val rnd = if (seed == null) kotlin.random.Random.Default else kotlin.random.Random(seed)
    override fun fill(out: FloatArray, scale: Float) {
        var i = 0
        while (i < out.size) {
            var u1 = rnd.nextDouble()
            if (u1 < 1e-300) u1 = 1e-300
            val u2 = rnd.nextDouble()
            val r = kotlin.math.sqrt(-2.0 * kotlin.math.ln(u1))
            val a = 2.0 * kotlin.math.PI * u2
            out[i++] = (r * kotlin.math.cos(a)).toFloat() * scale
            if (i < out.size) out[i++] = (r * kotlin.math.sin(a)).toFloat() * scale
        }
    }
}

/** Testler için: önceden kaydedilmiş gürültüyü sırayla verir (ölçek zaten içinde). */
class FixedGauss(private val data: FloatArray) : Gauss {
    private var pos = 0
    override fun fill(out: FloatArray, scale: Float) {
        data.copyInto(out, 0, pos, pos + out.size)
        pos += out.size
    }
}

/** Bir ses motoru: metin (bir ya da birkaç cümle) -> mono float ses. */
interface NeuralEngine {
    val sampleRate: Int
    /** speed: 1 = normal. */
    fun synthesize(text: String, speed: Float): FloatArray
    fun close()
}
