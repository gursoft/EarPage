package com.gursoft.earpage.voice.core

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Yerinde karmaşık FFT (n 2'nin kuvveti). inverse=true ise ölçeklemesiz ters dönüşüm. */
class Fft(val n: Int) {
    private val levels = 31 - Integer_numberOfLeadingZeros(n)
    private val cosT = DoubleArray(n / 2) { cos(2 * PI * it / n) }
    private val sinT = DoubleArray(n / 2) { sin(2 * PI * it / n) }
    private val rev = IntArray(n) { reverse(it) }

    init {
        require(n >= 2 && (n and (n - 1)) == 0) { "FFT boyu 2'nin kuvveti olmalı" }
    }

    private fun reverse(x: Int): Int {
        var r = 0
        var v = x
        repeat(levels) { r = (r shl 1) or (v and 1); v = v shr 1 }
        return r
    }

    fun transform(re: DoubleArray, im: DoubleArray, inverse: Boolean) {
        for (i in 0 until n) {
            val j = rev[i]
            if (j > i) {
                var t = re[i]; re[i] = re[j]; re[j] = t
                t = im[i]; im[i] = im[j]; im[j] = t
            }
        }
        var size = 2
        while (size <= n) {
            val half = size / 2
            val step = n / size
            var i = 0
            while (i < n) {
                var k = 0
                for (j in i until i + half) {
                    val c = cosT[k]
                    val s = if (inverse) sinT[k] else -sinT[k]
                    val l = j + half
                    val tr = re[l] * c - im[l] * s
                    val ti = re[l] * s + im[l] * c
                    re[l] = re[j] - tr; im[l] = im[j] - ti
                    re[j] += tr; im[j] += ti
                    k += step
                }
                i += size
            }
            size *= 2
        }
    }
}

private fun Integer_numberOfLeadingZeros(i: Int): Int {
    if (i == 0) return 32
    var n = 1
    var x = i
    if (x ushr 16 == 0) { n += 16; x = x shl 16 }
    if (x ushr 24 == 0) { n += 8; x = x shl 8 }
    if (x ushr 28 == 0) { n += 4; x = x shl 4 }
    if (x ushr 30 == 0) { n += 2; x = x shl 2 }
    return n - (x ushr 31)
}

/**
 * torch.istft(n_fft, hop, hann (periodic), center=True) ve sona hop kadar sıfır ekleme (Vocos tarzı vokoder).
 * mag/phase: [bins, frames] satır düzeninde (bins = nFft/2 + 1).
 */
fun istft(mag: FloatArray, phase: FloatArray, frames: Int, nFft: Int, hop: Int): FloatArray {
    val bins = nFft / 2 + 1
    val fft = Fft(nFft)
    val win = DoubleArray(nFft) { 0.5 - 0.5 * cos(2 * PI * it / nFft) }
    val total = nFft + hop * (frames - 1)
    val y = DoubleArray(total)
    val wsum = DoubleArray(total)
    val re = DoubleArray(nFft)
    val im = DoubleArray(nFft)
    for (t in 0 until frames) {
        for (k in 0 until bins) {
            val m = mag[k * frames + t].toDouble()
            val p = phase[k * frames + t].toDouble()
            re[k] = m * cos(p)
            im[k] = m * sin(p)
        }
        // irfft: DC ve Nyquist'in sanal kısmı yok sayılır; Hermit simetrisi
        im[0] = 0.0
        im[bins - 1] = 0.0
        for (k in bins until nFft) {
            re[k] = re[nFft - k]
            im[k] = -im[nFft - k]
        }
        fft.transform(re, im, inverse = true)
        val off = t * hop
        for (i in 0 until nFft) {
            val w = win[i]
            y[off + i] += re[i] / nFft * w
            wsum[off + i] += w * w
        }
    }
    val pad = nFft / 2
    val len = total - 2 * pad
    val out = FloatArray(len + hop)
    for (i in 0 until len) {
        val ws = wsum[i + pad]
        out[i] = if (ws > 1e-11) (y[i + pad] / ws).toFloat() else 0f
    }
    return out
}

/** RBJ biquad (Antalia çıkış EQ'su için). */
class Biquad(private val b0: Double, private val b1: Double, private val b2: Double, private val a1: Double, private val a2: Double) {
    private var z1 = 0.0
    private var z2 = 0.0

    fun process(x: FloatArray) {
        for (i in x.indices) {
            val v = x[i].toDouble()
            val o = b0 * v + z1
            z1 = b1 * v - a1 * o + z2
            z2 = b2 * v - a2 * o
            x[i] = o.toFloat()
        }
    }

    companion object {
        private fun make(b0: Double, b1: Double, b2: Double, a0: Double, a1: Double, a2: Double) =
            Biquad(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)

        fun highPass(sr: Int, f: Double, q: Double): Biquad {
            val w = 2 * PI * f / sr
            val al = sin(w) / (2 * q)
            val c = cos(w)
            return make((1 + c) / 2, -(1 + c), (1 + c) / 2, 1 + al, -2 * c, 1 - al)
        }

        fun peak(sr: Int, f: Double, db: Double, q: Double): Biquad {
            val a = kotlin.math.exp(db / 40 * kotlin.math.ln(10.0))
            val w = 2 * PI * f / sr
            val al = sin(w) / (2 * q)
            val c = cos(w)
            return make(1 + al * a, -2 * c, 1 - al * a, 1 + al / a, -2 * c, 1 - al / a)
        }

        fun lowShelf(sr: Int, f: Double, db: Double, q: Double): Biquad {
            val a = kotlin.math.exp(db / 40 * kotlin.math.ln(10.0))
            val w = 2 * PI * f / sr
            val al = sin(w) / (2 * q)
            val c = cos(w)
            val sq = 2 * kotlin.math.sqrt(a) * al
            return make(a * ((a + 1) - (a - 1) * c + sq), 2 * a * ((a - 1) - (a + 1) * c), a * ((a + 1) - (a - 1) * c - sq),
                (a + 1) + (a - 1) * c + sq, -2 * ((a - 1) + (a + 1) * c), (a + 1) + (a - 1) * c - sq)
        }

        fun highShelf(sr: Int, f: Double, db: Double, q: Double): Biquad {
            val a = kotlin.math.exp(db / 40 * kotlin.math.ln(10.0))
            val w = 2 * PI * f / sr
            val al = sin(w) / (2 * q)
            val c = cos(w)
            val sq = 2 * kotlin.math.sqrt(a) * al
            return make(a * ((a + 1) + (a - 1) * c + sq), -2 * a * ((a - 1) + (a + 1) * c), a * ((a + 1) + (a - 1) * c - sq),
                (a + 1) - (a - 1) * c + sq, 2 * ((a - 1) - (a + 1) * c), (a + 1) - (a - 1) * c - sq)
        }
    }
}

/** 48 kHz -> 24 kHz gibi tam sayı oranlı basit seyreltme (düşük geçiren pencereli sinc). */
fun decimate(x: FloatArray, factor: Int): FloatArray {
    if (factor <= 1) return x
    val half = 16 * factor
    val cutoff = 0.45 / factor
    val taps = DoubleArray(2 * half + 1) { i ->
        val n = (i - half).toDouble()
        val s = if (n == 0.0) 2 * cutoff else sin(2 * PI * cutoff * n) / (PI * n)
        val w = 0.42 - 0.5 * cos(2 * PI * i / (2 * half)) + 0.08 * cos(4 * PI * i / (2 * half))
        s * w
    }
    val sum = taps.sum()
    for (i in taps.indices) taps[i] /= sum
    val out = FloatArray(x.size / factor)
    for (o in out.indices) {
        val c = o * factor
        var acc = 0.0
        for (k in taps.indices) {
            val j = c + k - half
            if (j in x.indices) acc += taps[k] * x[j]
        }
        out[o] = acc.toFloat()
    }
    return out
}
