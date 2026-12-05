import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    id("org.jetbrains.kotlin.multiplatform") version "2.0.20" apply false
    id("org.jetbrains.kotlin.android") version "2.0.20" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.0.20" apply false
    id("com.android.application") version "8.5.0" apply false
    id("com.android.library") version "8.5.0" apply false
    id("com.google.devtools.ksp") version "2.0.20-1.0.25" apply false
    id("com.google.dagger.hilt.android") version "2.51.1" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.20" apply false
    id("com.mikepenz.aboutlibraries.plugin") version "10.10.1" apply false
    id("com.squareup.sqldelight") version "2.1.0" apply false
    // JPackage plugin for desktop packaging
    id("org.jetbrains.jpackage") version "1.0.0" apply false
}

rootProject.name = "YumaPlayer"

// Include existing Android modules
include(":app")
include(":designsystem")
include(":database")
include(":core")
include(":core:innertube")
include(":core:audio-dsp")
include(":lyrics:kugou")
include(":lyrics:lrclib")
include(":lyrics:simpmusic")
include(":lyrics:betterlyrics")
include(":lyrics:unison")
include(":lyrics:youlyplus")
include(":lastfm")
include(":canvas")
include(":shazamkit")
include(":spotifycore")
include(":flaccore")
include(":addons")
include(":moriextractor")
include(":morideobfuscator")
include(":morideobfuscator-quickjs")
include(":cipher-api")

// Include new KMP shared modules
include(":kmp-shared:yuma-domain")
include(":kmp-shared:yuma-data")
include(":kmp-shared:yuma-network")
include(":kmp-shared:yuma-audio-core")
include(":kmp-shared:yuma-flac-core")
include(":kmp-shared:yuma-spotify-core")
include(":kmp-shared:yuma-tidal-core")
include(":kmp-shared:yuma-download-core")
include(":kmp-shared:yuma-db")

// Include new platform modules
include(":composeApp") // Android app (replaces :app eventually)
include(":desktopApp") // Windows desktop app

// Local NewPipe Extractor (optional)
/*
includeBuild("../NewPipeExtractor") {
    dependencySubstitution {
        substitute(module("com.github.TeamNewPipe:NewPipeExtractor")).using(project(":extractor"))
    }
}
*/

// Build configuration
subprojects {
    group = "re.muwmix.yumaplayer"
    version = "2.0.0-SNAPSHOT"

    tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
        kotlinOptions {
            jvmTarget = JvmTarget.JVM_21.toString()
            freeCompilerArgs += listOf(
                "-opt-in=kotlin.RequiresOptIn",
                "-opt-in=kotlinx.coroutines.ExperimentalCoroutinesApi",
                "-opt-in=kotlinx.serialization.ExperimentalSerializationApi",
                "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
                "-opt-in=androidx.compose.material3.ExperimentalMaterial3ExpressiveApi",
                "-opt-in=kotlinx.datetime.ExperimentalDateTimeApi"
            )
        }
    }

    tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_21)
        }
    }
}

// Global JVM toolchain
kotlin {
    jvmToolchain(21)
}

// Configurable properties
ext {
    isCanary = findProperty("canary")?.toString()?.toBoolean() == true
    nightlyVersionName = findProperty("nightlyVersionName")?.toString()?.trim()?.takeIf { it.isNotEmpty() }
}
