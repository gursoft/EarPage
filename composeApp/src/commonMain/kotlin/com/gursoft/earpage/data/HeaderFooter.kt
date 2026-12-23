package com.gursoft.earpage.data

import com.gursoft.earpage.platform.TextLine

/**
 * Sayfanın üst ve alt kenarındaki üst bilgi, alt bilgi ve sayfa numaralarını bulur.
 *
 * Bir satır şu durumlarda atılır (yalnızca sayfanın üst ya da alt kenar bandındaki ilk/son satırlar aday olur):
 *  - sayfa numarasına benziyorsa ("12", "- 12 -", "Sayfa 12", "12 / 240", "xii"),
 *  - komşu sayfaların aynı kenarında da aynı metin varsa (kitap ya da bölüm adı gibi tekrarlanan başlık),
 *  - gövde metninden belirgin bir boşlukla ayrılmış, daha küçük yazılmış kısa bir satırsa.
 */
object HeaderFooter {

    private const val TOP_BAND = 0.14f
    private const val BOTTOM_BAND = 0.86f
    private const val MAX_PER_EDGE = 2

    fun find(lines: List<TextLine>, neighbours: List<List<TextLine>>): Set<TextLine> {
        if (lines.size < 2) return emptySet()
        val sorted = lines.sortedBy { it.y }
        val bodyHeight = sorted.map { it.h }.sorted()[sorted.size / 2]
        val drop = HashSet<TextLine>()

        val top = sorted.take(MAX_PER_EDGE).filter { it.cy < TOP_BAND }
        val bottom = sorted.takeLast(MAX_PER_EDGE).filter { it.cy > BOTTOM_BAND }
        val nTop = neighbours.flatMap { n -> n.sortedBy { it.y }.take(MAX_PER_EDGE + 1).filter { it.cy < TOP_BAND } }
        val nBottom = neighbours.flatMap { n -> n.sortedBy { it.y }.takeLast(MAX_PER_EDGE + 1).filter { it.cy > BOTTOM_BAND } }

        fun check(c: TextLine, others: List<TextLine>) {
            if (isPageNumber(c.t)) { drop += c; return }
            val key = norm(c.t)
            if (key.length >= 3 && others.any { norm(it.t) == key }) { drop += c; return }
            if (c.t.length <= 70 && c.h < bodyHeight * 0.95f) {
                val rest = sorted.filter { it !== c && it !in drop }
                val gap = rest.minOfOrNull { o ->
                    if (o.y >= c.y + c.h) o.y - (c.y + c.h) else if (c.y >= o.y + o.h) c.y - (o.y + o.h) else 0f
                } ?: 0f
                if (gap >= maxOf(c.h, bodyHeight) * 2.2f) drop += c
            }
        }
        for (c in top) check(c, nTop)
        for (c in bottom.reversed()) check(c, nBottom)
        // Hepsi atılacaksa (ör. tek satırlık sayfa) hiçbir şey atma
        return if (drop.size >= lines.size) emptySet() else drop
    }

    /** Yalnızca harfler, küçük harfe çevrilmiş: "Bölüm 3 · Liman  45" ile "Bölüm 3 · Liman  47" eşleşir. */
    private fun norm(s: String): String = buildString { for (ch in s) if (ch.isLetter()) append(ch.lowercaseChar()) }

    private val pageWords = listOf("sayfa", "page", "seite", "página", "pagina", "pag", "pág", "p", "s", "sf", "of", "de", "von", "di", "sur")

    fun isPageNumber(text: String): Boolean {
        val t = text.trim()
        if (t.isEmpty() || t.length > 25) return false
        // sözcük ve işaretleri ayır
        val tokens = ArrayList<String>()
        val cur = StringBuilder()
        for (ch in t.lowercase()) {
            if (ch.isLetterOrDigit()) cur.append(ch) else { if (cur.isNotEmpty()) tokens += cur.toString(); cur.clear() }
        }
        if (cur.isNotEmpty()) tokens += cur.toString()
        val core = tokens.filterNot { it in pageWords }
        if (core.isEmpty() || core.size > 2) return false
        return core.all { tok -> tok.all { it.isDigit() } || isRoman(tok) }
    }

    /** Geçerli bir Roma rakamı mı (sayıya çevirip geri yazınca aynısı çıkmalı). */
    private fun isRoman(tok: String): Boolean {
        if (tok.isEmpty() || tok.length > 8 || !tok.all { it in "ivxlcdm" }) return false
        val v = mapOf('i' to 1, 'v' to 5, 'x' to 10, 'l' to 50, 'c' to 100, 'd' to 500, 'm' to 1000)
        var n = 0
        for (i in tok.indices) {
            val a = v.getValue(tok[i]); val b = if (i + 1 < tok.length) v.getValue(tok[i + 1]) else 0
            n += if (a < b) -a else a
        }
        if (n !in 1..3999) return false
        val vals = listOf(1000 to "m", 900 to "cm", 500 to "d", 400 to "cd", 100 to "c", 90 to "xc", 50 to "l", 40 to "xl", 10 to "x", 9 to "ix", 5 to "v", 4 to "iv", 1 to "i")
        var r = n; val sb = StringBuilder()
        for ((k, s) in vals) while (r >= k) { sb.append(s); r -= k }
        return sb.toString() == tok
    }
}
