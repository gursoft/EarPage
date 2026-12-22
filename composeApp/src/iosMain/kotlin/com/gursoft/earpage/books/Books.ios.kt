@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.gursoft.earpage.books

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.toKString
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.dataWithContentsOfFile
import platform.posix.memcpy
import platform.zlib.Z_NO_FLUSH
import platform.zlib.Z_OK
import platform.zlib.Z_STREAM_END
import platform.zlib.inflate
import platform.zlib.inflateEnd
import platform.zlib.inflateInit2_
import platform.zlib.z_stream
import platform.zlib.zlibVersion

actual fun readFileBytes(path: String): ByteArray? {
    val d = NSData.dataWithContentsOfFile(path) ?: return null
    val n = d.length.toInt()
    val out = ByteArray(n)
    if (n > 0) out.usePinned { memcpy(it.addressOf(0), d.bytes, d.length) }
    return out
}

actual fun inflateRaw(data: ByteArray, expectedSize: Int): ByteArray? {
    if (data.isEmpty()) return ByteArray(0)
    return memScoped {
        val strm = alloc<z_stream>()
        strm.zalloc = null; strm.zfree = null; strm.opaque = null
        strm.avail_in = 0u; strm.next_in = null
        if (inflateInit2_(strm.ptr, -15, zlibVersion()?.toKString(), sizeOf<z_stream>().toInt()) != Z_OK) return@memScoped null
        var out = ByteArray(maxOf(expectedSize, 1024))
        var ok = false
        try {
            data.usePinned { inp ->
                strm.next_in = inp.addressOf(0).reinterpret()
                strm.avail_in = data.size.toUInt()
                while (true) {
                    val done = strm.total_out.toInt()
                    if (done == out.size) out = out.copyOf(out.size * 2)
                    val r = out.usePinned { op ->
                        strm.next_out = op.addressOf(done).reinterpret()
                        strm.avail_out = (out.size - done).toUInt()
                        inflate(strm.ptr, Z_NO_FLUSH)
                    }
                    if (r == Z_STREAM_END) { ok = true; break }
                    if (r != Z_OK) { ok = strm.avail_in == 0u; break }
                }
            }
            if (ok) out.copyOf(strm.total_out.toInt()) else null
        } finally {
            inflateEnd(strm.ptr)
        }
    }
}

actual fun decodeImage(bytes: ByteArray): ImageBitmap? =
    runCatching { org.jetbrains.skia.Image.makeFromEncoded(bytes).toComposeImageBitmap() }.getOrNull()

actual fun renameFile(from: String, to: String): Boolean =
    platform.Foundation.NSFileManager.defaultManager.moveItemAtPath(from, to, null)
