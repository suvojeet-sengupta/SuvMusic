pluginManagement {
    repositories {
        google()
        maven { url = uri("https://maven-central.storage-download.googleapis.com/maven2/") }
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        // NewPipe is only published on JitPack. Without these filters Gradle asks
        // Google and Maven Central for it first, and when Central answers 429 Too Many
        // Requests (it does on busy CI runners) the build fails instead of moving on.
        // Google's mirror of Maven Central is tried before Central itself (as in
        // pluginManagement above), so most artifacts never touch Central's rate limit.
        google {
            content { excludeGroupByRegex("com\\.github\\.TeamNewPipe.*") }
        }
        maven {
            url = uri("https://maven-central.storage-download.googleapis.com/maven2/")
            content { excludeGroupByRegex("com\\.github\\.TeamNewPipe.*") }
        }
        mavenCentral {
            content { excludeGroupByRegex("com\\.github\\.TeamNewPipe.*") }
        }
        maven { url = uri("https://jitpack.io") }
        maven { url = uri("https://central.sonatype.com/repository/maven-snapshots/") }
    }
}

rootProject.name = "SuvMusic"
include(":app")
include(":updater")
include(":media-source")
include(":scrobbler")
include(":lyric-simpmusic")
include(":lyric-lrclib")
include(":lyric-kugou")
include(":extractor")
include(":core:model")
include(":core:data")
include(":core:domain")
include(":core:db")
// KMP migration (Phase 0): parallel desktop/multiplatform module. Does not yet
// replace :app — Android APK still builds from :app unchanged.
include(":composeApp")