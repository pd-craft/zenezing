@file:OptIn(ExperimentalKotlinGradlePluginApi::class)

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
        namespace = "com.dpcraft.zenezing.shared"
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
            implementation(libs.androidx.datastore.preferences.core)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}
