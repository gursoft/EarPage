package com.gursoft.earpage.voice.core

/**
 * Seslendirme öncesi metin normalizasyonu: sayıları, yüzdeleri, sıra sayılarını, saatleri ve sık kısaltmaları
 * okunduğu gibi yazar. Kural tabanlıdır ve hiçbir girdide hata vermez.
 */
object TextNorm {
    // Kotlin/Native düzenli ifadeleri \p{..} sınıflarını desteklemiyor: harf sınıflarını açıkça yazıyoruz.
    private const val L = "A-Za-zÀ-ÖØ-öø-ÿĀ-ſÇĞİÖŞÜçğıöşüÂÎÛâîû"
    private const val LL = "a-zß-öø-ÿçğıöşüâîû"

    fun turkishLower(s: String): String {
        val sb = StringBuilder(s.length)
        for (ch in s) {
            when (ch) {
                'I' -> sb.append('ı')
                'İ' -> sb.append('i')
                else -> sb.append(ch.lowercaseChar())
            }
        }
        return sb.toString()
    }

    /** Tipografik işaretleri sadeleştirir. */
    fun fold(s: String): String {
        val sb = StringBuilder(s.length)
        for (ch in s) {
            when (ch) {
                '’', '‘', 'ʼ', '´', '`' -> sb.append('\'')
                '“', '”', '„', '«', '»' -> sb.append('"')
                '–', '—', '−' -> sb.append('-')
                '…' -> sb.append("...")
                '\u00A0', '\t', '\n', '\r' -> sb.append(' ')
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    /** Türkçe alfabe dışındaki aksanlı harfleri sadeleştirir (é -> e). Türkçe harfler korunur. */
    fun stripForeignAccents(s: String): String {
        val sb = StringBuilder(s.length)
        for (ch in s) sb.append(ACCENTS[ch] ?: ch)
        return sb.toString()
    }

    private val ACCENTS: Map<Char, String> = buildMap {
        fun m(from: String, to: String) { for (c in from) put(c, to) }
        m("àáäãåā", "a"); m("ÀÁÄÃÅĀ", "A"); m("èéëēę", "e"); m("ÈÉËĒĘ", "E"); m("ìíïī", "i"); m("ÌÍÏĪ", "I")
        m("òóõøō", "o"); m("ÒÓÕØŌ", "O"); m("ùúū", "u"); m("ÙÚŪ", "U"); m("ñń", "n"); m("ÑŃ", "N")
        m("ýÿ", "y"); m("Ý", "Y"); m("ß", "ss"); m("æ", "ae"); m("Æ", "AE"); m("œ", "oe"); m("Œ", "OE")
        m("ł", "l"); m("Ł", "L"); m("ž", "z"); m("Ž", "Z"); m("ř", "r"); m("č", "ç"); m("Č", "Ç"); m("š", "ş"); m("Š", "Ş")
    }

    /* ------------------------------------------------------------------ Türkçe */

    private val ONES_TR = arrayOf("", "bir", "iki", "üç", "dört", "beş", "altı", "yedi", "sekiz", "dokuz")
    private val TENS_TR = arrayOf("", "on", "yirmi", "otuz", "kırk", "elli", "altmış", "yetmiş", "seksen", "doksan")
    private val SCALES_TR = arrayOf("", "bin", "milyon", "milyar", "trilyon", "katrilyon")

    fun numberTr(n: Long): String {
        if (n == 0L) return "sıfır"
        if (n < 0) return "eksi " + numberTr(-n)
        val parts = ArrayList<String>()
        var rest = n
        var scale = 0
        while (rest > 0 && scale < SCALES_TR.size) {
            val group = (rest % 1000).toInt()
            if (group > 0) {
                val words = if (scale == 1 && group == 1) "" else hundredsTr(group)
                parts.add(0, listOf(words, SCALES_TR[scale]).filter { it.isNotEmpty() }.joinToString(" "))
            }
            rest /= 1000
            scale++
        }
        return parts.joinToString(" ")
    }

    private fun hundredsTr(n: Int): String {
        val h = n / 100
        val t = (n % 100) / 10
        val o = n % 10
        val w = ArrayList<String>()
        if (h > 0) w.add(if (h == 1) "yüz" else ONES_TR[h] + " yüz")
        if (t > 0) w.add(TENS_TR[t])
        if (o > 0) w.add(ONES_TR[o])
        return w.joinToString(" ")
    }

    /** "beş" -> "beşinci", "iki" -> "ikinci" (ünlü uyumu). */
    fun ordinalTr(n: Long): String {
        val w = numberTr(n)
        val last = w.last()
        val vowel = w.lastOrNull { it in "aeıioöuü" } ?: 'i'
        val suffix = when (vowel) { 'a', 'ı' -> "ıncı"; 'e', 'i' -> "inci"; 'o', 'u' -> "uncu"; else -> "üncü" }
        return if (last in "aeıioöuü") w + suffix.drop(1) else w + suffix
    }

    private val ABBR_TR = mapOf(
        "dr." to "doktor", "prof." to "profesör", "doç." to "doçent", "yrd." to "yardımcı", "av." to "avukat",
        "vb." to "ve benzeri", "vs." to "vesaire", "örn." to "örneğin", "bkz." to "bakınız", "yy." to "yüzyıl",
        "m.ö." to "milattan önce", "m.s." to "milattan sonra", "sn." to "sayın", "st." to "saint", "mah." to "mahallesi",
        "cad." to "caddesi", "sok." to "sokağı", "no." to "numara", "tel." to "telefon", "km" to "kilometre",
        "kg" to "kilogram", "cm" to "santimetre", "mm" to "milimetre", "tl" to "lira", "ab" to "a be",
        "abd" to "a be de", "tbmm" to "te be me me", "tdk" to "te de ka", "trt" to "te re te", "thy" to "te ha ye",
    )

    private val NUM by lazy { Regex("""(?<![${L}\d])(\d{1,3}(?:\.\d{3})+|\d+)(?:,(\d+))?(?![\d])""") }

    /** Türkçe metni okunuş biçimine çevirir (büyük/küçük harf korunur). */
    fun normalizeTr(raw: String): String {
        var s = fold(raw)
        // saat 14:30
        s = Regex("""\b(\d{1,2})[:.](\d{2})\b(?!\d)""").replace(s) { m ->
            val h = m.groupValues[1].toLong()
            val mm = m.groupValues[2].toLong()
            if (h <= 24 && mm < 60 && m.value.contains(':')) numberTr(h) + (if (mm == 0L) "" else " " + numberTr(mm)) else m.value
        }
        // yüzde
        s = Regex("""%\s?(\d+(?:,\d+)?)""").replace(s) { "yüzde " + it.groupValues[1] }
        // sıra sayısı: "15. yüzyıl", "3. bölüm" (ardından küçük harf ya da sayı sonu)
        s = Regex("""(?<![\d.,])(\d{1,4})\.(?=\s+[${LL}])""").replace(s) { ordinalTr(it.groupValues[1].toLong()) }
        // kesme işaretli ekler: 1990'da -> bin dokuz yüz doksanda, %85'i -> yüzde seksen beşi
        s = Regex("""(?<![\d.,])(\d{1,3}(?:\.\d{3})+|\d+)'([${L}]+)""").replace(s) { m ->
            val n = m.groupValues[1].replace(".", "").toLongOrNull() ?: return@replace m.value
            numberTr(n) + m.groupValues[2]
        }
        // sayılar
        s = NUM.replace(s) { m ->
            val whole = m.groupValues[1].replace(".", "")
            val n = whole.toLongOrNull() ?: return@replace m.value
            val frac = m.groupValues[2]
            if (frac.isNotEmpty()) "${numberTr(n)} virgül ${fracTr(frac)}" else numberTr(n) + " "
        }
        s = Regex("""(\d+)""").replace(s) { m -> m.value.map { ONES_TR.getOrNull(it - '0')?.ifEmpty { "sıfır" } ?: "" }.joinToString(" ") }
        // kısaltmalar
        s = Regex("""(?<![${L}])([${L}.]{1,5}\.?)(?![${L}])""").replace(s) { m ->
            ABBR_TR[turkishLower(m.value)] ?: m.value
        }
        s = s.replace("&", " ve ").replace("+", " artı ").replace("=", " eşittir ").replace("@", " et ")
        s = s.replace(Regex("""\s+"""), " ").replace(Regex("""\s+([.,!?;:])"""), "$1")
        return s.trim()
    }

    private fun fracTr(frac: String): String =
        if (frac.length <= 3 && !frac.startsWith("0")) numberTr(frac.toLong())
        else frac.map { if (it == '0') "sıfır" else ONES_TR[it - '0'] }.joinToString(" ")

    /* ------------------------------------------------------------------ İngilizce */

    private val ONES_EN = arrayOf("", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten",
        "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen")
    private val TENS_EN = arrayOf("", "", "twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety")
    private val SCALES_EN = arrayOf("", "thousand", "million", "billion", "trillion")

    fun numberEn(n: Long): String {
        if (n == 0L) return "zero"
        if (n < 0) return "minus " + numberEn(-n)
        val parts = ArrayList<String>()
        var rest = n
        var scale = 0
        while (rest > 0 && scale < SCALES_EN.size) {
            val g = (rest % 1000).toInt()
            if (g > 0) parts.add(0, (hundredsEn(g) + " " + SCALES_EN[scale]).trim())
            rest /= 1000
            scale++
        }
        return parts.joinToString(" ")
    }

    private fun hundredsEn(n: Int): String {
        val w = ArrayList<String>()
        if (n >= 100) w.add(ONES_EN[n / 100] + " hundred")
        val r = n % 100
        if (r in 1..19) w.add(ONES_EN[r])
        else if (r >= 20) w.add(TENS_EN[r / 10] + if (r % 10 > 0) " " + ONES_EN[r % 10] else "")
        return w.joinToString(" ")
    }

    private val ABBR_EN = mapOf("mr." to "mister", "mrs." to "missus", "dr." to "doctor", "st." to "saint",
        "etc." to "et cetera", "vs." to "versus", "e.g." to "for example", "i.e." to "that is", "no." to "number")

    fun normalizeEn(raw: String): String {
        var s = fold(raw)
        s = Regex("""(\d+(?:\.\d+)?)\s?%""").replace(s) { it.groupValues[1] + " percent" }
        s = Regex("""\$(\d+(?:\.\d+)?)""").replace(s) { it.groupValues[1] + " dollars" }
        s = Regex("""(?<![\d.])(\d{1,3}(?:,\d{3})+|\d+)(?:\.(\d+))?(?!\d)""").replace(s) { m ->
            val n = m.groupValues[1].replace(",", "").toLongOrNull() ?: return@replace m.value
            val frac = m.groupValues[2]
            val year = frac.isEmpty() && m.groupValues[1].length == 4 && n in 1100..2099 && n % 100 != 0L && n !in 2000..2009
            when {
                year -> numberEn(n / 100) + " " + (if (n % 100 < 10) "oh " + numberEn(n % 100) else numberEn(n % 100))
                frac.isNotEmpty() -> numberEn(n) + " point " + frac.map { ONES_EN.getOrNull(it - '0')?.ifEmpty { "zero" } ?: "" }.joinToString(" ")
                else -> numberEn(n)
            }
        }
        s = Regex("""(?<![${L}])([${L}.]{2,4}\.)""").replace(s) { m -> ABBR_EN[m.value.lowercase()] ?: m.value }
        s = s.replace("&", " and ").replace("+", " plus ").replace("=", " equals ").replace("@", " at ")
        s = s.replace(Regex("""\s+"""), " ").replace(Regex("""\s+([.,!?;:])"""), "$1")
        return s.trim()
    }
}
