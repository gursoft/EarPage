package com.gursoft.earpage.voice.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.tanh

private val json = Json { ignoreUnknownKeys = true }

private fun JsonObject.d(key: String, def: Double = 0.0): Double = (this[key] as? JsonPrimitive)?.doubleOrNull ?: def
private fun JsonObject.i(key: String): Int = this[key]!!.jsonPrimitive.int
private fun JsonObject.s(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

private fun concat(parts: List<FloatArray>): FloatArray {
    val out = FloatArray(parts.sumOf { it.size })
    var o = 0
    for (p in parts) { p.copyInto(out, o); o += p.size }
    return out
}

/* ============================================================================================ Piper */

/**
 * Piper (VITS) sesi: <dir>/<name>.onnx + <name>.onnx.json. Türkçe ve İngilizce için kural tabanlı G2P (G2P.kt).
 * İngilizce seslerde CMUdict (cmudict.txt) varsa kullanılır.
 */
class PiperEngine(modelPath: String, files: TextFiles, loader: OnnxLoader, cmudictPath: String?) : NeuralEngine {
    private val cfg = json.parseToJsonElement(files.read("$modelPath.json") ?: error("Piper ayar dosyası yok")).jsonObject
    private val idMap: Map<String, IntArray> = cfg["phoneme_id_map"]!!.jsonObject.mapValues { (_, v) ->
        v.jsonArray.map { it.jsonPrimitive.int }.toIntArray()
    }
    override val sampleRate: Int = cfg["audio"]!!.jsonObject.i("sample_rate")
    private val inference = cfg["inference"]?.jsonObject ?: JsonObject(emptyMap())
    private val noiseScale = inference.d("noise_scale", 0.667).toFloat()
    private val lengthScale = inference.d("length_scale", 1.0).toFloat()
    private val noiseW = inference.d("noise_w", 0.8).toFloat()
    private val voice = cfg["espeak"]?.jsonObject?.s("voice") ?: "en-us"
    val turkish = voice.startsWith("tr")
    private val english: EnglishG2P? = if (turkish) null else EnglishG2P(cmudictPath?.let { files.read(it) })
    private val multiSpeaker = (cfg["num_speakers"] as? JsonPrimitive)?.content?.toIntOrNull()?.let { it > 1 } ?: false
    private val model = loader.load(modelPath)

    fun phonemes(text: String): String =
        if (turkish) TurkishG2P.phonemize(TextNorm.normalizeTr(text)) else english!!.phonemize(TextNorm.normalizeEn(text))

    fun ids(phonemes: String): LongArray {
        val ids = ArrayList<Long>()
        val pad = idMap["_"]!!
        idMap["^"]!!.forEach { ids.add(it.toLong()) }
        pad.forEach { ids.add(it.toLong()) }
        var i = 0
        while (i < phonemes.length) {
            val cp = if (phonemes[i].isHighSurrogate() && i + 1 < phonemes.length) phonemes.substring(i, i + 2) else phonemes[i].toString()
            i += cp.length
            val m = idMap[cp] ?: continue
            m.forEach { ids.add(it.toLong()) }
            pad.forEach { ids.add(it.toLong()) }
        }
        idMap["$"]!!.forEach { ids.add(it.toLong()) }
        return ids.toLongArray()
    }

    override fun synthesize(text: String, speed: Float): FloatArray {
        val ph = phonemes(text)
        if (ph.isBlank()) return FloatArray(0)
        val ids = ids(ph)
        val inputs = HashMap<String, Tensor>()
        inputs["input"] = Tensor.l(ids, 1, ids.size.toLong())
        inputs["input_lengths"] = Tensor.l(longArrayOf(ids.size.toLong()), 1)
        inputs["scales"] = Tensor.f(floatArrayOf(noiseScale, lengthScale / speed.coerceIn(0.3f, 3f), noiseW), 3)
        if (multiSpeaker) inputs["sid"] = Tensor.l(longArrayOf(0), 1)
        return model.run(inputs, listOf("output"))["output"]!!.floats!!
    }

    override fun close() = model.close()
}

/* ============================================================================================= EMA */

/** EMA Lightning: ema_text / ema_sound / ema_decoder + ema.json (scripts/voices/export_voices.py ema_glue ile birebir). */
class EmaEngine(dir: String, files: TextFiles, loader: OnnxLoader, private val gauss: Gauss = RandomGauss()) : NeuralEngine {
    private val cfg = json.parseToJsonElement(files.read("$dir/ema.json") ?: error("ema.json yok")).jsonObject
    private val vocab: List<String> = cfg["vocab"]!!.jsonArray.map { it.jsonPrimitive.content }
    private val stoi: Map<Char, Long> = vocab.withIndex().filter { it.value.length == 1 }.associate { it.value[0] to it.index.toLong() }
    private val times = cfg["times"]!!.jsonArray.size
    private val latent = cfg.i("latentDim")
    override val sampleRate = cfg.i("sampleRate")
    private val maxWordFrames = cfg.i("maxWordFrames")
    private val maxFrames = cfg.i("maxFrames")
    private val maxLetters = cfg.i("maxLetters")
    private val lettersPerSecond = cfg.d("lettersPerSecond", 18.0)
    private val maxSeconds = cfg.d("maxSeconds", 10.0)
    private val sentencePause = cfg.d("sentencePause", 0.25)
    private val clausePause = cfg.d("clausePause", 0.12)
    private val text = loader.load("$dir/ema_text.onnx")
    private val sound = loader.load("$dir/ema_sound.onnx")
    private val decoder = loader.load("$dir/ema_decoder.onnx")

    /** frontend.alphabet: Türkçe küçük harf, modelin alfabesi dışındakiler boşluk. */
    fun spoken(raw: String): String {
        val t = TextNorm.turkishLower(TextNorm.stripForeignAccents(TextNorm.fold(TextNorm.normalizeTr(raw))))
            .replace('â', 'a').replace('î', 'i').replace('û', 'u')
        val sb = StringBuilder()
        for (ch in t) sb.append(if (ch in stoi) ch else ' ')
        return sb.toString().split(' ').filter { it.isNotEmpty() }.joinToString(" ")
    }

    /** chunker.chunk */
    fun chunks(text: String, speed: Float): List<Pair<String, Double>> {
        val limit = minOf(maxLetters.toDouble(), lettersPerSecond * maxSeconds * speed).toInt()
        val pieces = ArrayList<Pair<String, Double>>()
        var rest = text.trim()
        while (rest.isNotEmpty()) {
            var cut = rest.length
            var pause = 0.0
            if (rest.length > limit) {
                cut = limit
                val a = lastCut(rest, limit, 0)
                val b = if (a < 0) lastCut(rest, limit, 1) else -1
                val c = if (a < 0 && b < 0) lastCut(rest, limit, 2) else -1
                when {
                    a >= 0 -> { cut = a; pause = sentencePause }
                    b >= 0 -> { cut = b; pause = clausePause }
                    c >= 0 -> { cut = c; pause = clausePause }
                }
            }
            var piece = rest.substring(0, cut).trim()
            rest = rest.substring(cut).trim()
            if (piece.any { it.isLetter() }) {
                if (piece.trimEnd('"', '\'', ')').lastOrNull() !in listOf('.', '!', '?')) piece = piece.trimEnd(',', ';', ':', '-', ' ') + "."
                pieces.add(piece to pause)
            }
        }
        if (pieces.isNotEmpty()) pieces[pieces.size - 1] = pieces.last().first to 0.0
        return pieces
    }

    /** Sınır içindeki son uygun kesim noktası (bitişi), yoksa -1. kind 0: cümle sonu, 1: virgül vb., 2: boşluk. */
    private fun lastCut(s: String, limit: Int, kind: Int): Int {
        var best = -1
        var i = 0
        while (i < s.length) {
            when (kind) {
                0 -> if (s[i] in ".!?") {
                    var j = i
                    while (j < s.length && s[j] in ".!?") j++
                    while (j < s.length && s[j] in "\"')") j++
                    if (j <= limit && j < s.length && s[j] == ' ') best = j
                    i = j; continue
                }
                1 -> if (s[i] in ",;:" && i + 1 <= limit && i + 1 < s.length && s[i + 1] == ' ') best = i + 1
                2 -> if (s[i] != ' ' && i + 1 <= limit && i + 1 < s.length && s[i + 1] == ' ') best = i + 1
            }
            i++
        }
        return best
    }

    override fun synthesize(text: String, speed: Float): FloatArray = synthesizeSpoken(spoken(text), speed)

    /** Normalize edilmiş metinden ses (test vektörleri bu yoldan gelir). */
    fun synthesizeSpoken(spoken: String, speed: Float): FloatArray {
        val out = ArrayList<FloatArray>()
        for ((piece, pause) in chunks(spoken, speed)) {
            out.add(piece(piece, speed))
            out.add(FloatArray((pause * sampleRate).roundToInt()))
        }
        return concat(out)
    }

    private fun piece(piece: String, speed: Float): FloatArray {
        val L = piece.length
        val ids = LongArray(L) { stoi[piece[it]] ?: 1L }
        // kelime sınırları: boşluk kendinden önceki kelimeye aittir
        val starts = piece.indices.filter { piece[it] != ' ' && (it == 0 || piece[it - 1] == ' ') }.ifEmpty { listOf(0) }
        val bounds = listOf(0) + starts.drop(1) + listOf(L)
        val cw = LongArray(L)
        val wstart = LongArray(L)
        for (w in 0 until bounds.size - 1) for (k in bounds[w] until bounds[w + 1]) { cw[k] = w.toLong(); wstart[k] = bounds[w].toLong() }
        val r1 = text.run(mapOf("ids" to Tensor.l(ids, 1, L.toLong())), listOf("h", "dur"))
        val h = r1["h"]!!
        val dur = r1["dur"]!!.floats!!.copyOf()
        for (k in dur.indices) dur[k] = dur[k] / speed
        val nw = (cw.last() + 1).toInt()
        val sums = DoubleArray(nw)
        for (k in 0 until L) sums[cw[k].toInt()] += dur[k].toDouble()
        val counts = IntArray(nw) { roundHalfEven(sums[it].toFloat()).coerceIn(1, maxWordFrames) }
        val frames = minOf(counts.sum(), maxFrames)
        val fw = LongArray(frames)
        val fp = FloatArray(frames)
        var f = 0
        loop@ for (w in 0 until nw) for (j in 0 until counts[w]) {
            if (f >= frames) break@loop
            fw[f] = w.toLong()
            fp[f] = (j.toDouble() / counts[w]).toFloat()
            f++
        }
        val noise = FloatArray(times * frames * latent)
        gauss.fill(noise)
        val lat = sound.run(mapOf(
            "h" to h, "dur" to Tensor.f(dur, 1, L.toLong()), "cw" to Tensor.l(cw, 1, L.toLong()),
            "wstart" to Tensor.l(wstart, 1, L.toLong()), "fw" to Tensor.l(fw, 1, frames.toLong()),
            "fp" to Tensor.f(fp, 1, frames.toLong()), "noise" to Tensor.f(noise, 1, times.toLong(), frames.toLong(), latent.toLong()),
        ), listOf("latents"))["latents"]!!.floats!!
        // [1, T, 64] -> [1, 64, T]
        val z = FloatArray(lat.size)
        for (t in 0 until frames) for (c in 0 until latent) z[c * frames + t] = lat[t * latent + c]
        return decoder.run(mapOf("z" to Tensor.f(z, 1, latent.toLong(), frames.toLong())), listOf("audio"))["audio"]!!.floats!!
    }

    override fun close() { text.close(); sound.close(); decoder.close() }
}

/** numpy/torch round: yarımlar çifte. */
internal fun roundHalfEven(x: Float): Int {
    val f = kotlin.math.floor(x.toDouble())
    val d = x - f
    return when {
        d > 0.5 -> f.toInt() + 1
        d < 0.5 -> f.toInt()
        else -> if (f.toLong() % 2 == 0L) f.toInt() else f.toInt() + 1
    }
}

/* ========================================================================================= Antalia */

/** Antalia Mini: ant_encoder / ant_prep / ant_gen / ant_vocoder + antalia.json (export_voices.py ant_glue ile birebir). */
class AntaliaEngine(dir: String, files: TextFiles, loader: OnnxLoader, private val gauss: Gauss = RandomGauss(),
                    private val eq: Boolean = true) : NeuralEngine {
    private val cfg = json.parseToJsonElement(files.read("$dir/antalia.json") ?: error("antalia.json yok")).jsonObject
    private val symbols: Map<Char, Long> = cfg["symbols"]!!.jsonArray.map { it.jsonPrimitive.content }.withIndex()
        .filter { it.value.length == 1 }.associate { it.value[0] to it.index.toLong() }
    private val nMels = cfg.i("nMels")
    private val stack = cfg.i("stack")
    private val maxDur = cfg.i("maxDurFrames")
    private val melMean = cfg.d("melMean").toFloat()
    private val melStd = cfg.d("melStd").toFloat()
    private val nFft = cfg.i("nFft")
    private val hop = cfg.i("hop")
    override val sampleRate = cfg.i("sampleRate")
    private val steps = cfg.i("steps")
    private val cfgScale = cfg.d("cfg", 1.0).toFloat()
    val defaultSpeed = cfg.d("speed", 1.0).toFloat()
    private val temperature = cfg.d("temperature", 1.0).toFloat()
    private val prefix = cfg.s("prefix") ?: ""
    private val suffix = cfg.s("suffix") ?: ""
    private val prefixInitials = cfg.s("prefixInitials")
    private val prefixMarginMs = cfg.d("prefixMarginMs")
    private val suffixMarginMs = cfg.d("suffixMarginMs")
    private val firstStretch = cfg.d("firstStretch", 1.0)
    private val spaceStretch = cfg.d("spaceStretch", 1.0)
    private val gemStretch = cfg.d("gemStretch", 1.0)
    private val melSharpen = cfg.d("melSharpen", 1.0).toFloat()
    private val fadeMs = cfg.d("fadeMs", 5.0)
    private val gainDb = cfg.d("gainDb")
    private val makeupDb = cfg.d("makeupDb")
    private val curve = (cfg["curve"] as? JsonArray)?.map { band -> band.jsonArray.map { it.jsonPrimitive.content } }
    private val encoder = loader.load("$dir/ant_encoder.onnx")
    private val prep = loader.load("$dir/ant_prep.onnx")
    private val gen = loader.load("$dir/ant_gen.onnx")
    private val vocoder = loader.load("$dir/ant_vocoder.onnx")

    private fun encode(s: String): LongArray {
        val out = ArrayList<Long>()
        out.add(1)
        for (c in s) symbols[c]?.let { out.add(it) }
        out.add(2)
        return out.toLongArray()
    }

    /** api.model_text: normalize + Türkçe küçük harf + clean_model_text. */
    fun modelText(raw: String): String {
        val t = TextNorm.turkishLower(TextNorm.fold(TextNorm.normalizeTr(raw)))
        val sb = StringBuilder()
        for (c in t) sb.append(if (c in symbols && c.code > 2 && symbols[c]!! >= 3) c else ' ')
        var s = sb.toString().split(' ').filter { it.isNotEmpty() }.joinToString(" ")
        // noktalamadan önceki boşluğu sil
        val o = StringBuilder()
        for (i in s.indices) {
            if (s[i] == ' ' && i + 1 < s.length && s[i + 1] in ".,?!:;") continue
            o.append(s[i])
        }
        s = o.toString().trim()
        return s
    }

    /** split_model_text: cümleleri 300 karaktere kadar paketler, uzun cümleyi virgüllerden ve boşluklardan böler. */
    fun chunks(text: String, maxChars: Int = 300): List<String> {
        val sentences = splitAfter(text, ".?!")
        val pieces = ArrayList<String>()
        for (s in sentences) if (s.length > maxChars) pieces.addAll(pack(splitAfter(s, ",;:"), maxChars)) else pieces.add(s)
        return pack(pieces, maxChars).filter { c -> c.any { it.isLetter() } }
    }

    private fun splitAfter(s: String, marks: String): List<String> {
        val out = ArrayList<String>()
        var start = 0
        for (i in s.indices) if (s[i] in marks && i + 1 < s.length && s[i + 1] == ' ') {
            out.add(s.substring(start, i + 1).trim()); start = i + 1
        }
        out.add(s.substring(start).trim())
        return out.filter { it.isNotEmpty() }
    }

    private fun pack(pieces: List<String>, maxChars: Int): List<String> {
        val out = ArrayList<String>()
        var cur = ""
        for (p in pieces) {
            if (p.length > maxChars) {
                if (cur.isNotEmpty()) { out.add(cur); cur = "" }
                if (' ' in p) out.addAll(pack(p.split(' '), maxChars)) else p.chunked(maxChars).forEach(out::add)
                continue
            }
            if (cur.isNotEmpty() && cur.length + 1 + p.length > maxChars) { out.add(cur); cur = p }
            else cur = if (cur.isNotEmpty()) "$cur $p" else p
        }
        if (cur.isNotEmpty()) out.add(cur)
        return out
    }

    override fun synthesize(text: String, speed: Float): FloatArray {
        val chunks = chunks(modelText(text))
        val parts = ArrayList<FloatArray>()
        for ((k, c) in chunks.withIndex()) {
            parts.add(chunk(c, defaultSpeed * speed))
            if (k < chunks.size - 1) parts.add(FloatArray(((if (c.trimEnd().lastOrNull() in listOf('.', '?', '!')) 0.12 else 0.06) * sampleRate).toInt()))
        }
        val wav = concat(parts)
        if (eq) post(wav)
        return wav
    }

    /** Çıkış EQ'su + telafi kazancı + yumuşak sınırlayıcı (de-esser yok). */
    fun post(wav: FloatArray) {
        curve?.forEach { b ->
            val f = b[1].toDouble()
            val q: Biquad = when (b[0]) {
                "hpf" -> Biquad.highPass(sampleRate, f, b[2].toDouble())
                "low" -> Biquad.lowShelf(sampleRate, f, b[2].toDouble(), b[3].toDouble())
                "high" -> Biquad.highShelf(sampleRate, f, b[2].toDouble(), b[3].toDouble())
                "peak" -> Biquad.peak(sampleRate, f, b[2].toDouble(), b[3].toDouble())
                else -> return@forEach
            }
            q.process(wav)
        }
        val g = 10.0.pow(makeupDb / 20).toFloat()
        for (i in wav.indices) {
            val v = wav[i] * g
            val a = kotlin.math.abs(v)
            wav[i] = if (a <= 0.9f) v else kotlin.math.sign(v) * (0.9f + 0.09f * tanh((a - 0.9f) / 0.09f))
        }
    }

    /** Bir parça (model metni) -> ses; ant_glue. */
    fun chunk(text: String, speed: Float): FloatArray {
        val pre = if (prefix.isNotEmpty() && (prefixInitials == null || text.take(1).let { it.isNotEmpty() && it[0] in prefixInitials })) prefix else ""
        val npre = if (pre.isNotEmpty()) encode(pre).size - 2 else 0
        val nsuf = if (suffix.isNotEmpty()) encode(suffix).size - 2 else 0
        val ids = encode("$pre$text$suffix")
        val L = ids.size
        val r = encoder.run(mapOf("ids" to Tensor.l(ids, 1, L.toLong())), listOf("h", "logd"))
        val h = r["h"]!!.floats!!
        val d = (r["h"]!!.shape[2]).toInt()
        val logd = r["logd"]!!.floats!!.copyOf()
        val space = symbols[' ']!!
        if (firstStretch != 1.0) {
            var j = 1 + npre
            while (j < L - 1 && ids[j] != space) j++
            for (k in 1 + npre until j) logd[k] += ln(firstStretch).toFloat()
        }
        if (spaceStretch != 1.0) for (k in 0 until L) if (ids[k] == space) logd[k] += ln(spaceStretch).toFloat()
        if (gemStretch != 1.0) {
            val g = ln(gemStretch).toFloat()
            for (j in 2 until L - 1) {
                if (ids[j] == ids[j - 1] && ids[j] != space) logd[j] += g
                else if (ids[j - 1] == space && ids[j] == ids[j - 2]) logd[j - 1] += g
            }
        }
        val dur = IntArray(L) { roundHalfEven(exp(logd[it]) / speed).coerceIn(1, maxDur) }
        val total = dur.sum()
        val melLen = (total + stack - 1) / stack * stack
        val cond = FloatArray(melLen * d)
        var f = 0
        for (k in 0 until L) for (j in 0 until dur[k]) {
            if (f >= melLen) break
            h.copyInto(cond, f * d, k * d, k * d + d)
            f++
        }
        while (f < melLen) { h.copyInto(cond, f * d, (L - 1) * d, L * d); f++ }
        val pr = prep.run(mapOf("cond" to Tensor.f(cond, 1, melLen.toLong(), d.toLong())), listOf("ctok", "cnull"))
        val ctok = pr["ctok"]!!.floats!!
        val cnull = pr["cnull"]!!.floats!!
        val N = melLen / stack
        val width = nMels * stack
        val x = FloatArray(N * width)
        gauss.fill(x, temperature)
        val dt = 1f / steps
        val guided = cfgScale != 1f
        val ctokBoth = if (guided) ctok + cnull else ctok
        for (i in 0 until steps) {
            val t = i * dt
            val dd = if (steps > 1) dt else 1f
            if (guided) {
                val xx = x + x
                val v = gen.run(mapOf(
                    "x" to Tensor.f(xx, 2, N.toLong(), width.toLong()), "t" to Tensor.f(floatArrayOf(t, t), 2),
                    "d" to Tensor.f(floatArrayOf(dd, dd), 2), "ctok" to Tensor.f(ctokBoth, 2, N.toLong(), d.toLong()),
                ), listOf("v"))["v"]!!.floats!!
                val n = N * width
                for (k in 0 until n) {
                    val vc = v[k]
                    val vu = v[n + k]
                    x[k] += (vc + (cfgScale - 1f) * (vc - vu)) * dt
                }
            } else {
                val v = gen.run(mapOf(
                    "x" to Tensor.f(x, 1, N.toLong(), width.toLong()), "t" to Tensor.f(floatArrayOf(t), 1),
                    "d" to Tensor.f(floatArrayOf(dd), 1), "ctok" to Tensor.f(ctok, 1, N.toLong(), d.toLong()),
                ), listOf("v"))["v"]!!.floats!!
                for (k in x.indices) x[k] += v[k] * dt
            }
        }
        // [N, stack*nMels] -> [N*stack, nMels] -> mel [nMels, T]
        val T = N * stack
        if (melSharpen != 1f) {
            for (m in 0 until nMels) {
                var mu = 0.0
                for (tt in 0 until T) mu += x[tt * nMels + m]
                val muf = (mu / T).toFloat()
                for (tt in 0 until T) x[tt * nMels + m] = muf + melSharpen * (x[tt * nMels + m] - muf)
            }
        }
        val mel = FloatArray(nMels * T)
        for (tt in 0 until T) for (m in 0 until nMels) mel[m * T + tt] = x[tt * nMels + m] * melStd + melMean
        val vr = vocoder.run(mapOf("mel" to Tensor.f(mel, 1, nMels.toLong(), T.toLong())), listOf("mag", "phase"))
        var wav = istft(vr["mag"]!!.floats!!, vr["phase"]!!.floats!!, T, nFft, hop)
        if (wav.size > melLen * hop) wav = wav.copyOf(melLen * hop)
        val fade = (fadeMs * sampleRate / 1000).toInt()
        if (pre.isNotEmpty() || suffix.isNotEmpty()) {
            val cum = IntArray(L)
            var acc = 0
            for (k in 0 until L) { acc += dur[k]; cum[k] = acc }
            val a = cum[npre]
            val b = cum[L - 2 - nsuf]
            val hasPre = pre.isNotEmpty()
            val s0 = if (hasPre) maxOf(0, a * hop - (prefixMarginMs * sampleRate / 1000).toInt()) else 0
            val s1 = if (suffix.isNotEmpty()) minOf(wav.size, b * hop + (suffixMarginMs * sampleRate / 1000).toInt()) else wav.size
            wav = wav.copyOfRange(s0, maxOf(s0, s1))
            if (hasPre && fade > 0 && wav.size > 2 * fade) for (k in 0 until fade) wav[k] *= (k.toFloat() / (fade - 1))
            if (suffix.isNotEmpty() && fade > 0 && wav.size > 2 * fade) for (k in 0 until fade) wav[wav.size - fade + k] *= (1f - k.toFloat() / (fade - 1))
        }
        if (gainDb != 0.0) { val g = 10.0.pow(gainDb / 20).toFloat(); for (k in wav.indices) wav[k] *= g }
        return wav
    }

    override fun close() { encoder.close(); prep.close(); gen.close(); vocoder.close() }
}
