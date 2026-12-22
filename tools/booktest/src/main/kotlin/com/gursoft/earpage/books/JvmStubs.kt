package com.gursoft.earpage.books

import java.util.zip.Inflater

// Uygulamadaki expect işlevlerinin masaüstü karşılıkları (yalnızca test için)
fun inflateRaw(data: ByteArray, expectedSize: Int): ByteArray? = runCatching {
    val inf = Inflater(true)
    inf.setInput(data + byteArrayOf(0))
    var out = ByteArray(maxOf(expectedSize, 1024)); var n = 0
    while (!inf.finished()) {
        if (n == out.size) out = out.copyOf(out.size * 2)
        val r = inf.inflate(out, n, out.size - n)
        if (r == 0 && inf.needsInput()) break
        n += r
    }
    inf.end(); out.copyOf(n)
}.getOrNull()
