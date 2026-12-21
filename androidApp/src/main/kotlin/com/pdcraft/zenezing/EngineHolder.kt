package com.pdcraft.zenezing

import android.app.Activity
import android.content.ContentResolver
import android.content.Intent
import android.content.res.AssetManager
import android.net.Uri
import android.os.Build
import android.os.Debug
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.pdcraft.zenezing.domain.catalogue.EffectTestRows
import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.catalogue.ParameterRow
import com.pdcraft.zenezing.domain.statefile.StateFile
import com.pdcraft.zenezing.domain.statefile.StateFileCodec
import com.pdcraft.zenezing.domain.statefile.StateFileDecode
import com.pdcraft.zenezing.effects.audio.AudioSink
import com.pdcraft.zenezing.effects.audio.BankLoader
import com.pdcraft.zenezing.effects.audio.BankLog
import com.pdcraft.zenezing.effects.presets.PresetPersistence
import com.pdcraft.zenezing.effects.settings.SettingsPersistence
import com.pdcraft.zenezing.services.audio.api.EffectTest
import com.pdcraft.zenezing.services.audio.api.LoadedBank
import com.pdcraft.zenezing.services.audio.api.NoteSender
import com.pdcraft.zenezing.services.audio.api.StartExtras
import com.pdcraft.zenezing.services.audio.impl.NativeAudioEngine
import com.pdcraft.zenezing.services.presets.api.PresetLog
import com.pdcraft.zenezing.services.presets.impl.createFilePresetStore
import com.pdcraft.zenezing.services.settings.impl.DataStoreSettingsStore
import com.pdcraft.zenezing.services.settings.impl.SettingsLog
import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.BankLoaded
import com.pdcraft.zenezing.services.state.api.Clock
import com.pdcraft.zenezing.services.state.api.FlushScheduler
import com.pdcraft.zenezing.services.state.api.GestureEnded
import com.pdcraft.zenezing.services.state.api.MainThreadCheck
import com.pdcraft.zenezing.services.state.api.PreNoteFlush
import com.pdcraft.zenezing.services.state.api.PresetsLoaded
import com.pdcraft.zenezing.services.state.api.ResultReleaser
import com.pdcraft.zenezing.services.state.api.ResultSink
import com.pdcraft.zenezing.services.state.api.SetAnimationRate
import com.pdcraft.zenezing.services.state.api.SetPadLayout
import com.pdcraft.zenezing.services.state.api.SetPadShape
import com.pdcraft.zenezing.services.state.api.SetParameter
import com.pdcraft.zenezing.services.state.api.SetSlideEffect
import com.pdcraft.zenezing.services.state.api.SetSparkles
import com.pdcraft.zenezing.services.state.api.SettingsLoaded
import com.pdcraft.zenezing.services.state.api.State
import com.pdcraft.zenezing.services.state.api.StateImported
import com.pdcraft.zenezing.services.state.api.captureActivePreset
import com.pdcraft.zenezing.services.state.impl.ACTION_LOG_CAPACITY
import com.pdcraft.zenezing.services.state.impl.Store
import com.pdcraft.zenezing.services.state.impl.actionLogLines
import com.pdcraft.zenezing.ui.instrument.FlashFrameWriter
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.Base64
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

/**
 * Process-level owner of the store and the audio engine: it outlives an Activity re-created for a configuration change and is closed
 * when its last Activity finishes for good. The stream runs while an Activity is started. Main thread only.
 */
class EngineHolder private constructor(
    private val extras: StartExtras,
    // The `state` start extra (debug and measure builds): a state file as base64, imported once after the start-up loads.
    private val stateExtra: String?,
    assets: AssetManager,
    filesDir: File,
) {
    private val mainHandler = Handler(Looper.getMainLooper())

    // The Activities using this holder, and how many of them are started: on a configuration change Android calls the old Activity's
    // onStop before the new Activity's onStart, so streamRunning tracks whether Oboe is open and keeps it alive across re-creation.
    private var users = 0
    private var startedUsers = 0
    private var streamRunning = false

    // Cancelled by release, so a background result that arrives later is dropped. A throw there is a programmer error (a failed read is
    // a result): debug builds rethrow it on the main looper, so it crashes the app instead of only ending the work that threw.
    private val scope =
        CoroutineScope(
            SupervisorJob() + Dispatchers.Main +
                CoroutineExceptionHandler { _, failure ->
                    Log.e(TAG, "ZENEZING holder: background work failed", failure)
                    if (BuildConfig.DEBUG) mainHandler.post { throw failure }
                },
        )

    /** The loader: one background thread for file reads and decodes (bank loads). */
    @Suppress("InjectDispatcher") // Composition root: EngineHolder is where dispatchers are created and injected.
    private val loader = Dispatchers.IO.limitedParallelism(1, "loader")
    @Suppress("ForbiddenMethodCall") // Platform clock boundary: feeds the monotonic clock into the pure store.
    private val clock = Clock { System.nanoTime() }
    private val engine = NativeAudioEngine.create(extras, BuildConfig.COMMIT)
    private val flushTask = Runnable { store.flush() }

    // While a stream runs with the trace on: the JVM counters for the trace's per-second record (no native thread attaches to the VM).
    private val jvmSampleTask =
        object : Runnable {
            override fun run() {
                engine.traceJvm(allocatedBytes = runtimeStat(STAT_ALLOCATED_BYTES), gcCount = runtimeStat(STAT_GC_COUNT))
                mainHandler.postDelayed(this, JVM_SAMPLE_MS)
            }
        }

    val store: Store =
        Store(
            State.initial(ParameterCatalogue.rows),
            flushScheduler = FlushScheduler { mainHandler.post(flushTask) },
            clock = clock,
            actionLogCapacity = if (BuildConfig.DIAGNOSTICS) ACTION_LOG_CAPACITY else 0,
            mainThreadCheck = if (BuildConfig.DEBUG) MainThreadCheck { Looper.getMainLooper().isCurrentThread } else null,
            resultReleaser = ResultReleaser { if (it is BankLoaded) (it.bank as? LoadedBank)?.free(engine) },
        )

    /** The pad canvas's way to the engine (the note path); flushes only audio params/pitch, never persistence IO. */
    val notes = NoteSender(store.state, PreNoteFlush { if (store.isAudioDirty) store.flushAudio() }, engine)

    private val bankLog = BankLog { Log.i(TAG, it) }
    private val assetSource = AndroidAssetSource(assets)

    /** The owner's Stage images this build carries, decoded on the loader (shared with bank loads, one at a time). */
    internal val stageImages = AndroidStageImages(assetSource, loader, BuildConfig.STAGE_IMAGES)

    private val settingsStore =
        DataStoreSettingsStore.create(
            producePath = { File(filesDir, DataStoreSettingsStore.FILE_NAME).absolutePath },
            // Run DataStore's internal IO actor on the serial loader, never on Dispatchers.Main.
            scope = CoroutineScope(SupervisorJob(scope.coroutineContext[Job]) + loader),
            log = SettingsLog { Log.w(TAG, it) },
        )

    private val settingsPersistence = SettingsPersistence(settingsStore, store.state.value.rows, scope, loader)

    private val presetStore =
        createFilePresetStore(
            directory = filesDir,
            catalogueRows = store.state.value.rows,
            assetSource = assetSource,
            log = PresetLog { Log.i(TAG, it) },
        )

    private val presetPersistence = PresetPersistence(presetStore, scope, loader)

    // Main thread only: flipped once SettingsLoaded and PresetsLoaded have been dispatched and flushed.
    private var initialStateReady = false
    private val initialStateReadyCallbacks = ArrayList<() -> Unit>()

    // Told when the stream starts and stops: its retire collector runs only while the stream plays.
    private val sink =
        AudioSink(
            engine,
            store.state.value.rows,
            BankLoader(assetSource, engine, ResultSink(store::send), scope, loader, bankLog),
            store::dispatch,
            scope,
            bankLog,
        )

    init {
        // Subscribed before initial loads, so settings, presets, and the active preset's bank reach their handlers.
        store.subscribe(sink)
        store.subscribe(settingsPersistence)
        store.subscribe(presetPersistence)
        scope.launch { store.readResults() }
        // Load settings and preset library on the serial loader before the first frame (and before WAV decoding) so
        // the saved theme and active preset apply with no flash of the default sound.
        scope.launch {
            val loadedSettings = settingsPersistence.loadInitial(store.state.value)
            val loadedPresets = presetPersistence.loadInitial()
            val rows = store.state.value.rows
            val takeState = stateExtra?.let { withContext(loader) { decodeStateExtra(it, rows) } }
            store.dispatch(SettingsLoaded(loadedSettings.stored.settings, loadedSettings.stored.lowCut, loadedSettings.stored.limiter))
            store.dispatch(PresetsLoaded(loadedPresets.library, loadedPresets.factory))
            // After the loads, so the imported state is marked changed and saved; before the other extras, which still apply over it.
            takeState?.let(::applyStateFile)
            applyEffectTest(extras.effectTest)
            extras.padLayout?.let { store.dispatch(SetPadLayout(it, ActionSource.Settings)) }
            extras.padShape?.let { store.dispatch(SetPadShape(it, ActionSource.Settings)) }
            extras.animationRate?.let { store.dispatch(SetAnimationRate(it, ActionSource.Settings)) }
            extras.sparkles?.let { store.dispatch(SetSparkles(it, ActionSource.Settings)) }
            extras.slideEffect?.let { store.dispatch(SetSlideEffect(it, ActionSource.Settings)) }
            store.flush()
            initialStateReady = true
            for (i in 0 until initialStateReadyCallbacks.size) initialStateReadyCallbacks[i]()
            initialStateReadyCallbacks.clear()
        }
    }

    /** Invokes [callback] on the main thread once initial settings and presets are loaded (immediately if already loaded). */
    fun whenInitialStateLoaded(callback: () -> Unit) {
        if (initialStateReady) {
            callback()
        } else {
            initialStateReadyCallbacks.add(callback)
        }
    }

    /** Synchronously flushes any dirty pending settings or preset write; no-op when clean. Main thread only (`onPause`, `onStop`). */
    fun flushPersistenceSync() {
        if (store.isDirty) store.flush()
        if (settingsPersistence.hasPendingWork()) {
            runBlocking { settingsPersistence.flushPending() }
        }
        if (presetPersistence.hasPendingWork()) {
            val startNs = clock.nowNs()
            runBlocking { presetPersistence.flushPending() }
            if (BuildConfig.DIAGNOSTICS) {
                val elapsedMs = (clock.nowNs() - startNs) / NS_PER_MS
                Log.i(TAG, "ZENEZING presets: flushSyncMs=$elapsedMs")
            }
        }
    }

    /**
     * Settings' Export state: the persisted state (the playing Sound with its live edits, the settings, Low Cut and Limiter) written to
     * [uri] on the loader; [done] gets true once it is written, on the main thread.
     */
    fun exportState(resolver: ContentResolver, uri: Uri, done: (Boolean) -> Unit) {
        val state = store.state.value
        val library = captureActivePreset(state)?.takeUnless { it.readOnlyNewerSchema }
        if (library == null) {
            done(false)
            return
        }
        val file = StateFile(settingsPersistence.snapshotOf(state), library)
        scope.launch { done(withContext(loader) { writeStateFile(resolver, uri, StateFileCodec.encode(file)) }) }
    }

    /** Settings' Import state: reads and decodes [uri] on the loader, then applies it on the main thread; [done] gets true when applied. */
    fun importState(resolver: ContentResolver, uri: Uri, done: (Boolean) -> Unit) {
        val rows = store.state.value.rows
        scope.launch {
            val decoded = withContext(loader) { readStateFile(resolver, uri, rows) }
            done(applyStateFile(decoded))
        }
    }

    // Main thread only. The one `ZENEZING state:` line per import; string-bound: the take tools wait for `ZENEZING state: imported`,
    // so its words and keys change only with them.
    private fun applyStateFile(decoded: StateFileDecode): Boolean =
        when (decoded) {
            is StateFileDecode.Valid -> {
                val stored = decoded.file.settings
                store.dispatch(StateImported(stored.settings, stored.lowCut, stored.limiter, decoded.file.library))
                val library = checkNotNull(store.state.value.presets.library) { "StateImported installs a library" }
                Log.i(TAG, "ZENEZING state: imported presets=${library.presets.size} active=${library.activeId.value}")
                true
            }
            is StateFileDecode.Refused -> {
                Log.i(TAG, "ZENEZING state: refused ${decoded.reason}")
                false
            }
        }

    /** Stop and focus loss end a live slide as its lift would (each lane follows its Release); no lane moves without a finger. */
    fun endGesture() {
        store.dispatch(GestureEnded(pointerId = null, ActionSource.User))
    }

    /** From an Activity's onStart: the first started one opens and starts the stream unless a configuration change kept it running. */
    fun start() {
        if (startedUsers++ > 0 || streamRunning) return
        if (!engine.start()) return
        streamRunning = true
        sink.onStreamStarted()
        if (extras.trace) mainHandler.post(jvmSampleTask)
    }

    /**
     * From an Activity's onStop: the last started one stops and closes the stream (unless [changingConfigurations] is true, in which
     * case the re-created Activity keeps the stream running with no gap); debug and measure builds then write the action log.
     */
    fun stop(changingConfigurations: Boolean) {
        endGesture()
        if (--startedUsers > 0 || changingConfigurations) return
        stopStream()
    }

    private fun stopStream() {
        if (!streamRunning) return
        streamRunning = false
        mainHandler.removeCallbacks(jvmSampleTask)
        // Notes ringing at stop must not resume on return: the queued release ramps them out in the first block after restart.
        engine.allNotesOff()
        engine.stop()
        sink.onStreamStopped()
        if (store.actionLog.capacity == 0) return
        for (line in actionLogLines(store.actionLog, store.state.value.rows, clock.nowNs())) Log.i(TAG, line)
    }

    /** From an Activity's onDestroy: the last user's final finish cancels background work and frees the engine (a new holder follows). */
    fun release(finishing: Boolean) {
        if (--users > 0 || !finishing) return
        stopStream()
        scope.cancel()
        store.close()
        // A flush still posted would reach the closed engine (it drops the calls, but nothing is left to flush to).
        mainHandler.removeCallbacks(flushTask)
        engine.close()
        instance = null
        Log.i(TAG, "ZENEZING audio: event=closed")
    }

    /** The trace's `F1` for the pad canvas: each played hit's first drawn flash frame; null while the trace is off. */
    val traceFlash: FlashFrameWriter? =
        if (extras.trace) {
            FlashFrameWriter { pad, touchNanos, frameNanos, presentNanos ->
                engine.traceFlash(pad, touchNanos = touchNanos, frameNanos = frameNanos, presentNanos = presentNanos)
            }
        } else {
            null
        }

    /** The play screen's CPU readout (debug and measure builds; null in release): its own background thread, the holder's clock. */
    @Suppress("InjectDispatcher") // Composition root: EngineHolder is where dispatchers are created and injected.
    internal val cpuSampler: CpuSampler? =
        if (BuildConfig.DIAGNOSTICS) CpuSampler(Dispatchers.IO.limitedParallelism(1, "cpu"), clock) else null

    /** The trace's `C1`: a screen layer, by name, opened or closed. */
    fun traceScreen(screen: String, open: Boolean) = engine.traceScreen(screen, open)

    /** From an Activity's onCreate: the display facts of the trace's set-up record. */
    fun traceDisplay(activity: Activity) {
        if (!extras.trace) return
        val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) activity.display else null
        @Suppress("DEPRECATION") // the only display accessor below API 30
        val refreshHz = (display ?: activity.windowManager.defaultDisplay).refreshRate
        val metrics = activity.resources.displayMetrics
        engine.traceDisplay(refreshHz, widthPx = metrics.widthPixels, heightPx = metrics.heightPixels)
    }

    private fun applyEffectTest(test: EffectTest) {
        val effect =
            when (test) {
                EffectTest.Off -> return
                EffectTest.Every -> null
                is EffectTest.Single -> test.effect
            }
        val rows = store.state.value.rows
        for (id in EffectTestRows.select(rows, effect)) {
            store.dispatch(SetParameter(id, EffectTestRows.testValue(rows[id.index]), ActionSource.Settings))
        }
    }

    companion object {
        /** The app's log tag. */
        const val TAG = "ZENEZING"

        private const val JVM_SAMPLE_MS = 1000L

        // Base64 holds 3 bytes in 4 characters (plus up to 3 padding characters).
        private const val MAX_STATE_BASE64_CHARS = (StateFileCodec.MAX_FILE_BYTES + 2) / 3 * 4

        // ContentResolver.openOutputStream mode: write and truncate (a plain "w" may leave an older, longer file's tail).
        private const val WRITE_TRUNCATE = "wt"
        private const val READ_BUFFER_BYTES = 8 * 1024
        private const val NS_PER_MS = 1_000_000L

        // ART runtime statistics (android.os.Debug.getRuntimeStat, API 23): cumulative per process.
        private const val STAT_ALLOCATED_BYTES = "art.gc.bytes-allocated"
        private const val STAT_GC_COUNT = "art.gc.gc-count"

        /** -1 when the runtime does not give the statistic. */
        private fun runtimeStat(name: String): Long = Debug.getRuntimeStat(name)?.toLongOrNull() ?: -1L

        // main thread only
        private var instance: EngineHolder? = null

        /**
         * The process's holder; the call that makes it reads the start extras of [intent] (debug and measure builds only).
         * [assets] and [filesDir]: the application's.
         */
        fun obtain(intent: Intent, assets: AssetManager, filesDir: File): EngineHolder {
            val holder = instance ?: create(intent, assets, filesDir).also { instance = it }
            holder.users++
            return holder
        }

        private fun create(intent: Intent, assets: AssetManager, filesDir: File): EngineHolder {
            val extras = if (BuildConfig.DIAGNOSTICS) readExtras(intent) else StartExtras.RELEASE
            // Beside the other extras but never part of them: it is imported into the store, not sent to the engine. A present extra
            // that is not a text reads as "", which decodeStateExtra refuses and logs (getStringExtra gives null for it).
            val hasState = BuildConfig.DIAGNOSTICS && intent.hasExtra(StartExtras.KEY_STATE)
            val stateExtra = if (hasState) intent.getStringExtra(StartExtras.KEY_STATE).orEmpty() else null
            return EngineHolder(extras, stateExtra, assets, filesDir)
        }

        // Loader thread only (the three below).
        private fun decodeStateExtra(base64: String, rows: List<ParameterRow>): StateFileDecode =
            when {
                base64.isEmpty() -> StateFileDecode.Refused("state extra is empty or not a text")
                base64.length > MAX_STATE_BASE64_CHARS -> StateFileDecode.Refused("state extra too long")
                else ->
                    try {
                        StateFileCodec.decode(Base64.getDecoder().decode(base64).decodeToString(), rows)
                    } catch (e: IllegalArgumentException) {
                        StateFileDecode.Refused("state extra is not base64: ${e.message ?: "IllegalArgumentException"}")
                    }
            }

        private fun readStateFile(resolver: ContentResolver, uri: Uri, rows: List<ParameterRow>): StateFileDecode =
            try {
                // One byte over the limit is read, so the codec's size check refuses an oversized file.
                val bytes = resolver.openInputStream(uri)?.use { it.readAtMost(StateFileCodec.MAX_FILE_BYTES + 1) }
                if (bytes == null) StateFileDecode.Refused("file not readable") else StateFileCodec.decode(bytes.decodeToString(), rows)
            } catch (e: IOException) {
                StateFileDecode.Refused("read failed: ${e.message ?: "IOException"}")
            }

        private fun InputStream.readAtMost(limit: Int): ByteArray {
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(READ_BUFFER_BYTES)
            while (out.size() < limit) {
                val n = read(buffer, 0, minOf(buffer.size, limit - out.size()))
                if (n < 0) break
                out.write(buffer, 0, n)
            }
            return out.toByteArray()
        }

        private fun writeStateFile(resolver: ContentResolver, uri: Uri, text: String): Boolean =
            try {
                resolver.openOutputStream(uri, WRITE_TRUNCATE)?.use { it.write(text.encodeToByteArray()) } != null
            } catch (e: IOException) {
                Log.w(TAG, "ZENEZING state: export failed: ${e.message ?: "IOException"}")
                false
            }

        private fun readExtras(intent: Intent): StartExtras {
            fun int(key: String): Int? = if (intent.hasExtra(key)) intent.getIntExtra(key, 0) else null

            // getBooleanExtra returns its default when an extra is present but not a boolean; only then do two opposite defaults differ.
            val wrongType = ArrayList<String>()

            fun flag(key: String): Boolean? {
                if (!intent.hasExtra(key)) return null
                val value = intent.getBooleanExtra(key, false)
                return if (value == intent.getBooleanExtra(key, true)) {
                    value
                } else {
                    wrongType.add(key)
                    null
                }
            }

            // A present extra that is not a text reads as "", which the parse refuses (getStringExtra gives null for it).
            fun text(key: String): String? = if (intent.hasExtra(key)) intent.getStringExtra(key).orEmpty() else null

            val parse =
                StartExtras.parse(
                    subBlockFrames = int(StartExtras.KEY_SUB_BLOCK),
                    bufferBursts = int(StartExtras.KEY_BURSTS),
                    trace = flag(StartExtras.KEY_TRACE),
                    effectTest = text(StartExtras.KEY_EFFECT_TEST),
                    effectsBypassed = flag(StartExtras.KEY_BYPASS),
                    performanceHint = text(StartExtras.KEY_PERFORMANCE_HINT),
                    padLayout = text(StartExtras.KEY_PAD_LAYOUT),
                    padShape = text(StartExtras.KEY_PAD_SHAPE),
                    animationHz = int(StartExtras.KEY_ANIMATION_HZ),
                    sparkles = text(StartExtras.KEY_SPARKLES),
                    slideEffect = text(StartExtras.KEY_SLIDE_EFFECT),
                    wrongTypeKeys = wrongType,
                )
            if (parse.rejectedKeys.isNotEmpty()) {
                Log.w(TAG, "ZENEZING audio: start extras refused, defaults kept: ${parse.rejectedKeys.joinToString(";")}")
            }
            return parse.extras
        }
    }
}
