package com.pdcraft.zenezing.effects.statefile

import com.pdcraft.zenezing.domain.catalogue.ParameterId
import com.pdcraft.zenezing.domain.presets.FactoryPresets
import com.pdcraft.zenezing.domain.settings.Settings
import com.pdcraft.zenezing.domain.statefile.StateFileCodec
import com.pdcraft.zenezing.services.state.api.ChangeSubscriber
import com.pdcraft.zenezing.services.state.api.GestureState
import com.pdcraft.zenezing.services.state.api.HitCounter
import com.pdcraft.zenezing.services.state.api.Sounds
import com.pdcraft.zenezing.services.state.api.State
import com.pdcraft.zenezing.services.state.api.phoneRows
import com.pdcraft.zenezing.services.state.api.stateFileOf
import com.pdcraft.zenezing.services.statefile.api.StateFileLoad
import com.pdcraft.zenezing.services.statefile.api.StateFileLog
import com.pdcraft.zenezing.services.statefile.api.StateFileStore
import kotlin.concurrent.Volatile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A change is written this long after the last one, when no pad was hit or held since. */
internal const val SAVE_DELAY_MS = 1_000L

/** Else after the first period of this length with no pad hit or held: at most twice as long after the last hit or lift. */
internal const val QUIET_MS = 5_000L

/**
 * Saves the state file, never while pads are played: a changed setting, phone row or Sound is written after [SAVE_DELAY_MS], or once
 * the pads were quiet for [QUIET_MS]; [flushPending] (`onPause`, `onStop`) writes at once. A failed write stays pending until the next
 * change or flush.
 */
// Main thread only; the store's calls and the encoding run on ioDispatcher, which is serial, so writes land in their order.
class StateFilePersistence(
    private val store: StateFileStore,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher,
    private val log: StateFileLog,
    private val states: StateFlow<State>,
    private val hits: HitCounter,
) : ChangeSubscriber {
    /** What tells that a state has something new to save. */
    private data class SaveMark(
        val settings: Settings,
        val phoneRows: Map<String, Float>,
        val dirtyRevision: Long,
        val switchRevision: Long,
    )

    /** One write; [saved] is set on ioDispatcher. */
    private class Write(val state: State) {
        @Volatile
        var saved = false
    }

    // Null until loadInitial gave what the store read: nothing is saved before.
    private var seen: SaveMark? = null
    private var pending: State? = null
    private var waitJob: Job? = null
    private var lastWrite: Write? = null
    private var writeJob: Job? = null

    /**
     * Reads the file once at start-up; what it gives counts as saved, so applying it to the store writes nothing. A store that throws
     * gives the defaults, and this process saves nothing: the file it did not read may be good.
     */
    @Suppress("TooGenericExceptionCaught") // The app starts whatever the load threw.
    suspend fun loadInitial(): StateFileLoad {
        val load =
            try {
                withContext(ioDispatcher) { store.load() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.log("ZENEZING statefile: load failed, defaults used, nothing is saved: $e")
                val factory = FactoryPresets.defaultLibrary()
                return StateFileLoad(StateFileCodec.defaults(states.value.rows, factory), factory)
            }
        seen = SaveMark(load.file.settings, load.file.phoneRows, dirtyRevision = 0L, switchRevision = 0L)
        return load
    }

    // Runs before a note (the store's flushAudio): a phone row comes with onSettingsChanged, a Sound's row with onPresetsChanged.
    override fun onParameterChanged(id: ParameterId, state: State) = Unit

    override fun onBankChanged(state: State) = Unit

    override fun onSettingsChanged(state: State) = onChanged(state)

    override fun onPresetsChanged(state: State) = onChanged(state)

    /** True when a change waits for its write, or the last write is still running or failed. */
    fun hasPendingWork(): Boolean = pending != null || lastWrite?.saved == false

    /** Waits for a running write, then writes what is still unsaved; no-op when clean. */
    suspend fun flushPending() {
        writeJob?.join()
        val unsaved = pending ?: lastWrite?.takeUnless { it.saved }?.state ?: return
        write(unsaved).join()
    }

    private fun onChanged(state: State) {
        val before = seen
        if (before == null || state.presets.sounds == Sounds.NotLoaded) return
        val mark = SaveMark(state.settings, phoneRows(state), state.presets.dirtyRevision, state.presets.switchRevision)
        if (mark == before) return
        seen = mark
        pending = state
        waitJob?.cancel()
        // Undispatched: the hits and the held pad are read now, so a hit before the scope's next turn still puts the write off.
        waitJob =
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                var waitMs = SAVE_DELAY_MS
                while (!isQuietFor(waitMs)) waitMs = QUIET_MS
                val _ = write(state)
            }
    }

    // Looks at the start and the end only, so a hit costs nothing. The gesture finger is the pad finger the store knows of.
    private suspend fun isQuietFor(ms: Long): Boolean {
        val hitsBefore = hits.total
        val heldBefore = isPadHeld()
        delay(ms)
        return hits.total == hitsBefore && !heldBefore && !isPadHeld()
    }

    private fun isPadHeld(): Boolean = states.value.gesture is GestureState.Touching

    private fun write(state: State): Job {
        waitJob?.cancel()
        waitJob = null
        pending = null
        val write = Write(state)
        lastWrite = write
        // Launched on the scope, not in the wait's job: cancelling that never cancels a write.
        val job =
            scope.launch(ioDispatcher) {
                val sounds = state.presets.sounds
                check(sounds is Sounds.Loaded) { "ZENEZING statefile: a write before the library is loaded" }
                write.saved = store.save(stateFileOf(state, sounds.library))
            }
        writeJob = job
        return job
    }
}
