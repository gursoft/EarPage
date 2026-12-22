package com.gursoft.earpage.books

/** DRM'siz MOBI / AZW / AZW3 / PRC (PalmDOC sıkıştırması). Huffman sıkıştırmalı ve DRM'li dosyalar açılmaz. */
object MobiParser {
    fun parse(b: ByteArray): ParsedBook? {
        val count = b.be16(76)
        val offsets = IntArray(count) { b.be32(78 + it * 8).toInt() }
        fun record(i: Int): ByteArray? {
            if (i !in 0 until count) return null
            val end = if (i + 1 < count) offsets[i + 1] else b.size
            val s = offsets[i]
            return if (s in 0..end && end <= b.size) b.copyOfRange(s, end) else null
        }
        var r0 = record(0) ?: return null
        var base = 0
        // KF8 (AZW3) bölümü varsa onu kullan
        val ex0 = exth(r0)
        ex0[121]?.let { v -> val boundary = v.be32(0).toInt(); if (boundary in 1 until count) record(boundary)?.let { r0 = it; base = boundary } }

        val compression = r0.be16(0)
        val textRecords = r0.be16(8)
        if (r0.be16(12) != 0) return null // DRM
        if (compression != 1 && compression != 2) return null // Huffman (17480) desteklenmiyor
        val hasMobi = r0.size > 24 && r0.decodeToString(16, 20) == "MOBI"
        val headerLen = if (hasMobi) r0.be32(20).toInt() else 0
        val encoding = if (hasMobi) r0.be32(28).toInt() else 1252
        val extraFlags = if (hasMobi && headerLen >= 0xE4 && r0.size > 0xF4) r0.be16(0xF2) else 0
        val ex = exth(r0)

        val raw = ArrayList<Byte>()
        for (k in 1..textRecords) {
            val rec = record(base + k) ?: break
            val size = rec.size - trailing(rec, extraFlags)
            if (size <= 0) continue
            val data = rec.copyOf(size)
            val out = if (compression == 2) palmDoc(data) else data
            for (x in out) raw.add(x)
        }
        val bytes = raw.toByteArray()
        val html = if (encoding == 65001) bytes.decodeToString() else Charsets.cp125x(bytes, turkish = false)

        val chapters = ArrayList<Chapter>()
        val parts = splitOn(html, listOf("<mbp:pagebreak", "<MBP:PAGEBREAK"))
        for (p in parts) {
            val (text, heading) = Markup.toText(p)
            if (text.isNotBlank()) chapters.add(Chapter(heading, text))
        }

        var title = ex[503]?.decodeToString()
        if (title.isNullOrBlank() && hasMobi) {
            val off = r0.be32(84).toInt(); val len = r0.be32(88).toInt()
            if (off > 0 && off + len <= r0.size) title = r0.decodeToString(off, off + len)
        }
        if (title.isNullOrBlank()) title = b.decodeToString(0, 32).trimEnd('\u0000').replace('_', ' ')
        val author = ex[100]?.decodeToString()
        val firstImage = if (hasMobi && r0.size > 112) r0.be32(108).toInt() else -1
        val cover = ex[201]?.let { v ->
            val idx = v.be32(0).toInt()
            if (firstImage <= 0) null
            else listOf(base + firstImage + idx, firstImage + idx).firstNotNullOfOrNull { r -> record(r)?.takeIf { isImage(it) } }
        }
        return ParsedBook(title?.trim(), author?.trim(), chapters, cover)
    }

    private fun isImage(d: ByteArray) = d.size > 100 &&
        ((d.u8(0) == 0xFF && d.u8(1) == 0xD8) || (d.u8(0) == 0x89 && d.u8(1) == 0x50) || (d.u8(0) == 0x47 && d.u8(1) == 0x49))

    private fun splitOn(s: String, markers: List<String>): List<String> {
        val out = ArrayList<String>()
        var start = 0
        while (true) {
            val i = markers.map { s.indexOf(it, start + 1) }.filter { it > 0 }.minOrNull() ?: break
            out.add(s.substring(start, i)); start = i
        }
        out.add(s.substring(start))
        return out
    }

    /** EXTH kayıtları (tür -> veri). */
    private fun exth(r0: ByteArray): Map<Int, ByteArray> {
        if (r0.size < 24 || r0.decodeToString(16, 20) != "MOBI") return emptyMap()
        val headerLen = r0.be32(20).toInt()
        if (r0.size < 0x84 || (r0.be32(0x80) and 0x40L) == 0L) return emptyMap()
        var p = 16 + headerLen
        if (p + 12 > r0.size || r0.decodeToString(p, p + 4) != "EXTH") return emptyMap()
        val n = r0.be32(p + 8).toInt()
        p += 12
        val out = HashMap<Int, ByteArray>()
        repeat(n) {
            if (p + 8 > r0.size) return out
            val type = r0.be32(p).toInt()
            val len = r0.be32(p + 4).toInt()
            if (len < 8 || p + len > r0.size) return out
            out.putIfMissing(type, r0.copyOfRange(p + 8, p + len))
            p += len
        }
        return out
    }

    /** Kayıt sonundaki ek verinin boyu. */
    private fun trailing(rec: ByteArray, flags: Int): Int {
        var num = 0
        var f = flags shr 1
        while (f != 0) {
            if (f and 1 != 0) {
                val end = rec.size - num
                var result = 0
                var shift = 0
                var i = end - 1
                while (i >= 0 && i >= end - 4) {
                    val v = rec.u8(i)
                    result = result or ((v and 0x7F) shl shift)
                    shift += 7
                    if (v and 0x80 != 0) break
                    i--
                }
                num += result
            }
            f = f shr 1
        }
        if (flags and 1 != 0) {
            val i = rec.size - num - 1
            if (i >= 0) num += (rec.u8(i) and 3) + 1
        }
        return num.coerceIn(0, rec.size)
    }

    /** PalmDOC LZ77 açma. */
    private fun palmDoc(d: ByteArray): ByteArray {
        val out = ByteArray(maxOf(4096, d.size * 8))
        var o = 0
        var buf = out
        fun put(x: Int) {
            if (o >= buf.size) buf = buf.copyOf(buf.size * 2)
            buf[o++] = x.toByte()
        }
        var i = 0
        while (i < d.size) {
            val c = d.u8(i++)
            when {
                c in 1..8 -> repeat(c) { if (i < d.size) put(d.u8(i++)) }
                c < 0x80 -> put(c)
                c >= 0xC0 -> { put(0x20); put(c xor 0x80) }
                else -> {
                    if (i >= d.size) break
                    val m = ((c shl 8) or d.u8(i++)) and 0x3FFF
                    val dist = m shr 3
                    val len = (m and 7) + 3
                    if (dist == 0 || dist > o) continue
                    repeat(len) { put(buf[o - dist].toInt() and 0xFF) }
                }
            }
        }
        return buf.copyOf(o)
    }
}
