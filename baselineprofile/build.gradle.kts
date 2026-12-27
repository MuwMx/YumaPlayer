// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

plugins {
    alias(libs.plugins.android.test)
    alias(libs.plugins.baselineprofile)
}

android {
    namespace = "re.muwmix.yuma.baselineprofile"
    compileSdk = 37

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    defaultConfig {
        minSdk = 28
        targetSdk = 37

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    targetProjectPath = ":app"

    // Mirror :app flavor dimensions so every variant matches cleanly without attribute fallbacks.
    flavorDimensions += listOf("distribution", "device", "abi")
    productFlavors {
        create("gms") { dimension = "distribution" }
        create("foss") { dimension = "distribution" }
        create("mobile") { dimension = "device" }
        create("tv") { dimension = "device" }
        create("universal") { dimension = "abi" }
        create("arm64") { dimension = "abi" }
        create("armeabi") { dimension = "abi" }
        create("x86") { dimension = "abi" }
        create("x86_64") { dimension = "abi" }
    }
}

baselineProfile {
    useConnectedDevices = true
}

dependencies {
    implementation(libs.androidx.test.ext.junit)
    implementation(libs.androidx.uiautomator)
    implementation(libs.androidx.benchmark.macro.junit4)
}

androidComponents {
    onVariants { v ->
        val artifactsLoader = v.artifacts.getBuiltArtifactsLoader()
        val targetAppIdProvider = v.testedApks.map { testedApk ->
            artifactsLoader.load(testedApk)?.applicationId ?: "re.muwmix.yumaplayer"
        }
        v.instrumentationRunnerArguments.put("targetAppId", targetAppIdProvider)
    }
}
