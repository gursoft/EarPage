// Uygulamadaki kitap biçimi çözücülerini (composeApp/.../books) masaüstü JVM'de gerçek dosyalarla dener.
plugins {
    kotlin("jvm") version "2.1.0"
    application
}

kotlin { jvmToolchain(17) }

sourceSets {
    main {
        kotlin.srcDir("../../composeApp/src/commonMain/kotlin")
        kotlin.include(
            "com/gursoft/earpage/books/Zip.kt", "com/gursoft/earpage/books/Charsets.kt", "com/gursoft/earpage/books/Markup.kt",
            "com/gursoft/earpage/books/Parsers.kt", "com/gursoft/earpage/books/Mobi.kt", "com/gursoft/earpage/books/Formats.kt",
            "booktest/**", "com/gursoft/earpage/books/JvmStubs.kt",
        )
    }
}

application { mainClass.set("booktest.MainKt") }
