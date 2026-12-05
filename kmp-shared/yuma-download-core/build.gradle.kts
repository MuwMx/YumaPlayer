plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    jvmToolchain(21)

    androidTarget()
    jvm("desktop")

    sourceSets {
        val commonMain by getting {
            dependencies {
                implementation(project(":kmp-shared:yuma-domain"))
                implementation(project(":kmp-shared:yuma-tidal-core"))
                implementation(project(":kmp-shared:yuma-flac-core"))
                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.kotlinx.datetime)
            }
        }
        val androidMain by getting {
            dependencies {
                implementation(libs.kotlinx.coroutines.android)
                implementation(libs.work.runtime)
            }
        }
        val desktopMain by getting {
            dependencies {
            }
        }
    }
}

kotlin {
    targets.withType<org.jetbrains.kotlin.gradle.plugin.mpp.KotlinJvmTarget> {
        compilations["main"].defaultSourceSet {
            dependencies {
                implementation(libs.kotlin.stdlib)
            }
        }
    }
}