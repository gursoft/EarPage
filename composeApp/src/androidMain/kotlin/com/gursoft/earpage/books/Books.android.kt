package com.gursoft.earpage.books

import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import java.util.zip.Inflater

actual fun readFileBytes(path: String): ByteArray? = runCatching { File(path).readBytes() }.getOrNull()

actual fun inflateRaw(data: ByteArray, expectedSize: Int): ByteArray? = runCatching {
    val inf = Inflater(true)
    try {
        // "nowrap" kipinde sona bir boş bayt gerekir
        inf.setInput(data + byteArrayOf(0))
        var out = ByteArray(maxOf(expectedSize, 1024))
        var n = 0
        while (!inf.finished()) {
            if (n == out.size) out = out.copyOf(out.size * 2)
            val r = inf.inflate(out, n, out.size - n)
            if (r == 0 && (inf.needsInput() || inf.needsDictionary())) break
            n += r
        }
        out.copyOf(n)
    } finally { inf.end() }
}.getOrNull()

actual fun decodeImage(bytes: ByteArray): ImageBitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= 600) sample *= 2
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
}.getOrNull()

actual fun renameFile(from: String, to: String): Boolean = runCatching { File(from).renameTo(File(to)) }.getOrDefault(false)
