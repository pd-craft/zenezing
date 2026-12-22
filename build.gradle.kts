import dev.detekt.gradle.Detekt
import dev.detekt.gradle.DetektCreateBaselineTask
import dev.detekt.gradle.extensions.DetektExtension
import org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask
import java.util.Properties

plugins {
    alias(libs.plugins.androidApplication) apply false
    alias(libs.plugins.androidKmpLibrary) apply false
    alias(libs.plugins.kotlinMultiplatform) apply false
    alias(libs.plugins.composeMultiplatform) apply false
    alias(libs.plugins.composeCompiler) apply false
    alias(libs.plugins.detekt) apply false
}

// `zenezing.samplesDir` of local.properties (git-ignored), read here once: androidApp copies the samples into the app (copySamples) and
// shared's manifest test reads them. Null when unset; the build fails where it needs the samples.
extra["zenezingSamplesDir"] = rootProject.file("local.properties")
    .takeIf { it.isFile }
    ?.let { file -> Properties().apply { file.inputStream().use(::load) } }
    ?.getProperty("zenezing.samplesDir")

// One place for every module's Kotlin compilations, androidApp's built-in one included: a warning is an error.
allprojects {
    tasks.withType<KotlinCompilationTask<*>>().configureEach {
        compilerOptions.allWarningsAsErrors.set(true)
    }
}

// detekt with the compose rules in every module: the project's config on top of the defaults, findings already
// in the tree held in each module's baseline. The catalog is read here: subprojects have no `libs` extension yet.
val detektPluginId: String = libs.plugins.detekt.get().pluginId
val composeRulesDetekt: Provider<MinimalExternalModuleDependency> = libs.compose.rules.detekt
subprojects {
    apply(plugin = detektPluginId)
    extensions.configure<DetektExtension> {
        buildUponDefaultConfig = true
        config.setFrom(rootProject.file("config/detekt/detekt.yml"))
        baseline = file("detekt-baseline.xml")
        // The app's build types share one source set; debug alone covers it.
        ignoredBuildTypes = listOf("release", "measure")
    }
    // Generated code (Compose resource accessors) is not ours to fix.
    val isGenerated = Spec<FileTreeElement> { it.file.invariantSeparatorsPath.contains("/build/generated/") }
    tasks.withType<Detekt>().configureEach { exclude(isGenerated) }
    tasks.withType<DetektCreateBaselineTask>().configureEach { exclude(isGenerated) }
    dependencies {
        "detektPlugins"(composeRulesDetekt)
    }
}
