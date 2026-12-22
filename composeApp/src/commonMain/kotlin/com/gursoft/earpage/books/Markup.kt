package com.gursoft.earpage.books

/** Hoşgörülü XML/HTML ayrıştırıcı: etiketleri ve metni sırayla verir (düzenli ifade kullanmaz). */
sealed class Node {
    /** name küçük harfli ve ad alanı önekisiz ("dc:title" -> "title"); raw özgün ad. */
    class Start(val name: String, val raw: String, val attrs: Map<String, String>, val selfClosing: Boolean) : Node()
    class End(val name: String) : Node()
    class Text(val text: String) : Node()
}

object Markup {
    private val ENTITIES = mapOf(
        "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ", "shy" to "",
        "mdash" to "—", "ndash" to "–", "hellip" to "…", "laquo" to "«", "raquo" to "»", "ldquo" to "“", "rdquo" to "”",
        "lsquo" to "‘", "rsquo" to "’", "bdquo" to "„", "sbquo" to "‚", "copy" to "©", "reg" to "®", "trade" to "™",
        "deg" to "°", "middot" to "·", "bull" to "•", "times" to "×", "divide" to "÷", "euro" to "€", "pound" to "£",
        "sect" to "§", "para" to "¶", "iexcl" to "¡", "iquest" to "¿", "thinsp" to " ", "ensp" to " ", "emsp" to " ",
        "zwnj" to "", "zwj" to "", "lrm" to "", "rlm" to "",
        "agrave" to "à", "aacute" to "á", "acirc" to "â", "auml" to "ä", "atilde" to "ã", "aring" to "å", "aelig" to "æ",
        "ccedil" to "ç", "egrave" to "è", "eacute" to "é", "ecirc" to "ê", "euml" to "ë", "igrave" to "ì", "iacute" to "í",
        "icirc" to "î", "iuml" to "ï", "ntilde" to "ñ", "ograve" to "ò", "oacute" to "ó", "ocirc" to "ô", "ouml" to "ö",
        "otilde" to "õ", "oslash" to "ø", "ugrave" to "ù", "uacute" to "ú", "ucirc" to "û", "uuml" to "ü", "yacute" to "ý",
        "szlig" to "ß", "Ccedil" to "Ç", "Ouml" to "Ö", "Uuml" to "Ü", "Eacute" to "É", "Auml" to "Ä", "Acirc" to "Â",
    )

    fun decodeEntities(s: String): String {
        if ('&' !in s) return s
        val sb = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '&') {
                val semi = s.indexOf(';', i + 1)
                if (semi in (i + 2)..(i + 12)) {
                    val name = s.substring(i + 1, semi)
                    val rep: String? = when {
                        name.startsWith("#x") || name.startsWith("#X") -> name.substring(2).toIntOrNull(16)?.let { codePoint(it) }
                        name.startsWith("#") -> name.substring(1).toIntOrNull()?.let { codePoint(it) }
                        else -> ENTITIES[name] ?: ENTITIES[name.lowercase()]
                    }
                    if (rep != null) { sb.append(rep); i = semi + 1; continue }
                }
            }
            sb.append(c)
            i++
        }
        return sb.toString()
    }

    private fun codePoint(cp: Int): String = when {
        cp <= 0 || cp > 0x10FFFF -> ""
        cp < 0x10000 -> cp.toChar().toString()
        else -> {
            val v = cp - 0x10000
            charArrayOf((0xD800 + (v shr 10)).toChar(), (0xDC00 + (v and 0x3FF)).toChar()).concatToString()
        }
    }

    private fun local(raw: String): String = raw.substringAfter(':').lowercase()

    fun parse(src: String): Sequence<Node> = sequence {
        var i = 0
        val n = src.length
        while (i < n) {
            val lt = src.indexOf('<', i)
            if (lt < 0) { yield(Node.Text(decodeEntities(src.substring(i)))); break }
            if (lt > i) yield(Node.Text(decodeEntities(src.substring(i, lt))))
            when {
                src.startsWith("<!--", lt) -> { val e = src.indexOf("-->", lt + 4); i = if (e < 0) n else e + 3 }
                src.startsWith("<![CDATA[", lt) -> {
                    val e = src.indexOf("]]>", lt + 9)
                    yield(Node.Text(src.substring(lt + 9, if (e < 0) n else e)))
                    i = if (e < 0) n else e + 3
                }
                src.startsWith("<?", lt) || src.startsWith("<!", lt) -> { val e = src.indexOf('>', lt + 2); i = if (e < 0) n else e + 1 }
                src.startsWith("</", lt) -> {
                    val e = src.indexOf('>', lt + 2)
                    if (e < 0) { i = n } else {
                        yield(Node.End(local(src.substring(lt + 2, e).trim())))
                        i = e + 1
                    }
                }
                else -> {
                    // etiket sonu: tırnak içindeki '>' karakterlerini atla
                    var j = lt + 1
                    var quote = 0.toChar()
                    while (j < n) {
                        val c = src[j]
                        if (quote != 0.toChar()) { if (c == quote) quote = 0.toChar() }
                        else if (c == '"' || c == '\'') quote = c
                        else if (c == '>') break
                        j++
                    }
                    if (j >= n) { yield(Node.Text(src.substring(lt))); i = n } else {
                        var body = src.substring(lt + 1, j)
                        val self = body.endsWith("/")
                        if (self) body = body.dropLast(1)
                        var k = 0
                        while (k < body.length && !body[k].isWhitespace()) k++
                        val raw = body.substring(0, k)
                        if (raw.isEmpty() || !(raw[0].isLetter() || raw[0] == '_')) {
                            yield(Node.Text(decodeEntities(src.substring(lt, j + 1))))
                        } else {
                            yield(Node.Start(local(raw), raw, attrs(body.substring(k)), self))
                        }
                        i = j + 1
                    }
                }
            }
        }
    }

    private fun attrs(s: String): Map<String, String> {
        val out = HashMap<String, String>()
        var i = 0
        while (i < s.length) {
            while (i < s.length && s[i].isWhitespace()) i++
            val ns = i
            while (i < s.length && !s[i].isWhitespace() && s[i] != '=') i++
            if (i == ns) { i++; continue }
            val name = s.substring(ns, i)
            while (i < s.length && s[i].isWhitespace()) i++
            var value = ""
            if (i < s.length && s[i] == '=') {
                i++
                while (i < s.length && s[i].isWhitespace()) i++
                if (i < s.length && (s[i] == '"' || s[i] == '\'')) {
                    val q = s[i]
                    val e = s.indexOf(q, i + 1).let { if (it < 0) s.length else it }
                    value = s.substring(i + 1, e)
                    i = e + 1
                } else {
                    val vs = i
                    while (i < s.length && !s[i].isWhitespace()) i++
                    value = s.substring(vs, i)
                }
            }
            val key = name.lowercase()
            out[key] = decodeEntities(value)
            out.putIfMissing(key.substringAfter(':'), decodeEntities(value))
        }
        return out
    }

    private val BLOCK = setOf("p", "div", "br", "h1", "h2", "h3", "h4", "h5", "h6", "li", "tr", "blockquote", "section",
        "article", "pre", "hr", "dt", "dd", "header", "footer", "aside", "figure", "figcaption", "table", "ul", "ol",
        "title", "subtitle", "epigraph", "poem", "stanza", "v", "text-author", "empty-line", "cite", "body", "center", "td")
    private val SKIP = setOf("script", "style", "head", "noscript", "rt", "rp", "svg", "math", "binary", "template")

    /** HTML/XHTML/FB2 gövdesini paragraf düzenli düz metne çevirir; ilk başlığı da döndürür. */
    fun toText(src: String): Pair<String, String?> {
        val out = StringBuilder()
        var skip = 0
        var heading: String? = null
        var inHeading = false
        val headBuf = StringBuilder()
        var lastSpace = true
        fun para() {
            while (out.isNotEmpty() && out.last() == ' ') out.setLength(out.length - 1)
            if (out.isNotEmpty() && !out.endsWith("\n\n")) out.append(if (out.endsWith("\n")) "\n" else "\n\n")
            lastSpace = true
        }
        for (node in parse(src)) {
            when (node) {
                is Node.Start -> {
                    if (node.name in SKIP && !node.selfClosing) skip++
                    if (node.name in BLOCK) para()
                    if (skip == 0 && heading == null && (node.name == "h1" || node.name == "h2" || node.name == "title" && out.isNotEmpty())) {
                        inHeading = true; headBuf.clear()
                    }
                }
                is Node.End -> {
                    if (node.name in SKIP && skip > 0) skip--
                    if (node.name in BLOCK) para()
                    if (inHeading && (node.name == "h1" || node.name == "h2" || node.name == "title")) {
                        inHeading = false
                        heading = headBuf.toString().trim().takeIf { it.isNotEmpty() && it.length < 160 }
                    }
                }
                is Node.Text -> if (skip == 0) {
                    for (c in node.text) {
                        if (c.isWhitespace() || c == '\u00A0') {
                            if (!lastSpace) { out.append(' '); lastSpace = true }
                        } else { out.append(c); lastSpace = false }
                    }
                    if (inHeading) headBuf.append(node.text)
                }
            }
        }
        return out.toString().trim() to heading?.replace(Regex("\\s+"), " ")
    }
}
