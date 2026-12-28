import com.android.build.api.artifact.SingleArtifact

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
}

// Sample banks are not part of this repository. `zenezing.samplesDir` in local.properties points to a
// directory with `manifest.json` and the WAV files; they are copied into generated assets under
// `samples/`, where the bank loader reads them (shared `effects/audio/BankLoader.kt` SAMPLES_DIR). The build needs
// them: without the property, or without a manifest in its directory, packaging fails.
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
        if (!samplesDir.isPresent) throw GradleException("zenezing.samplesDir is not set in local.properties")
        val source = samplesDir.get().asFile
        if (!source.isDirectory) throw GradleException("zenezing.samplesDir is not a directory: $source")
        if (!source.resolve("manifest.json").isFile) throw GradleException("zenezing.samplesDir has no manifest.json: $source")
        fileSystem.copy {
            from(samplesDir) {
                include("manifest.json", "**/*.wav")
            }
            into(outputDir.dir("samples"))
        }
    }
}

// Copies single files into one directory of a generated asset or resource root.
abstract class CopyFilesTask : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val files: ConfigurableFileCollection

    @get:Input
    abstract val directoryName: Property<String>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @get:Inject
    abstract val fileSystem: FileSystemOperations

    @TaskAction
    fun copy() {
        fileSystem.delete { delete(outputDir) }
        fileSystem.copy {
            from(files)
            into(outputDir.dir(directoryName))
        }
    }
}

// The Play upload bundle is handed on as `zenezing-<versionName>-<gitCommit>.aab`, beside AGP's `androidApp-release.aab`, so the
// file names the version and commit it was built from.
abstract class NameBundleTask : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val bundle: RegularFileProperty

    @get:OutputFile
    abstract val namedBundle: RegularFileProperty

    @TaskAction
    fun copy() {
        bundle.get().asFile.copyTo(namedBundle.get().asFile, overwrite = true)
    }
}

// Read at configuration time: the configuration cache tracks the dir's contents, so adding or removing an image reconfigures.
val stageImageFiles: List<File> =
    rootProject.file("stage-images-local").listFiles { file -> file.isFile && file.extension == "jpg" }?.sortedBy { it.name }.orEmpty()

// `zenezing.samplesDir`, read by the root script.
val samplesDirPath: String? = rootProject.extra["zenezingSamplesDir"] as String?

// The app commit the trace's set-up record names: git HEAD at build time.
val gitCommit: String = providers.exec { commandLine("git", "rev-parse", "--short=12", "HEAD") }.standardOutput.asText.get().trim()

val copySamples = tasks.register<CopySamplesTask>("copySamples") {
    samplesDirPath?.let { samplesDir.set(rootProject.layout.projectDirectory.dir(it)) }
}

// The owner's Stage images are local only: the git-ignored `stage-images-local/` at the repo root is never committed (this repository
// is public). When it holds `<StageBackground.wireKey>.jpg` files they are copied into generated assets under `stage-images/`
// (`AndroidStageImages.STAGE_IMAGE_DIR`) and named in `BuildConfig.STAGE_IMAGES`; without the dir the app builds with no images and
// Settings offers none.
val copyStageImages = tasks.register<CopyFilesTask>("copyStageImages") {
    files.from(stageImageFiles)
    directoryName = "stage-images"
}

// The app's logo files as `@drawable/logo` and `@drawable/logo_background`, for the launcher icon
// (`res/drawable/ic_launcher_foreground.xml`, `ic_launcher_background.xml`): Compose packs its own copies as assets, which a
// launcher cannot read. Without the files the resource link fails.
val copyLogo = tasks.register<CopyFilesTask>("copyLogo") {
    val drawables = rootProject.file("composeApp/src/commonMain/composeResources/drawable")
    files.from(drawables.resolve("logo.xml"), drawables.resolve("logo_background.xml"))
    directoryName = "drawable"
}

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(copySamples, CopySamplesTask::outputDir)
        variant.sources.assets?.addGeneratedSourceDirectory(copyStageImages, CopyFilesTask::outputDir)
        variant.sources.res?.addGeneratedSourceDirectory(copyLogo, CopyFilesTask::outputDir)
        // A package task (APK or bundle) runs both host suites first: a broken shipped file or sample stops the build here.
        val packageName = variant.name.replaceFirstChar { it.uppercaseChar() }
        tasks.named { it == "package$packageName" || it == "package${packageName}Bundle" }.configureEach {
            dependsOn(":shared:testAndroidHostTest", ":composeApp:testAndroidHostTest")
        }
        if (variant.buildType == "release") {
            val nameBundle = tasks.register<NameBundleTask>("nameReleaseBundle") {
                bundle.set(variant.artifacts.get(SingleArtifact.BUNDLE))
                namedBundle.set(
                    layout.buildDirectory.file(
                        variant.outputs.single().versionName.map { "outputs/bundle/release/zenezing-$it-$gitCommit.aab" },
                    ),
                )
            }
            tasks.named { it == "bundleRelease" }.configureEach { finalizedBy(nameBundle) }
        }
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
        versionCode = 5
        versionName = "0.4.0"
        ndk { abiFilters += "arm64-v8a" }
        // Start extras, the action log and (from the trace step) the trace: debug and measure builds only.
        buildConfigField("boolean", "DIAGNOSTICS", "false")
        buildConfigField("String", "COMMIT", "\"$gitCommit\"")
        // The Stage image files this build carries (copyStageImages), for AndroidStageImages.
        buildConfigField("String[]", "STAGE_IMAGES", stageImageFiles.joinToString(",", "{", "}") { "\"${it.name}\"" })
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

    // Play installs every language: Settings' language choice may name one the phone does not use, and a language split would leave out
    // its Android strings (the shell's and Material's; the Compose ones are assets, which are never split).
    bundle { language { enableSplit = false } }

    // The demo recorder is in the debug sources alone; measure shares the release build's empty one.
    sourceSets.named("measure") { kotlin.directories.add("src/release/kotlin") }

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
    implementation(libs.androidx.lifecycle.common)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.compose.ui)
    implementation(libs.oboe)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
