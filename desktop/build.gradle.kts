import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("jvm") version "2.4.0"
    kotlin("plugin.serialization") version "2.4.0"
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.0"
    id("org.jetbrains.compose") version "1.13.0"
}

group = "re.muwmix.yuma"
version = "1.3.0"

kotlin {
    jvmToolchain(21)
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_21)
        freeCompilerArgs.addAll("-opt-in=kotlinx.coroutines.ExperimentalCoroutinesApi", "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api")
    }
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.11.0")

    implementation(project(":core"))
    implementation(project(":core:innertube"))
    implementation(project(":cipher-api"))
    implementation(project(":morideobfuscator"))
    implementation(project(":flaccore"))
    implementation(project(":spotifycore"))
    implementation(project(":lyrics:kugou"))
    implementation(project(":lyrics:lrclib"))
    implementation(project(":lyrics:simpmusic"))
    implementation(project(":lyrics:betterlyrics"))
    implementation(project(":lyrics:unison"))
    implementation(project(":lyrics:youlyplus"))
    implementation(project(":lastfm"))
    implementation(project(":shazamkit"))
    implementation(project(":canvas"))

    implementation("io.ktor:ktor-client-core:3.5.1")
    implementation("io.ktor:ktor-client-okhttp:3.5.1")
    implementation("io.ktor:ktor-client-content-negotiation:3.5.1")
    implementation("io.ktor:ktor-serialization-kotlinx-json:3.5.1")
    implementation("com.squareup.okhttp3:okhttp:5.4.0")
    implementation("org.xerial:sqlite-jdbc:3.50.3.0")

    val fxVersion = "21.0.9"
    val fxClassifier = when {
        System.getProperty("os.name").lowercase().contains("win") -> "win"
        else -> "linux"
    }
    listOf("base", "graphics", "controls", "swing", "media", "web").forEach { module ->
        implementation("org.openjfx:javafx-$module:$fxVersion:$fxClassifier")
    }

    testImplementation("junit:junit:4.13.2")
}

tasks.test {
    useJUnit()
    val testHome = layout.buildDirectory.dir("test-home")
    environment("YUMA_DESKTOP_CONFIG_DIR", testHome.get().dir("config").asFile.absolutePath)
    environment("YUMA_DESKTOP_DATA_DIR", testHome.get().dir("data").asFile.absolutePath)
    environment("YUMA_DESKTOP_CACHE_DIR", testHome.get().dir("cache").asFile.absolutePath)
    testLogging {
        events("passed", "failed", "skipped")
    }
}

compose.desktop {
    application {
        mainClass = "re.muwmix.yuma.desktop.MainKt"
        nativeDistributions {
            includeAllModules = true
            targetFormats(TargetFormat.Deb, TargetFormat.AppImage, TargetFormat.Msi, TargetFormat.Exe)
            packageName = "YumaPlayer"
            packageVersion = "1.3.0"
            description = "YumaPlayer Desktop"
            vendor = "proudcat8 / MuwMix"
            linux {
                menuGroup = "AudioVideo"
                shortcut = true
                appCategory = "AudioVideo"
                iconFile.set(project.file("src/main/resources/icons/yuma.png"))
            }
            windows {
                menuGroup = "YumaPlayer"
                shortcut = true
                dirChooser = true
                perUserInstall = true
                iconFile.set(project.file("src/main/resources/icons/yuma.ico"))
                upgradeUuid = "e2f6a34c-85f1-4c8d-9a1e-3b7f6d1c54a2"
            }
        }
    }
}
