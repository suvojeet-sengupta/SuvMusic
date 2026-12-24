plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.sqldelight)
}

kotlin {
    compilerOptions {
        // expect/actual classes (MusicPlayer, DatabaseDriverFactory) are Beta; opt in explicitly.
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    android {
        namespace = "com.suvojeet.suvmusic.core.db"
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
                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.sqldelight.coroutines)
            }
        }

        getByName("androidMain") {
            dependencies {
                implementation(libs.sqldelight.android.driver)
            }
        }

        getByName("desktopMain") {
            dependencies {
                implementation(libs.sqldelight.jvm.driver)
            }
        }
    }
}

sqldelight {
    databases {
        create("SuvMusicDatabase") {
            packageName.set("com.suvojeet.suvmusic.core.db")
        }
    }
}
