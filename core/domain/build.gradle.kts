plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
}

kotlin {
    compilerOptions {
        // expect/actual classes (MusicPlayer, DatabaseDriverFactory) are Beta; opt in explicitly.
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    android {
        namespace = "com.suvojeet.suvmusic.core.domain"
        compileSdk {
            // Compose 1.13 and Coil 3.7 need compiling against 37.1 or later.
            version = release(37) { minorApiLevel = 2 }
        }
        minSdk = 26
        withHostTestBuilder { }
    }

    jvm("desktop") {
        compilations.all {
            compileTaskProvider.configure {
                compilerOptions {
                    jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21)
                }
            }
        }
    }

    sourceSets {
        getByName("commonMain") {
            dependencies {
                implementation(project(":core:model"))
                implementation(libs.kotlinx.coroutines.core)
            }
        }
        getByName("androidMain") {
            dependencies {
                // Media3 ExoPlayer — Phase 4.2 Android audio backend. The
                // shared MusicPlayer expect/actual delegates to ExoPlayer
                // here; the legacy rich :app player (spatial audio, audio
                // focus, MediaSession, BT autoplay) stays separate and is
                // not consumed through this surface. Common code only needs
                // the basic playback verbs.
                implementation(libs.androidx.media3.exoplayer)
                implementation(libs.androidx.media3.common)
            }
        }
        getByName("desktopMain") {
            dependencies {
                // VLCJ — Phase 4.1 Desktop audio backend. Uses LibVLC native
                // libraries that the user must have installed (typically via
                // `winget install VideoLAN.VLC` on Windows, or VLC.app on
                // macOS, or system package manager on Linux). LibVLC bundling
                // into the MSI is deferred — VLCJ's NativeDiscovery handles
                // typical install paths and we fall back to a logged warning
                // (no crash) when the lib isn't found.
                implementation(libs.vlcj)
            }
        }
    }
}
