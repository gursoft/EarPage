package com.gursoft.earpage.books

/** Bölüm: başlık ve paragrafları "\n\n" ile ayrılmış düz metin. */
class Chapter(val title: String?, val text: String)

class ParsedBook(val title: String?, val author: String?, val chapters: List<Chapter>, val cover: ByteArray?)

/* =============================================================================== Biçimler ve açma */

enum class BookFormat(val label: String) {
    Pdf("PDF"), Epub("EPUB"), Mobi("MOBI"), Fb2("FB2"), Docx("DOCX"), Odt("ODT"), Rtf("RTF"),
    Html("HTML"), Markdown("MD"), Txt("TXT");

    companion object {
        /** Seçicide ve "Birlikte aç"ta kabul edilen uzantılar. */
        val extensions = listOf("pdf", "epub", "mobi", "azw", "azw3", "prc", "fb2", "docx", "odt", "rtf",
            "html", "htm", "xhtml", "md", "markdown", "txt", "text")

        fun fromExtension(ext: String): BookFormat? = when (ext.lowercase()) {
            "pdf" -> Pdf; "epub" -> Epub; "mobi", "azw", "azw3", "prc" -> Mobi; "fb2" -> Fb2; "docx" -> Docx
            "odt" -> Odt; "rtf" -> Rtf; "html", "htm", "xhtml" -> Html; "md", "markdown" -> Markdown
            "txt", "text" -> Txt; else -> null
        }

        /** İçeriğe bakarak biçim (uzantı yanlış ya da eksik olabilir). */
        fun detect(bytes: ByteArray, nameHint: String): BookFormat? {
            fun startsWith(s: String) = bytes.size >= s.length && s.indices.all { bytes.u8(it) == s[it].code }
            if (startsWith("%PDF")) return Pdf
            if (bytes.size > 68 && bytes.decodeToString(60, 68).let { it == "BOOKMOBI" || it == "TEXtREAd" }) return Mobi
            if (startsWith("{\\rtf")) return Rtf
            if (startsWith("PK")) {
                val zip = runCatching { ZipArchive(bytes) }.getOrNull() ?: return null
                return when {
                    zip.has("META-INF/container.xml") || zip.text("mimetype")?.trim() == "application/epub+zip" -> Epub
                    zip.has("word/document.xml") -> Docx
                    zip.has("content.xml") -> Odt
                    else -> null
                }
            }
            val ext = fromExtension(nameHint.substringAfterLast('.', ""))
            val head = Charsets.decode(bytes.copyOf(minOf(bytes.size, 4096))).trimStart().lowercase()
            if (head.contains("<fictionbook")) return Fb2
            if (ext == Html || head.startsWith("<!doctype html") || head.startsWith("<html") || head.contains("<body")) return Html
            return when (ext) {
                Markdown -> Markdown
                Txt, null -> if (looksLikeText(bytes)) Txt else null
                else -> ext.takeIf { it == Txt }
            }
        }

        private fun looksLikeText(b: ByteArray): Boolean {
            val n = minOf(b.size, 8000)
            if (n == 0) return false
            var bad = 0
            for (i in 0 until n) {
                val c = b.u8(i)
                if (c == 0) return false
                if (c < 9 || (c in 14..31 && c != 27)) bad++
            }
            return bad * 100 < n
        }
    }
}

fun parse(format: BookFormat, bytes: ByteArray): ParsedBook? = when (format) {
    BookFormat.Epub -> EpubParser.parse(bytes)
    BookFormat.Mobi -> MobiParser.parse(bytes)
    BookFormat.Fb2 -> Fb2Parser.parse(bytes)
    BookFormat.Docx -> OfficeParser.docx(bytes)
    BookFormat.Odt -> OfficeParser.odt(bytes)
    BookFormat.Rtf -> RtfParser.parse(bytes)
    BookFormat.Html -> Charsets.decode(bytes, sniffCharset(bytes)).let { src ->
        val (text, heading) = Markup.toText(src)
        ParsedBook(htmlTitle(src) ?: heading, null, listOf(Chapter(null, text)), null)
    }
    BookFormat.Markdown -> Charsets.decode(bytes).let { src ->
        val (t, a) = PlainText.frontMatter(src)
        ParsedBook(t, a, PlainText.chapters(PlainText.stripMarkdown(src)), null)
    }
    BookFormat.Txt -> ParsedBook(null, null, PlainText.chapters(Charsets.decode(bytes)), null)
    BookFormat.Pdf -> null
}

internal fun sniffCharset(bytes: ByteArray): String? {
    val head = bytes.copyOf(minOf(bytes.size, 2048)).decodeToString().lowercase()
    val i = head.indexOf("charset=").takeIf { it >= 0 } ?: head.indexOf("encoding=").takeIf { it >= 0 } ?: return null
    return head.substring(i).substringAfter('=').trim('"', '\'', ' ').takeWhile { it.isLetterOrDigit() || it == '-' || it == '_' }
}

internal fun htmlTitle(src: String): String? {
    val a = src.indexOf("<title", ignoreCase = true).takeIf { it >= 0 } ?: return null
    val b = src.indexOf('>', a) + 1
    val e = src.indexOf("</title", b, ignoreCase = true).takeIf { it > b } ?: return null
    return Markup.decodeEntities(src.substring(b, e)).trim().takeIf { it.length in 2..150 }
}
