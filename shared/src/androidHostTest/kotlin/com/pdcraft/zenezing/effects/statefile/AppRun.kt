package com.pdcraft.zenezing.effects.statefile

import com.pdcraft.zenezing.app.AppCore
import com.pdcraft.zenezing.app.AppPorts
import com.pdcraft.zenezing.app.StartGate
import com.pdcraft.zenezing.domain.bank.BANK_CELLO
import com.pdcraft.zenezing.domain.bank.BANK_DAN_TRANH
import com.pdcraft.zenezing.domain.bank.BANK_HAND_CHIMES
import com.pdcraft.zenezing.domain.bank.BANK_KIT_FUN
import com.pdcraft.zenezing.domain.bank.BANK_PIANO
import com.pdcraft.zenezing.domain.bank.BANK_RECORDER
import com.pdcraft.zenezing.domain.bank.BankId
import com.pdcraft.zenezing.domain.bank.FIRST_BANK
import com.pdcraft.zenezing.domain.bank.TestBank
import com.pdcraft.zenezing.domain.bank.manifestJson
import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.catalogue.ParameterId
import com.pdcraft.zenezing.domain.catalogue.RowSaved
import com.pdcraft.zenezing.domain.presets.FactoryPresets
import com.pdcraft.zenezing.domain.presets.PresetId
import com.pdcraft.zenezing.domain.presets.bundledFactoryFile
import com.pdcraft.zenezing.domain.statefile.StateFileCodec
import com.pdcraft.zenezing.domain.statefile.StateFileDecode
import com.pdcraft.zenezing.domain.touch.PadIndex
import com.pdcraft.zenezing.services.assets.api.AssetRead
import com.pdcraft.zenezing.services.assets.api.AssetSource
import com.pdcraft.zenezing.services.audio.api.FakeAudioEngine
import com.pdcraft.zenezing.services.state.api.Action
import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.PadHit
import com.pdcraft.zenezing.services.state.api.SelectPreset
import com.pdcraft.zenezing.services.state.api.SetParameter
import com.pdcraft.zenezing.services.state.api.State
import com.pdcraft.zenezing.services.state.api.StateImported
import com.pdcraft.zenezing.services.state.api.stateFileOf
import com.pdcraft.zenezing.services.state.impl.ACTION_LOG_CAPACITY
import com.pdcraft.zenezing.services.state.impl.Store
import com.pdcraft.zenezing.services.state.impl.TickingClock
import com.pdcraft.zenezing.services.state.impl.loadedSounds
import com.pdcraft.zenezing.services.statefile.impl.PrivateStateFileStore
import com.pdcraft.zenezing.services.statefile.impl.StateFileSystem
import kotlin.test.assertEquals
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope

/** The factory file the app ships. */
internal val shippedFactory: ByteArray by lazy { bundledFactoryFile().readBytes() }

// Small banks: every bank load reads the whole manifest again, and these tests load thousands.
private val sampleFiles: Map<String, ByteArray> by lazy {
    val ids = listOf(FIRST_BANK, BANK_RECORDER, BANK_CELLO, BANK_HAND_CHIMES, BANK_PIANO, BANK_KIT_FUN, BANK_DAN_TRANH)
    val banks = ids.map { TestBank(it.value, twoLayers = true, padCount = 5) }.toTypedArray()
    banks.fold(mapOf("samples/manifest.json" to manifestJson(*banks).encodeToByteArray())) { files, bank -> files + bank.assets() }
}

/** What a user finds again after a restart; [values] are the rows' base values but the never saved ones', -0 as the 0 it sounds like. */
internal data class Seen(val text: String, val values: Map<String, Float>, val bank: BankId)

/**
 * One process of the app over the files of [fs]: the app's own wiring ([AppCore]) with the real file store, started as the holder
 * (`EngineHolder` in androidApp) does it, over a fake engine and test banks. Another run over the same files is a restart. Time is virtual.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class AppRun(
    private val test: TestScope,
    fs: StateFileSystem,
    factoryFile: ByteArray = shippedFactory,
    /** A debug build; false: a release build, whose refused actions go into [refusals]. */
    debug: Boolean = true,
) {
    private val rows = ParameterCatalogue.rows
    private val job = SupervisorJob(test.backgroundScope.coroutineContext[Job])

    // The end of the process at a fault point is the test's own; any other throw is reported to the test.
    private val throws =
        CoroutineExceptionHandler { context, thrown ->
            if (thrown !is ProcessEnded) test.coroutineContext[CoroutineExceptionHandler]!!.handleException(context, thrown)
        }
    private val scope = CoroutineScope(job + StandardTestDispatcher(test.testScheduler) + throws)
    private val background = StandardTestDispatcher(test.testScheduler)
    private val assetSource =
        AssetSource { path ->
            val bytes = if (path == FactoryPresets.ASSET_PATH) factoryFile else sampleFiles[path]
            bytes?.let(AssetRead::Bytes) ?: AssetRead.Missing
        }

    val engine = FakeAudioEngine()
    val logs = ArrayList<String>()
    val refusals = ArrayList<Exception>()
    private val core =
        AppCore(
            AppPorts(
                engine = engine,
                assets = assetSource,
                stateFile = PrivateStateFileStore(fs, rows, assetSource, logs::add),
                scope = scope,
                loaderDispatcher = background,
                stateFileDispatcher = background,
                flushScheduler = { scope.launch { flush() } },
                clock = TickingClock(),
                actionLogCapacity = ACTION_LOG_CAPACITY,
                mainThreadCheck = null,
                failures = { if (debug) throw it else refusals.add(it) },
                checksState = debug,
                bankLog = logs::add,
                stateFileLog = logs::add,
            ),
        )
    val store: Store = core.store
    val notes = core.notes

    /** Frames drawn: one, once the start-up load ended. */
    var frames = 0
        private set

    /** The app's jobs that still run. */
    val runningJobs: Int get() = job.children.count()

    val hasPendingWork: Boolean get() = core.hasPendingWork()

    val state: State get() = store.state.value

    init {
        core.onStreamStarted()
        val gate = StartGate()
        val _ = gate.whenOpen { frames++ }
        scope.launch {
            gate.openAfter {
                core.loadInitialState { {} }
            }
        }
        settle()
        assertEquals(1, frames, "first frame")
    }

    private fun flush() = store.flush()

    /** Runs all that is due now. */
    fun settle() = test.testScheduler.runCurrent()

    /** Lets [ms] pass. */
    fun advance(ms: Long) {
        test.testScheduler.advanceTimeBy(ms)
        settle()
    }

    /** [actions] in one pass of the main thread, then what they started. */
    fun act(vararg actions: Action) {
        for (action in actions) store.dispatch(action)
        settle()
    }

    fun set(key: String, value: Float) = act(SetParameter(id(key), value, ActionSource.User))

    fun hit() = act(PadHit(PadIndex(0), ActionSource.User))

    fun play(sound: PresetId) = act(SelectPreset(sound, ActionSource.User))

    fun value(key: String): Float = state.base(id(key))

    private fun id(key: String): ParameterId = ParameterCatalogue.idOf(rows, key)

    /** `onPause`, `onStop`. */
    suspend fun pause() {
        if (store.isDirty) store.flush()
        if (core.hasPendingWork()) core.flushPending()
    }

    /** The process ends here, with nothing written on the way. */
    fun kill() {
        core.close()
        settle()
    }

    /** Closed from Recents: paused, then ended. */
    suspend fun close() {
        pause()
        kill()
    }

    /** Settings' Export state. */
    fun export(): String {
        val file = stateFileOf(state, state.loadedSounds().library)
        return StateFileCodec.encode(file, rows, state.loadedSounds().factory).decodeToString()
    }

    /** Settings' Import state; false when [bytes] are refused. */
    fun import(bytes: ByteArray): Boolean {
        val decoded = StateFileCodec.decodeImport(bytes, rows, state.loadedSounds().factory)
        if (decoded !is StateFileDecode.Valid) return false
        val before = state
        act(StateImported(decoded.file.settings, decoded.file.phoneRows, decoded.file.library))
        return state !== before
    }

    fun import(text: String): Boolean = import(text.encodeToByteArray())

    fun seen(): Seen {
        val saved = rows.filter { it.saved != RowSaved.Never }
        val playing = stateFileOf(state, state.loadedSounds().library).library.activePreset()
        return Seen(export(), saved.associate { it.key to value(it.key) + 0f }, playing.bank)
    }
}
