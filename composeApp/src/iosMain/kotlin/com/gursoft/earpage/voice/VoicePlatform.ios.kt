@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)

package com.gursoft.earpage.voice

import com.gursoft.earpage.platform.BoolCallback
import com.gursoft.earpage.platform.IosPlatform
import com.gursoft.earpage.platform.OrtResult
import com.gursoft.earpage.platform.ProgressCallback
import com.gursoft.earpage.voice.core.OnnxLoader
import com.gursoft.earpage.voice.core.OnnxModel
import com.gursoft.earpage.voice.core.Tensor
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import platform.Foundation.NSData
import platform.Foundation.create
import platform.posix.memcpy
import kotlin.coroutines.resume

private fun FloatArray.toNSData(): NSData = if (isEmpty()) NSData() else usePinned {
    NSData.create(bytes = it.addressOf(0), length = (size * 4).toULong())
}

private fun LongArray.toNSData(): NSData = if (isEmpty()) NSData() else usePinned {
    NSData.create(bytes = it.addressOf(0), length = (size * 8).toULong())
}

private fun NSData.toFloats(): FloatArray {
    val n = (length.toLong() / 4).toInt()
    val out = FloatArray(n)
    if (n > 0) out.usePinned { memcpy(it.addressOf(0), bytes, length) }
    return out
}

private fun NSData.toLongs(): LongArray {
    val n = (length.toLong() / 8).toInt()
    val out = LongArray(n)
    if (n > 0) out.usePinned { memcpy(it.addressOf(0), bytes, length) }
    return out
}

private class IosOrtModel(private val handle: String) : OnnxModel {
    override fun run(inputs: Map<String, Tensor>, outputs: List<String>): Map<String, Tensor> {
        val names = inputs.keys.toList()
        val spec = buildJsonObject {
            put("inputs", buildJsonArray {
                for (n in names) {
                    val t = inputs[n]!!
                    add(buildJsonObject {
                        put("name", n)
                        put("type", if (t.floats != null) 0 else 1)
                        put("shape", buildJsonArray { t.shape.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
                    })
                }
            })
            put("outputs", buildJsonArray { outputs.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
        }.toString()
        val datas = names.map { n -> inputs[n]!!.let { it.floats?.toNSData() ?: it.longs!!.toNSData() } }
        var shapes: String? = null
        var outs: List<NSData>? = null
        var error: String? = null
        IosPlatform.native.ortRun(handle, spec, datas, object : OrtResult {
            override fun onResult(shapesJson: String?, datas: List<NSData>?, message: String?) {
                shapes = shapesJson
                outs = datas
                error = message
            }
        })
        val sj = shapes ?: throw IllegalStateException("ONNX çalıştırılamadı: ${error ?: "bilinmeyen hata"}")
        val arr = Json.parseToJsonElement(sj).jsonArray
        return outputs.withIndex().associate { (i, name) ->
            val o = arr[i].jsonObject
            val shape = o["shape"]!!.jsonArray.map { it.jsonPrimitive.long }.toLongArray()
            val data = outs!![i]
            name to if (o["type"]!!.jsonPrimitive.int == 1) Tensor.fromLongs(data.toLongs(), shape) else Tensor.fromFloats(data.toFloats(), shape)
        }
    }

    override fun close() = IosPlatform.native.ortClose(handle)
}

actual fun createOnnxLoader(): OnnxLoader = OnnxLoader { path ->
    val h = IosPlatform.native.ortLoad(path) ?: throw IllegalStateException("ONNX modeli açılamadı: $path")
    IosOrtModel(h)
}

private class IosPcmOut : PcmOut {
    private var token = 0
    override fun play(samples: FloatArray, sampleRate: Int, onDone: () -> Unit) {
        val my = ++token
        IosPlatform.native.pcmPlay(samples.toNSData(), sampleRate, object : BoolCallback {
            override fun onResult(ok: Boolean) { if (ok && my == token) onDone() }
        })
    }

    override fun stop() {
        token++
        IosPlatform.native.pcmStop()
    }
}

actual fun createPcmOut(): PcmOut = IosPcmOut()

actual suspend fun downloadWithProgress(url: String, destPath: String, onProgress: (Long, Long) -> Unit): Boolean =
    suspendCancellableCoroutine { c ->
        IosPlatform.native.downloadProgress(url, destPath, object : ProgressCallback {
            override fun onProgress(got: Long, total: Long) = onProgress(got, total)
        }, object : BoolCallback {
            override fun onResult(ok: Boolean) { if (c.isActive) c.resume(ok) }
        })
    }

actual fun deleteDirectory(path: String) = IosPlatform.native.deleteFile(path)
