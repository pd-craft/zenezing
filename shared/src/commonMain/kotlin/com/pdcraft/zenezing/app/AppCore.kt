package com.pdcraft.zenezing.app

import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.effects.audio.AudioSink
import com.pdcraft.zenezing.effects.audio.BankLoader
import com.pdcraft.zenezing.effects.statefile.StateFilePersistence
import com.pdcraft.zenezing.services.audio.api.LoadedBank
import com.pdcraft.zenezing.services.audio.api.NoteSender
import com.pdcraft.zenezing.services.state.api.BankLoaded
import com.pdcraft.zenezing.services.state.api.PreNoteFlush
import com.pdcraft.zenezing.services.state.api.PresetsLoaded
import com.pdcraft.zenezing.services.state.api.ResultReleaser
import com.pdcraft.zenezing.services.state.api.ResultSink
import com.pdcraft.zenezing.services.state.api.SettingsLoaded
import com.pdcraft.zenezing.services.state.api.State
import com.pdcraft.zenezing.services.state.impl.Store
import com.pdcraft.zenezing.services.statefile.api.StateFileLoad
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * The app's one wiring: the store, the way of a note to the engine and both effect handlers, over what [AppPorts] gives. The shell and
 * the test rigs build it, so the tests run what the app runs. Main thread only.
 */
class AppCore(private val ports: AppPorts) {
    val store: Store =
        Store(
            State.initial(ParameterCatalogue.rows),
            flushScheduler = ports.flushScheduler,
            clock = ports.clock,
            actionLogCapacity = ports.actionLogCapacity,
            mainThreadCheck = ports.mainThreadCheck,
            resultReleaser = ResultReleaser { if (it is BankLoaded) (it.bank as? LoadedBank)?.free(ports.engine) },
            failures = ports.failures,
            checksState = ports.checksState,
        )

    /** The pad canvas's way to the engine (the note path): flushes only a pending parameter or pitch change, never saving. */
    val notes = NoteSender(store.state, PreNoteFlush(store::flushAudio), ports.engine)

    private val persistence =
        StateFilePersistence(
            ports.stateFile,
            ports.scope,
            ports.stateFileDispatcher,
            ports.stateFileLog,
            store.state,
            store.hits,
        )

    private val sink =
        AudioSink(
            ports.engine,
            ParameterCatalogue.rows,
            BankLoader(ports.assets, ports.engine, ResultSink(store::send), ports.scope, ports.loaderDispatcher, ports.bankLog),
            store::dispatch,
            ports.scope,
            ports.bankLog,
        )

    init {
        // Before any load, so the saved settings, the Sounds and the active Sound's bank reach their handlers.
        store.subscribe(sink)
        store.subscribe(persistence)
        ports.scope.launch { store.readResults() }
    }

    /**
     * The start-up, once: reads the state file, then in one pass of the main thread applies the settings and the Sounds, runs what
     * [prepare] returned and flushes. [prepare] gets what was read and may suspend; its result adds the caller's own start actions.
     */
    suspend fun loadInitialState(prepare: suspend (StateFileLoad) -> (() -> Unit)) {
        val load = persistence.loadInitial()
        val applyOwn = prepare(load)
        store.dispatch(SettingsLoaded(load.file.settings, load.file.phoneRows))
        store.dispatch(PresetsLoaded(load.file.library, load.factory))
        applyOwn()
        store.flush()
    }

    /**
     * The engine's start or resume returned true: what a full command queue refused is sent again, and the clips of banks no longer
     * played are collected again.
     */
    fun onStreamStarted() = sink.onStreamStarted(store.state.value)

    /** The engine's stream stopped. */
    fun onStreamStopped() = sink.onStreamStopped()

    /** True when a flushed change is not in the state file yet; a change still pending in [store] does not count. */
    fun hasPendingWork(): Boolean = persistence.hasPendingWork()

    /** Writes at once what [hasPendingWork] tells of. */
    suspend fun flushPending() = persistence.flushPending()

    /** The end: cancels the scope and frees the clips of results never dispatched, now and later. The engine is closed after this. */
    fun close() {
        ports.scope.cancel()
        store.close()
    }
}
