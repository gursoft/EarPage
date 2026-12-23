package com.gursoft.earpage.data

import com.gursoft.earpage.platform.PlatformFiles
import kotlinx.serialization.Serializable

@Serializable
data class Book(
    val id: String,
    val title: String,
    val author: String = "",
    /** Kayıtta yalnızca dosya adı anlamlıdır; tam yol için [path] kullanın. */
    val filePath: String,
    val pageCount: Int = 0,
    val sizeBytes: Long = 0,
    val addedAt: Long = 0,
    val lastOpenedAt: Long = 0,
    /** 0 tabanlı sayfa numarası. */
    val currentPage: Int = 0,
    /** Sesli okumada sayfa içindeki cümle sırası. */
    val currentSentence: Int = 0,
    val finished: Boolean = false,
    val listenedMillis: Long = 0,
    val readMillis: Long = 0,
    val coverStyle: Int = 0,
    /** Metin dizini tamamlandı mı (arama ve sesli okuma için). */
    val indexed: Boolean = false,
    val hasText: Boolean = true,
    /** Odak Alanı: her sayfada yalnızca bu dikdörtgenin içi okunur (null: tüm sayfa). */
    val focusArea: ReadArea? = null,
) {
    val progress: Float get() = if (pageCount <= 1) 0f else currentPage / (pageCount - 1).toFloat()
    val isStarted: Boolean get() = lastOpenedAt > 0

    /**
     * Dosyanın güncel tam yolu. iOS'ta uygulama klasörünün yolu güncellemelerde değiştiği için
     * mutlak yol saklamak yerine books klasörüne göre çözülür.
     */
    val path: String get() = PlatformFiles.booksDir() + "/" + filePath.substringAfterLast('/')
}

/** Sayfa üzerinde dikdörtgen; 0..1 aralığında, sol üst köşe başlangıç. */
@Serializable
data class ReadArea(val x: Float, val y: Float, val w: Float, val h: Float) {
    fun contains(cx: Float, cy: Float) = cx >= x && cx <= x + w && cy >= y && cy <= y + h
}

@Serializable
data class Bookmark(
    val id: String,
    val bookId: String,
    val page: Int,
    val excerpt: String,
    val createdAt: Long,
)

@Serializable
data class Note(
    val id: String,
    val bookId: String,
    val page: Int,
    val text: String,
    val createdAt: Long,
)

@Serializable
enum class ReaderTheme { Light, Sepia, Gray, Dark }

@Serializable
enum class PageMode { Paged, Scroll }

@Serializable
enum class ReaderFont { Serif, Sans, Mono }

@Serializable
enum class LibraryFilter { All, Reading, Audio, Finished }

@Serializable
enum class LibrarySort { Recent, Title, Added }

@Serializable
enum class ThemeMode { System, Light, Dark }

@Serializable
data class Settings(
    val onboardingDone: Boolean = false,
    val userName: String = "",
    val readerTheme: ReaderTheme = ReaderTheme.Sepia,
    val pageMode: PageMode = PageMode.Paged,
    /** Metin modunda yazı boyutu adımı (0..6). */
    val textSizeStep: Int = 3,
    /** PDF modunda yakınlaştırma (1.0..2.5). */
    val pdfZoom: Float = 1f,
    val lineHeight: Float = 1.6f,
    val font: ReaderFont = ReaderFont.Serif,
    /** -1: sistem parlaklığı */
    val brightness: Float = -1f,
    val highlightSentence: Boolean = true,
    /** Üst bilgi, alt bilgi ve sayfa numaraları da okunsun mu (varsayılan: atlanır). */
    val readHeaders: Boolean = false,
    val textMode: Boolean = false,
    val keepScreenOn: Boolean = true,
    val voiceId: String? = null,
    val speechRate: Float = 1.0f,
    val sleepMinutes: Int = 0,
    /** "system" (telefon dili), "tr" veya "en" */
    val language: String = "system",
    val themeMode: ThemeMode = ThemeMode.System,
    val ocrOnImport: Boolean = true,
    val wifiOnlyDownloads: Boolean = true,
    val librarySort: LibrarySort = LibrarySort.Recent,
    val libraryGrid: Boolean = true,
    val recentSearches: List<String> = emptyList(),
    val weeklyGoalMinutes: Int = 120,
    /** Okurken çevir: kaynak dildeki cümleyi hedef dile çevirip seslendirir. */
    val translateEnabled: Boolean = false,
    /** "auto" ya da ML Kit dil kodu ("ja", "en" ...) */
    val translateFrom: String = "auto",
    /** "" = uygulama dili */
    val translateTo: String = "",
)

@Serializable
data class LibraryData(
    val books: List<Book> = emptyList(),
    val bookmarks: List<Bookmark> = emptyList(),
    val notes: List<Note> = emptyList(),
    val settings: Settings = Settings(),
    /** gün (epoch day) -> o gün okuma+dinleme süresi (ms) */
    val activity: Map<Long, Long> = emptyMap(),
)
