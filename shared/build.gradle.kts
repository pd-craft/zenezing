@file:OptIn(ExperimentalKotlinGradlePluginApi::class)

import org.gradle.api.tasks.testing.Test
import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dsl.ReturnValueCheckerMode

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidKmpLibrary)
}

kotlin {
    // An ignored reduce or trySend result is a bug, so main code gets the full checker; tests may ignore results.
    returnValueCheckerMode = ReturnValueCheckerMode.Full
    returnValueCheckerModeForTests = ReturnValueCheckerMode.Disabled

    android {
        namespace = "com.pdcraft.zenezing.shared"
        compileSdk {
            version = release(libs.versions.androidCompileSdk.get().toInt()) {
                minorApiLevel = libs.versions.androidCompileSdkMinor.get().toInt()
            }
        }
        minSdk = libs.versions.androidMinSdk.get().toInt()
        withHostTest {}
    }

    sourceSets {
        commonMain.dependencies {
            // StateFlow is part of the store's public API.
            api(libs.kotlinx.coroutines.core)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}

// The host tests read these files by plain path (from this module's directory): each is an input, so a change reruns them before the
// package tasks that depend on them (androidApp/build.gradle.kts). The sample set is `zenezing.samplesDir` (root script), passed as the
// system property the manifest test reads; without it the test fails.
val samplesDirPath = rootProject.extra["zenezingSamplesDir"] as String?
tasks.withType<Test>().matching { it.name == "testAndroidHostTest" }.configureEach {
    // FactoryPresetsParityTests, SamplesManifestTests: the bundled factory file (bundledFactoryFile in the test sources).
    inputs.file(rootProject.file("androidApp/src/main/assets/presets/factory.v1.json")).withPropertyName("factoryFile")
    // BundledDemoTakeTests: the demo song.
    inputs.file(rootProject.file("androidApp/src/main/assets/demo/demo.txt")).withPropertyName("demoTake")
    // PadFormArtParityTests: the pad-form art.
    inputs.dir(rootProject.file("art/pad-forms/v1")).withPropertyName("padFormArt").withPathSensitivity(PathSensitivity.RELATIVE)
    samplesDirPath?.let { path ->
        val samples = rootProject.file(path)
        // The files the sample copy takes (androidApp CopySamplesTask), by content: the manifest and every WAV.
        inputs.files(project.fileTree(samples) { include("manifest.json", "**/*.wav") })
            .withPropertyName("samples")
            .withPathSensitivity(PathSensitivity.RELATIVE)
        systemProperty("zenezing.samplesDir", samples.path)
    }
}
