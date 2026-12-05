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
                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.kotlinx.datetime)
                implementation(libs.kotlinx.collections.immutable)
            }
        }
        val androidMain by getting {
            dependencies {
                implementation(libs.kotlinx.coroutines.android)
            }
        }
        val desktopMain by getting {
            dependencies {
            }
        }
    }
}

// Configure JVM targets
kotlin {
    targets.withType<org.jetbrains.kotlin.gradle.plugin.mpp.KotlinJvmTarget> {
        compilations["main"].defaultSourceSet {
            dependencies {
                implementation(libs.kotlin.stdlib)
            }
        }
    }
}