package com.gursoft.earpage

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import com.gursoft.earpage.data.Book
import com.gursoft.earpage.data.LibraryRepository
import com.gursoft.earpage.data.TextIndex
import com.gursoft.earpage.i18n.I18n
import com.gursoft.earpage.i18n.stringsFor
import com.gursoft.earpage.platform.systemLanguage
import com.gursoft.earpage.platform.IncomingFiles
import com.gursoft.earpage.platform.PdfDoc
import com.gursoft.earpage.platform.PickedFile
import com.gursoft.earpage.platform.PlatformFiles
import com.gursoft.earpage.platform.downloadFile
import com.gursoft.earpage.platform.nowMillis
import com.gursoft.earpage.books.openDocument
import com.gursoft.earpage.books.BookFormat
import com.gursoft.earpage.platform.randomId
import com.gursoft.earpage.player.ReadAloudPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed interface Screen {
    data object Onboarding : Screen
    data object Library : Screen
    data class Detail(val bookId: String) : Screen
    data class Reader(val bookId: String) : Screen
    data object Player : Screen
    data class Toc(val bookId: String, val tab: Int = 0) : Screen
    data object Search : Screen
    data object Import : Screen
    data object Settings : Screen
    data object Voices : Screen
}

data class ImportJob(
    val id: String,
    val name: String,
    val status: String,
    val progress: Float = 0f,
    val error: Boolean = false,
    val bookId: String? = null,
)

object AppGraph {
    val state: AppState by lazy { AppState() }
}

class AppState {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    val repo = LibraryRepository(scope)

    init {
        I18n.current = stringsFor(repo.settings.language, systemLanguage())
    }
    val textIndex = TextIndex()

    /* ---------- Açık PDF'ler (en fazla 3) ---------- */
    private val docs = LinkedHashMap<String, PdfDoc>()
    private val docMutex = Mutex()

    suspend fun doc(book: Book): PdfDoc? = docMutex.withLock {
        docs.remove(book.id)?.let { docs[book.id] = it; return@withLock it }
        val d = openDocument(book.path) ?: return@withLock null
        docs[book.id] = d
        while (docs.size > 3) {
            val oldest = docs.keys.first()
            if (oldest == player.state.value.bookId && docs.size > 1) {
                // Çalan kitabı kapatma; sıradakini kapat
                val other = docs.keys.drop(1).firstOrNull { it != book.id } ?: break
                docs.remove(other)?.close()
            } else docs.remove(oldest)?.close()
        }
        d
    }

    private suspend fun closeDoc(bookId: String) = docMutex.withLock { docs.remove(bookId)?.close() }

    val player = ReadAloudPlayer(scope, repo, textIndex) { doc(it) }

    /* ---------- Gezinme ---------- */
    val stack = mutableStateListOf<Screen>(if (repo.settings.onboardingDone) Screen.Library else Screen.Onboarding)
    val current: Screen get() = stack.last()
    var readerSheetOpen by mutableStateOf(false)
    /** Okuyucuda Odak Alanı çizim ekranı açık mı. */
    var focusEditorOpen by mutableStateOf(false)

    fun navigate(screen: Screen) {
        if (stack.lastOrNull() == screen) return
        stack.add(screen)
    }

    /** Alt menü sekmeleri: yığını sıfırlar. */
    fun switchTab(screen: Screen) {
        stack.clear()
        stack.add(screen)
    }

    fun replace(screen: Screen) {
        if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex)
        stack.add(screen)
    }

    /** true: geri gidildi; false: uygulamadan çıkılmalı. */
    fun back(): Boolean {
        if (readerSheetOpen) { readerSheetOpen = false; return true }
        if (focusEditorOpen) { focusEditorOpen = false; return true }
        if (stack.size > 1) { stack.removeAt(stack.lastIndex); return true }
        if (current != Screen.Library && current != Screen.Onboarding) { switchTab(Screen.Library); return true }
        return false
    }

    fun finishOnboarding(next: Screen) {
        repo.updateSettings { it.copy(onboardingDone = true) }
        switchTab(Screen.Library)
        if (next != Screen.Library) navigate(next)
    }

    fun openReader(book: Book, page: Int? = null) {
        if (page != null) repo.setPosition(book.id, page) else repo.setPosition(book.id, book.currentPage, book.currentSentence)
        val top = current
        if (top is Screen.Reader && top.bookId == book.id) return
        if (top is Screen.Toc && stack.size >= 2 && stack[stack.size - 2] == Screen.Reader(book.id)) {
            stack.removeAt(stack.lastIndex); return
        }
        navigate(Screen.Reader(book.id))
    }

    fun listen(book: Book, page: Int = book.currentPage, sentence: Int = book.currentSentence) {
        player.open(book, page, sentence, autoplay = true)
        navigate(Screen.Player)
    }

    /* ---------- Mesajlar ---------- */
    val messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    fun toast(text: String) { messages.tryEmit(text) }

    /* ---------- Kapak küçük resimleri ---------- */
    val thumbnails = mutableStateMapOf<String, ImageBitmap>()
    private val thumbMutex = Mutex()
    private val thumbRequested = HashSet<String>()

    fun requestThumbnail(book: Book) {
        if (thumbnails.containsKey(book.id) || !thumbRequested.add(book.id)) return
        scope.launch {
            thumbMutex.withLock {
                val d = openDocument(book.path) ?: return@withLock
                try {
                    d.render(0, 360)?.let { thumbnails[book.id] = it }
                } finally { d.close() }
            }
        }
    }

    /* ---------- İçe aktarma ---------- */
    val imports = mutableStateListOf<ImportJob>()
    private val importJobs = HashMap<String, Job>()

    private fun updateJob(id: String, block: (ImportJob) -> ImportJob) {
        val i = imports.indexOfFirst { it.id == id }
        if (i >= 0) imports[i] = block(imports[i])
    }

    fun importFiles(files: List<PickedFile>, openAfter: Boolean = false) {
        files.forEach { importOne(it, openAfter && files.size == 1) }
    }

    private fun importOne(file: PickedFile, openAfter: Boolean) {
        val jobId = randomId()
        imports.add(0, ImportJob(jobId, file.name, I18n.current.opening))
        importJobs[jobId] = scope.launch {
            val doc = openDocument(file.path)
            if (doc == null) {
                PlatformFiles.delete(file.path)
                updateJob(jobId) { it.copy(status = I18n.current.openFailed, error = true) }
                return@launch
            }
            val ext = file.name.substringAfterLast('.', "")
            val fallbackTitle = (if (BookFormat.fromExtension(ext) != null) file.name.substringBeforeLast('.') else file.name)
                .replace('_', ' ').trim()
            val book = Book(
                id = randomId(),
                title = doc.title?.takeIf { it.length in 2..120 && !it.contains("untitled", true) } ?: fallbackTitle,
                author = doc.author.orEmpty(),
                filePath = file.path,
                pageCount = doc.pageCount,
                sizeBytes = PlatformFiles.size(file.path),
                addedAt = nowMillis(),
                coverStyle = (file.name.hashCode() and 0x7fffffff) % 6,
                indexed = false,
            )
            repo.addBook(book)
            doc.render(0, 360)?.let { thumbnails[book.id] = it }
            updateJob(jobId) { it.copy(bookId = book.id, status = I18n.current.extracting, progress = 0f) }
            if (openAfter) navigate(Screen.Detail(book.id))
            try {
                val hasText = textIndex.indexAll(book.id, doc, repo.settings.ocrOnImport) { done, total ->
                    updateJob(jobId) { it.copy(status = I18n.current.extractingPages(done, total), progress = done / total.toFloat()) }
                }
                repo.updateBook(book.id) { it.copy(indexed = true, hasText = hasText) }
                imports.removeAll { it.id == jobId }
                toast(I18n.current.addedToLibrary(book.title))
            } finally {
                doc.close()
                importJobs.remove(jobId)
            }
        }
    }

    /** Dizinlemeyi durdurur. Kitap eklendiyse okunabilir kalır; eksik dizin sonra tamamlanır. */
    fun cancelImport(jobId: String) {
        importJobs.remove(jobId)?.cancel()
        imports.removeAll { it.id == jobId }
    }

    fun dismissImport(jobId: String) { imports.removeAll { it.id == jobId } }

    fun importUrl(url: String) {
        val clean = url.trim()
        if (!clean.startsWith("http://") && !clean.startsWith("https://")) {
            toast(I18n.current.enterValidUrl); return
        }
        val name = clean.substringAfterLast('/').substringBefore('?').substringBefore('#').ifBlank { "Belge.pdf" }
        val urlExt = name.substringAfterLast('.', "").lowercase().takeIf { BookFormat.fromExtension(it) != null } ?: "pdf"
        val jobId = randomId()
        imports.add(0, ImportJob(jobId, name, I18n.current.downloading))
        scope.launch {
            var dest = PlatformFiles.booksDir() + "/" + randomId() + "." + urlExt
            val ok = downloadFile(clean, dest)
            imports.removeAll { it.id == jobId }
            val real = if (ok) com.gursoft.earpage.books.detectFormat(dest, name) else null
            if (ok && real == null) PlatformFiles.delete(dest)
            if (ok && real != null) {
                // uzantı içerikle uyuşmuyorsa düzelt (ör. adres .php ile bitiyor)
                val want = real.name.lowercase().let { if (it == "markdown") "md" else it }
                if (BookFormat.fromExtension(urlExt) != real) {
                    val fixed = dest.substringBeforeLast('.') + "." + want
                    if (com.gursoft.earpage.books.renameFile(dest, fixed)) dest = fixed
                }
                importOne(PickedFile(dest, if (name.contains('.')) name else "$name.$want", PlatformFiles.size(dest)), false)
            } else {
                imports.add(0, ImportJob(jobId, name, if (ok) I18n.current.openFailed else I18n.current.downloadFailed, error = true))
            }        }
    }

    /** Eksik dizinleri (ör. yarıda kalan içe aktarma) arka planda tamamlar. */
    private fun resumeIndexing() {
        scope.launch {
            for (b in repo.data.value.books.filter { !it.indexed }) {
                val d = openDocument(b.path) ?: continue
                try {
                    val has = textIndex.indexAll(b.id, d, repo.settings.ocrOnImport) { _, _ -> }
                    repo.updateBook(b.id) { it.copy(indexed = true, hasText = has) }
                } finally { d.close() }
            }
        }
    }

    fun removeBook(book: Book) {
        player.closeBook(book.id)
        scope.launch {
            closeDoc(book.id)
            textIndex.forget(book.id)
            repo.removeBook(book.id)
            thumbnails.remove(book.id)
        }
        stack.removeAll { (it is Screen.Detail && it.bookId == book.id) || (it is Screen.Reader && it.bookId == book.id) || (it is Screen.Toc && it.bookId == book.id) }
        if (stack.isEmpty()) stack.add(Screen.Library)
    }

    fun clearAllData() {
        repo.data.value.books.forEach { b -> player.closeBook(b.id) }
        scope.launch {
            repo.data.value.books.forEach { b ->
                closeDoc(b.id); textIndex.forget(b.id); repo.removeBook(b.id)
            }
            thumbnails.clear()
            repo.updateSettings { com.gursoft.earpage.data.Settings(onboardingDone = true) }
            toast(I18n.current.allDeleted)
        }
        switchTab(Screen.Library)
    }

    init {
        scope.launch {
            IncomingFiles.flow.collect { importFiles(listOf(it), openAfter = true) }
        }
        resumeIndexing()
    }
}
