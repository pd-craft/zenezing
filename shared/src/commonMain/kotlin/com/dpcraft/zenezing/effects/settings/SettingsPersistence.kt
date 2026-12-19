package com.dpcraft.zenezing.effects.settings

import com.dpcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.dpcraft.zenezing.domain.catalogue.ParameterId
import com.dpcraft.zenezing.domain.catalogue.ParameterRow
import com.dpcraft.zenezing.domain.settings.StoredSettings
import com.dpcraft.zenezing.services.settings.api.SettingsReadResult
import com.dpcraft.zenezing.services.settings.api.SettingsStore
import com.dpcraft.zenezing.services.state.api.ChangeSubscriber
import com.dpcraft.zenezing.services.state.api.State
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Effect handler that persists the [Settings] slice and the two phone-owned output rows (`output.lowcut`, `output.limiter`) through one
 * serial writer ([ioDispatcher]). Debounces normal edits and flushes on [flushPending] (only when dirty).
 */
// Main thread only for subscribe callbacks, loadInitial completion, and flushSync; IO runs on ioDispatcher.
class SettingsPersistence(
    private val settingsStore: SettingsStore,
    rows: List<ParameterRow>,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher,
    private val debounceMs: Long = DEFAULT_DEBOUNCE_MS,
) : ChangeSubscriber {
    private val lowCutId: ParameterId? = ParameterCatalogue.find(rows, ParameterCatalogue.KEY_OUTPUT_LOW_CUT)
    private val limiterId: ParameterId? = ParameterCatalogue.find(rows, ParameterCatalogue.KEY_OUTPUT_LIMITER)

    private var loaded = false
    private var newerVersion = false
    private var lastPersisted: StoredSettings? = null
    private var pendingSnapshot: StoredSettings? = null
    private var debounceJob: Job? = null
    private var inFlightWrite: Job? = null

    /** Reads settings once on [ioDispatcher]; records the initial snapshot so applying it to the store does not trigger a write. */
    suspend fun loadInitial(initialState: State): SettingsReadResult {
        val result = withContext(ioDispatcher) { settingsStore.load() }
        loaded = true
        newerVersion = result.newerVersion
        val effectiveLowCut = result.stored.lowCut ?: lowCutId?.let(initialState::base)
        val effectiveLimiter = result.stored.limiter ?: limiterId?.let(initialState::base)
        lastPersisted = StoredSettings(result.stored.settings, effectiveLowCut, effectiveLimiter)
        return result
    }

    override fun onParameterChanged(id: ParameterId, state: State) {
        if (id != lowCutId && id != limiterId) return
        scheduleSave(state)
    }

    override fun onBankChanged(state: State) = Unit

    override fun onSettingsChanged(state: State) {
        scheduleSave(state)
    }

    /** True when a debounced write is waiting or an IO write is still running. */
    fun hasPendingWork(): Boolean = pendingSnapshot != null || inFlightWrite?.isActive == true

    /** Flushes any dirty pending write (and awaits an in-flight write) on [ioDispatcher]; no-op when clean. */
    suspend fun flushPending() {
        if (!loaded || newerVersion) return
        debounceJob?.cancel()
        debounceJob = null
        val snapshot = pendingSnapshot
        if (snapshot != null) {
            pendingSnapshot = null
            lastPersisted = snapshot
            withContext(ioDispatcher) { settingsStore.save(snapshot) }
            return
        }
        inFlightWrite?.join()
    }

    private fun scheduleSave(state: State) {
        if (!loaded || newerVersion) return
        val snapshot = snapshotOf(state)
        if (snapshot == lastPersisted) {
            pendingSnapshot = null
            debounceJob?.cancel()
            debounceJob = null
            return
        }
        pendingSnapshot = snapshot
        debounceJob?.cancel()
        debounceJob =
            scope.launch {
                delay(debounceMs)
                val toWrite = pendingSnapshot ?: return@launch
                pendingSnapshot = null
                lastPersisted = toWrite
                // Launch on parent scope so cancelling debounceJob in flushPending never cancels an in-flight write.
                val writeJob = scope.launch(ioDispatcher) { settingsStore.save(toWrite) }
                inFlightWrite = writeJob
                writeJob.join()
            }
    }

    /** What this handler saves of [state]: the settings slice and the two phone output rows' base values (the state file's too). */
    fun snapshotOf(state: State): StoredSettings =
        StoredSettings(
            settings = state.settings,
            lowCut = lowCutId?.let(state::base),
            limiter = limiterId?.let(state::base),
        )

    companion object {
        const val DEFAULT_DEBOUNCE_MS = 300L
    }
}
