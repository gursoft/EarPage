package com.gursoft.earpage.data

import com.gursoft.earpage.platform.PlatformFiles
import com.gursoft.earpage.platform.nowMillis
import com.gursoft.earpage.platform.randomId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

/** Kütüphaneyi tek bir JSON dosyasında tutar; her değişiklikten kısa süre sonra diske yazar. */
class LibraryRepository(private val scope: CoroutineScope) {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val file = PlatformFiles.dataDir() + "/library.json"
    private val _data = MutableStateFlow(load())
    val data: StateFlow<LibraryData> = _data.asStateFlow()
    private var saveJob: Job? = null

    private fun load(): LibraryData {
        val text = PlatformFiles.readText(file) ?: return LibraryData()
        return runCatching { json.decodeFromString(LibraryData.serializer(), text) }
            .getOrElse { LibraryData() }
            // Dosyası silinmiş kitapları ayıkla
            .let { d -> d.copy(books = d.books.filter { PlatformFiles.exists(it.path) }) }
    }

    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = scope.launch(Dispatchers.Default) {
            delay(400)
            PlatformFiles.writeText(file, json.encodeToString(LibraryData.serializer(), _data.value))
        }
    }

    fun flush() {
        saveJob?.cancel()
        PlatformFiles.writeText(file, json.encodeToString(LibraryData.serializer(), _data.value))
    }

    private inline fun edit(block: (LibraryData) -> LibraryData) {
        _data.update(block)
        scheduleSave()
    }

    val settings: Settings get() = _data.value.settings
    fun book(id: String): Book? = _data.value.books.firstOrNull { it.id == id }

    fun updateSettings(block: (Settings) -> Settings) = edit { it.copy(settings = block(it.settings)) }

    fun addBook(book: Book) = edit { it.copy(books = listOf(book) + it.books.filterNot { b -> b.id == book.id }) }

    fun updateBook(id: String, block: (Book) -> Book) = edit { d ->
        d.copy(books = d.books.map { if (it.id == id) block(it) else it })
    }

    fun removeBook(id: String) {
        val b = book(id) ?: return
        PlatformFiles.delete(b.path)
        PlatformFiles.delete(TextIndex.fileFor(id))
        PlatformFiles.delete(TextIndex.linesFileFor(id))
        edit { d ->
            d.copy(
                books = d.books.filterNot { it.id == id },
                bookmarks = d.bookmarks.filterNot { it.bookId == id },
                notes = d.notes.filterNot { it.bookId == id },
            )
        }
    }

    fun setPosition(id: String, page: Int, sentence: Int = 0) = updateBook(id) {
        val last = it.pageCount - 1
        it.copy(
            currentPage = page.coerceIn(0, maxOf(0, last)),
            currentSentence = sentence,
            lastOpenedAt = nowMillis(),
            finished = it.finished || (last > 0 && page >= last),
        )
    }

    fun markFinished(id: String, finished: Boolean) = updateBook(id) { it.copy(finished = finished) }

    fun addTime(id: String, millis: Long, listening: Boolean) {
        if (millis <= 0) return
        val day = nowMillis() / 86_400_000L
        edit { d ->
            d.copy(
                books = d.books.map {
                    if (it.id != id) it
                    else if (listening) it.copy(listenedMillis = it.listenedMillis + millis)
                    else it.copy(readMillis = it.readMillis + millis)
                },
                activity = (d.activity + (day to ((d.activity[day] ?: 0L) + millis)))
                    .filterKeys { it > day - 60 },
            )
        }
    }

    fun weekMillis(): Long {
        val today = nowMillis() / 86_400_000L
        return _data.value.activity.filterKeys { it > today - 7 }.values.sum()
    }

    /* Yer imleri */
    fun isBookmarked(bookId: String, page: Int) =
        _data.value.bookmarks.any { it.bookId == bookId && it.page == page }

    fun toggleBookmark(bookId: String, page: Int, excerpt: String) {
        if (isBookmarked(bookId, page)) {
            edit { d -> d.copy(bookmarks = d.bookmarks.filterNot { it.bookId == bookId && it.page == page }) }
        } else {
            val bm = Bookmark(randomId(), bookId, page, excerpt.take(220), nowMillis())
            edit { d -> d.copy(bookmarks = d.bookmarks + bm) }
        }
    }

    fun removeBookmark(id: String) = edit { d -> d.copy(bookmarks = d.bookmarks.filterNot { it.id == id }) }

    /* Notlar */
    fun addNote(bookId: String, page: Int, text: String) {
        if (text.isBlank()) return
        val n = Note(randomId(), bookId, page, text.trim(), nowMillis())
        edit { d -> d.copy(notes = d.notes + n) }
    }

    fun updateNote(id: String, text: String) = edit { d ->
        d.copy(notes = d.notes.map { if (it.id == id) it.copy(text = text.trim()) else it })
    }

    fun removeNote(id: String) = edit { d -> d.copy(notes = d.notes.filterNot { it.id == id }) }

    fun addRecentSearch(q: String) {
        val t = q.trim()
        if (t.length < 2) return
        updateSettings { s -> s.copy(recentSearches = (listOf(t) + s.recentSearches.filterNot { it.equals(t, true) }).take(8)) }
    }

    fun clearRecentSearches() = updateSettings { it.copy(recentSearches = emptyList()) }
}
