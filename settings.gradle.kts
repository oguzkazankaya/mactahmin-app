// Maven Central bazen derleme makinelerine "429 Too Many Requests" veriyor: önce Google'ın resmi Maven Central aynası,
// orada bulunmayan her şey için asıl depolar (Gradle depoları sırayla dener)
val centralMirror = "https://maven-central.storage-download.googleapis.com/maven2"

pluginManagement {
    repositories {
        google()
        maven("https://maven-central.storage-download.googleapis.com/maven2")
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        // ekran görüntüsü testindeki Robolectric (büyük dosyaları Maven Central'dan sık sık "429" ile reddediliyor)
        // yalnızca aynadan
        exclusiveContent {
            forRepository { maven(centralMirror) }
            filter { includeGroup("org.robolectric") }
        }
        google()
        maven(centralMirror)
        mavenCentral()
    }
}
rootProject.name = "SantraLive"
include(":app")
include(":baselineprofile")
