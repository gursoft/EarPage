package com.gursoft.earpage.platform

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import com.gursoft.earpage.AndroidContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

actual object PlatformFiles {
    actual fun dataDir(): String = AndroidContext.app.filesDir.absolutePath
    actual fun booksDir(): String = File(AndroidContext.app.filesDir, "books").apply { mkdirs() }.absolutePath
    actual fun readText(path: String): String? = File(path).takeIf { it.exists() }?.readText()
    actual fun writeText(path: String, text: String) {
        val f = File(path)
        f.parentFile?.mkdirs()
        val tmp = File(path + ".tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
    }
    actual fun delete(path: String) { File(path).delete() }
    actual fun exists(path: String): Boolean = File(path).exists()
    actual fun size(path: String): Long = File(path).length()
}

actual fun nowMillis(): Long = System.currentTimeMillis()
actual fun systemLanguage(): String = java.util.Locale.getDefault().language
actual fun randomId(): String = UUID.randomUUID().toString().replace("-", "").take(16)

actual suspend fun downloadFile(url: String, destPath: String): Boolean = withContext(Dispatchers.IO) {
    runCatching {
        var u = URL(url)
        var conn: HttpURLConnection
        var redirects = 0
        while (true) {
            conn = (u.openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000; readTimeout = 30_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "EarPage/1.0")
            }
            val code = conn.responseCode
            if (code in 300..399 && redirects < 5) {
                u = URL(u, conn.getHeaderField("Location")); redirects++; conn.disconnect(); continue
            }
            if (code !in 200..299) return@runCatching false
            break
        }
        val dest = File(destPath)
        conn.inputStream.use { input -> dest.outputStream().use { input.copyTo(it) } }
        conn.disconnect()
        val head = dest.inputStream().use { s -> ByteArray(4).also { s.read(it) } }
        if (String(head) != "%PDF") { dest.delete(); false } else true
    }.getOrDefault(false)
}

actual fun shareFile(path: String, title: String) {
    val ctx = AndroidContext.activity ?: AndroidContext.app
    val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", File(path))
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "application/pdf"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, title)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    ctx.startActivity(Intent.createChooser(send, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

actual fun setScreenBrightness(value: Float?) {
    val a = AndroidContext.activity ?: return
    a.runOnUiThread {
        val lp = a.window.attributes
        lp.screenBrightness = value?.coerceIn(0.02f, 1f) ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        a.window.attributes = lp
    }
}

actual fun keepScreenOn(on: Boolean) {
    val a = AndroidContext.activity ?: return
    a.runOnUiThread {
        if (on) a.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else a.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
}

actual fun setLightSystemBars(light: Boolean) {
    val a = AndroidContext.activity ?: return
    a.runOnUiThread {
        val c = WindowCompat.getInsetsController(a.window, a.window.decorView)
        c.isAppearanceLightStatusBars = light
        c.isAppearanceLightNavigationBars = light
    }
}

/** Seçilen içeriği uygulamanın books klasörüne kopyalar. */
fun copyUriToBooks(ctx: Context, uri: Uri): PickedFile? = runCatching {
    var name = "Belge.pdf"
    ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0)?.let { name = it }
    }
    val dest = File(PlatformFiles.booksDir(), randomId() + ".pdf")
    ctx.contentResolver.openInputStream(uri)?.use { input -> dest.outputStream().use { input.copyTo(it) } }
        ?: return null
    PickedFile(dest.absolutePath, name, dest.length())
}.getOrNull()

@Composable
actual fun rememberPdfPicker(onPicked: (List<PickedFile>) -> Unit): () -> Unit {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val callback by rememberUpdatedState(onPicked)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            val files = withContext(Dispatchers.IO) { uris.mapNotNull { copyUriToBooks(ctx, it) } }
            callback(files)
        }
    }
    return { launcher.launch(arrayOf("application/pdf")) }
}
