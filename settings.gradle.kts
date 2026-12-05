pluginManagement {
    repositories {
        google {
            content {
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
                includeGroupAndSubgroups("androidx")
            }
        }
        mavenCentral()
        gradlePluginPortal()
        maven { url = uri("https://maven.pkg.jetbrains.space/public/p/compose/dev") }
        maven {
            name = "JitPack"
            url = uri("https://jitpack.io")
        }
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://maven.pkg.jetbrains.space/public/p/compose/dev") }
        exclusiveContent {
            forRepository {
                maven { name = "JitPack"; setUrl("https://jitpack.io") }
            }
            filter {
                includeGroup("com.github.TeamNewPipe")
                includeGroup("com.github.mikepenz")
            }
        }
    }
}

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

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
include(":desktopApp")

// Local NewPipe Extractor (optional)
/*
includeBuild("../NewPipeExtractor") {
    dependencySubstitution {
        substitute(module("com.github.TeamNewPipe:NewPipeExtractor")).using(project(":extractor"))
    }
}
*/

