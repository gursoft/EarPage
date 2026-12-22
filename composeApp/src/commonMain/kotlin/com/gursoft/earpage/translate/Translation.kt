package com.gursoft.earpage.translate

/**
 * Cihaz üzerinde çeviri (Google ML Kit Translation) ve dil algılama.
 * Dil kodları ML Kit'in BCP-47 kısa kodlarıdır: "ja", "tr", "en", "zh", "de" ...
 * Her dilin modeli (~30 MB) ilk kullanımda indirilir, sonra internetsiz çalışır.
 */
interface OnDeviceTranslator {
    /** Metnin dilini tahmin eder; bilinmiyorsa null. */
    suspend fun identify(text: String): String?
    suspend fun isDownloaded(lang: String): Boolean
    /** Dil modelini indirir (varsa hemen döner). */
    suspend fun download(lang: String, wifiOnly: Boolean): Boolean
    suspend fun delete(lang: String): Boolean
    /** Çevirir; hata olursa null. */
    suspend fun translate(text: String, from: String, to: String): String?
}

expect fun createTranslator(): OnDeviceTranslator

/** ML Kit Translation'ın desteklediği diller (ML Kit kodu, Türkçe ad, İngilizce ad). */
object TranslationLanguages {
    data class Lang(val code: String, val tr: String, val en: String)

    val all: List<Lang> = listOf(
        Lang("af", "Afrikaanca", "Afrikaans"), Lang("ar", "Arapça", "Arabic"), Lang("be", "Belarusça", "Belarusian"),
        Lang("bg", "Bulgarca", "Bulgarian"), Lang("bn", "Bengalce", "Bengali"), Lang("ca", "Katalanca", "Catalan"),
        Lang("cs", "Çekçe", "Czech"), Lang("cy", "Galce", "Welsh"), Lang("da", "Danca", "Danish"),
        Lang("de", "Almanca", "German"), Lang("el", "Yunanca", "Greek"), Lang("en", "İngilizce", "English"),
        Lang("eo", "Esperanto", "Esperanto"), Lang("es", "İspanyolca", "Spanish"), Lang("et", "Estonca", "Estonian"),
        Lang("fa", "Farsça", "Persian"), Lang("fi", "Fince", "Finnish"), Lang("fr", "Fransızca", "French"),
        Lang("ga", "İrlandaca", "Irish"), Lang("gl", "Galiçyaca", "Galician"), Lang("gu", "Guceratça", "Gujarati"),
        Lang("he", "İbranice", "Hebrew"), Lang("hi", "Hintçe", "Hindi"), Lang("hr", "Hırvatça", "Croatian"),
        Lang("ht", "Haiti Kreolü", "Haitian Creole"), Lang("hu", "Macarca", "Hungarian"), Lang("id", "Endonezce", "Indonesian"),
        Lang("is", "İzlandaca", "Icelandic"), Lang("it", "İtalyanca", "Italian"), Lang("ja", "Japonca", "Japanese"),
        Lang("ka", "Gürcüce", "Georgian"), Lang("kn", "Kannada", "Kannada"), Lang("ko", "Korece", "Korean"),
        Lang("lt", "Litvanca", "Lithuanian"), Lang("lv", "Letonca", "Latvian"), Lang("mk", "Makedonca", "Macedonian"),
        Lang("mr", "Marathi", "Marathi"), Lang("ms", "Malayca", "Malay"), Lang("mt", "Maltaca", "Maltese"),
        Lang("nl", "Felemenkçe", "Dutch"), Lang("no", "Norveççe", "Norwegian"), Lang("pl", "Lehçe", "Polish"),
        Lang("pt", "Portekizce", "Portuguese"), Lang("ro", "Rumence", "Romanian"), Lang("ru", "Rusça", "Russian"),
        Lang("sk", "Slovakça", "Slovak"), Lang("sl", "Slovence", "Slovenian"), Lang("sq", "Arnavutça", "Albanian"),
        Lang("sv", "İsveççe", "Swedish"), Lang("sw", "Svahili", "Swahili"), Lang("ta", "Tamilce", "Tamil"),
        Lang("te", "Telugu", "Telugu"), Lang("th", "Tayca", "Thai"), Lang("tl", "Tagalogca", "Tagalog"),
        Lang("tr", "Türkçe", "Turkish"), Lang("uk", "Ukraynaca", "Ukrainian"), Lang("ur", "Urduca", "Urdu"),
        Lang("vi", "Vietnamca", "Vietnamese"), Lang("zh", "Çince", "Chinese"),
    )

    private val codes = all.map { it.code }.toSet()

    fun isSupported(code: String?) = code != null && code in codes

    /** "zh-Hans", "ja-JP", "iw" gibi kodları ML Kit koduna indirger. */
    fun normalize(code: String?): String? {
        if (code == null) return null
        val base = code.lowercase().substringBefore('-').substringBefore('_')
        val mapped = when (base) { "iw" -> "he"; "nb", "nn" -> "no"; "fil" -> "tl"; else -> base }
        return mapped.takeIf { it in codes }
    }

    fun name(code: String, turkishUi: Boolean): String =
        all.firstOrNull { it.code == code }?.let { if (turkishUi) it.tr else it.en } ?: code

    /** Seslendirme motoru için BCP-47 yerel ayarı. */
    fun ttsLocale(code: String): String = when (code) {
        "tr" -> "tr-TR"; "en" -> "en-US"; "ja" -> "ja-JP"; "zh" -> "zh-CN"; "ko" -> "ko-KR"; "de" -> "de-DE"
        "fr" -> "fr-FR"; "es" -> "es-ES"; "it" -> "it-IT"; "pt" -> "pt-BR"; "ru" -> "ru-RU"; "ar" -> "ar-SA"
        "nl" -> "nl-NL"; "pl" -> "pl-PL"; "sv" -> "sv-SE"; "uk" -> "uk-UA"; "el" -> "el-GR"; "he" -> "he-IL"
        "hi" -> "hi-IN"; "id" -> "id-ID"; "th" -> "th-TH"; "vi" -> "vi-VN"; "no" -> "nb-NO"; "da" -> "da-DK"
        "fi" -> "fi-FI"; "cs" -> "cs-CZ"; "hu" -> "hu-HU"; "ro" -> "ro-RO"; "fa" -> "fa-IR"; "bg" -> "bg-BG"
        else -> code
    }
}
