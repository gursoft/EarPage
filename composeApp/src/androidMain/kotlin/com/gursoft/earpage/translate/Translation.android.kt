package com.gursoft.earpage.translate

import com.google.android.gms.tasks.Task
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

private suspend fun <T> Task<T>.awaitOrNull(): T? = suspendCancellableCoroutine { c ->
    addOnSuccessListener { if (c.isActive) c.resume(it) }
    addOnFailureListener { if (c.isActive) c.resume(null) }
    addOnCanceledListener { if (c.isActive) c.resume(null) }
}

private class MlKitTranslator : OnDeviceTranslator {
    private val ident by lazy { LanguageIdentification.getClient() }
    private val models by lazy { RemoteModelManager.getInstance() }
    private val translators = HashMap<String, Translator>()

    override suspend fun identify(text: String): String? {
        val code = runCatching { ident.identifyLanguage(text.take(1500)).awaitOrNull() }.getOrNull()
        return if (code == null || code == "und") null else TranslationLanguages.normalize(code)
    }

    private fun model(lang: String) = TranslateRemoteModel.Builder(lang).build()

    override suspend fun isDownloaded(lang: String): Boolean =
        runCatching { models.isModelDownloaded(model(lang)).awaitOrNull() == true }.getOrDefault(false)

    override suspend fun download(lang: String, wifiOnly: Boolean): Boolean {
        if (isDownloaded(lang)) return true
        val cond = DownloadConditions.Builder().apply { if (wifiOnly) requireWifi() }.build()
        val ok = runCatching { models.download(model(lang), cond).awaitOrNull() }.isSuccess
        return ok && isDownloaded(lang)
    }

    override suspend fun delete(lang: String): Boolean =
        runCatching { models.deleteDownloadedModel(model(lang)).awaitOrNull(); true }.getOrDefault(false)

    override suspend fun translate(text: String, from: String, to: String): String? {
        if (from == to) return text
        val key = "$from>$to"
        val t = synchronized(translators) {
            translators.getOrPut(key) {
                Translation.getClient(TranslatorOptions.Builder().setSourceLanguage(from).setTargetLanguage(to).build())
            }
        }
        return runCatching { t.translate(text).awaitOrNull() }.getOrNull()
    }
}

actual fun createTranslator(): OnDeviceTranslator = MlKitTranslator()
