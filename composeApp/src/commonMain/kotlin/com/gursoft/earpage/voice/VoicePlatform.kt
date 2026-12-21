package com.gursoft.earpage.voice

import com.gursoft.earpage.voice.core.OnnxLoader

/** ONNX Runtime (Android: onnxruntime-android, iOS: onnxruntime-objc). */
expect fun createOnnxLoader(): OnnxLoader

/** Ham ses çalar (mono float, -1..1). */
interface PcmOut {
    /** Önceki çalmayı keser. Ses bitince onDone ana iş parçacığında çağrılır (stop ile kesilirse çağrılmaz). */
    fun play(samples: FloatArray, sampleRate: Int, onDone: () -> Unit)
    fun stop()
}

expect fun createPcmOut(): PcmOut

/** İndirir; ilerleme (inen, toplam; toplam bilinmiyorsa -1). Başarısızsa false ve yarım dosya silinir. */
expect suspend fun downloadWithProgress(url: String, destPath: String, onProgress: (Long, Long) -> Unit): Boolean

/** Bir klasördeki dosyalar ve boyutları (ses klasörünü temizlemek için). */
expect fun deleteDirectory(path: String)
