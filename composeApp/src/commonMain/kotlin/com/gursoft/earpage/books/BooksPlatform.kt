package com.gursoft.earpage.books

/** Dosyanın tamamını okur (kitaplar en fazla birkaç on MB). */
expect fun readFileBytes(path: String): ByteArray?

/** Dosyayı yeniden adlandırır / taşır. */
expect fun renameFile(from: String, to: String): Boolean

/** Ham DEFLATE (zlib başlıksız) açar. */
expect fun inflateRaw(data: ByteArray, expectedSize: Int): ByteArray?

/** Resim baytlarını (JPEG/PNG/GIF/WebP) çizilebilir görüntüye çevirir. */
expect fun decodeImage(bytes: ByteArray): androidx.compose.ui.graphics.ImageBitmap?

