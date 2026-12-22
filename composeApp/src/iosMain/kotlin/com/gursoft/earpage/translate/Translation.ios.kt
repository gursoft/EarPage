package com.gursoft.earpage.translate

import com.gursoft.earpage.platform.BoolCallback
import com.gursoft.earpage.platform.IosPlatform
import com.gursoft.earpage.platform.StringCallback
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

private class IosTranslator : OnDeviceTranslator {
    private val n get() = IosPlatform.native

    override suspend fun identify(text: String): String? =
        TranslationLanguages.normalize(n.languageIdentify(text.take(1500)))

    override suspend fun isDownloaded(lang: String): Boolean = n.translateIsDownloaded(lang)

    override suspend fun download(lang: String, wifiOnly: Boolean): Boolean = suspendCancellableCoroutine { c ->
        n.translateDownload(lang, wifiOnly, object : BoolCallback {
            override fun onResult(ok: Boolean) { if (c.isActive) c.resume(ok) }
        })
    }

    override suspend fun delete(lang: String): Boolean = suspendCancellableCoroutine { c ->
        n.translateDelete(lang, object : BoolCallback {
            override fun onResult(ok: Boolean) { if (c.isActive) c.resume(ok) }
        })
    }

    override suspend fun translate(text: String, from: String, to: String): String? {
        if (from == to) return text
        return suspendCancellableCoroutine { c ->
            n.translateText(text, from, to, object : StringCallback {
                override fun onResult(value: String?) { if (c.isActive) c.resume(value) }
            })
        }
    }
}

actual fun createTranslator(): OnDeviceTranslator = IosTranslator()
