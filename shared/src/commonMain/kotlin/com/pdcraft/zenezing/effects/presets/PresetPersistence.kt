package com.pdcraft.zenezing.effects.presets

import com.pdcraft.zenezing.domain.catalogue.ParameterId
import com.pdcraft.zenezing.domain.presets.PresetLibrary
import com.pdcraft.zenezing.services.presets.api.PresetLoadResult
import com.pdcraft.zenezing.services.presets.api.PresetStore
import com.pdcraft.zenezing.services.state.api.ChangeSubscriber
import com.pdcraft.zenezing.services.state.api.State
import com.pdcraft.zenezing.services.state.api.captureActivePreset
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Effect handler that autosaves the active preset after [debounceMs] (2.0 s default), flushes immediately on preset
 * switch, and flushes synchronously via [flushPending] on `onPause`/`onStop` (only when dirty).
 * Snapshots are captured on the main thread and written sequentially on [ioDispatcher] with a monotonic sequence number.
 */
// Main thread only for subscribe callbacks, loadInitial completion, and flushPending entry; IO runs on ioDispatcher.
class PresetPersistence(
    private val presetStore: PresetStore,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher,
    private val debounceMs: Long = DEFAULT_DEBOUNCE_MS,
) : ChangeSubscriber {
    private var loaded = false
    private var readOnlyNewerSchema = false
    private var lastDirtyRevision = 0L
    private var lastSwitchRevision = 0L
    private var pendingSnapshot: PresetLibrary? = null
    private var nextSequence = 1L
    private var debounceJob: Job? = null
    private var inFlightWrite: Job? = null

    /** Loads the preset library once at start-up on [ioDispatcher]. */
    suspend fun loadInitial(): PresetLoadResult {
        val result = withContext(ioDispatcher) { presetStore.load() }
        loaded = true
        readOnlyNewerSchema = result.library.readOnlyNewerSchema
        lastDirtyRevision = 0L
        lastSwitchRevision = 0L
        return result
    }

    override fun onParameterChanged(id: ParameterId, state: State) = Unit

    override fun onBankChanged(state: State) = Unit

    override fun onPresetsChanged(state: State) {
        val presets = state.presets
        val writableLib = presets.library?.takeUnless { it.readOnlyNewerSchema }
        if (!loaded || readOnlyNewerSchema || writableLib == null) return

        if (presets.switchRevision != lastSwitchRevision) {
            lastSwitchRevision = presets.switchRevision
            lastDirtyRevision = presets.dirtyRevision
            debounceJob?.cancel()
            debounceJob = null
            pendingSnapshot = null
            captureActivePreset(state)?.let(::enqueueWrite)
        } else if (presets.dirtyRevision != lastDirtyRevision) {
            lastDirtyRevision = presets.dirtyRevision
            captureActivePreset(state)?.let(::scheduleDebouncedWrite)
        }
    }

    /** True when a debounced write is waiting or an IO write is still running. */
    fun hasPendingWork(): Boolean = pendingSnapshot != null || inFlightWrite?.isActive == true

    /** Synchronously flushes any dirty pending write (and awaits an in-flight write) on [ioDispatcher]; no-op when clean. */
    suspend fun flushPending() {
        if (!loaded || readOnlyNewerSchema) return
        debounceJob?.cancel()
        debounceJob = null
        val snapshot = pendingSnapshot
        if (snapshot != null) {
            pendingSnapshot = null
            val seq = nextSequence++
            val _ = withContext(ioDispatcher) { presetStore.save(snapshot, seq) }
            return
        }
        inFlightWrite?.join()
    }

    private fun scheduleDebouncedWrite(snapshot: PresetLibrary) {
        pendingSnapshot = snapshot
        debounceJob?.cancel()
        debounceJob =
            scope.launch {
                delay(debounceMs)
                val toWrite = pendingSnapshot ?: return@launch
                pendingSnapshot = null
                enqueueWrite(toWrite)
            }
    }

    private fun enqueueWrite(snapshot: PresetLibrary) {
        val seq = nextSequence++
        // Launch on parent scope so cancelling debounceJob in flushPending never cancels an in-flight write.
        val writeJob =
            scope.launch(ioDispatcher) {
                val _ = presetStore.save(snapshot, seq)
            }
        inFlightWrite = writeJob
    }

    companion object {
        const val DEFAULT_DEBOUNCE_MS = 2000L
    }
}
