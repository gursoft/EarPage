# EarPage — PDF okuma ve sesli dinleme (Android + iOS)

Kotlin Multiplatform + Compose Multiplatform ile tek kod tabanı. Arayüz ve uygulama mantığı `composeApp/src/commonMain` içinde ortaktır; platforma özel kısımlar:

| İş | Android (`androidMain`) | iOS (`iosApp/iosApp/NativeBridge.swift`) |
|---|---|---|
| PDF sayfa çizimi | `PdfRenderer` | PDFKit / CoreGraphics |
| Metin çıkarma, içindekiler | PdfBox-Android | PDFKit |
| OCR (taranmış sayfa) | ML Kit Text Recognition | Vision |
| Sesli okuma | `TextToSpeech` + ön plan hizmeti (bildirimden kontrol) | `AVSpeechSynthesizer` + kilit ekranı kontrolleri |
| Dosya seçme | Storage Access Framework (Drive dahil) | `UIDocumentPicker` (iCloud, Drive dahil) |
| "Birlikte aç" ile PDF alma | VIEW / SEND intent | `CFBundleDocumentTypes` + `onOpenURL` |

Paket / Bundle ID: `com.gursoft.earpage`

## Dil ve görünüm

- **İki dil:** Türkçe ve İngilizce. Telefon dili Türkçe ise uygulama Türkçe, diğer tüm dillerde İngilizce açılır. Ayarlar › Görünüm ve dil › Dil'den elle değiştirilebilir. Tüm metinler `i18n/Strings.kt` içindedir (yeni dil eklemek için `Strings`'ten bir nesne türetin).
- **Gündüz / gece modu:** Telefon ayarını izler ya da Ayarlar'dan Gündüz / Gece seçilir.
- **Renkler logodan alınmıştır:** mor (#6A2FC0 / #B794F6), turuncu ayraç (#F5A33A), krem sayfa ve lavanta tonları. Oynatıcı ekranı her zaman logonun koyu mor zemininde.
- Uygulama simgesi ve tanıtım ekranındaki logo: `composeApp/src/commonMain/composeResources/drawable/logo.png`, Android `mipmap-*/ic_launcher_foreground.png`, iOS `Assets.xcassets/AppIcon.appiconset`.
- Sesli okuma, ses seçilmemişse arayüz dilindeki varsayılan sesi kullanır (Türkçe: tr-TR, İngilizce: en-US).

## Özellikler

- **Hoş geldin** ekranı (3 adımlı tanıtım)
- **Kütüphane**: kaldığın yer kartı, Tümü / Okunuyor / Sesli / Biten filtreleri, sıralama, ızgara/liste görünümü, uzun basınca menü
- **Kitap detayı**: istatistikler, tahmini dinleme süresi, bölüm önizlemesi, paylaş, yer imleri, notlar, kaldır, ad değiştirme
- **PDF okuyucu**: sayfa sayfa ya da kaydırarak okuma, çift dokunarak yakınlaştırma, sayfa kaydırıcısı, yer imi, not, sayfaya gitme
- **Metin görünümü**: PDF metnini yazı tipi, boyut ve satır aralığı seçerek okuma; sesli okumada okunan cümle vurgulanır
- **Okuma ayarları**: Açık / Sepya / Gri / Koyu tema (PDF sayfalarına da uygulanır), parlaklık, ekranı açık tutma
- **Sesli dinleme**: cümle cümle okuma, cümleye dokunarak atlama, 15 sn geri / 30 sn ileri, önceki/sonraki sayfa, hız (0,75×–2×), ses seçimi, uyku zamanlayıcı (dakika ya da sayfa sonu), arka planda çalma
- **İçindekiler / Yer imleri / Notlar**: PDF'in kendi içindekiler tablosu yoksa sayfa aralıkları
- **Arama**: tüm kitapların metninde (Türkçe I/ı duyarlı), başlıklarda ve notlarda; son aramalar
- **PDF ekleme**: çoklu dosya seçme, bağlantıdan indirme, ilerleme ve iptal, OCR seçeneği
- **Ayarlar**: profil adı, haftalık okuma süresi, varsayılan ses ve hız, uygulama koyu teması, depolama, metin önbelleğini temizleme, tüm verileri silme

Tüm veriler cihazda tutulur (`library.json` ve sayfa metinleri); hesap ya da sunucu gerekmez.

## Gereksinimler

- Android Studio (Ladybug veya üstü) + **Kotlin Multiplatform** eklentisi
- JDK 17
- iOS için: macOS, Xcode 16, `brew install xcodegen`
- Android en düşük sürüm: 8.0 (API 26) · iOS en düşük sürüm: 16.0

## Android Studio'da açma

1. Klasörü Android Studio ile açın (File › Open › `EarPage`). Gradle eşitlemesi bağımlılıkları indirir.
2. Android: çalıştırma yapılandırmasından **composeApp**'i seçip çalıştırın.
3. iOS (Mac'te): bir kez Xcode projesini üretin:
   ```bash
   cd iosApp && xcodegen
   ```
   Ardından Android Studio'da **iosApp** yapılandırmasını seçip simülatörde çalıştırın, ya da `iosApp/iosApp.xcodeproj`'u Xcode ile açın. Gerçek cihaz için Xcode › Signing & Capabilities'ten takımınızı seçin (veya `project.yml` içinde `DEVELOPMENT_TEAM` değerini doldurup `xcodegen`'i tekrar çalıştırın).

## APK üretme

```bash
./scripts/build-apk.sh
```
Çıktı: `dist/EarPage.apk` (doğrudan kurulabilir) ve `dist/EarPage.aab` (Play Store).

**İmza:** Proje köküne `keystore.properties` koyarsanız release bu anahtarla imzalanır; yoksa debug anahtarıyla imzalanır (test için kurulur, Play Store kabul etmez).

```properties
storeFile=release.keystore
storePassword=...
keyAlias=...
keyPassword=...
```
Anahtar oluşturmak için: `keytool -genkey -v -keystore release.keystore -alias earpage -keyalg RSA -keysize 2048 -validity 10000`

## IPA üretme (Mac)

```bash
TEAM_ID=ABCDE12345 ./scripts/build-ipa.sh                       # App Store Connect / TestFlight
TEAM_ID=ABCDE12345 METHOD=release-testing ./scripts/build-ipa.sh # Ad Hoc
```
Çıktı: `dist/EarPage.ipa`. Apple Developer hesabında `com.gursoft.earpage` Bundle ID'sinin kayıtlı olması gerekir (Xcode otomatik imzalama bunu kendisi de oluşturabilir).

## GitHub Actions

`.github/workflows/build.yml`, `main` dalına her gönderimde iki iş çalıştırır:

- **Android APK**: Ubuntu'da APK + AAB üretir. Gizli değişkenler (`ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`) tanımlıysa release anahtarıyla imzalar.
- **iOS IPA (imzasız)**: macOS'ta derler ve `EarPage-unsigned.ipa` üretir. İmzasız IPA doğrudan iPhone'a kurulmaz; derlemenin sağlam olduğunu doğrular. Dağıtım için IPA'yı Mac'te `build-ipa.sh` ile imzalı üretin.

Çıktılar, iş tamamlanınca Actions sayfasında **Artifacts** altından indirilir.

## Proje yapısı

```
composeApp/src/commonMain/kotlin/com/gursoft/earpage/
  App.kt                 Tema, gezinme, alt menü
  AppState.kt            Uygulama durumu, içe aktarma, açık PDF önbelleği
  data/                  Modeller, kütüphane deposu (JSON), metin dizini, cümle bölücü
  player/                Sesli okuma motoru (cümle kuyruğu, uyku zamanlayıcı, sarma)
  platform/Platform.kt   expect/actual sözleşmeleri
  ui/                    Tema, ortak bileşenler, 10 ekran
composeApp/src/androidMain/   MainActivity, PDF, TTS, ön plan hizmeti, dosya işlemleri
composeApp/src/iosMain/       Swift köprüsüne bağlanan Kotlin uygulamaları
iosApp/                       SwiftUI giriş noktası, NativeBridge.swift, Info.plist, XcodeGen project.yml
```

## Notlar

- Sesli okuma cihazın konuşma motorunu kullanır. Android'de Türkçe ses yüklü değilse Ayarlar › Sistem › Dil › Metin okuma çıktısı'ndan Google Konuşma Hizmetleri için Türkçe ses verisi indirin. iOS'ta Ayarlar › Erişilebilirlik › Seslendirilen İçerik › Sesler'den daha kaliteli (gelişmiş/premium) Türkçe sesler indirilebilir.
- "15 sn geri / 30 sn ileri" sesli okumada cümle sınırlarına göre yaklaşık süreyle sarar (TTS'te gerçek zaman çizelgesi yoktur).
- Şifreli PDF'ler açılmaz; içe aktarma bu durumu bildirir.
