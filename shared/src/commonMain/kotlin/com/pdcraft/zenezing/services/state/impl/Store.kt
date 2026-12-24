package com.pdcraft.zenezing.services.state.impl

import com.pdcraft.zenezing.services.state.api.Action
import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.Back
import com.pdcraft.zenezing.services.state.api.BankApplied
import com.pdcraft.zenezing.services.state.api.BankLoadFailed
import com.pdcraft.zenezing.services.state.api.BankLoaded
import com.pdcraft.zenezing.services.state.api.Celebrate
import com.pdcraft.zenezing.services.state.api.ChangeSubscriber
import com.pdcraft.zenezing.services.state.api.Clock
import com.pdcraft.zenezing.services.state.api.DeletePreset
import com.pdcraft.zenezing.services.state.api.DuplicatePreset
import com.pdcraft.zenezing.services.state.api.FlushScheduler
import com.pdcraft.zenezing.services.state.api.GestureEnded
import com.pdcraft.zenezing.services.state.api.GestureMoved
import com.pdcraft.zenezing.services.state.api.GestureStarted
import com.pdcraft.zenezing.services.state.api.GestureTick
import com.pdcraft.zenezing.services.state.api.HitCounter
import com.pdcraft.zenezing.services.state.api.MainThreadCheck
import com.pdcraft.zenezing.services.state.api.OpenLayer
import com.pdcraft.zenezing.services.state.api.PadHit
import com.pdcraft.zenezing.services.state.api.PresetsLoaded
import com.pdcraft.zenezing.services.state.api.RenamePreset
import com.pdcraft.zenezing.services.state.api.ResetAllPresets
import com.pdcraft.zenezing.services.state.api.ResetPreset
import com.pdcraft.zenezing.services.state.api.ResetToFactory
import com.pdcraft.zenezing.services.state.api.ResultReleaser
import com.pdcraft.zenezing.services.state.api.SelectBank
import com.pdcraft.zenezing.services.state.api.SelectPreset
import com.pdcraft.zenezing.services.state.api.SetAnimationRate
import com.pdcraft.zenezing.services.state.api.SetCpuReadout
import com.pdcraft.zenezing.services.state.api.SetDemoPlaying
import com.pdcraft.zenezing.services.state.api.SetEffect
import com.pdcraft.zenezing.services.state.api.SetFineTuneCents
import com.pdcraft.zenezing.services.state.api.SetFxTabVisible
import com.pdcraft.zenezing.services.state.api.SetGestureSlot
import com.pdcraft.zenezing.services.state.api.SetFormHits
import com.pdcraft.zenezing.services.state.api.SetFormInMs
import com.pdcraft.zenezing.services.state.api.SetFullScreenSnow
import com.pdcraft.zenezing.services.state.api.SetFormOutMs
import com.pdcraft.zenezing.services.state.api.SetGestureSpan
import com.pdcraft.zenezing.services.state.api.SetLayerStarts
import com.pdcraft.zenezing.services.state.api.SetMacro
import com.pdcraft.zenezing.services.state.api.SetMacroStrength
import com.pdcraft.zenezing.services.state.api.SetOctave
import com.pdcraft.zenezing.services.state.api.SetPadLayout
import com.pdcraft.zenezing.services.state.api.SetParameter
import com.pdcraft.zenezing.services.state.api.SetShowFxTabs
import com.pdcraft.zenezing.services.state.api.SetPadShape
import com.pdcraft.zenezing.services.state.api.SetShowNoteLabels
import com.pdcraft.zenezing.services.state.api.SetShowPro
import com.pdcraft.zenezing.services.state.api.SetSlideEffect
import com.pdcraft.zenezing.services.state.api.SetSnowMode
import com.pdcraft.zenezing.services.state.api.SetSparkles
import com.pdcraft.zenezing.services.state.api.SetStageBackground
import com.pdcraft.zenezing.services.state.api.SetTheme
import com.pdcraft.zenezing.services.state.api.SetTranspose
import com.pdcraft.zenezing.services.state.api.SetVelocityRange
import com.pdcraft.zenezing.services.state.api.SettingsLoaded
import com.pdcraft.zenezing.services.state.api.ShowView
import com.pdcraft.zenezing.services.state.api.State
import com.pdcraft.zenezing.services.state.api.StateImported
import com.pdcraft.zenezing.services.state.api.StoreFailureHandler
import com.pdcraft.zenezing.services.state.api.bendSemitones
import com.pdcraft.zenezing.services.state.api.isEffectOn
import com.pdcraft.zenezing.services.state.api.output
import com.pdcraft.zenezing.services.state.api.shownPadNotes
import com.pdcraft.zenezing.domain.catalogue.ParameterId
import com.pdcraft.zenezing.domain.festive.FestiveRules
import com.pdcraft.zenezing.domain.pitch.NO_MIDI
import com.pdcraft.zenezing.domain.touch.PadConfig
import com.pdcraft.zenezing.domain.touch.PadIndex
import com.pdcraft.zenezing.services.state.api.SetLanguage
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
     * action. Else a refused action leaves the state as it was and is reported once per kind.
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

    private val reportedRefusals = HashSet<RefusalKind>()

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

    // The reducer rejected the action, or a state type refused what it built (cause): the state stays. Reported once per kind, because a
    // faulty caller may send it on every frame.
    private fun refuse(state: State, action: Action, cause: IllegalArgumentException?) {
        val requested = requestedValue(action)
        record(action, old = loggedValue(state, action), new = requested, applied = false)
        if (!checksState && !reportedRefusals.add(refusalKind(action))) return
        val failure = IllegalStateException("ZENEZING store: refused ${actionTarget(action, state.rows)} -> $requested", cause)
        if (checksState) throw failure
        failures.onFailure(failure)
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
        if (flushing || !isAudioDirty) return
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
            if (row.macro == null && !row.gate && row.openedBy == null) continue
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

/** What the action log shows as old and new: the row's base, the effect's activity as 1 or 0, or the number of open layers. */
@Suppress("CyclomaticComplexMethod") // Exhaustive dispatch over sealed Action subtypes.
private fun loggedValue(state: State, action: Action): Float =
    when (action) {
        is SetParameter -> if (action.id.index in 0 until state.rows.size) state.base(action.id) else Float.NaN
        is SetEffect -> if (isEffectOn(state, action.effect)) 1f else 0f
        is OpenLayer, is Back -> state.layers.size.toFloat()
        is SelectBank, is BankLoaded, is BankLoadFailed, is BankApplied -> state.bank.request.value.toFloat()
        // Never logged: a hit changes no state.
        is PadHit -> Float.NaN
        is Celebrate -> state.celebration.toFloat()
        is SetDemoPlaying -> if (state.demoPlaying) 1f else 0f
        is SetTheme -> state.settings.theme.ordinal.toFloat()
        is SetLanguage -> state.settings.language.ordinal.toFloat()
        is SetVelocityRange -> (state.settings.minVelocity * VELOCITY_LOG_SCALE + state.settings.maxVelocity).toFloat()
        is SetLayerStarts -> (state.settings.mediumFrom * VELOCITY_LOG_SCALE + state.settings.loudFrom).toFloat()
        is SettingsLoaded -> state.settings.theme.ordinal.toFloat()
        is SetFxTabVisible -> if (action.card in state.visibleFxTabs) 1f else 0f
        is SetShowFxTabs -> if (state.settings.showFxTabs) 1f else 0f
        is ShowView -> state.playView.ordinal.toFloat()
        is SetShowPro -> if (state.settings.showPro) 1f else 0f
        is SetPadLayout -> state.settings.padLayout.ordinal.toFloat()
        is SetShowNoteLabels -> if (state.settings.showNoteLabels) 1f else 0f
        is SetGestureSpan -> state.settings.gestureSpan.ordinal.toFloat()
        is SetPadShape -> state.settings.padShape.ordinal.toFloat()
        is SetFormInMs -> state.settings.formInMs.toFloat()
        is SetFormOutMs -> state.settings.formOutMs.toFloat()
        is SetFormHits -> state.settings.formHits.toFloat()
        is SetSparkles -> if (state.settings.sparkles) 1f else 0f
        is SetCpuReadout -> if (state.settings.cpuReadout) 1f else 0f
        is SetFullScreenSnow -> if (state.settings.fullScreenSnow) 1f else 0f
        is SetSnowMode -> state.settings.snowMode.ordinal.toFloat()
        is SetStageBackground -> state.settings.stageBackground.ordinal.toFloat()
        is SetAnimationRate -> state.settings.animationRate.hz.toFloat()
        is SetSlideEffect -> state.settings.slideEffect.ordinal.toFloat()
        is SetTranspose -> state.pitch.transpose.toFloat()
        is SetOctave -> state.pitch.octave.toFloat()
        is SetFineTuneCents -> state.pitch.fineTuneCents.toFloat()
        is PresetsLoaded, is SelectPreset, is RenamePreset,
        is DuplicatePreset, is DeletePreset, is ResetPreset, is ResetAllPresets, is ResetToFactory, is StateImported,
        -> (state.presets.library?.presets?.size ?: 0).toFloat()
        is SetGestureSlot -> state.gestureSlots.of(action.direction).amount
        is SetMacro -> state.macros.of(action.macro)
        is SetMacroStrength -> state.macroStrengths.percent(action.effect)
        is GestureStarted, is GestureEnded -> state.gesture.x
        // Never logged: one per frame while sliding or gliding would push every other action out of the ring.
        is GestureMoved, is GestureTick -> Float.NaN
    }

private const val VELOCITY_LOG_SCALE = 1000

// The value a rejected action asked for; NaN where it is not one number.
private fun requestedValue(action: Action): Float =
    when (action) {
        is SetParameter -> action.value
        is SetEffect -> if (action.on) 1f else 0f
        is OpenLayer, is Back, is SelectBank, is BankLoaded, is BankLoadFailed, is BankApplied, is PadHit, is Celebrate,
        is SetTheme, is SetVelocityRange, is SettingsLoaded, is SetFxTabVisible, is SetShowFxTabs, is SetPadLayout, is SetShowNoteLabels,
        is SetLayerStarts,
        is SetTranspose, is SetOctave, is SetFineTuneCents, is PresetsLoaded, is SelectPreset,
        is RenamePreset, is DuplicatePreset, is DeletePreset, is ResetPreset, is ResetAllPresets, is ResetToFactory,
        is SetGestureSlot, is GestureStarted, is GestureMoved, is GestureEnded, is GestureTick, is SetGestureSpan,
        is SetPadShape, is SetFormInMs, is SetFormOutMs, is SetFormHits, is SetSparkles, is SetCpuReadout, is SetAnimationRate,
        is SetSlideEffect, is ShowView, is SetShowPro, is SetFullScreenSnow, is SetStageBackground, is StateImported,
        is SetDemoPlaying, is SetSnowMode, is SetLanguage,
        -> Float.NaN
        is SetMacro -> action.position
        is SetMacroStrength -> action.percent
    }

/** What a refusal is reported once per: each action [reduce] can reject, and the others together (a state type refused their value). */
private enum class RefusalKind { Parameter, Macro, MacroStrength, GestureStart, GestureMove, Hit, Load, Other }

@Suppress("ElseCaseInsteadOfExhaustiveWhen") // An action reduce never rejects has no kind of its own.
private fun refusalKind(action: Action): RefusalKind =
    when (action) {
        is SetParameter -> RefusalKind.Parameter
        is SetMacro -> RefusalKind.Macro
        is SetMacroStrength -> RefusalKind.MacroStrength
        is GestureStarted -> RefusalKind.GestureStart
        is GestureMoved -> RefusalKind.GestureMove
        is PadHit -> RefusalKind.Hit
        is SettingsLoaded, is StateImported -> RefusalKind.Load
        else -> RefusalKind.Other
    }
