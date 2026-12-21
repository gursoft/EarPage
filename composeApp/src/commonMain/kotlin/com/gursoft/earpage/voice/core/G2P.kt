package com.gursoft.earpage.voice.core

/**
 * Piper sesleri espeak-ng IPA'sıyla eğitildi. Uygulamada espeak yok; burada espeak-ng'nin çıktısına
 * (scripts/voices/piper_probe.sh ile alınan örnekler) göre yazılmış kural tabanlı dönüştürücüler var.
 * Çıktı: kelimeler arası boşluk, noktalama kelimeye bitişik ("mˈɛrhaba, dˈuɲja.").
 */

private const val PUNCT = ".,!?;:"

/** Metni (kelime, ardındaki noktalama) çiftlerine ayırır. */
internal fun tokenize(text: String, isLetter: (Char) -> Boolean): List<Pair<String, String>> {
    val out = ArrayList<Pair<String, String>>()
    var i = 0
    while (i < text.length) {
        while (i < text.length && !isLetter(text[i]) && text[i] !in PUNCT) i++
        val s = i
        while (i < text.length && (isLetter(text[i]) || (text[i] == '\'' && i + 1 < text.length && isLetter(text[i + 1])))) i++
        val word = text.substring(s, i)
        val p = StringBuilder()
        while (i < text.length && !isLetter(text[i])) {
            if (text[i] in PUNCT && (p.isEmpty() || p.last() != text[i])) p.append(text[i])
            i++
        }
        if (word.isNotEmpty()) out.add(word to p.toString().take(1))
        else if (p.isNotEmpty() && out.isNotEmpty() && out.last().second.isEmpty()) out[out.size - 1] = out.last().first to p.toString().take(1)
    }
    return out
}

object TurkishG2P {
    private const val VOWELS = "aeıioöuüâîû"
    private const val FRONT = "eiöüîê"
    private val UNSTRESSED = setOf("ve", "de", "da", "ki", "mi", "mı", "mu", "mü", "bir", "ile", "ya", "ise", "gibi", "için")
    private val FIRST_STRESS = setOf("merhaba", "değil", "nasıl", "şimdi", "ankara", "türkiye", "lütfen",
        "sonra", "önce", "çünkü", "belki", "hemen", "nerede", "neden", "hangi", "kadar", "evet", "hayır", "tamam")

    fun isLetter(c: Char) = c.isLetter()

    fun phonemize(text: String): String {
        val words = tokenize(TextNorm.turkishLower(text), ::isLetter)
        return words.joinToString(" ") { (w, p) -> word(w.replace("'", "")) + p }
    }

    private fun isV(c: Char) = c in VOWELS

    /** Bir kelimeyi IPA'ya çevirir. */
    fun word(raw: String): String {
        val w = raw.filter { it.isLetter() }
        if (w.isEmpty()) return ""
        data class Ph(val s: String, val vowel: Boolean)
        val out = ArrayList<Ph>()
        var i = 0
        fun nextVowel(from: Int): Char? { for (k in from until w.length) if (isV(w[k])) return w[k]; return null }
        fun prevVowel(from: Int): Char? { for (k in from downTo 0) if (isV(w[k])) return w[k]; return null }
        // hecenin kapalı olup olmadığı: ünlüden sonra ünsüz ve ardından (ünsüz ya da kelime sonu)
        fun closed(k: Int): Boolean {
            val a = w.getOrNull(k + 1) ?: return false
            if (a == 'ğ') { val b = w.getOrNull(k + 2); return b != null && !isV(b) }
            if (isV(a)) return false
            val b = w.getOrNull(k + 2) ?: return true
            return !isV(b)
        }
        while (i < w.length) {
            val c = w[i]
            val next = w.getOrNull(i + 1)
            when {
                c == 'ğ' -> {
                    val pv = if (out.isNotEmpty() && out.last().vowel) w[i - 1] else null
                    if (pv == null) { i++; continue }
                    if (next != null && isV(next)) {
                        if (pv in FRONT) out.add(Ph("j", false))
                        else {
                            out[out.size - 1] = Ph(out.last().s + "ː", true)
                            if (next == pv) { i += 2; continue }
                        }
                    } else out[out.size - 1] = Ph(out.last().s.trimEnd('ː') + "ː", true)
                }
                isV(c) -> {
                    val cl = closed(i)
                    val nx = w.getOrNull(i + 1)
                    val s = when (c) {
                        'a', 'â' -> "a"
                        'ı' -> "ɯ"
                        'o' -> if (cl) "ɔ" else "o"
                        'u', 'û' -> if (cl) "ʊ" else "u"
                        'ö' -> if (cl) "œ" else "ø"
                        'ü' -> if (cl) "ø" else "y"
                        'i', 'î' -> if (cl || i == w.length - 1) "ɪ" else "i"
                        'e' -> when {
                            cl && nx != null && nx in "lmn" -> "æ"
                            cl || i == w.length - 1 -> "ɛ"
                            else -> "e"
                        }
                        else -> c.toString()
                    }
                    out.add(Ph(s, true))
                }
                else -> {
                    // ikiz ünsüz: Cː
                    if (next == c && c != 'ğ') {
                        out.add(Ph(cons(w, i, ::nextVowel, ::prevVowel) + "ː", false))
                        i += 2; continue
                    }
                    out.add(Ph(cons(w, i, ::nextVowel, ::prevVowel), false))
                }
            }
            i++
        }
        val word = w
        if (word in UNSTRESSED) return out.joinToString("") { it.s }
        // vurgu: son hece (bazı sık kelimelerde ilk hece)
        val vowelIdx = out.indices.filter { out[it].vowel }
        if (vowelIdx.isEmpty()) return out.joinToString("") { it.s }
        val stressAt = if (word in FIRST_STRESS && vowelIdx.size > 1) vowelIdx.first() else vowelIdx.last()
        val sb = StringBuilder()
        for (k in out.indices) {
            if (k == stressAt) sb.append('ˈ')
            sb.append(out[k].s)
        }
        return sb.toString()
    }

    private fun cons(w: String, i: Int, nextVowel: (Int) -> Char?, prevVowel: (Int) -> Char?): String {
        val c = w[i]
        val nv = nextVowel(i + 1)
        val prevIsV = i > 0 && (isV(w[i - 1]) || (w[i - 1] == 'ğ' && i > 1 && isV(w[i - 2])))
        val nextIsV = i + 1 < w.length && isV(w[i + 1])
        return when (c) {
            'c' -> "dʒ"
            'ç' -> "tʃ"
            'j' -> "ʒ"
            'ş' -> "ʃ"
            'y' -> "j"
            'g' -> if ((nv ?: prevVowel(i - 1) ?: 'a') in FRONT || nv == 'â') "ɟ" else "ɡ"
            'l' -> {
                val v = if (nv != null && (nextIsV || prevVowel(i - 1) == null)) nv else (prevVowel(i - 1) ?: nv ?: 'e')
                if (v in "aıouû") "ɫ" else "l"
            }
            'r' -> if (prevIsV && nextIsV) "ɾ" else "r"
            'q' -> "k"
            'w' -> "v"
            'x' -> "ks"
            else -> c.toString()
        }
    }
}

/** İngilizce: CMUdict (ARPAbet) -> espeak en-us IPA; sözlükte olmayan kelimeler için basit harf kuralları. */
class EnglishG2P(dict: String?) {
    private val lexicon: Map<String, String> = buildMap {
        dict?.lineSequence()?.forEach { line ->
            val sp = line.indexOf(' ')
            if (sp > 0) put(line.substring(0, sp), line.substring(sp + 1))
        }
    }

    fun phonemize(text: String): String =
        tokenize(text.lowercase(), { it in 'a'..'z' }).joinToString(" ") { (w, p) -> word(w) + p }

    private val functionWords = setOf("a", "an", "the", "of", "to", "in", "on", "at", "is", "are", "was", "were", "and", "or",
        "but", "for", "with", "as", "by", "it", "its", "this", "that", "be", "from", "his", "her", "he", "she", "we", "they",
        "you", "i", "me", "my", "your", "our", "their", "them", "him", "us", "has", "have", "had", "do", "does", "did", "not")

    fun word(w: String): String {
        val arpa = lexicon[w] ?: lexicon[w.replace("'", "")] ?: return fallback(w)
        val ipa = arpaToIpa(arpa)
        return if (w in functionWords) ipa.replace("ˈ", "").replace("ˌ", "") else ipa
    }

    private fun arpaToIpa(arpa: String): String {
        val sb = StringBuilder()
        val parts = arpa.split(' ').filter { it.isNotEmpty() }
        for ((idx, p) in parts.withIndex()) {
            val stress = p.lastOrNull()?.takeIf { it.isDigit() }
            val base = if (stress != null) p.dropLast(1) else p
            if (stress == '1') sb.append('ˈ') else if (stress == '2') sb.append('ˌ')
            val last = idx == parts.size - 1
            sb.append(
                when (base) {
                    "AA" -> "ɑː"; "AE" -> "æ"; "AH" -> if (stress == '0') "ə" else "ʌ"; "AO" -> "ɔː"; "AW" -> "aʊ"
                    "AY" -> "aɪ"; "EH" -> "ɛ"; "ER" -> if (stress == '0') "ɚ" else "ɜː"; "EY" -> "eɪ"; "IH" -> "ɪ"
                    "IY" -> if (stress == '0' && last) "i" else "iː"; "OW" -> "oʊ"; "OY" -> "ɔɪ"; "UH" -> "ʊ"; "UW" -> "uː"
                    "B" -> "b"; "CH" -> "tʃ"; "D" -> "d"; "DH" -> "ð"; "F" -> "f"; "G" -> "ɡ"; "HH" -> "h"; "JH" -> "dʒ"
                    "K" -> "k"; "L" -> "l"; "M" -> "m"; "N" -> "n"; "NG" -> "ŋ"; "P" -> "p"; "R" -> "ɹ"; "S" -> "s"
                    "SH" -> "ʃ"; "T" -> "t"; "TH" -> "θ"; "V" -> "v"; "W" -> "w"; "Y" -> "j"; "Z" -> "z"; "ZH" -> "ʒ"
                    else -> ""
                }
            )
        }
        return sb.toString()
    }

    /** Sözlük dışı kelimeler: kaba harf -> ses kuralları. */
    private fun fallback(w: String): String {
        val s = w.replace("'", "")
        val sb = StringBuilder()
        var i = 0
        var stressed = false
        fun v(x: String) { if (!stressed) { sb.append('ˈ'); stressed = true }; sb.append(x) }
        while (i < s.length) {
            val c = s[i]
            val two = if (i + 1 < s.length) s.substring(i, i + 2) else ""
            when {
                two == "th" -> { sb.append("θ"); i += 2; continue }
                two == "sh" -> { sb.append("ʃ"); i += 2; continue }
                two == "ch" -> { sb.append("tʃ"); i += 2; continue }
                two == "ph" -> { sb.append("f"); i += 2; continue }
                two == "ng" -> { sb.append("ŋ"); i += 2; continue }
                two == "ee" || two == "ea" -> { v("iː"); i += 2; continue }
                two == "oo" -> { v("uː"); i += 2; continue }
                two == "ou" || two == "ow" -> { v("aʊ"); i += 2; continue }
                two == "ai" || two == "ay" -> { v("eɪ"); i += 2; continue }
                two == "oa" -> { v("oʊ"); i += 2; continue }
            }
            when (c) {
                'a' -> v("æ"); 'e' -> if (i == s.length - 1 && s.length > 2) Unit else v("ɛ"); 'i' -> v("ɪ"); 'o' -> v("ɑː")
                'u' -> v("ʌ"); 'y' -> if (i == 0) sb.append("j") else v("i")
                'c' -> sb.append(if (s.getOrNull(i + 1) in listOf('e', 'i', 'y')) "s" else "k")
                'g' -> sb.append("ɡ"); 'j' -> sb.append("dʒ"); 'q' -> sb.append("k"); 'r' -> sb.append("ɹ")
                'x' -> sb.append("ks"); else -> sb.append(c)
            }
            i++
        }
        return sb.toString()
    }
}
