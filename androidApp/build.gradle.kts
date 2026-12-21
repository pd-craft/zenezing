import java.util.Properties

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
}

// Sample banks are not part of this repository. `zenezing.samplesDir` in local.properties points to a
// directory with `manifest.json` and the WAV files; they are copied into generated assets under
// `samples/`, where the bank loader reads them (shared `effects/audio/BankLoader.kt` SAMPLES_DIR). Without the
// property the app builds and shows that it has no samples.
abstract class CopySamplesTask : DefaultTask() {
    @get:InputFiles
    @get:Optional
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val samplesDir: DirectoryProperty

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @get:Inject
    abstract val fileSystem: FileSystemOperations

    @TaskAction
    fun copy() {
        fileSystem.delete { delete(outputDir) }
        if (!samplesDir.isPresent) return
        val source = samplesDir.get().asFile
        if (!source.isDirectory) throw GradleException("zenezing.samplesDir is not a directory: $source")
        fileSystem.copy {
            from(samplesDir) {
                include("manifest.json", "**/*.wav")
            }
            into(outputDir.dir("samples"))
        }
    }
}

val samplesDirPath: String? = rootProject.file("local.properties")
    .takeIf { it.isFile }
    ?.let { file -> Properties().apply { file.inputStream().use(::load) } }
    ?.getProperty("zenezing.samplesDir")

// The app commit the trace's set-up record names: git HEAD at build time.
val gitCommit: String = providers.exec { commandLine("git", "rev-parse", "--short=12", "HEAD") }.standardOutput.asText.get().trim()

val copySamples = tasks.register<CopySamplesTask>("copySamples") {
    samplesDirPath?.let { samplesDir.set(rootProject.layout.projectDirectory.dir(it)) }
}

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(copySamples, CopySamplesTask::outputDir)
    }
}

android {
    namespace = "com.pdcraft.zenezing"
    compileSdk {
        version = release(libs.versions.androidCompileSdk.get().toInt()) {
            minorApiLevel = libs.versions.androidCompileSdkMinor.get().toInt()
        }
    }
    ndkVersion = libs.versions.ndk.get()

    defaultConfig {
        applicationId = "com.pdcraft.zenezing"
        minSdk = libs.versions.androidMinSdk.get().toInt()
        targetSdk = libs.versions.androidTargetSdk.get().toInt()
        versionCode = 1
        versionName = "0.1.0"
        ndk { abiFilters += "arm64-v8a" }
        // Start extras, the action log and (from the trace step) the trace: debug and measure builds only.
        buildConfigField("boolean", "DIAGNOSTICS", "false")
        buildConfigField("String", "COMMIT", "\"$gitCommit\"")
        // Oboe's prefab package is built against the shared C++ runtime.
        externalNativeBuild { cmake { arguments += "-DANDROID_STL=c++_shared" } }
    }

    // Upload signing from the environment: the keystore and its passwords stay outside both repos.
    // Without the variables the release bundle comes out unsigned.
    signingConfigs {
        create("upload") {
            storeFile = providers.environmentVariable("ZENEZING_UPLOAD_STORE_FILE").orNull?.let { file(it) }
            storeType = "PKCS12"
            storePassword = providers.environmentVariable("ZENEZING_UPLOAD_STORE_PASSWORD").orNull
            keyAlias = providers.environmentVariable("ZENEZING_UPLOAD_KEY_ALIAS").orNull
            keyPassword = providers.environmentVariable("ZENEZING_UPLOAD_KEY_PASSWORD").orNull
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            buildConfigField("boolean", "DIAGNOSTICS", "true")
            // Debug runs judge latency and sound, so the engine is optimised here too; -g keeps its symbols.
            externalNativeBuild { cmake { cppFlags("-O2", "-g") } }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("upload")
            // Native symbols go into the bundle, so Play's crash stacks are symbolicated (AGP 4.1+).
            ndk { debugSymbolLevel = "FULL" }
        }
        // Release-like build for measurements: not debuggable, R8 on, debug-signed so it installs
        // without the release key.
        create("measure") {
            initWith(getByName("release"))
            applicationIdSuffix = ".measure"
            buildConfigField("boolean", "DIAGNOSTICS", "true")
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
        }
    }

    // One lint run for the app and the KMP modules it depends on; findings already in the tree are in the baseline.
    // AGP 9.5.3 analyses only the KMP modules' host tests, not their main code (no lintAnalyze task for it,
    // checked 2026-12-12); detekt covers that code.
    lint {
        checkDependencies = true
        warningsAsErrors = true
        baseline = file("lint-baseline.xml")
    }

    buildFeatures {
        compose = true
        prefab = true
        buildConfig = true
    }

    externalNativeBuild {
        cmake {
            path = file("../engine/CMakeLists.txt")
            version = libs.versions.cmake.get()
        }
    }
}

dependencies {
    implementation(projects.shared)
    implementation(projects.composeApp)
    implementation(libs.androidx.activity.compose)
    implementation(libs.compose.ui)
    implementation(libs.oboe)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
