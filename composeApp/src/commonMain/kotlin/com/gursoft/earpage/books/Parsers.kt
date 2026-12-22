package com.gursoft.earpage.books

/* ============================================================================================ EPUB */

object EpubParser {
    fun parse(bytes: ByteArray): ParsedBook? {
        val zip = ZipArchive(bytes)
        val container = zip.text("META-INF/container.xml")
        val opfPath = container?.let { c ->
            Markup.parse(c).filterIsInstance<Node.Start>().firstOrNull { it.name == "rootfile" }?.attrs?.get("full-path")
        } ?: zip.names.firstOrNull { it.endsWith(".opf", true) } ?: return null
        val opf = zip.text(opfPath) ?: return null

        var title: String? = null
        var author: String? = null
        var coverId: String? = null
        val manifest = HashMap<String, Triple<String, String, String>>() // id -> (href, media-type, properties)
        val spine = ArrayList<String>()
        var tocId: String? = null
        var field: String? = null
        val buf = StringBuilder()
        for (n in Markup.parse(opf)) {
            when (n) {
                is Node.Start -> when (n.name) {
                    "title", "creator" -> if (!n.selfClosing) { field = n.name; buf.clear() }
                    "meta" -> if (n.attrs["name"] == "cover") coverId = n.attrs["content"]
                    "item" -> {
                        val id = n.attrs["id"] ?: continue
                        manifest[id] = Triple(n.attrs["href"].orEmpty(), n.attrs["media-type"].orEmpty(), n.attrs["properties"].orEmpty())
                    }
                    "itemref" -> n.attrs["idref"]?.let { if (n.attrs["linear"] != "no") spine.add(it) }
                    "spine" -> tocId = n.attrs["toc"]
                }
                is Node.End -> if (n.name == field) {
                    val v = buf.toString().trim()
                    if (field == "title" && title == null && v.isNotEmpty()) title = v
                    if (field == "creator" && author == null && v.isNotEmpty()) author = v
                    field = null
                }
                is Node.Text -> if (field != null) buf.append(n.text)
            }
        }

        // İçindekiler başlıkları: EPUB3 nav ya da EPUB2 NCX -> dosya yolu -> başlık
        val titles = HashMap<String, String>()
        manifest.values.firstOrNull { it.third.split(' ').contains("nav") }?.let { nav ->
            val navPath = resolvePath(opfPath, nav.first)
            zip.text(navPath)?.let { readNav(it, navPath, titles) }
        }
        if (titles.isEmpty()) (tocId?.let { manifest[it] } ?: manifest.values.firstOrNull { it.second == "application/x-dtbncx+xml" })?.let { ncx ->
            val ncxPath = resolvePath(opfPath, ncx.first)
            zip.text(ncxPath)?.let { readNcx(it, ncxPath, titles) }
        }

        val chapters = ArrayList<Chapter>()
        for (id in spine) {
            val item = manifest[id] ?: continue
            if (!item.second.contains("html") && !item.second.contains("xml")) continue
            val path = resolvePath(opfPath, item.first)
            val raw = zip.bytes(path) ?: continue
            val (text, heading) = Markup.toText(Charsets.decode(raw, sniffCharset(raw)))
            if (text.isBlank()) continue
            chapters.add(Chapter(titles[path] ?: heading, text))
        }

        val coverHref = manifest.values.firstOrNull { it.third.split(' ').contains("cover-image") }?.first
            ?: coverId?.let { manifest[it]?.first }
            ?: manifest.values.firstOrNull { it.second.startsWith("image/") && it.first.contains("cover", true) }?.first
        val cover = coverHref?.let { zip.bytes(resolvePath(opfPath, it)) }
        return ParsedBook(title, author, chapters, cover)
    }

    private fun readNav(src: String, base: String, out: MutableMap<String, String>) {
        var inToc = false
        var depth = 0
        var href: String? = null
        val buf = StringBuilder()
        for (n in Markup.parse(src)) {
            when (n) {
                is Node.Start -> {
                    if (n.name == "nav") { if (n.attrs["type"] == "toc" || n.attrs["epub:type"] == "toc" || !inToc) { inToc = true; depth = 0 } ; depth++ }
                    if (inToc && n.name == "a") { href = n.attrs["href"]; buf.clear() }
                }
                is Node.End -> {
                    if (n.name == "a" && href != null) {
                        val p = resolvePath(base, href!!)
                        val t = buf.toString().trim().replace(Regex("\\s+"), " ")
                        if (t.isNotEmpty()) out.putIfMissing(p, t)
                        href = null
                    }
                    if (n.name == "nav") { depth--; if (depth <= 0 && out.isNotEmpty()) return }
                }
                is Node.Text -> if (href != null) buf.append(n.text)
            }
        }
    }

    private fun readNcx(src: String, base: String, out: MutableMap<String, String>) {
        var label = StringBuilder()
        var inText = false
        var pending: String? = null
        for (n in Markup.parse(src)) {
            when (n) {
                is Node.Start -> when (n.name) {
                    "navpoint" -> pending = null
                    "text" -> { inText = true; label = StringBuilder() }
                    "content" -> n.attrs["src"]?.let { s ->
                        val t = (pending ?: label.toString()).trim()
                        if (t.isNotEmpty()) out.putIfMissing(resolvePath(base, s), t)
                    }
                }
                is Node.End -> if (n.name == "text") { inText = false; pending = label.toString() }
                is Node.Text -> if (inText) label.append(n.text)
            }
        }
    }
}

/* ======================================================================================= FB2 */

object Fb2Parser {
    fun parse(bytes: ByteArray): ParsedBook? {
        val src = Charsets.decode(bytes, sniffCharset(bytes))
        var title: String? = null
        val first = StringBuilder(); val last = StringBuilder()
        var field: String? = null
        var inTitleInfo = false
        var coverId: String? = null
        val binaries = HashMap<String, String>()
        var binId: String? = null
        val binBuf = StringBuilder()
        val buf = StringBuilder()
        for (n in Markup.parse(src.substringBefore("<body"))) {
            when (n) {
                is Node.Start -> when (n.name) {
                    "title-info" -> inTitleInfo = true
                    "book-title", "first-name", "last-name" -> if (inTitleInfo) { field = n.name; buf.clear() }
                    "image" -> if (inTitleInfo && coverId == null) coverId = (n.attrs["href"] ?: n.attrs["l:href"])?.removePrefix("#")
                }
                is Node.End -> {
                    if (n.name == "title-info") inTitleInfo = false
                    if (n.name == field) {
                        when (field) {
                            "book-title" -> title = buf.toString().trim()
                            "first-name" -> if (first.isEmpty()) first.append(buf.toString().trim())
                            "last-name" -> if (last.isEmpty()) last.append(buf.toString().trim())
                        }
                        field = null
                    }
                }
                is Node.Text -> if (field != null) buf.append(n.text)
            }
        }
        // ikili veriler (kapak) yalnızca gerekli olan için
        if (coverId != null) {
            val tail = src.substring(src.lastIndexOf("</body>").coerceAtLeast(0))
            for (n in Markup.parse(tail)) {
                when (n) {
                    is Node.Start -> if (n.name == "binary") { binId = n.attrs["id"]; binBuf.clear() }
                    is Node.End -> if (n.name == "binary") { binId?.let { binaries[it] = binBuf.toString() }; binId = null }
                    is Node.Text -> if (binId == coverId) binBuf.append(n.text)
                }
            }
        }
        // bölümler: gövdedeki üst düzey <section> öğeleri
        val bodyStart = src.indexOf("<body").takeIf { it >= 0 } ?: return null
        val bodyEnd = src.lastIndexOf("</body>").takeIf { it > bodyStart } ?: src.length
        val body = src.substring(bodyStart, bodyEnd)
        val chapters = ArrayList<Chapter>()
        var depth = 0
        var start = -1
        var i = 0
        while (true) {
            val open = body.indexOf("<section", i)
            val close = body.indexOf("</section>", i)
            if (open < 0 && close < 0) break
            if (open >= 0 && (close < 0 || open < close)) {
                if (depth == 0) start = open
                depth++; i = open + 8
            } else {
                depth--; i = close + 10
                if (depth == 0 && start >= 0) {
                    val (t, h) = Markup.toText(body.substring(start, i))
                    if (t.isNotBlank()) chapters.add(Chapter(h ?: t.substringBefore("\n").take(80), t))
                    start = -1
                }
            }
        }
        if (chapters.isEmpty()) chapters.add(Chapter(null, Markup.toText(body).first))
        val cover = coverId?.let { binaries[it] }?.let { b64 -> runCatching { base64(b64) }.getOrNull() }
        val author = listOf(first.toString(), last.toString()).filter { it.isNotEmpty() }.joinToString(" ").ifEmpty { null }
        return ParsedBook(title, author, chapters, cover)
    }
}

internal fun base64(s: String): ByteArray {
    val table = IntArray(128) { -1 }
    "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/".forEachIndexed { i, c -> table[c.code] = i }
    table['-'.code] = 62; table['_'.code] = 63
    val out = ArrayList<Byte>(s.length * 3 / 4)
    var acc = 0
    var bits = 0
    for (c in s) {
        val v = if (c.code < 128) table[c.code] else -1
        if (v < 0) continue
        acc = (acc shl 6) or v
        bits += 6
        if (bits >= 8) { bits -= 8; out.add(((acc shr bits) and 0xFF).toByte()) }
    }
    return out.toByteArray()
}

/* ================================================================================ DOCX / ODT */

object OfficeParser {
    fun docx(bytes: ByteArray): ParsedBook? {
        val zip = ZipArchive(bytes)
        val doc = zip.text("word/document.xml") ?: return null
        val sb = StringBuilder()
        val chapters = ArrayList<Chapter>()
        var chTitle: String? = null
        var inText = false
        var paraStyle = ""
        val para = StringBuilder()
        fun endPara() {
            val p = para.toString().trim()
            para.clear()
            if (p.isEmpty()) return
            val heading = paraStyle.startsWith("heading1", true) || paraStyle.equals("title", true) || paraStyle.startsWith("başlık1", true)
            if (heading && sb.isNotBlank()) { chapters.add(Chapter(chTitle, sb.toString().trim())); sb.clear() }
            if (heading) chTitle = p
            sb.append(p).append("\n\n")
        }
        for (n in Markup.parse(doc)) {
            when (n) {
                is Node.Start -> when (n.name) {
                    "p" -> { para.clear(); paraStyle = "" }
                    "pstyle" -> paraStyle = n.attrs["val"].orEmpty().replace(" ", "")
                    "t" -> inText = !n.selfClosing
                    "tab" -> para.append(' ')
                    "br", "cr" -> para.append(' ')
                }
                is Node.End -> when (n.name) {
                    "t" -> inText = false
                    "p" -> endPara()
                }
                is Node.Text -> if (inText) para.append(n.text)
            }
        }
        endPara()
        if (sb.isNotBlank()) chapters.add(Chapter(chTitle, sb.toString().trim()))
        val (title, author) = coreProps(zip.text("docProps/core.xml"))
        return ParsedBook(title, author, chapters, null)
    }

    fun odt(bytes: ByteArray): ParsedBook? {
        val zip = ZipArchive(bytes)
        val content = zip.text("content.xml") ?: return null
        val sb = StringBuilder()
        val chapters = ArrayList<Chapter>()
        var chTitle: String? = null
        var depth = 0
        var heading = false
        val para = StringBuilder()
        for (n in Markup.parse(content)) {
            when (n) {
                is Node.Start -> when (n.name) {
                    "p", "h" -> { if (depth == 0) { para.clear(); heading = n.name == "h" && (n.attrs["outline-level"] ?: "1") == "1" }; depth++ }
                    "s", "tab", "line-break" -> para.append(' ')
                }
                is Node.End -> if ((n.name == "p" || n.name == "h") && depth > 0) {
                    depth--
                    if (depth == 0) {
                        val p = para.toString().trim()
                        if (p.isNotEmpty()) {
                            if (heading && sb.isNotBlank()) { chapters.add(Chapter(chTitle, sb.toString().trim())); sb.clear() }
                            if (heading) chTitle = p
                            sb.append(p).append("\n\n")
                        }
                    }
                }
                is Node.Text -> if (depth > 0) para.append(n.text)
            }
        }
        if (sb.isNotBlank()) chapters.add(Chapter(chTitle, sb.toString().trim()))
        val (title, author) = coreProps(zip.text("meta.xml"))
        return ParsedBook(title, author, chapters, null)
    }

    private fun coreProps(xml: String?): Pair<String?, String?> {
        if (xml == null) return null to null
        var title: String? = null
        var author: String? = null
        var field: String? = null
        val buf = StringBuilder()
        for (n in Markup.parse(xml)) {
            when (n) {
                is Node.Start -> if (n.name == "title" || n.name == "creator" || n.name == "initial-creator") { field = n.name; buf.clear() }
                is Node.End -> if (n.name == field) {
                    val v = buf.toString().trim().takeIf { it.isNotEmpty() }
                    if (field == "title") title = title ?: v else author = author ?: v
                    field = null
                }
                is Node.Text -> if (field != null) buf.append(n.text)
            }
        }
        return title to author
    }
}

/* ========================================================================================= RTF */

object RtfParser {
    private val SKIP_DEST = setOf("fonttbl", "colortbl", "stylesheet", "info", "pict", "object", "header", "footer",
        "headerl", "headerr", "footerl", "footerr", "listtable", "listoverridetable", "rsidtbl", "generator", "themedata",
        "colorschememapping", "datastore", "latentstyles", "xmlnstbl", "fldinst", "pgdsctbl", "revtbl", "mmathPr")

    fun parse(bytes: ByteArray): ParsedBook? {
        val s = bytes.decodeToString().let { if (it.contains('\uFFFD')) Charsets.cp125x(bytes, turkish = false) else it }
        val out = StringBuilder()
        val pending = ArrayList<Byte>()
        var turkish = s.contains("\\ansicpg1254")
        // yığın: her grup için (atla mı, \uc değeri)
        val skipStack = ArrayList<Boolean>()
        var skip = false
        var uc = 1
        var skipChars = 0
        var title: String? = null
        fun flush() {
            if (pending.isNotEmpty()) { out.append(Charsets.cp125x(pending.toByteArray(), turkish)); pending.clear() }
        }
        var i = 0
        while (i < s.length) {
            val c = s[i]
            when {
                c == '{' -> { skipStack.add(skip); i++ }
                c == '}' -> { flush(); skip = skipStack.removeLastOrNull() ?: false; i++ }
                c == '\\' && i + 1 < s.length -> {
                    val n = s[i + 1]
                    when {
                        n == '\'' && i + 3 < s.length -> {
                            if (skipChars > 0) skipChars-- else if (!skip) s.substring(i + 2, i + 4).toIntOrNull(16)?.let { pending.add(it.toByte()) }
                            i += 4
                        }
                        n == '*' -> { skip = true; i += 2 }
                        n == '\\' || n == '{' || n == '}' -> { flush(); if (!skip) out.append(n); i += 2 }
                        n == '~' -> { flush(); if (!skip) out.append(' '); i += 2 }
                        n == '\n' || n == '\r' -> { flush(); if (!skip) out.append("\n\n"); i += 2 }
                        n.isLetter() -> {
                            var j = i + 1
                            while (j < s.length && s[j].isLetter()) j++
                            val word = s.substring(i + 1, j)
                            var k = j
                            if (k < s.length && (s[k] == '-' || s[k].isDigit())) { k++; while (k < s.length && s[k].isDigit()) k++ }
                            val param = s.substring(j, k).toIntOrNull()
                            if (k < s.length && s[k] == ' ') k++
                            flush()
                            when (word) {
                                in SKIP_DEST -> skip = true
                                "par", "line", "sect", "page" -> if (!skip) out.append("\n\n")
                                "tab", "cell" -> if (!skip) out.append(' ')
                                "row" -> if (!skip) out.append("\n\n")
                                "uc" -> uc = param ?: 1
                                "u" -> if (!skip && param != null) {
                                    val cp = if (param < 0) param + 65536 else param
                                    out.append(cp.toChar()); skipChars = uc
                                }
                                "ansicpg" -> turkish = param == 1254
                                "emdash" -> if (!skip) out.append('—')
                                "endash" -> if (!skip) out.append('–')
                                "lquote" -> if (!skip) out.append('‘')
                                "rquote" -> if (!skip) out.append('’')
                                "ldblquote" -> if (!skip) out.append('“')
                                "rdblquote" -> if (!skip) out.append('”')
                                "bullet" -> if (!skip) out.append('•')
                            }
                            i = k
                        }
                        else -> i += 2
                    }
                }
                c == '\r' || c == '\n' -> i++
                else -> {
                    flush()
                    if (skipChars > 0) skipChars-- else if (!skip) out.append(c)
                    i++
                }
            }
        }
        flush()
        val text = out.toString().split("\n\n").map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n\n")
        return ParsedBook(title, null, PlainText.chapters(text), null)
    }
}

/* ================================================================================ TXT / MD */

object PlainText {
    /** Satır sonlarını paragraf düzenine çevirir ve "Bölüm 1" / "Chapter 1" gibi başlıklardan böler. */
    fun chapters(raw: String): List<Chapter> {
        val text = raw.replace("\r\n", "\n").replace('\r', '\n')
        val lines = text.split('\n')
        val chapters = ArrayList<Chapter>()
        val sb = StringBuilder()
        var title: String? = null
        for (line in lines) {
            val t = line.trim()
            if (t.isEmpty()) { if (sb.isNotEmpty() && !sb.endsWith("\n\n")) sb.append("\n\n"); continue }
            if (isChapterHeading(t)) {
                if (sb.isNotBlank()) chapters.add(Chapter(title, sb.toString().trim()))
                sb.clear(); title = t
                sb.append(t).append("\n\n")
                continue
            }
            if (sb.isNotEmpty() && !sb.endsWith("\n")) sb.append('\n')
            sb.append(t)
        }
        if (sb.isNotBlank()) chapters.add(Chapter(title, sb.toString().trim()))
        return chapters
    }

    private val HEADINGS = listOf("bölüm", "kısım", "chapter", "part", "prologue", "epilogue", "önsöz", "sonsöz", "giriş")

    private fun isChapterHeading(t: String): Boolean {
        if (t.length > 60) return false
        val l = t.lowercase()
        if (HEADINGS.any { l.startsWith(it) } && t.split(' ').size <= 6) return true
        // "1. BÖLÜM", "BİRİNCİ BÖLÜM"
        if (HEADINGS.any { l.endsWith(it) } && t.split(' ').size <= 4) return true
        if (t.startsWith("#")) return true
        return false
    }

    /** YAML ön bilgisindeki başlık ve yazar ("title:", "author:"). */
    fun frontMatter(src: String): Pair<String?, String?> {
        val t = src.replace("\r\n", "\n")
        if (!t.startsWith("---\n")) return null to null
        val end = t.indexOf("\n---", 4).takeIf { it > 0 } ?: return null to null
        val lines = t.substring(4, end).split('\n')
        fun v(k: String) = lines.firstOrNull { it.startsWith("$k:") }?.substringAfter(':')?.trim()?.trim('"', '\'')?.ifEmpty { null }
        return v("title") to v("author")
    }

    fun stripMarkdown(src0: String): String {
        var src = src0.replace("\r\n", "\n")
        if (src.startsWith("---\n")) src.indexOf("\n---", 4).takeIf { it > 0 }?.let { src = src.substring(it + 4) }
        val sb = StringBuilder()
        var inCode = false
        for (line in src.split('\n')) {
            if (line.trimStart().startsWith("```")) { inCode = !inCode; continue }
            if (inCode) continue
            var l = line
            l = l.trimStart('>', ' ')
            if (l.startsWith("#")) { sb.append("\n").append(l.trimStart('#', ' ')).append("\n\n"); continue }
            if (l.startsWith("- ") || l.startsWith("* ") || l.startsWith("+ ")) l = l.substring(2)
            // [metin](bağlantı) -> metin, ![alt](resim) -> ""
            val o = StringBuilder()
            var i = 0
            while (i < l.length) {
                val c = l[i]
                if (c == '!' && i + 1 < l.length && l[i + 1] == '[') {
                    val close = l.indexOf("](", i); val end = if (close > 0) l.indexOf(')', close) else -1
                    if (end > 0) { i = end + 1; continue }
                }
                if (c == '[') {
                    val close = l.indexOf("](", i); val end = if (close > 0) l.indexOf(')', close) else -1
                    if (end > 0) { o.append(l, i + 1, close); i = end + 1; continue }
                }
                if (c == '*' || c == '_' || c == '`') { i++; continue }
                o.append(c); i++
            }
            sb.append(o).append('\n')
        }
        return sb.toString()
    }
}
