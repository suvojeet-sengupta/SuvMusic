plugins {
    alias(libs.plugins.kotlin.multiplatform)
    // AGP 9+ KMP-aware Android library plugin. Replaces the
    // `com.android.library` + `androidTarget()` combo which is deprecated and
    // broken in AGP 9.1 / Kotlin 2.3 (gives "Missing androidTarget()" hard
    // fail). https://kotl.in/gradle/agp-new-kmp
    alias(libs.plugins.android.kotlin.multiplatform.library)
}

kotlin {
    android {
        namespace = "com.suvojeet.suvmusic.core.model"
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
        // commonMain stays free of Android and Compose deps. kotlinx-datetime
        // is the one allowed addition — it gives us `Clock.System.now()` so
        // data classes can pick up timestamps in default parameters without
        // reaching for the JVM-only `System.currentTimeMillis()`.
        getByName("commonMain") {
            dependencies {
                implementation(libs.kotlinx.datetime)
            }
        }

        // androidMain currently only holds the `Song.fromLocal(Uri, Uri)`
        // convenience factory, which still references android.net.Uri.
        // Everything else has migrated to commonMain.
        getByName("androidMain") {
            // No deps for now.
        }
    }
}
