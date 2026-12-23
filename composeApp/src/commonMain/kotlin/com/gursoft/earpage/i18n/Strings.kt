package com.gursoft.earpage.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Uygulamadaki tüm metinler. Telefon dili Türkçe ise Türkçe, diğer tüm dillerde İngilizce kullanılır;
 * Ayarlar'dan elle de seçilebilir.
 */
abstract class Strings {
    abstract val code: String          // "tr" / "en"
    abstract val ttsLanguage: String   // varsayılan konuşma dili

    // Genel
    abstract val close: String
    abstract val save: String
    abstract val cancel: String
    abstract val back: String
    abstract val more: String
    abstract val share: String
    abstract val remove: String
    abstract val done: String
    abstract val edit: String
    abstract val delete: String
    abstract val clear: String
    abstract val play: String
    abstract val pause: String
    abstract val today: String
    abstract val yesterday: String
    abstract fun daysAgo(n: Int): String
    abstract fun weeksAgo(n: Int): String
    abstract fun monthsAgo(n: Int): String
    abstract fun hoursMinutes(h: Int, m: Int): String
    abstract fun hours(h: Int): String
    abstract fun minutes(m: Int): String
    abstract fun pageOf(page: Int, total: Int): String
    abstract fun page(n: Int): String
    abstract fun pageUpper(n: Int): String

    // Sekmeler
    abstract val tabLibrary: String
    abstract val tabListen: String
    abstract val tabSearch: String
    abstract val tabSettings: String

    // Hoş geldin
    abstract val skip: String
    abstract val introTitles: List<String>
    abstract val introTexts: List<String>
    abstract val addFirstPdf: String
    abstract val browseLibrary: String

    // Kütüphane
    abstract val myLibrary: String
    abstract val search: String
    abstract val continueReading: String
    abstract fun filterAll(n: Int): String
    abstract val filterReading: String
    abstract val filterAudio: String
    abstract val filterFinished: String
    abstract val sortRecent: String
    abstract val sortTitle: String
    abstract val sortAdded: String
    abstract val sortRecentShort: String
    abstract val sortTitleShort: String
    abstract val sortAddedShort: String
    abstract val changeView: String
    abstract val libraryEmptyTitle: String
    abstract val libraryEmptyText: String
    abstract val addPdf: String
    abstract val noBooksInFilter: String
    abstract val read: String
    abstract val listen: String
    abstract val markFinished: String
    abstract val markUnread: String
    abstract val badgeFinished: String
    abstract val badgeNew: String
    abstract fun pagesCount(n: Int): String
    abstract val removeBookTitle: String
    abstract fun removeBookText(title: String): String

    // Detay
    abstract val rename: String
    abstract val startOver: String
    abstract val bookTitle: String
    abstract val statPages: String
    abstract val statListenTime: String
    abstract val statCompleted: String
    abstract val statFinished: String
    abstract val noTextWarning: String
    abstract val continueBtn: String
    abstract val startBtn: String
    abstract val listenBtn: String
    abstract val bookmarks: String
    abstract fun bookmarksN(n: Int): String
    abstract val notes: String
    abstract fun notesN(n: Int): String
    abstract val chapters: String
    abstract val all: String
    abstract val noOutline: String
    abstract val now: String
    abstract val readDone: String

    // Okuyucu
    abstract val contents: String
    abstract val addBookmark: String
    abstract val removeBookmark: String
    abstract val addNoteHere: String
    abstract val goToPage: String
    abstract val goToPageEllipsis: String
    abstract val go: String
    abstract val switchToText: String
    abstract val switchToPdf: String
    abstract val pdfOpenFailed: String
    abstract fun noteFor(page: Int): String
    abstract val notePlaceholder: String
    abstract val noteAdded: String
    abstract val listenFromHere: String
    abstract fun playingPage(p: Int): String
    abstract fun pausedPage(p: Int): String
    abstract fun sentenceOf(i: Int, n: Int): String
    abstract val readAloud: String
    abstract val startReadAloud: String
    abstract val back15: String
    abstract val forward30: String
    abstract val imageOnlyPage: String

    // Okuma ayarları
    abstract val appearance: String
    abstract val theme: String
    abstract val themeLight: String
    abstract val themeSepia: String
    abstract val themeGray: String
    abstract val themeDark: String
    abstract val display: String
    abstract val originalPdf: String
    abstract val text: String
    abstract val textSize: String
    abstract val font: String
    abstract val lineSpacing: String
    abstract val lineTight: String
    abstract val lineNormal: String
    abstract val lineWide: String
    abstract fun zoom(p: Int): String
    abstract val zoomHint: String
    abstract val pageLayout: String
    abstract val layoutPaged: String
    abstract val layoutScroll: String
    abstract val brightness: String
    abstract val useSystemBrightness: String
    abstract val highlightSentence: String
    abstract val highlightSentenceSub: String
    abstract val keepScreenOn: String
    abstract val keepScreenOnSub: String
    abstract val readingSection: String
    abstract val readHeaders: String
    abstract val readHeadersSub: String
    abstract val focusArea: String
    abstract val focusAreaOff: String
    abstract val focusAreaOn: String
    abstract val focusAreaDraw: String
    abstract val focusAreaRedraw: String
    abstract val focusAreaRemove: String
    abstract val focusAreaHint: String
    abstract val focusAreaSaved: String
    abstract val focusAreaRemoved: String
    abstract val focusAreaTooSmall: String
    abstract val focusAreaPdfOnly: String
    abstract val focusAreaWhere: String
    abstract val textSizeNames: List<String>

    // Oynatıcı
    abstract val nowReadingAloud: String
    abstract val minimize: String
    abstract val backToText: String
    abstract val prevPage: String
    abstract val nextPage: String
    abstract val speed: String
    abstract val readingSpeed: String
    abstract val sleep: String
    abstract val sleepTimer: String
    abstract val endOfPage: String
    abstract val voice: String
    abstract val defaultVoice: String
    abstract val bookmark: String
    abstract val bookmarked: String
    abstract val off: String
    abstract fun minutesLong(m: Int): String
    abstract val oneHour: String
    abstract val atEndOfThisPage: String
    abstract val pickBookToListen: String
    abstract val nothingToListenTitle: String
    abstract val nothingToListenText: String
    abstract val noTextOnPage: String
    abstract val bookFinished: String
    abstract val sleepStopped: String
    abstract val voiceOnDevice: String
    abstract val voiceOnline: String
    abstract val voiceEnhanced: String
    abstract fun voiceN(lang: String, n: Int, kind: String): String

    // İçindekiler
    abstract val noOutlinePickRange: String
    abstract fun pageRange(a: Int, b: Int): String
    abstract fun nowAt(p: Int): String
    abstract val nowSuffix: String
    abstract val noBookmarksTitle: String
    abstract val noBookmarksText: String
    abstract val listenHere: String
    abstract val noNotesTitle: String
    abstract val noNotesText: String
    abstract val addNote: String
    abstract val editNote: String

    // Arama
    abstract val searchHint: String
    abstract val searchEmptyTitle: String
    abstract val searchEmptyText: String
    abstract val recentSearches: String
    abstract fun inText(n: Int, more: Boolean): String
    abstract fun inTitles(n: Int): String
    abstract fun inNotes(n: Int): String
    abstract val noTextResults: String
    abstract val noTitleResults: String
    abstract val noNoteResults: String
    abstract fun bookPage(title: String, p: Int): String

    // İçe aktarma
    abstract val chooseFile: String
    abstract val chooseFileSub: String
    abstract val elsewhere: String
    abstract val cloudDrives: String
    abstract val cloudDrivesSub: String
    abstract val fromLink: String
    abstract val fromLinkSub: String
    abstract val download: String
    abstract val uploading: String
    abstract val stop: String
    abstract val prepareAudio: String
    abstract val prepareAudioSub: String
    abstract val opening: String
    abstract val openFailed: String
    abstract val extracting: String
    abstract fun extractingPages(d: Int, t: Int): String
    abstract fun addedToLibrary(title: String): String
    abstract val enterValidUrl: String
    abstract val downloading: String
    abstract val downloadFailed: String

    // Ayarlar
    abstract val settings: String
    abstract val reader: String
    abstract fun weekStat(d: String): String
    abstract val weekNone: String
    abstract val sectionAudio: String
    abstract val sectionAppearance: String
    abstract val sectionReading: String
    abstract val sectionStorage: String
    abstract val sectionAbout: String
    abstract val language: String
    abstract val langSystem: String
    abstract val dayNight: String
    abstract val modeSystem: String
    abstract val modeDay: String
    abstract val modeNight: String
    abstract val readerTheme: String
    abstract val textSizeInTextView: String
    abstract val ocrScanned: String
    abstract val ocrScannedSub: String
    abstract val booksLabel: String
    abstract fun booksSize(n: Int, size: String): String
    abstract val textCache: String
    abstract val textCacheSub: String
    abstract val clearCacheTitle: String
    abstract val clearCacheText: String
    abstract val cacheCleared: String
    abstract val deleteAll: String
    abstract val deleteAllText: String
    abstract val deleteAllConfirm: String
    abstract val allDeleted: String
    abstract val version: String
    abstract val contact: String
    abstract val yourName: String
    abstract val namePlaceholder: String
    abstract val reader0: String
    abstract val defaultVoiceSetting: String

    // İndirilebilir sesler
    abstract val voiceLibrary: String
    abstract val voiceLibrarySub: String
    abstract val voiceLibraryNote: String
    abstract val voiceDownload: String
    abstract val voiceDownloading: String
    abstract val installed: String
    abstract val voiceDownloadFailed: String
    abstract val deleteVoiceTitle: String
    abstract fun deleteVoiceText(name: String): String
    abstract val downloadedVoice: String
    abstract val voicePreparing: String
    abstract val voiceLoadFailed: String
    abstract val voiceTryIt: String
    abstract val useVoice: String
    abstract val inUse: String
    abstract val voiceSample: String
    abstract val langTurkish: String
    abstract val langEnglish: String
    abstract fun voiceDesc(engine: String): String
    abstract fun installedCount(n: Int): String

    // Çeviri
    abstract val sectionTranslate: String
    abstract val translateReadAloud: String
    abstract val translateReadAloudSub: String
    abstract val sourceLanguage: String
    abstract val targetLanguage: String
    abstract val autoDetect: String
    abstract fun appLanguageOption(name: String): String
    abstract val translateNote: String
    abstract val translateNoSource: String
    abstract fun translateModelDownloading(lang: String): String
    abstract val translateModelFailed: String

    // Bildirim
    abstract val notifChannel: String
    abstract val notifChannelDesc: String
}

object Tr : Strings() {
    override val code = "tr"
    override val ttsLanguage = "tr-TR"

    override val sectionTranslate = "Çeviri"
    override val translateReadAloud = "Çevirerek seslendir"
    override val translateReadAloudSub = "Kitap başka dildeyse cümleleri çevirip seçtiğiniz dilde okur"
    override val sourceLanguage = "Kaynak dil (kitap)"
    override val targetLanguage = "Hedef dil"
    override val autoDetect = "Otomatik algıla"
    override fun appLanguageOption(name: String) = "Uygulama dili ($name)"
    override val translateNote = "Çeviri telefonda yapılır (Google ML Kit). Her dilin modeli ilk kullanımda bir kez indirilir (yaklaşık 30 MB), sonra internetsiz çalışır. Makine çevirisi hatalı olabilir."
    override val translateNoSource = "Kaynak dil algılanamadı, asıl metin okunuyor"
    override fun translateModelDownloading(lang: String) = "$lang çeviri modeli indiriliyor…"
    override val translateModelFailed = "Çeviri modeli indirilemedi, asıl metin okunuyor."

    override val voiceLibrary = "Ses kütüphanesi"
    override val voiceLibrarySub = "Daha doğal okuma için indirilebilir sesler"
    override val voiceLibraryNote = "Sesler bir kez indirilir, sonra internetsiz çalışır. Telefonun hızına göre cümle başında kısa bir bekleme olabilir."
    override val voiceDownload = "İndir"
    override val voiceDownloading = "İndiriliyor"
    override val installed = "Yüklü"
    override val voiceDownloadFailed = "İndirilemedi. İnternet bağlantınızı kontrol edip yeniden deneyin."
    override val deleteVoiceTitle = "Ses silinsin mi?"
    override fun deleteVoiceText(name: String) = "$name telefondan silinecek. İstediğiniz zaman yeniden indirebilirsiniz."
    override val downloadedVoice = "indirilen ses"
    override val voicePreparing = "Ses hazırlanıyor…"
    override val voiceLoadFailed = "Ses açılamadı, telefonun sesiyle devam ediliyor."
    override val voiceTryIt = "Dinle"
    override val useVoice = "Kullan"
    override val inUse = "Kullanılıyor"
    override val voiceSample = "Merhaba! Kitabınızı bu sesle okuyabilirim."
    override val langTurkish = "Türkçe"
    override val langEnglish = "İngilizce"
    override fun voiceDesc(engine: String) = when (engine) {
        "piper" -> "Piper · açık kaynak, hızlı"
        "ema" -> "EMA Lightning · Türkçe, 48 kHz"
        "antalia" -> "Antalia Mini · Türkçe, 48 kHz"
        else -> engine
    }
    override fun installedCount(n: Int) = if (n == 0) "Yüklü ses yok" else "$n ses yüklü"
    override val close = "Kapat"
    override val save = "Kaydet"
    override val cancel = "Vazgeç"
    override val back = "Geri"
    override val more = "Diğer seçenekler"
    override val share = "Paylaş"
    override val remove = "Kaldır"
    override val done = "Bitti"
    override val edit = "Düzenle"
    override val delete = "Sil"
    override val clear = "Temizle"
    override val play = "Oynat"
    override val pause = "Duraklat"
    override val today = "Bugün"
    override val yesterday = "Dün"
    override fun daysAgo(n: Int) = "$n gün önce"
    override fun weeksAgo(n: Int) = "$n hafta önce"
    override fun monthsAgo(n: Int) = "$n ay önce"
    override fun hoursMinutes(h: Int, m: Int) = "$h sa $m dk"
    override fun hours(h: Int) = "$h sa"
    override fun minutes(m: Int) = "$m dk"
    override fun pageOf(page: Int, total: Int) = "Sayfa $page / $total"
    override fun page(n: Int) = "Sayfa $n"
    override fun pageUpper(n: Int) = "SAYFA $n"

    override val tabLibrary = "Kütüphane"
    override val tabListen = "Dinle"
    override val tabSearch = "Ara"
    override val tabSettings = "Ayarlar"

    override val skip = "Atla"
    override val introTitles = listOf("Kitaplarını oku.\nYorulunca dinle.", "Metni takip et,\nyerini kaybetme.", "Her şey cebinde,\nçevrim dışı.")
    override val introTexts = listOf(
        "Kitaplarını tek yerde topla, kaldığın satırdan sesli okumaya geç. İlerlemen iki modda da aynı yerde kalır.",
        "Sesli okurken okunan cümle ekranda vurgulanır. Hızı, sesi ve uyku zamanlayıcısını sen seçersin.",
        "Yer imi ve not ekle, kitap içinde ara. Taranmış sayfalar bile metin tanıma ile okunur.",
    )
    override val addFirstPdf = "İlk kitabını ekle"
    override val browseLibrary = "Kütüphaneye göz at"

    override val myLibrary = "Kütüphanem"
    override val search = "Ara"
    override val continueReading = "KALDIĞIN YER"
    override fun filterAll(n: Int) = "Tümü · $n"
    override val filterReading = "Okunuyor"
    override val filterAudio = "Sesli"
    override val filterFinished = "Biten"
    override val sortRecent = "Son açılana göre"
    override val sortTitle = "Ada göre"
    override val sortAdded = "Eklenme tarihine göre"
    override val sortRecentShort = "Son açılan"
    override val sortTitleShort = "Ad"
    override val sortAddedShort = "Eklenme tarihi"
    override val changeView = "Görünümü değiştir"
    override val libraryEmptyTitle = "Kütüphanen boş"
    override val libraryEmptyText = "Bir kitap ekle (PDF, EPUB, MOBI, FB2, TXT…); okuyabilir, sesli dinleyebilir, içinde arama yapabilirsin."
    override val addPdf = "Kitap ekle"
    override val noBooksInFilter = "Bu filtrede kitap yok."
    override val read = "Oku"
    override val listen = "Dinle"
    override val markFinished = "Bitti olarak işaretle"
    override val markUnread = "Okunmadı olarak işaretle"
    override val badgeFinished = "Bitti"
    override val badgeNew = "Yeni"
    override fun pagesCount(n: Int) = "$n sayfa"
    override val removeBookTitle = "Kitabı kaldır"
    override fun removeBookText(title: String) = "“$title” ve yer imleri, notları cihazdan silinecek."

    override val rename = "Adı düzenle"
    override val startOver = "Baştan başla"
    override val bookTitle = "Kitap adı"
    override val statPages = "sayfa"
    override val statListenTime = "dinleme süresi"
    override val statCompleted = "tamamlandı"
    override val statFinished = "Bitti"
    override val noTextWarning = "Bu kitapta okunabilir metin bulunamadı. Sesli dinleme ve arama için Ayarlar'dan metin tanımayı (OCR) açıp kitabı yeniden ekleyebilirsin."
    override val continueBtn = "Okumaya devam"
    override val startBtn = "Okumaya başla"
    override val listenBtn = "Sesli dinle"
    override val bookmarks = "Yer imleri"
    override fun bookmarksN(n: Int) = "Yer imi · $n"
    override val notes = "Notlar"
    override fun notesN(n: Int) = "Notlar · $n"
    override val chapters = "Bölümler"
    override val all = "Tümü"
    override val noOutline = "Bu kitapta içindekiler tablosu yok. Sayfalara İçindekiler ekranından gidebilirsin."
    override val now = "Şimdi"
    override val readDone = "Okundu"

    override val contents = "İçindekiler"
    override val addBookmark = "Yer imi ekle"
    override val removeBookmark = "Yer imini kaldır"
    override val addNoteHere = "Bu sayfaya not ekle"
    override val goToPage = "Sayfaya git"
    override val goToPageEllipsis = "Sayfaya git…"
    override val go = "Git"
    override val switchToText = "Metin görünümüne geç"
    override val switchToPdf = "PDF görünümüne geç"
    override val pdfOpenFailed = "Kitap açılamadı."
    override fun noteFor(page: Int) = "Sayfa $page için not"
    override val notePlaceholder = "Notunu yaz…"
    override val noteAdded = "Not eklendi"
    override val listenFromHere = "Bu sayfadan dinle"
    override fun playingPage(p: Int) = "Okunuyor · sayfa $p"
    override fun pausedPage(p: Int) = "Duraklatıldı · sayfa $p"
    override fun sentenceOf(i: Int, n: Int) = "Cümle $i / $n"
    override val readAloud = "Sesli okuma"
    override val startReadAloud = "Sesli okumayı başlat"
    override val back15 = "15 saniye geri"
    override val forward30 = "30 saniye ileri"
    override val imageOnlyPage = "Bu sayfada metin yok (görsel sayfa)."

    override val appearance = "Görünüm"
    override val theme = "Tema"
    override val themeLight = "Açık"
    override val themeSepia = "Sepya"
    override val themeGray = "Gri"
    override val themeDark = "Koyu"
    override val display = "Gösterim"
    override val originalPdf = "Özgün PDF"
    override val text = "Metin"
    override val textSize = "Yazı boyutu"
    override val font = "Yazı tipi"
    override val lineSpacing = "Satır aralığı"
    override val lineTight = "Sık"
    override val lineNormal = "Orta"
    override val lineWide = "Geniş"
    override fun zoom(p: Int) = "Yakınlaştırma · %$p"
    override val zoomHint = "İpucu: sayfaya çift dokunarak da yakınlaştırabilirsin."
    override val pageLayout = "Sayfa düzeni"
    override val layoutPaged = "Sayfa"
    override val layoutScroll = "Kaydır"
    override val brightness = "Parlaklık"
    override val useSystemBrightness = "Sistem parlaklığını kullan"
    override val highlightSentence = "Okunan cümleyi vurgula"
    override val highlightSentenceSub = "Sesli dinlerken metin görünümünde takip et"
    override val keepScreenOn = "Ekran açık kalsın"
    override val keepScreenOnSub = "Okurken ekran kararmaz"
    override val readingSection = "Sesli okuma"
    override val readHeaders = "Üst ve alt bilgileri oku"
    override val readHeadersSub = "Kapalıyken sayfa numaraları ve kenarlarda tekrar eden başlıklar atlanır"
    override val focusArea = "Odak Alanı"
    override val focusAreaOff = "Kapalı: sayfanın tamamı okunur"
    override val focusAreaOn = "Açık: her sayfada yalnızca çizdiğin alan okunur"
    override val focusAreaDraw = "Alan çiz"
    override val focusAreaRedraw = "Yeniden çiz"
    override val focusAreaRemove = "Kaldır"
    override val focusAreaHint = "Okunmasını istediğin bölümü parmağınla dikdörtgen olarak çiz. Köşelerinden tutup boyutunu, ortasından tutup yerini değiştirebilirsin. Bu kitapta her sayfada yalnızca bu alan okunur."
    override val focusAreaSaved = "Odak Alanı bu kitap için kaydedildi"
    override val focusAreaRemoved = "Odak Alanı kaldırıldı"
    override val focusAreaTooSmall = "Alan çok küçük, biraz daha büyük çiz"
    override val focusAreaPdfOnly = "Odak Alanı yalnızca PDF kitaplarda çizilir"
    override val focusAreaWhere = "Her sayfada yalnızca seçtiğin bölüm okunur. Kitabı aç, Aa › Odak Alanı › Alan çiz. Her kitap için ayrı kaydedilir."
    override val textSizeNames = listOf("En küçük", "Küçük", "Orta-küçük", "Orta", "Orta-büyük", "Büyük", "En büyük")

    override val nowReadingAloud = "SESLİ OKUNUYOR"
    override val minimize = "Küçült"
    override val backToText = "Metne dön"
    override val prevPage = "Önceki sayfa"
    override val nextPage = "Sonraki sayfa"
    override val speed = "Hız"
    override val readingSpeed = "Okuma hızı"
    override val sleep = "Uyku"
    override val sleepTimer = "Uyku zamanlayıcı"
    override val endOfPage = "Sayfa sonu"
    override val voice = "Ses"
    override val defaultVoice = "Varsayılan ses"
    override val bookmark = "İşaretle"
    override val bookmarked = "İşaretli"
    override val off = "Kapalı"
    override fun minutesLong(m: Int) = "$m dakika"
    override val oneHour = "1 saat"
    override val atEndOfThisPage = "Bu sayfanın sonunda"
    override val pickBookToListen = "Bir kitap seç, kaldığın yerden okumaya başlasın."
    override val nothingToListenTitle = "Dinlenecek kitap yok"
    override val nothingToListenText = "Önce kütüphanene bir kitap ekle, sonra buradan sesli dinlemeye başla."
    override val noTextOnPage = "Bu sayfada okunacak metin yok."
    override val bookFinished = "Kitap bitti"
    override val sleepStopped = "Uyku zamanlayıcı okumayı durdurdu"
    override val voiceOnDevice = "cihazda"
    override val voiceOnline = "çevrim içi"
    override val voiceEnhanced = "gelişmiş"
    override fun voiceN(lang: String, n: Int, kind: String) = "$lang · Ses $n ($kind)"

    override val noOutlinePickRange = "Bu kitapta içindekiler tablosu yok. Bir sayfa aralığı seç:"
    override fun pageRange(a: Int, b: Int) = "Sayfa $a – $b"
    override fun nowAt(p: Int) = "şu an · $p"
    override val nowSuffix = "şu an"
    override val noBookmarksTitle = "Yer imi yok"
    override val noBookmarksText = "Okurken üst çubuktaki yer imi düğmesiyle sayfa işaretleyebilirsin."
    override val listenHere = "Buradan dinle"
    override val noNotesTitle = "Not yok"
    override val noNotesText = "Okuyucuda ⋮ menüsünden ya da buradan sayfaya not ekleyebilirsin."
    override val addNote = "Not ekle"
    override val editNote = "Notu düzenle"

    override val searchHint = "Kitap, yazar veya metin içinde ara"
    override val searchEmptyTitle = "Kitaplarında ara"
    override val searchEmptyText = "Tüm kitapların metni içinde arama yapılır. Sonuca dokununca o sayfa açılır."
    override val recentSearches = "Son aramalar"
    override fun inText(n: Int, more: Boolean) = "Metin içinde · $n${if (more) "+" else ""}"
    override fun inTitles(n: Int) = "Başlıklar · $n"
    override fun inNotes(n: Int) = "Notlar · $n"
    override val noTextResults = "Metin içinde sonuç yok."
    override val noTitleResults = "Başlıkta sonuç yok."
    override val noNoteResults = "Notlarda sonuç yok."
    override fun bookPage(title: String, p: Int) = "$title · sayfa $p"

    override val chooseFile = "Dosya seç"
    override val chooseFileSub = "PDF, EPUB, MOBI, AZW3, FB2, DOCX, ODT, RTF, HTML, TXT · birden fazla seçebilirsin"
    override val elsewhere = "Başka bir yerden"
    override val cloudDrives = "Bulut sürücüleri"
    override val cloudDrivesSub = "Google Drive, iCloud Drive, OneDrive…"
    override val fromLink = "Bağlantıdan ekle"
    override val fromLinkSub = "Herkese açık bir kitap adresi (PDF, EPUB …)"
    override val download = "İndir"
    override val uploading = "Yükleniyor"
    override val stop = "Durdur"
    override val prepareAudio = "Sesli okumaya hazırla"
    override val prepareAudioSub = "Taranmış sayfalarda metin tanıma (OCR) uygular"
    override val opening = "Açılıyor…"
    override val openFailed = "Açılamadı: desteklenmeyen, şifreli (DRM) veya bozuk dosya"
    override val extracting = "Metin ayıklanıyor"
    override fun extractingPages(d: Int, t: Int) = "Metin ayıklanıyor · $d / $t sayfa"
    override fun addedToLibrary(title: String) = "“$title” kütüphaneye eklendi"
    override val enterValidUrl = "Geçerli bir adres girin (https://…)"
    override val downloading = "İndiriliyor…"
    override val downloadFailed = "İndirilemedi: adres bir kitap dosyası döndürmedi"

    override val settings = "Ayarlar"
    override val reader = "Okur"
    override fun weekStat(d: String) = "Bu hafta $d okudun ve dinledin"
    override val weekNone = "Bu hafta henüz okumadın"
    override val sectionAudio = "Sesli okuma"
    override val sectionAppearance = "Görünüm ve dil"
    override val sectionReading = "Okuma"
    override val sectionStorage = "İçe aktarma ve depolama"
    override val sectionAbout = "Hakkında"
    override val language = "Dil"
    override val langSystem = "Telefon dili"
    override val dayNight = "Gündüz / gece modu"
    override val modeSystem = "Telefon ayarı"
    override val modeDay = "Gündüz"
    override val modeNight = "Gece"
    override val readerTheme = "Okuyucu teması"
    override val textSizeInTextView = "Metin görünümünde yazı boyutu"
    override val ocrScanned = "Taranmış sayfalarda OCR"
    override val ocrScannedSub = "Görüntü sayfalardaki yazıyı tanır"
    override val booksLabel = "Kitaplar"
    override fun booksSize(n: Int, size: String) = "$n kitap · $size"
    override val textCache = "Metin önbelleği"
    override val textCacheSub = "Arama ve sesli okuma için"
    override val clearCacheTitle = "Metin önbelleğini temizle"
    override val clearCacheText = "Arama ve sesli okuma için çıkarılan metinler silinir; kitaplar yeniden açıldıkça tekrar oluşturulur."
    override val cacheCleared = "Metin önbelleği temizlendi"
    override val deleteAll = "Tüm verileri sil"
    override val deleteAllText = "Tüm kitaplar, yer imleri, notlar ve ayarlar bu cihazdan kalıcı olarak silinir. Bu işlem geri alınamaz."
    override val deleteAllConfirm = "Hepsini sil"
    override val allDeleted = "Tüm veriler silindi"
    override val version = "Sürüm"
    override val contact = "İletişim"
    override val yourName = "Adın"
    override val namePlaceholder = "Ad Soyad"
    override val reader0 = "Okur"
    override val defaultVoiceSetting = "Varsayılan ses"

    override val notifChannel = "Sesli okuma"
    override val notifChannelDesc = "Okuma sürerken gösterilir"
}

object En : Strings() {
    override val code = "en"
    override val ttsLanguage = "en-US"

    override val sectionTranslate = "Translation"
    override val translateReadAloud = "Translate while reading aloud"
    override val translateReadAloudSub = "If the book is in another language, sentences are translated and read in your chosen language"
    override val sourceLanguage = "Source language (book)"
    override val targetLanguage = "Target language"
    override val autoDetect = "Detect automatically"
    override fun appLanguageOption(name: String) = "App language ($name)"
    override val translateNote = "Translation runs on your phone (Google ML Kit). Each language model is downloaded once on first use (about 30 MB) and then works offline. Machine translation can contain mistakes."
    override val translateNoSource = "Couldn't detect the source language, reading the original text"
    override fun translateModelDownloading(lang: String) = "Downloading the $lang translation model…"
    override val translateModelFailed = "The translation model couldn't be downloaded; reading the original text."

    override val voiceLibrary = "Voice library"
    override val voiceLibrarySub = "Downloadable voices for more natural reading"
    override val voiceLibraryNote = "Voices are downloaded once and then work offline. Depending on your phone, there may be a short pause before each sentence."
    override val voiceDownload = "Download"
    override val voiceDownloading = "Downloading"
    override val installed = "Installed"
    override val voiceDownloadFailed = "Download failed. Check your internet connection and try again."
    override val deleteVoiceTitle = "Delete voice?"
    override fun deleteVoiceText(name: String) = "$name will be removed from your phone. You can download it again any time."
    override val downloadedVoice = "downloaded voice"
    override val voicePreparing = "Preparing voice…"
    override val voiceLoadFailed = "The voice could not be opened; continuing with the phone's voice."
    override val voiceTryIt = "Listen"
    override val useVoice = "Use"
    override val inUse = "In use"
    override val voiceSample = "Hello! I can read your book in this voice."
    override val langTurkish = "Turkish"
    override val langEnglish = "English"
    override fun voiceDesc(engine: String) = when (engine) {
        "piper" -> "Piper · open source, fast"
        "ema" -> "EMA Lightning · Turkish, 48 kHz"
        "antalia" -> "Antalia Mini · Turkish, 48 kHz"
        else -> engine
    }
    override fun installedCount(n: Int) = if (n == 0) "No voices installed" else "$n installed"
    override val close = "Close"
    override val save = "Save"
    override val cancel = "Cancel"
    override val back = "Back"
    override val more = "More options"
    override val share = "Share"
    override val remove = "Remove"
    override val done = "Done"
    override val edit = "Edit"
    override val delete = "Delete"
    override val clear = "Clear"
    override val play = "Play"
    override val pause = "Pause"
    override val today = "Today"
    override val yesterday = "Yesterday"
    override fun daysAgo(n: Int) = "$n days ago"
    override fun weeksAgo(n: Int) = if (n == 1) "1 week ago" else "$n weeks ago"
    override fun monthsAgo(n: Int) = if (n == 1) "1 month ago" else "$n months ago"
    override fun hoursMinutes(h: Int, m: Int) = "$h h $m min"
    override fun hours(h: Int) = "$h h"
    override fun minutes(m: Int) = "$m min"
    override fun pageOf(page: Int, total: Int) = "Page $page of $total"
    override fun page(n: Int) = "Page $n"
    override fun pageUpper(n: Int) = "PAGE $n"

    override val tabLibrary = "Library"
    override val tabListen = "Listen"
    override val tabSearch = "Search"
    override val tabSettings = "Settings"

    override val skip = "Skip"
    override val introTitles = listOf("Read your books.\nListen when tired.", "Follow the text,\nnever lose your place.", "All in your pocket,\nworks offline.")
    override val introTexts = listOf(
        "Keep your books in one place and switch to listening from the line you stopped at. Your progress stays in sync in both modes.",
        "While listening, the sentence being read is highlighted. You choose the speed, the voice and the sleep timer.",
        "Add bookmarks and notes, search inside books. Even scanned pages are read with text recognition.",
    )
    override val addFirstPdf = "Add your first book"
    override val browseLibrary = "Browse the library"

    override val myLibrary = "My Library"
    override val search = "Search"
    override val continueReading = "CONTINUE READING"
    override fun filterAll(n: Int) = "All · $n"
    override val filterReading = "Reading"
    override val filterAudio = "Listened"
    override val filterFinished = "Finished"
    override val sortRecent = "Recently opened"
    override val sortTitle = "By title"
    override val sortAdded = "By date added"
    override val sortRecentShort = "Recently opened"
    override val sortTitleShort = "Title"
    override val sortAddedShort = "Date added"
    override val changeView = "Change view"
    override val libraryEmptyTitle = "Your library is empty"
    override val libraryEmptyText = "Add a book (PDF, EPUB, MOBI, FB2, TXT…) to read it, listen to it and search inside it."
    override val addPdf = "Add book"
    override val noBooksInFilter = "No books in this filter."
    override val read = "Read"
    override val listen = "Listen"
    override val markFinished = "Mark as finished"
    override val markUnread = "Mark as unread"
    override val badgeFinished = "Done"
    override val badgeNew = "New"
    override fun pagesCount(n: Int) = "$n pages"
    override val removeBookTitle = "Remove book"
    override fun removeBookText(title: String) = "“$title” and its bookmarks and notes will be deleted from this device."

    override val rename = "Rename"
    override val startOver = "Start over"
    override val bookTitle = "Book title"
    override val statPages = "pages"
    override val statListenTime = "listening time"
    override val statCompleted = "completed"
    override val statFinished = "Done"
    override val noTextWarning = "No readable text was found in this book. To listen and search, turn on text recognition (OCR) in Settings and add the book again."
    override val continueBtn = "Continue"
    override val startBtn = "Start reading"
    override val listenBtn = "Listen"
    override val bookmarks = "Bookmarks"
    override fun bookmarksN(n: Int) = "Bookmarks · $n"
    override val notes = "Notes"
    override fun notesN(n: Int) = "Notes · $n"
    override val chapters = "Chapters"
    override val all = "All"
    override val noOutline = "This book has no table of contents. You can jump to pages from the Contents screen."
    override val now = "Now"
    override val readDone = "Read"

    override val contents = "Contents"
    override val addBookmark = "Add bookmark"
    override val removeBookmark = "Remove bookmark"
    override val addNoteHere = "Add a note to this page"
    override val goToPage = "Go to page"
    override val goToPageEllipsis = "Go to page…"
    override val go = "Go"
    override val switchToText = "Switch to text view"
    override val switchToPdf = "Switch to PDF view"
    override val pdfOpenFailed = "Couldn't open the book."
    override fun noteFor(page: Int) = "Note for page $page"
    override val notePlaceholder = "Write your note…"
    override val noteAdded = "Note added"
    override val listenFromHere = "Listen from this page"
    override fun playingPage(p: Int) = "Playing · page $p"
    override fun pausedPage(p: Int) = "Paused · page $p"
    override fun sentenceOf(i: Int, n: Int) = "Sentence $i of $n"
    override val readAloud = "Read aloud"
    override val startReadAloud = "Start reading aloud"
    override val back15 = "Back 15 seconds"
    override val forward30 = "Forward 30 seconds"
    override val imageOnlyPage = "No text on this page (image page)."

    override val appearance = "Appearance"
    override val theme = "Theme"
    override val themeLight = "Light"
    override val themeSepia = "Sepia"
    override val themeGray = "Gray"
    override val themeDark = "Dark"
    override val display = "Display"
    override val originalPdf = "Original PDF"
    override val text = "Text"
    override val textSize = "Text size"
    override val font = "Font"
    override val lineSpacing = "Line spacing"
    override val lineTight = "Tight"
    override val lineNormal = "Normal"
    override val lineWide = "Wide"
    override fun zoom(p: Int) = "Zoom · $p%"
    override val zoomHint = "Tip: double-tap a page to zoom too."
    override val pageLayout = "Page layout"
    override val layoutPaged = "Pages"
    override val layoutScroll = "Scroll"
    override val brightness = "Brightness"
    override val useSystemBrightness = "Use system brightness"
    override val highlightSentence = "Highlight the spoken sentence"
    override val highlightSentenceSub = "Follow along in text view while listening"
    override val keepScreenOn = "Keep screen on"
    override val keepScreenOnSub = "The screen won't dim while reading"
    override val readingSection = "Read aloud"
    override val readHeaders = "Read headers and footers"
    override val readHeadersSub = "When off, page numbers and repeated titles at the page edges are skipped"
    override val focusArea = "Focus Area"
    override val focusAreaOff = "Off: the whole page is read"
    override val focusAreaOn = "On: only the area you drew is read on every page"
    override val focusAreaDraw = "Draw area"
    override val focusAreaRedraw = "Redraw"
    override val focusAreaRemove = "Remove"
    override val focusAreaHint = "Draw a rectangle with your finger around the part you want read. Drag a corner to resize it or the middle to move it. In this book, only this area is read on every page."
    override val focusAreaSaved = "Focus Area saved for this book"
    override val focusAreaRemoved = "Focus Area removed"
    override val focusAreaTooSmall = "The area is too small, draw a bigger one"
    override val focusAreaPdfOnly = "The Focus Area can be drawn on PDF books"
    override val focusAreaWhere = "Only the part you choose is read on every page. Open a book, then Aa › Focus Area › Draw area. Saved separately for each book."
    override val textSizeNames = listOf("Smallest", "Small", "Medium-small", "Medium", "Medium-large", "Large", "Largest")

    override val nowReadingAloud = "NOW READING ALOUD"
    override val minimize = "Minimize"
    override val backToText = "Back to text"
    override val prevPage = "Previous page"
    override val nextPage = "Next page"
    override val speed = "Speed"
    override val readingSpeed = "Reading speed"
    override val sleep = "Sleep"
    override val sleepTimer = "Sleep timer"
    override val endOfPage = "End of page"
    override val voice = "Voice"
    override val defaultVoice = "Default voice"
    override val bookmark = "Bookmark"
    override val bookmarked = "Bookmarked"
    override val off = "Off"
    override fun minutesLong(m: Int) = "$m minutes"
    override val oneHour = "1 hour"
    override val atEndOfThisPage = "At the end of this page"
    override val pickBookToListen = "Pick a book and it will start reading from where you left off."
    override val nothingToListenTitle = "Nothing to listen to"
    override val nothingToListenText = "Add a book to your library first, then start listening here."
    override val noTextOnPage = "There's no text to read on this page."
    override val bookFinished = "Book finished"
    override val sleepStopped = "Sleep timer stopped playback"
    override val voiceOnDevice = "on device"
    override val voiceOnline = "online"
    override val voiceEnhanced = "enhanced"
    override fun voiceN(lang: String, n: Int, kind: String) = "$lang · Voice $n ($kind)"

    override val noOutlinePickRange = "This book has no table of contents. Pick a page range:"
    override fun pageRange(a: Int, b: Int) = "Pages $a – $b"
    override fun nowAt(p: Int) = "now · $p"
    override val nowSuffix = "now"
    override val noBookmarksTitle = "No bookmarks"
    override val noBookmarksText = "While reading, tap the bookmark button in the top bar to mark a page."
    override val listenHere = "Listen from here"
    override val noNotesTitle = "No notes"
    override val noNotesText = "Add notes to a page from the ⋮ menu in the reader, or from here."
    override val addNote = "Add note"
    override val editNote = "Edit note"

    override val searchHint = "Search books, authors or text"
    override val searchEmptyTitle = "Search your books"
    override val searchEmptyText = "Searches the text of all your books. Tap a result to open that page."
    override val recentSearches = "Recent searches"
    override fun inText(n: Int, more: Boolean) = "In text · $n${if (more) "+" else ""}"
    override fun inTitles(n: Int) = "Titles · $n"
    override fun inNotes(n: Int) = "Notes · $n"
    override val noTextResults = "No results in text."
    override val noTitleResults = "No results in titles."
    override val noNoteResults = "No results in notes."
    override fun bookPage(title: String, p: Int) = "$title · page $p"

    override val chooseFile = "Choose files"
    override val chooseFileSub = "PDF, EPUB, MOBI, AZW3, FB2, DOCX, ODT, RTF, HTML, TXT · you can pick several"
    override val elsewhere = "From somewhere else"
    override val cloudDrives = "Cloud drives"
    override val cloudDrivesSub = "Google Drive, iCloud Drive, OneDrive…"
    override val fromLink = "Add from a link"
    override val fromLinkSub = "A public book address (PDF, EPUB …)"
    override val download = "Download"
    override val uploading = "Importing"
    override val stop = "Stop"
    override val prepareAudio = "Prepare for listening"
    override val prepareAudioSub = "Runs text recognition (OCR) on scanned pages"
    override val opening = "Opening…"
    override val openFailed = "Couldn't open: unsupported, DRM-protected or damaged file"
    override val extracting = "Extracting text"
    override fun extractingPages(d: Int, t: Int) = "Extracting text · page $d of $t"
    override fun addedToLibrary(title: String) = "“$title” was added to your library"
    override val enterValidUrl = "Enter a valid address (https://…)"
    override val downloading = "Downloading…"
    override val downloadFailed = "Download failed: the address didn't return a book file"

    override val settings = "Settings"
    override val reader = "Reader"
    override fun weekStat(d: String) = "You read and listened for $d this week"
    override val weekNone = "No reading yet this week"
    override val sectionAudio = "Read aloud"
    override val sectionAppearance = "Appearance and language"
    override val sectionReading = "Reading"
    override val sectionStorage = "Import and storage"
    override val sectionAbout = "About"
    override val language = "Language"
    override val langSystem = "Phone language"
    override val dayNight = "Day / night mode"
    override val modeSystem = "Phone setting"
    override val modeDay = "Day"
    override val modeNight = "Night"
    override val readerTheme = "Reader theme"
    override val textSizeInTextView = "Text size in text view"
    override val ocrScanned = "OCR for scanned pages"
    override val ocrScannedSub = "Recognizes text in image pages"
    override val booksLabel = "Books"
    override fun booksSize(n: Int, size: String) = "$n books · $size"
    override val textCache = "Text cache"
    override val textCacheSub = "Used for search and read aloud"
    override val clearCacheTitle = "Clear text cache"
    override val clearCacheText = "Extracted text used for search and read aloud will be deleted; it's rebuilt as books are opened again."
    override val cacheCleared = "Text cache cleared"
    override val deleteAll = "Delete all data"
    override val deleteAllText = "All books, bookmarks, notes and settings will be permanently deleted from this device. This can't be undone."
    override val deleteAllConfirm = "Delete everything"
    override val allDeleted = "All data deleted"
    override val version = "Version"
    override val contact = "Contact"
    override val yourName = "Your name"
    override val namePlaceholder = "Full name"
    override val reader0 = "Reader"
    override val defaultVoiceSetting = "Default voice"

    override val notifChannel = "Read aloud"
    override val notifChannelDesc = "Shown while a book is being read aloud"
}

/** Telefon diline göre seçim: Türkçe ise Türkçe, değilse İngilizce. */
fun stringsFor(setting: String, systemLanguage: String): Strings = when (setting) {
    "tr" -> Tr
    "en" -> En
    else -> if (systemLanguage.lowercase().startsWith("tr")) Tr else En
}

/** Bileşen dışındaki kod (bildirimler, oynatıcı mesajları) için geçerli dil. */
object I18n {
    var current: Strings = En
}

val LocalStrings = staticCompositionLocalOf<Strings> { En }

val S: Strings
    @Composable get() = LocalStrings.current
