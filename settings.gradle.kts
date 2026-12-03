pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        // yalnızca ekran görüntüsü testindeki Robolectric (büyük dosyaları Maven Central'dan sık sık "429" ile reddediliyor):
        // Google'ın Maven Central aynasından. Uygulamanın kendi bağımlılıkları etkilenmez.
        exclusiveContent {
            forRepository { maven("https://maven-central.storage-download.googleapis.com/maven2") }
            filter { includeGroup("org.robolectric") }
        }
        google()
        mavenCentral()
    }
}
rootProject.name = "SantraLive"
include(":app")
