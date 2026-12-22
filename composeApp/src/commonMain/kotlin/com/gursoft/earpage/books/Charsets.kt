package com.gursoft.earpage.books

/** Metin kodlaması tahmini: BOM, geçerli UTF-8, aksi halde Windows-1254 (Türkçe) / 1252. */
object Charsets {
    // 0x80..0x9F için Windows-1252/1254 karşılıkları
    private val CP125X_HIGH = charArrayOf(
        '€', '\uFFFD', '‚', 'ƒ', '„', '…', '†', '‡', 'ˆ', '‰', 'Š', '‹', 'Œ', '\uFFFD', 'Ž', '\uFFFD',
        '\uFFFD', '‘', '’', '“', '”', '•', '–', '—', '˜', '™', 'š', '›', 'œ', '\uFFFD', 'ž', 'Ÿ',
    )

    fun decode(bytes: ByteArray, declared: String? = null): String {
        if (bytes.size >= 3 && bytes.u8(0) == 0xEF && bytes.u8(1) == 0xBB && bytes.u8(2) == 0xBF) return bytes.decodeToString(3, bytes.size)
        if (bytes.size >= 2 && bytes.u8(0) == 0xFF && bytes.u8(1) == 0xFE) return utf16(bytes, 2, little = true)
        if (bytes.size >= 2 && bytes.u8(0) == 0xFE && bytes.u8(1) == 0xFF) return utf16(bytes, 2, little = false)
        val d = declared?.lowercase()
        if (d != null && (d.contains("1254") || d.contains("8859-9") || d.contains("latin5"))) return cp125x(bytes, turkish = true)
        if (d != null && (d.contains("1252") || d.contains("8859-1") || d.contains("latin1"))) return cp125x(bytes, turkish = false)
        if (d != null && d.contains("utf-16")) return utf16(bytes, 0, little = true)
        if (isUtf8(bytes)) return bytes.decodeToString()
        return cp125x(bytes, turkish = true)
    }

    private fun utf16(b: ByteArray, start: Int, little: Boolean): String {
        val sb = StringBuilder((b.size - start) / 2)
        var i = start
        while (i + 1 < b.size) {
            val v = if (little) b.u8(i) or (b.u8(i + 1) shl 8) else (b.u8(i) shl 8) or b.u8(i + 1)
            sb.append(v.toChar()); i += 2
        }
        return sb.toString()
    }

    fun cp125x(b: ByteArray, turkish: Boolean): String {
        val sb = StringBuilder(b.size)
        for (x in b) {
            val v = x.toInt() and 0xFF
            sb.append(
                when {
                    v < 0x80 -> v.toChar()
                    v < 0xA0 -> CP125X_HIGH[v - 0x80]
                    turkish && v == 0xD0 -> 'Ğ'; turkish && v == 0xDD -> 'İ'; turkish && v == 0xDE -> 'Ş'
                    turkish && v == 0xF0 -> 'ğ'; turkish && v == 0xFD -> 'ı'; turkish && v == 0xFE -> 'ş'
                    else -> v.toChar()
                }
            )
        }
        return sb.toString()
    }

    fun isUtf8(b: ByteArray): Boolean {
        var i = 0
        val n = minOf(b.size, 400_000)
        while (i < n) {
            val c = b.u8(i)
            val extra = when {
                c < 0x80 -> 0
                c in 0xC2..0xDF -> 1
                c in 0xE0..0xEF -> 2
                c in 0xF0..0xF4 -> 3
                else -> return false
            }
            if (extra > 0 && i + extra >= b.size) return true // dosya sonunda kesik karakter
            for (k in 1..extra) if (b.u8(i + k) and 0xC0 != 0x80) return false
            i += extra + 1
        }
        return true
    }
}
