import org.gradle.api.tasks.testing.Test

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidKmpLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    android {
        namespace = "com.pdcraft.zenezing.ui"
        compileSdk {
            version = release(libs.versions.androidCompileSdk.get().toInt()) {
                minorApiLevel = libs.versions.androidCompileSdkMinor.get().toInt()
            }
        }
        minSdk = libs.versions.androidMinSdk.get().toInt()
        androidResources { enable = true }
        withHostTest {}
    }

    sourceSets {
        commonMain.dependencies {
            api(projects.shared)
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(libs.compose.material3.adaptive)
            implementation(libs.compose.ui)
            implementation(libs.compose.components.resources)
            implementation(libs.compose.ui.tooling.preview)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}

compose.resources {
    packageOfResClass = "com.pdcraft.zenezing.ui.resources"
}

// TranslationTests reads every values-<lang>/strings.xml by path: each is an input, so a changed translation reruns the test before the
// package tasks that depend on it (androidApp/build.gradle.kts). The directory reaches the test as a system property, as the sample set
// does in shared/build.gradle.kts.
val composeResourcesPath = file("src/commonMain/composeResources")
tasks.withType<Test>().matching { it.name == "testAndroidHostTest" }.configureEach {
    inputs.files(project.fileTree(composeResourcesPath) { include("values*/strings.xml") })
        .withPropertyName("stringFiles")
        .withPathSensitivity(PathSensitivity.RELATIVE)
    systemProperty("zenezing.composeResourcesDir", composeResourcesPath.path)
}
