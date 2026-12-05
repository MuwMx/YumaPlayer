plugins {
    id("org.jetbrains.kotlin.multiplatform") version "2.0.20"
    id("org.jetbrains.kotlin.plugin.serialization") version "2.0.20"
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.20"
    id("org.jetbrains.jpackage") version "1.0.0"
}

kotlin {
    jvmToolchain(21)

    jvm("desktop") {
        withJava()
    }

    sourceSets {
        val desktopMain by getting {
            dependencies {
                implementation(project(":kmp-shared:yuma-domain"))
                implementation(project(":kmp-shared:yuma-data"))
                implementation(project(":kmp-shared:yuma-network"))
                implementation(project(":kmp-shared:yuma-tidal-core"))
                implementation(project(":kmp-shared:yuma-download-core"))
                implementation(project(":kmp-shared:yuma-flac-core"))
                implementation(project(":kmp-shared:yuma-db"))

                implementation(libs.compose.desktop.ui)
                implementation(libs.compose.desktop.material3)
                implementation(libs.compose.runtime)
                implementation(libs.compose.foundation)
                implementation(libs.compose.animation)
                implementation(libs.compose.material.icons.extended)
                implementation(libs.ktor.client.cio)
                implementation(libs.ktor.client.okhttp)
                implementation(libs.ktor.serialization.kotlinx.json)
                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.kotlinx.datetime)
                implementation(libs.okio.jvm)
                implementation("org.sqlite:sqlite-jdbc:3.46.0")
                implementation("org.slf4j:slf4j-simple:2.0.13")

                // Audio - libmpv via JNI
                implementation("io.github.libmpv:mpv:20240101") // Will need custom build
                // For now, use JavaFX MediaPlayer as fallback
                implementation("org.openjfx:javafx-media:21")

                // JNA for Windows media keys and system integration
                implementation("net.java.dev.jna:jna:5.14.0")
                implementation("net.java.dev.jna:jna-platform:5.14.0")

                // System tray and desktop integration
                implementation("com.formdev:flatlaf:3.5") // Modern look and feel

                // File watching
                implementation("com.google.guava:guava:33.0.0-jre")
            }
        }
    }
}

// JPackage configuration for Windows installer
jpackage {
    jpackageName = "Yuma Player"
    jpackageVersion = "2.0.0"
    jpackageVendor = "MuwMix"
    jpackageDescription = "Yuma Player - Multiplatform Hi-Res Music Player"
    jpackageCopyright = "Copyright © 2026 MuwMix"
    jpackageAppImage = false
    jpackageInstallerType = "exe"
    jpackageMainJar = "desktopApp.jar"
    jpackageMainClass = "com.yuma.desktop.MainKt"
    jpackageIcon = file("src/desktopMain/resources/icon.ico")
    jpackageWinMenu = true
    jpackageWinShortcut = true
    jpackageWinDirChooser = true
    jpackageWinPerUserInstall = false
    jpackageJvmArgs = listOf("--enable-preview", "-Xmx1g", "--add-modules=javafx.media")
    jpackageModulePath = listOf()
    jpackageAdditionalJPackageArgs = listOf(
        "--win-console",
        "--win-per-user-install=false",
        "--java-options=-Dprism.order=sw", // Software rendering fallback
    )
}

// Application configuration
application {
    mainClass.set("com.yuma.desktop.MainKt")
}

tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    kotlinOptions {
        jvmTarget = "21"
        freeCompilerArgs += listOf(
            "-opt-in=kotlin.RequiresOptIn",
            "-opt-in=kotlinx.coroutines.ExperimentalCoroutinesApi",
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3ExpressiveApi"
        )
    }
}

// Copy native libraries for libmpv
tasks.register("copyMpvLibs", Copy::class) {
    from(configurations.runtimeClasspath.filter { it.name.contains("mpv") })
    into(layout.buildDirectory.dir("mpv-libs"))
}

tasks.named("jpackage").configure {
    dependsOn("copyMpvLibs")
}