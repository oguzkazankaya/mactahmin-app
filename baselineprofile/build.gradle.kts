// Açılış profili üreticisi: uygulamayı bir (sanal) telefonda açıp gezer, sık çalışan kodun listesini çıkarır.
// Liste app/src/main/generated/baselineProfiles/ altına yazılır; Android uygulamayı kurarken bu kodu önceden derler,
// böylece ilk açılış ve kaydırma daha akıcı olur. Elle: "Açılış profili" iş akışı (.github/workflows/profil.yml).
plugins {
    id("com.android.test")
    id("org.jetbrains.kotlin.android")
    id("androidx.baselineprofile")
}

android {
    namespace = "com.mactahmin.baselineprofile"
    compileSdk = 36

    defaultConfig {
        minSdk = 28
        targetSdk = 36
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    targetProjectPath = ":app"

    // uygulamadaki dağıtımlarla aynı
    flavorDimensions += "dagitim"
    productFlavors {
        create("site") { dimension = "dagitim" }
        create("play") { dimension = "dagitim" }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

// profil, iş akışında öykünücüyü başlatan adım tarafından açılmış telefonda üretilir
baselineProfile {
    useConnectedDevices = true
}

dependencies {
    implementation("androidx.test.ext:junit:1.2.1")
    implementation("androidx.test.uiautomator:uiautomator:2.3.0")
    implementation("androidx.benchmark:benchmark-macro-junit4:1.3.4")
}
