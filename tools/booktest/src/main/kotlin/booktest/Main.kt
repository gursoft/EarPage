package booktest

import com.gursoft.earpage.books.BookFormat
import com.gursoft.earpage.books.parse
import java.io.File
import kotlin.system.exitProcess

/** Kullanım: booktest <klasör>  — her dosya için: biçim, başlık, yazar, bölüm sayısı, kapak, örnek metin.
 *  <dosya>.expect varsa içindeki her satır metinde geçmeli. */
fun main(args: Array<String>) {
    var fail = 0
    for (f in File(args[0]).listFiles()!!.filter { it.isFile && !it.name.endsWith(".expect") }.sortedBy { it.name }) {
        val bytes = f.readBytes()
        val t0 = System.nanoTime()
        val fmt = BookFormat.detect(bytes, f.name)
        val book = fmt?.let { runCatching { parse(it, bytes) }.onFailure { e -> e.printStackTrace() }.getOrNull() }
        val ms = (System.nanoTime() - t0) / 1_000_000
        val text = book?.chapters?.joinToString("\n\n") { it.text }.orEmpty()
        val expect = File(f.path + ".expect").takeIf { it.exists() }?.readLines()?.filter { it.isNotBlank() }.orEmpty()
        val missing = expect.filter { !text.contains(it) && book?.title?.contains(it) != true && book?.author?.contains(it) != true }
        val ok = fmt != null && book != null && text.length > 50 && missing.isEmpty()
        if (!ok) fail++
        println("${if (ok) "✓" else "✗"} ${f.name} (${bytes.size / 1024} KB, $ms ms) biçim=$fmt başlık=${book?.title} yazar=${book?.author} " +
            "bölüm=${book?.chapters?.size} kapak=${book?.cover?.size} karakter=${text.length}")
        book?.chapters?.take(4)?.forEach { println("    • ${it.title?.take(60)} | ${it.text.take(110).replace('\n', '¶')}") }
        if (missing.isNotEmpty()) println("    EKSİK: $missing")
    }
    if (fail > 0) { println("HATA: $fail dosya"); exitProcess(1) }
}
