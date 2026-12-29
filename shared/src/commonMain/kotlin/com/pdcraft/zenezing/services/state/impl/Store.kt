package com.pdcraft.zenezing.services.state.impl

import com.pdcraft.zenezing.domain.catalogue.NoEffect
import com.pdcraft.zenezing.domain.gesture.RowMacro
import com.pdcraft.zenezing.services.state.api.Action
import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.BankLoaded
import com.pdcraft.zenezing.services.state.api.Celebrate
import com.pdcraft.zenezing.services.state.api.ChangeSubscriber
import com.pdcraft.zenezing.services.state.api.Clock
import com.pdcraft.zenezing.services.state.api.FlushScheduler
import com.pdcraft.zenezing.services.state.api.GestureMoved
import com.pdcraft.zenezing.services.state.api.GestureTick
import com.pdcraft.zenezing.services.state.api.HitCounter
import com.pdcraft.zenezing.services.state.api.MainThreadCheck
import com.pdcraft.zenezing.services.state.api.PadHit
import com.pdcraft.zenezing.services.state.api.ResultReleaser
import com.pdcraft.zenezing.services.state.api.State
import com.pdcraft.zenezing.services.state.api.StoreFailureHandler
import com.pdcraft.zenezing.services.state.api.bendSemitones
import com.pdcraft.zenezing.services.state.api.output
import com.pdcraft.zenezing.services.state.api.shownPadNotes
import com.pdcraft.zenezing.domain.catalogue.ParameterId
import com.pdcraft.zenezing.domain.catalogue.RowSaved
import com.pdcraft.zenezing.domain.festive.FestiveRules
import com.pdcraft.zenezing.domain.pitch.NO_MIDI
import com.pdcraft.zenezing.domain.touch.PadConfig
import com.pdcraft.zenezing.domain.touch.PadIndex
import kotlin.reflect.KClass
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.yield

/** The one app store, owned by the process-level holder: [dispatch] → [reduce] → [state]; subscribers hear of changed rows in [flush]. */
// After warm-up a dispatch and a flush allocate nothing beyond what reduce allocates (test Dispatch_AllocatesNoMoreThanReduce).
@Suppress("LongParameterList") // The store's seams to its owner, each one hook, wired once.
class Store(
    initial: State,
    private val flushScheduler: FlushScheduler,
    private val clock: Clock,
    actionLogCapacity: Int,
    private val mainThreadCheck: MainThreadCheck?,
    /** Frees resources held by a background result that is never dispatched. */
    private val resultReleaser: ResultReleaser,
    /** Gets each failure the store caught and goes on after. */
    private val failures: StoreFailureHandler,
    /**
     * Debug builds: every new state is checked ([stateProblems]) before it is published, and a problem or a refused action throws at that
     * action. Else a refused action leaves the state as it was and is reported once per action type.
     */
    private val checksState: Boolean,
) {
    private val mutableState = MutableStateFlow(initial)

    /** For views only: conflated, so it may skip states; effect handlers subscribe instead. */
    val state: StateFlow<State> = mutableState.asStateFlow()

    val actionLog = ActionLog(actionLogCapacity)

    /** The hits played this session; the store counts each [PadHit]. */
    val hits = HitCounter(PadConfig.MAX_PAD_COUNT)

    // main thread only. shownPadNotes of the current state, NO_MIDI past the layout's pads: kept because a hit must not build that list.
    private val padNotes = IntArray(PadConfig.MAX_PAD_COUNT)

    private val subscribers = ArrayList<ChangeSubscriber>()

    // A loaded bank that is never dispatched (the channel closed with it inside, or a receive cancelled) frees its clips here.
    private val results = Channel<Action>(Channel.UNLIMITED, onUndeliveredElement = resultReleaser::release)

    // main thread only, like every member below except send. Two dirty sets: dispatch marks the pending one; flush swaps them and
    // raises from the other, so a dispatch made during a flush lands in the next pass. Rows are raised in first-changed order.
    private var pendingIds = IntArray(initial.rows.size)
    private var pendingFlags = BooleanArray(initial.rows.size)
    private var flushIds = IntArray(initial.rows.size)
    private var flushFlags = BooleanArray(initial.rows.size)
    private var pendingCount = 0
    private var pendingBank = false
    private var flushBank = false
    private var pendingSettings = false
    private var flushSettings = false
    private var pendingPitch = false
    private var flushPitch = false
    private var pendingPresets = false
    private var flushPresets = false
    private var flushing = false

    // The action types whose refusal is reported.
    private val reportedRefusals = ArrayList<KClass<out Action>>()

    init {
        readPadNotes(initial)
    }

    /** A change waits for the next [flush]. */
    val isDirty: Boolean get() = pendingCount > 0 || pendingBank || pendingSettings || pendingPitch || pendingPresets

    /** An audio-affecting change (parameter or pitch) waits for [flushAudio] before a note-on. */
    val isAudioDirty: Boolean get() = pendingCount > 0 || pendingPitch

    // main thread only
    fun subscribe(subscriber: ChangeSubscriber) {
        check(!flushing) { "ZENEZING store: subscribe during a flush" }
        subscribers.add(subscriber)
    }

    // main thread only (debug builds check it)
    fun dispatch(action: Action) {
        mainThreadCheck?.let { check(it.isMainThread()) { "ZENEZING store: dispatch off the main thread: $action" } }
        val before = mutableState.value
        // Only a limit of a state type (`require`) is caught: a cancellation or any other throw goes on to the caller.
        val result =
            try {
                reduce(before, action)
            } catch (e: IllegalArgumentException) {
                return refuse(before, action, e)
            }
        when (result) {
            Result.NoChange -> if (action is PadHit) countHit(action.pad)
            Result.Rejected -> refuse(before, action, cause = null)
            is Result.Applied -> {
                val after = result.state
                if (checksState) {
                    val problems = stateProblems(after, before)
                    check(problems.isEmpty()) { "ZENEZING store: ${actionTarget(action, after.rows)} makes an invalid state: $problems" }
                }
                mutableState.value = after
                markChanged(before, after)
                val layoutChanged = after.settings.padLayout != before.settings.padLayout
                if (layoutChanged) hits.resetPads()
                if (layoutChanged || after.engineBank !== before.engineBank) readPadNotes(after)
                if (action !is GestureMoved && action !is GestureTick) {
                    record(action, old = loggedValue(before, action), new = loggedValue(after, action), applied = true)
                }
            }
        }
    }

    // The reducer rejected the action, or a state type refused what it built (cause): the state stays. Reported once per action type,
    // because a faulty caller may send it on every frame.
    private fun refuse(state: State, action: Action, cause: IllegalArgumentException?) {
        val requested = requestedValue(action)
        record(action, old = loggedValue(state, action), new = requested, applied = false)
        if (!checksState) {
            if (isRefusalReported(action)) return
            reportedRefusals.add(action::class)
        }
        val failure = IllegalStateException("ZENEZING store: refused ${actionTarget(action, state.rows)} -> $requested", cause)
        if (checksState) throw failure
        failures.onFailure(failure)
    }

    // Asks the kept classes: `action::class` allocates on every call, and a refused action may come on every frame.
    private fun isRefusalReported(action: Action): Boolean {
        for (i in 0 until reportedRefusals.size) if (reportedRefusals[i].isInstance(action)) return true
        return false
    }

    private fun readPadNotes(state: State) {
        val notes = shownPadNotes(state)
        for (pad in padNotes.indices) padNotes[pad] = if (pad < notes.size) notes[pad] else NO_MIDI
    }

    // A celebration is the one hit that dispatches: a song's last note, or the FestiveRules.HITS_PER_CELEBRATIONth hit since the last
    // celebration (both at once: one celebration); the others allocate nothing.
    private fun countHit(pad: PadIndex) {
        val counted = hits.countHit(pad) == FestiveRules.HITS_PER_CELEBRATION.toLong()
        val song = hits.endsSong(padNotes[pad.value])
        if (counted || song) {
            hits.celebrated()
            dispatch(Celebrate(mutableState.value.celebration + 1, ActionSource.User))
        }
    }

    /**
     * Note-path fast flush: raises only pending parameter and pitch changes to subscribers, leaving bank, settings, and
     * preset persistence for the normal posted [flush] outside the note-path hot zone. Main thread only.
     */
    fun flushAudio() {
        // Before every note, mostly with nothing pending: that is asked first.
        if (!isAudioDirty || flushing) return
        flushing = true
        var failure: Exception? = null
        try {
            val count = beginAudioFlush()
            failure = flushParameters(count, failure)
            if (flushPitch) failure = flushPitchChange(failure)
        } finally {
            flushing = false
        }
        failure?.let(failures::onFailure)
    }

    /**
     * Raises each row changed before this call once, in first-changed order, to every subscriber; their dispatches land in the next pass.
     */
    // main thread only. A subscriber that throws does not stop the others and is not told of that change again (it would fail again, pass
    // after pass); the first failure goes to the failure handler after this pass, the later ones as its suppressed exceptions.
    fun flush() {
        if (flushing) return
        flushing = true
        var failure: Exception? = null
        try {
            val count = beginFlush()
            failure = flushParameters(count, failure)
            if (flushBank) failure = flushBankChange(failure)
            if (flushSettings) failure = flushSettingsChange(failure)
            if (flushPitch) failure = flushPitchChange(failure)
            if (flushPresets) failure = flushPresetsChange(failure)
        } finally {
            flushing = false
        }
        failure?.let(failures::onFailure)
    }

    @Suppress("TooGenericExceptionCaught") // Isolates subscriber exceptions so the other subscribers still run.
    private fun flushParameters(count: Int, initialFailure: Exception?): Exception? {
        var failure = initialFailure
        for (i in 0 until count) {
            val index = flushIds[i]
            flushFlags[index] = false
            val id = ParameterId(index)
            for (s in 0 until subscribers.size) {
                // Caught only to keep the other subscribers running; the failure handler gets it after the pass.
                try {
                    subscribers[s].onParameterChanged(id, mutableState.value)
                } catch (e: Exception) {
                    failure = recordFlushFailure(failure, e)
                }
            }
        }
        return failure
    }

    @Suppress("TooGenericExceptionCaught") // Isolates subscriber exceptions so the other subscribers still run.
    private fun flushBankChange(initialFailure: Exception?): Exception? {
        var failure = initialFailure
        flushBank = false
        for (s in 0 until subscribers.size) {
            // As above.
            try {
                subscribers[s].onBankChanged(mutableState.value)
            } catch (e: Exception) {
                failure = recordFlushFailure(failure, e)
            }
        }
        return failure
    }

    @Suppress("TooGenericExceptionCaught") // Isolates subscriber exceptions so the other subscribers still run.
    private fun flushSettingsChange(initialFailure: Exception?): Exception? {
        var failure = initialFailure
        flushSettings = false
        for (s in 0 until subscribers.size) {
            try {
                subscribers[s].onSettingsChanged(mutableState.value)
            } catch (e: Exception) {
                failure = recordFlushFailure(failure, e)
            }
        }
        return failure
    }

    @Suppress("TooGenericExceptionCaught") // Isolates subscriber exceptions so the other subscribers still run.
    private fun flushPitchChange(initialFailure: Exception?): Exception? {
        var failure = initialFailure
        flushPitch = false
        for (s in 0 until subscribers.size) {
            try {
                subscribers[s].onPitchChanged(mutableState.value)
            } catch (e: Exception) {
                failure = recordFlushFailure(failure, e)
            }
        }
        return failure
    }

    @Suppress("TooGenericExceptionCaught") // Isolates subscriber exceptions so the other subscribers still run.
    private fun flushPresetsChange(initialFailure: Exception?): Exception? {
        var failure = initialFailure
        flushPresets = false
        for (s in 0 until subscribers.size) {
            try {
                subscribers[s].onPresetsChanged(mutableState.value)
            } catch (e: Exception) {
                failure = recordFlushFailure(failure, e)
            }
        }
        return failure
    }

    private fun recordFlushFailure(current: Exception?, next: Exception): Exception {
        if (current == null) return next
        current.addSuppressed(next)
        return current
    }

    /** Any thread: hands a background result to the main thread, where [readResults] dispatches it in its own pass. */
    fun send(action: Action) {
        // Fails only after close (the holder's end): the late result is dropped.
        if (results.trySend(action).isFailure) resultReleaser.release(action)
    }

    /**
     * Runs in the holder's scope on the main dispatcher (not `.immediate`); dispatches each result and flushes its changes at once,
     * then yields, so each gets its own pass. A loaded bank for an older request is freed instead (it never reaches [reduce]).
     */
    // Flushing at once hands a Loaded bank's clips to the sink before any later action (a newer bank pick) can replace that state.
    // A result that fails goes to the failure handler and the next one is read: without its reader no bank load would ever complete.
    suspend fun readResults() {
        for (action in results) {
            applyResult(action)
            yield()
        }
    }

    @Suppress("TooGenericExceptionCaught") // One failed result must not end the reader, whatever it threw.
    private fun applyResult(action: Action) {
        try {
            if (action is BankLoaded && isStaleBankResult(mutableState.value, action)) {
                resultReleaser.release(action)
            } else {
                dispatch(action)
                flush()
            }
        } catch (e: Exception) {
            failures.onFailure(e)
        }
    }

    /** At the holder's end, after its scope is cancelled: results still waiting, and any sent later, are dropped (their clips freed). */
    fun close() {
        results.cancel()
    }

    private fun record(action: Action, old: Float, new: Float, applied: Boolean) {
        if (actionLog.capacity > 0) actionLog.record(clock.nowNs(), action, old, new, applied)
    }

    private fun markChanged(before: State, after: State) {
        var baseChanged = false
        for (index in 0 until before.rows.size) {
            val id = ParameterId(index)
            if (before.base(id) != after.base(id)) {
                markDirty(index)
                // Saved with the settings: their mark stays past flushAudio, so saving never runs before a note.
                if (before.rows[index].saved == RowSaved.Phone) markSettingsDirty()
                baseChanged = true
            }
        }
        if (before.bank !== after.bank) markBankDirty()
        if (before.settings != after.settings) markSettingsDirty()
        if (before.pitch != after.pitch) markPitchDirty()
        if (before.presets !== after.presets) markPresetsDirty()
        val pushChanged =
            before.gesture !== after.gesture || before.gestureSlots !== after.gestureSlots || before.macros !== after.macros ||
                before.macroStrengths !== after.macroStrengths
        if (baseChanged || pushChanged) markModulationChanged(before, after)
    }

    // A row's output moves with its macro or (a gate or opened-by row) an effect's push, and (an opened-by row) with another row's
    // base, which switches the opening effect; the bend rides on the pitch event.
    private fun markModulationChanged(before: State, after: State) {
        for (index in 0 until before.rows.size) {
            val row = before.rows[index]
            if (row.macro is RowMacro.None && !row.gate && row.openedBy is NoEffect) continue
            val id = ParameterId(index)
            if (output(before, id) != output(after, id)) markDirty(index)
        }
        if (bendSemitones(before) != bendSemitones(after)) markPitchDirty()
    }

    private fun markBankDirty() {
        if (pendingBank) return
        val wasClean = !isDirty
        pendingBank = true
        if (wasClean) flushScheduler.scheduleFlush()
    }

    private fun markSettingsDirty() {
        if (pendingSettings) return
        val wasClean = !isDirty
        pendingSettings = true
        if (wasClean) flushScheduler.scheduleFlush()
    }

    private fun markPitchDirty() {
        if (pendingPitch) return
        val wasClean = !isDirty
        pendingPitch = true
        if (wasClean) flushScheduler.scheduleFlush()
    }

    private fun markPresetsDirty() {
        if (pendingPresets) return
        val wasClean = !isDirty
        pendingPresets = true
        if (wasClean) flushScheduler.scheduleFlush()
    }

    private fun markDirty(index: Int) {
        if (pendingFlags[index]) return
        val wasClean = !isDirty
        pendingFlags[index] = true
        pendingIds[pendingCount++] = index
        if (wasClean) flushScheduler.scheduleFlush()
    }

    private fun beginAudioFlush(): Int {
        val ids = pendingIds
        pendingIds = flushIds
        flushIds = ids
        val flags = pendingFlags
        pendingFlags = flushFlags
        flushFlags = flags
        val count = pendingCount
        pendingCount = 0
        flushPitch = pendingPitch
        pendingPitch = false
        return count
    }

    private fun beginFlush(): Int {
        val count = beginAudioFlush()
        flushBank = pendingBank
        pendingBank = false
        flushSettings = pendingSettings
        pendingSettings = false
        flushPresets = pendingPresets
        pendingPresets = false
        return count
    }
}
