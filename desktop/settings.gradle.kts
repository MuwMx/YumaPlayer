pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
        google()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        exclusiveContent {
            forRepository {
                maven {
                    name = "JitPack"
                    setUrl("https://jitpack.io")
                }
            }
            filter {
                includeGroup("com.github.TeamNewPipe")
            }
        }
    }
}

rootProject.name = "YumaPlayerDesktop"

// Pure-JVM support modules used by the desktop app.
include(":cipher-api", ":morideobfuscator", ":moriextractor", ":core", ":core:innertube")
include(":flaccore", ":spotifycore", ":lastfm", ":shazamkit", ":canvas")
include(":lyrics:kugou", ":lyrics:lrclib", ":lyrics:simpmusic", ":lyrics:betterlyrics", ":lyrics:unison", ":lyrics:youlyplus")

val repoRoot = file("..")
project(":cipher-api").projectDir = repoRoot.resolve("cipher-api")
project(":morideobfuscator").projectDir = repoRoot.resolve("morideobfuscator")
project(":moriextractor").projectDir = repoRoot.resolve("moriextractor")
project(":core").projectDir = repoRoot.resolve("core")
project(":core:innertube").projectDir = repoRoot.resolve("core/innertube")
project(":flaccore").projectDir = repoRoot.resolve("flaccore")
project(":spotifycore").projectDir = repoRoot.resolve("spotifycore")
project(":lastfm").projectDir = repoRoot.resolve("lastfm")
project(":shazamkit").projectDir = repoRoot.resolve("shazamkit")
project(":canvas").projectDir = repoRoot.resolve("canvas")
project(":lyrics").projectDir = repoRoot.resolve("lyrics")
project(":lyrics:kugou").projectDir = repoRoot.resolve("lyrics/kugou")
project(":lyrics:lrclib").projectDir = repoRoot.resolve("lyrics/lrclib")
project(":lyrics:simpmusic").projectDir = repoRoot.resolve("lyrics/simpmusic")
project(":lyrics:betterlyrics").projectDir = repoRoot.resolve("lyrics/betterlyrics")
project(":lyrics:unison").projectDir = repoRoot.resolve("lyrics/unison")
project(":lyrics:youlyplus").projectDir = repoRoot.resolve("lyrics/youlyplus")
