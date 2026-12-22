package com.gursoft.earpage.books

internal fun ByteArray.u8(i: Int): Int = this[i].toInt() and 0xFF
internal fun ByteArray.le16(i: Int): Int = u8(i) or (u8(i + 1) shl 8)
internal fun ByteArray.le32(i: Int): Long = (le16(i).toLong()) or (le16(i + 2).toLong() shl 16)
internal fun ByteArray.be16(i: Int): Int = (u8(i) shl 8) or u8(i + 1)
internal fun ByteArray.be32(i: Int): Long = (be16(i).toLong() shl 16) or be16(i + 2).toLong()

/** EPUB, DOCX ve ODT için yalnızca okuyan basit ZIP çözücü (merkezi dizinden). */
class ZipArchive(private val data: ByteArray) {
    private class Entry(val name: String, val method: Int, val compSize: Int, val size: Int, val localOffset: Int)

    private val entries: Map<String, Entry>
    val names: List<String>

    init {
        var eocd = -1
        val min = maxOf(0, data.size - 65_557)
        var i = data.size - 22
        while (i >= min) {
            if (data.u8(i) == 0x50 && data.u8(i + 1) == 0x4B && data.u8(i + 2) == 5 && data.u8(i + 3) == 6) { eocd = i; break }
            i--
        }
        require(eocd >= 0) { "ZIP değil" }
        val count = data.le16(eocd + 10)
        var p = data.le32(eocd + 16).toInt()
        val map = LinkedHashMap<String, Entry>()
        repeat(count) {
            if (p + 46 > data.size || data.le32(p) != 0x02014b50L) return@repeat
            val method = data.le16(p + 10)
            val comp = data.le32(p + 20).toInt()
            val size = data.le32(p + 24).toInt()
            val nameLen = data.le16(p + 28)
            val extraLen = data.le16(p + 30)
            val commentLen = data.le16(p + 32)
            val local = data.le32(p + 42).toInt()
            val name = data.decodeToString(p + 46, p + 46 + nameLen)
            map[name] = Entry(name, method, comp, size, local)
            p += 46 + nameLen + extraLen + commentLen
        }
        entries = map
        names = map.keys.toList()
    }

    fun has(name: String) = entries.containsKey(name) || find(name) != null

    private fun find(name: String): Entry? =
        entries[name] ?: entries.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value

    fun bytes(name: String): ByteArray? {
        val e = find(name) ?: return null
        val p = e.localOffset
        if (p + 30 > data.size || data.le32(p) != 0x04034b50L) return null
        val start = p + 30 + data.le16(p + 26) + data.le16(p + 28)
        if (start + e.compSize > data.size) return null
        val raw = data.copyOfRange(start, start + e.compSize)
        return when (e.method) {
            0 -> raw
            8 -> inflateRaw(raw, e.size)
            else -> null
        }
    }

    fun text(name: String): String? = bytes(name)?.let { Charsets.decode(it) }
}

/** Yol birleştirme: "OEBPS/content.opf" + "../Text/ch1.xhtml" -> "Text/ch1.xhtml" */
internal fun resolvePath(baseFile: String, href: String): String {
    val clean = urlDecode(href.substringBefore('#'))
    if (clean.startsWith("/")) return clean.trimStart('/')
    val parts = baseFile.substringBeforeLast('/', "").split('/').filter { it.isNotEmpty() }.toMutableList()
    for (seg in clean.split('/')) {
        when (seg) {
            "", "." -> {}
            ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.size - 1)
            else -> parts.add(seg)
        }
    }
    return parts.joinToString("/")
}

internal fun urlDecode(s: String): String {
    if ('%' !in s) return s
    val out = ArrayList<Byte>()
    var i = 0
    while (i < s.length) {
        val c = s[i]
        if (c == '%' && i + 2 < s.length) {
            val v = s.substring(i + 1, i + 3).toIntOrNull(16)
            if (v != null) { out.add(v.toByte()); i += 3; continue }
        }
        c.toString().encodeToByteArray().forEach { out.add(it) }
        i++
    }
    return out.toByteArray().decodeToString()
}

/** Ortak (çok platformlu) putIfAbsent karşılığı. */
internal fun <K, V> MutableMap<K, V>.putIfMissing(key: K, value: V) { if (!containsKey(key)) put(key, value) }
