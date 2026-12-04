plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    // uygulamaya özel açılış profili (baselineprofile modülü üretir, iş akışı: profil.yml)
    id("androidx.baselineprofile")
}

// GitHub Actions her derlemede numarayı artırır; böylece yeni APK eskisinin üzerine kurulur.
val buildNumber = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()

android {
    namespace = "com.mactahmin.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.mactahmin.yeni"
        minSdk = 26
        targetSdk = 36
        versionCode = buildNumber
        // sürüm adı derleme iş akışında belirlenir (APP_VERSION: 1.1.0, 1.1.1 ...); yerel derlemede 0.0.<no>
        versionName = System.getenv("APP_VERSION")?.takeIf { it.isNotBlank() } ?: "0.0.$buildNumber"
    }

    // İmza anahtarı depoda değil: GitHub Actions, KEYSTORE_BASE64 secret'ından app/release.jks dosyasını oluşturur.
    // Bütün sürümler aynı anahtarla imzalandığı için yeni APK eskisinin üzerine kurulabilir.
    val releaseKeystore = file("release.jks")
    signingConfigs {
        create("release") {
            storeFile = releaseKeystore
            storePassword = "mactahmin"
            keyAlias = "mactahmin"
            keyPassword = "mactahmin"
        }
    }

    // İki dağıtım: "site" (santralive.com / GitHub'dan indirilen APK; uygulama içi güncelleyiciyle) ve
    // "play" (Google Play; güncellemeyi Play yapar, kendi kendini güncelleme ve "bilinmeyen kaynak" izni yok).
    // Uygulama kimliği ikisinde aynı. Play'de imzayı Google'ın anahtarı atar (bizim anahtar yalnızca yükleme anahtarı);
    // bu yüzden siteden kurulmuş uygulamadan Play sürümüne geçerken uygulama bir kez kaldırılıp yeniden kurulur.
    flavorDimensions += "dagitim"
    productFlavors {
        create("site") {
            dimension = "dagitim"
            buildConfigField("boolean", "SELF_UPDATE", "true")
            buildConfigField("boolean", "TEAM_LOGOS", "true")
            buildConfigField("boolean", "PLAYER_PHOTOS", "true")
        }
        create("play") {
            dimension = "dagitim"
            buildConfigField("boolean", "SELF_UPDATE", "false")
            // Google Play fikri mülkiyet politikası: kulüp/kupa logoları (marka) ve oyuncu fotoğrafları (telif) lisanssız
            // gösterilmez; takımlar kendi renkli armamızla (baş harfler), oyuncular forma numarası / baş harfle görünür.
            // Lisanslı bir kaynak (ör. ücretli spor verisi API'si) eklenirse true yapılır.
            buildConfigField("boolean", "TEAM_LOGOS", "false")
            buildConfigField("boolean", "PLAYER_PHOTOS", "false")
        }
    }

    buildTypes {
        release {
            // R8: kullanılmayan kod ve kaynaklar atılır, kod iyileştirilir (APK küçülür, Compose daha akıcı çalışır).
            // Adlar karıştırılmaz (proguard-rules.pro: -dontobfuscate): hata bildirimlerindeki yığın izleri okunur kalır.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    // ekran görüntüsü denetimi (telefonsuz): ./gradlew testDebugUnitTest -Pshots, çıktı app/build/shots/
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all { t ->
                t.enabled = project.hasProperty("shots")
                t.systemProperty("santra.data", System.getenv("SANTRA_DATA") ?: "${rootDir}/../mactahmin-data/data")
                t.systemProperty("santra.out", "${layout.buildDirectory.get().asFile}/shots")
                t.maxHeapSize = "3g"
                // Robolectric'in test sırasında indirdiği Android çekirdeği de aynı aynadan (settings.gradle.kts)
                t.systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2")
                t.systemProperty("robolectric.dependency.repo.id", "google-central")
                t.systemProperty("roborazzi.test.record", "true")
            }
        }
    }
}

// profil her derlemede değil, yalnızca "Açılış profili" iş akışıyla üretilir; üretilen dosya
// app/src/main/generated/baselineProfiles/ altında depoda durur ve her sürüme girer (site ve Play)
baselineProfile {
    mergeIntoMain = true
    automaticGenerationDuringBuild = false
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    // takım logoları (bellek + disk önbelleği)
    implementation("io.coil-kt:coil-compose:2.7.0")
    // açılış ekranı (Android 12+ ve öncesi için uyumlu)
    implementation("androidx.core:core-splashscreen:1.0.1")
    // açılış profilinin telefona kurulması (Play dışından kurulan APK'da da)
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    baselineProfile(project(":baselineprofile"))
    // favori maç bildirimleri (google-services eklentisi olmadan, Push.kt içinde elle başlatılır)
    implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
    implementation("com.google.firebase:firebase-messaging")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.39.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.39.0")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
