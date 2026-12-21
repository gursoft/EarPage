// Uygulamadaki ses motoru çekirdeğini (composeApp/.../voice/core) masaüstü JVM'de gerçek modellerle dener.
plugins {
    kotlin("jvm") version "2.1.0"
    application
}

kotlin { jvmToolchain(17) }

sourceSets {
    main {
        kotlin.srcDir("../../composeApp/src/commonMain/kotlin")
        kotlin.include("com/gursoft/earpage/voice/core/**", "voicetest/**")
    }
}

dependencies {
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("com.microsoft.onnxruntime:onnxruntime:1.20.0")
}

application { mainClass.set("voicetest.MainKt") }
