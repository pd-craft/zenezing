@file:Suppress("MatchingDeclarationName") // Holds Result and reduce() together.

package com.pdcraft.zenezing.services.state.impl

import com.pdcraft.zenezing.domain.catalogue.Effect
import com.pdcraft.zenezing.domain.catalogue.FoundRow
import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.catalogue.ParameterRow
import com.pdcraft.zenezing.domain.catalogue.RowSaved
import com.pdcraft.zenezing.domain.catalogue.RowSwitch
import com.pdcraft.zenezing.services.state.api.Action
import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.Back
import com.pdcraft.zenezing.services.state.api.BankApplied
import com.pdcraft.zenezing.services.state.api.BankLoadFailed
import com.pdcraft.zenezing.services.state.api.BankLoaded
import com.pdcraft.zenezing.services.state.api.BankState
import com.pdcraft.zenezing.services.state.api.EngineBank
import com.pdcraft.zenezing.services.state.api.Celebrate
import com.pdcraft.zenezing.services.state.api.DeletePreset
import com.pdcraft.zenezing.services.state.api.DuplicatePreset
import com.pdcraft.zenezing.services.state.api.GestureEnded
import com.pdcraft.zenezing.services.state.api.GestureMoved
import com.pdcraft.zenezing.services.state.api.GestureStarted
import com.pdcraft.zenezing.services.state.api.GestureStopped
import com.pdcraft.zenezing.services.state.api.GestureTick
import com.pdcraft.zenezing.services.state.api.OpenLayer
import com.pdcraft.zenezing.services.state.api.PadHit
import com.pdcraft.zenezing.services.state.api.PlayView
import com.pdcraft.zenezing.services.state.api.PresetsLoaded
import com.pdcraft.zenezing.services.state.api.RenamePreset
import com.pdcraft.zenezing.services.state.api.ResetAllPresets
import com.pdcraft.zenezing.services.state.api.ResetPreset
import com.pdcraft.zenezing.services.state.api.ResetToFactory
import com.pdcraft.zenezing.services.state.api.RequestId
import com.pdcraft.zenezing.services.state.api.SelectBank
import com.pdcraft.zenezing.services.state.api.SelectPreset
import com.pdcraft.zenezing.services.state.api.SetEffect
import com.pdcraft.zenezing.services.state.api.SetFineTuneCents
import com.pdcraft.zenezing.services.state.api.SetFxTabVisible
import com.pdcraft.zenezing.services.state.api.SetGestureSlot
import com.pdcraft.zenezing.services.state.api.SetAnimationRate
import com.pdcraft.zenezing.services.state.api.SetCpuReadout
import com.pdcraft.zenezing.services.state.api.SetDemoPlaying
import com.pdcraft.zenezing.services.state.api.SetFormHits
import com.pdcraft.zenezing.services.state.api.SetFormInMs
import com.pdcraft.zenezing.services.state.api.SetFormOutMs
import com.pdcraft.zenezing.services.state.api.SetFullScreenSnow
import com.pdcraft.zenezing.services.state.api.SetGestureSpan
import com.pdcraft.zenezing.services.state.api.SetLayerStarts
import com.pdcraft.zenezing.services.state.api.SetMacro
import com.pdcraft.zenezing.services.state.api.SetMacroStrength
import com.pdcraft.zenezing.services.state.api.SetOctave
import com.pdcraft.zenezing.services.state.api.SetPadLayout
import com.pdcraft.zenezing.services.state.api.SetPadShape
import com.pdcraft.zenezing.services.state.api.SetParameter
import com.pdcraft.zenezing.services.state.api.SetShowFxTabs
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
import com.pdcraft.zenezing.services.state.api.Sounds
import com.pdcraft.zenezing.services.state.api.State
import com.pdcraft.zenezing.services.state.api.StateImported
import com.pdcraft.zenezing.services.state.api.consumesBack
import com.pdcraft.zenezing.services.state.api.demoMayPlay
import com.pdcraft.zenezing.services.state.api.hitsPlay
import com.pdcraft.zenezing.services.state.api.isDemoLayout
import com.pdcraft.zenezing.services.state.api.isShownBy
import com.pdcraft.zenezing.domain.bank.BANK_HAND_CHIMES
import com.pdcraft.zenezing.domain.bank.BankFailure
import com.pdcraft.zenezing.domain.bank.BankId
import com.pdcraft.zenezing.domain.bank.FIRST_BANK
import com.pdcraft.zenezing.domain.catalogue.ParameterId
import com.pdcraft.zenezing.domain.catalogue.clamp
import com.pdcraft.zenezing.domain.festive.HitEnvelope
import com.pdcraft.zenezing.domain.festive.PadShapeStyle
import com.pdcraft.zenezing.domain.pitch.PitchMath
import com.pdcraft.zenezing.domain.settings.Settings
import com.pdcraft.zenezing.domain.touch.PadConfig
import com.pdcraft.zenezing.services.state.api.SetLanguage

/** Outcome of [reduce]; only [Applied] carries a new state, so a no-change or a rejection allocates nothing. */
sealed interface Result {
    class Applied(val state: State) : Result

    data object NoChange : Result

    data object Rejected : Result
}

/** The store's rules: pure, never writes [state]. An action that takes away what a playing demo needs ([demoMayPlay]) also stops it. */
fun reduce(state: State, action: Action): Result {
    val result = reduceAction(state, action)
    // The first check ends it for every hit and move while no demo plays.
    if (!state.demoPlaying || result !is Result.Applied || demoMayPlay(result.state)) return result
    return Result.Applied(result.state.withDemoPlaying(false))
}

@Suppress("LongMethod", "CyclomaticComplexMethod") // Exhaustive dispatch over sealed Action subtypes.
private fun reduceAction(state: State, action: Action): Result =
    when (action) {
        is SetParameter -> reduceParameter(state, action)
        is SetEffect -> reduceEffect(state, action)
        is OpenLayer -> if (action.layer in state.layers) Result.NoChange else Result.Applied(state.withLayers(state.layers + action.layer))
        is Back -> reduceBack(state)
        is SelectBank -> reduceSelectBank(state, action)
        is BankLoaded ->
            if (isStaleBankResult(state, action)) {
                Result.NoChange
            } else {
                Result.Applied(state.withBank(BankState.Loaded(action.bank, action.request)))
            }
        is BankLoadFailed -> reduceBankFailed(state, action)
        is BankApplied -> reduceBankApplied(state, action)
        is PadHit -> if (action.pad.value in 0 until PadConfig.MAX_PAD_COUNT) Result.NoChange else Result.Rejected
        is Celebrate ->
            if (action.index <= state.celebration) Result.NoChange else Result.Applied(state.withCelebration(action.index))
        is SetDemoPlaying -> reduceDemoPlaying(state, action)
        is SetTheme -> reduceTheme(state, action)
        is SetLanguage -> reduceSettings(state, state.settings.copy(language = action.language))
        is SetVelocityRange -> reduceVelocityRange(state, action)
        is SetLayerStarts -> reduceLayerStarts(state, action)
        is SettingsLoaded -> reduceSettingsLoaded(state, action)
        is SetFxTabVisible -> reduceFxTabVisible(state, action)
        is SetShowFxTabs -> reduceShowFxTabs(state, action)
        is ShowView -> reduceShowView(state, action)
        is SetShowPro -> reduceShowPro(state, action)
        is SetPadLayout -> reducePadLayout(state, action)
        is SetShowNoteLabels -> reduceShowNoteLabels(state, action)
        is SetGestureSpan -> reduceGestureSpan(state, action)
        is SetPadShape -> reducePadShape(state, action)
        is SetFormInMs -> reduceFormInMs(state, action)
        is SetFormOutMs -> reduceFormOutMs(state, action)
        is SetFormHits -> reduceFormHits(state, action)
        is SetSparkles -> reduceSettings(state, state.settings.copy(sparkles = action.on))
        is SetCpuReadout -> reduceSettings(state, state.settings.copy(cpuReadout = action.on))
        is SetFullScreenSnow -> reduceSettings(state, state.settings.copy(fullScreenSnow = action.on))
        is SetSnowMode -> reduceSettings(state, state.settings.copy(snowMode = action.mode))
        is SetStageBackground -> reduceSettings(state, state.settings.copy(stageBackground = action.background))
        is SetAnimationRate -> reduceSettings(state, state.settings.copy(animationRate = action.rate))
        is SetSlideEffect -> reduceSettings(state, state.settings.copy(slideEffect = action.effect))
        is SetTranspose -> reduceTranspose(state, action)
        is SetOctave -> reduceOctave(state, action)
        is SetFineTuneCents -> reduceFineTuneCents(state, action)
        is PresetsLoaded -> reducePresetsLoaded(state, action)
        is StateImported -> reduceStateImported(state, action)
        is SelectPreset -> ifLoaded(state) { reduceSelectPreset(state, it, action) }
        is ResetPreset -> ifLoaded(state) { reduceResetPreset(state, it, action) }
        is ResetAllPresets -> ifLoaded(state) { reduceResetAllPresets(state, it) }
        is ResetToFactory -> ifLoaded(state) { reduceResetToFactory(state, it) }
        is RenamePreset -> ifLoaded(state) { reduceRenamePreset(state, it, action) }
        is DuplicatePreset -> ifLoaded(state) { reduceDuplicatePreset(state, it, action) }
        is DeletePreset -> ifLoaded(state) { reduceDeletePreset(state, it, action) }
        is SetGestureSlot -> reduceGestureSlot(state, action)
        is SetMacro -> reduceMacro(state, action)
        is SetMacroStrength -> reduceMacroStrength(state, action)
        is GestureStarted -> reduceGestureStarted(state, action)
        is GestureMoved -> reduceGestureMoved(state, action)
        is GestureEnded -> reduceGestureEnded(state, action)
        is GestureTick -> reduceGestureTick(state, action)
        is GestureStopped -> reduceGestureStopped(state)
    }

/** What [change] makes of the loaded Sounds; before they are loaded nothing changes. */
internal inline fun ifLoaded(state: State, change: (Sounds.Loaded) -> Result): Result =
    when (val sounds = state.presets.sounds) {
        Sounds.NotLoaded -> Result.NoChange
        is Sounds.Loaded -> change(sounds)
    }

/**
 * A loaded bank for any request or bank but the one loading now: the store frees its clips instead of dispatching it, and [reduce] drops
 * it.
 */
fun isStaleBankResult(state: State, result: BankLoaded): Boolean {
    val bank = state.bank
    return bank !is BankState.Loading || bank.request != result.request || bank.bankId != result.bank.id
}

/** Returns the next [BankState.Loading] for [target], or [current] itself when [target] is already loading, loaded, or ready. */
internal fun nextBankLoading(current: BankState, target: BankId): BankState {
    val active =
        when (current) {
            BankState.None -> false
            is BankState.Loading, is BankState.Loaded, is BankState.Ready -> current.bankId == target
            // A failed bank may be picked again: the files may have become readable (a retry).
            is BankState.Failed -> false
        }
    return if (active) current else BankState.Loading(target, RequestId(current.request.value + 1))
}

private fun reduceSelectBank(state: State, action: SelectBank): Result {
    val nextBank = nextBankLoading(state.bank, action.bank)
    if (nextBank === state.bank) return Result.NoChange
    val presets = withActiveBank(dirtyPresetOnUserEdit(state, action.source), action.bank)
    return Result.Applied(withPickedCompressor(state, action.bank).withBank(nextBank, presets = presets))
}

// The owner's listening test (2026-12-28): at this Amount the Hand Chimes crackle stops; the row's default stays off.
private const val HAND_CHIMES_COMPRESSOR_PERCENT = 85f

/**
 * [state] with the Compressor Amount that picking [picked] gives it; [state] itself when the pick keeps it. Hand Chimes turns an off
 * Amount on, and leaving it turns off an Amount still at its value. The bank being left is the playing Sound's, also while a pick loads;
 * picking Hand Chimes again (a retry) changes nothing.
 */
private fun withPickedCompressor(state: State, picked: BankId): State {
    val found = ParameterCatalogue.find(state.rows, ParameterCatalogue.KEY_COMPRESSOR_AMOUNT)
    if (found !is FoundRow.At) return state
    val target = pickedCompressorAmount(state, picked, found.id)
    return if (target == state.base(found.id)) state else state.with(base = state.copyBase().also { it[found.id.index] = target })
}

/** The Amount that picking [picked] gives the Compressor row [id]: its current Amount when the pick keeps it. */
private fun pickedCompressorAmount(state: State, picked: BankId, id: ParameterId): Float {
    val amount = state.base(id)
    val switch = state.rows[id.index].switch
    if (switch !is RowSwitch.OffAt) return amount
    val leaving = (state.presets.sounds as? Sounds.Loaded)?.library?.activePreset()?.bank
    return when {
        picked == BANK_HAND_CHIMES && leaving != BANK_HAND_CHIMES && amount == switch.neutral -> HAND_CHIMES_COMPRESSOR_PERCENT
        leaving == BANK_HAND_CHIMES && picked != BANK_HAND_CHIMES && amount == HAND_CHIMES_COMPRESSOR_PERCENT -> switch.neutral
        else -> amount
    }
}

private fun reduceBankFailed(state: State, action: BankLoadFailed): Result {
    val bank = state.bank
    val pending = bank is BankState.Loading || bank is BankState.Loaded
    if (!pending || bank.request != action.request || bank.bankId != action.bank) return Result.NoChange
    val fallback = if (action.reason == BankFailure.UnknownBank) fallbackBank(state.presets.sounds, action.bank) else action.bank
    val next = nextBankLoading(bank, fallback)
    return Result.Applied(
        if (next === bank) {
            state.withBank(BankState.Failed(action.bank, action.reason, action.request))
        } else {
            // No user edit, so it starts no save: the Sound is saved with this bank at the next one.
            state.withBank(next, presets = withActiveBank(state.presets, fallback))
        },
    )
}

/**
 * The bank the playing Sound takes when the build lacks its bank [unknown]: its factory Sound's, then [FIRST_BANK]. [unknown] itself when
 * no bank is left to try ([FIRST_BANK] is always the last, so this ends) or no Sound plays yet.
 */
private fun fallbackBank(sounds: Sounds, unknown: BankId): BankId {
    if (sounds !is Sounds.Loaded || unknown == FIRST_BANK) return unknown
    val factoryBank = sounds.factory.presets.firstOrNull { it.id == sounds.library.activeId }?.bank ?: FIRST_BANK
    return if (factoryBank == unknown) FIRST_BANK else factoryBank
}

private fun reduceBankApplied(state: State, action: BankApplied): Result {
    val bank = state.bank
    if (bank !is BankState.Loaded || bank.request != action.request) return Result.NoChange
    val engineBank = EngineBank.Playing(bank.bank.definition)
    return Result.Applied(state.withBank(BankState.Ready(bank.bank.id, bank.request), engineBank = engineBank))
}

private fun reduceTheme(state: State, action: SetTheme): Result =
    if (action.theme == state.settings.theme) {
        Result.NoChange
    } else {
        Result.Applied(state.withSettings(state.settings.copy(theme = action.theme)))
    }

private fun reduceVelocityRange(state: State, action: SetVelocityRange): Result {
    val max = Settings.clampMaxVelocity(action.maxVelocity)
    val min = Settings.clampMinVelocity(action.minVelocity, max)
    return if (min == state.settings.minVelocity && max == state.settings.maxVelocity) {
        Result.NoChange
    } else {
        Result.Applied(state.withSettings(state.settings.copy(minVelocity = min, maxVelocity = max)))
    }
}

private fun reduceLayerStarts(state: State, action: SetLayerStarts): Result {
    val medium = Settings.clampMediumFrom(action.mediumFrom)
    val loud = Settings.clampLoudFrom(action.loudFrom, medium)
    return if (medium == state.settings.mediumFrom && loud == state.settings.loudFrom) {
        Result.NoChange
    } else {
        Result.Applied(state.withSettings(state.settings.copy(mediumFrom = medium, loudFrom = loud)))
    }
}

private fun reduceSettingsLoaded(state: State, action: SettingsLoaded): Result {
    if (!areFinite(action.phoneRows)) return Result.Rejected
    val next = withLoadedSettings(state, action.settings, action.phoneRows)
    return if (next === state) Result.NoChange else Result.Applied(next)
}

/** Whether a load's [phoneRows] may be applied: no file gives a value that is not finite, so one refuses the whole action. */
internal fun areFinite(phoneRows: Map<String, Float>): Boolean = phoneRows.values.all { it.isFinite() }

/**
 * [state] with loaded or imported [settings] and [phoneRows] (finite; a missing one: its default); the same instance when equal. A view
 * they hide gives way to Stage.
 */
internal fun withLoadedSettings(state: State, settings: Settings, phoneRows: Map<String, Float>): State {
    val base = state.copyBase()
    var moved = false
    for (index in base.indices) {
        val row = state.rows[index]
        if (row.saved != RowSaved.Phone) continue
        val value = row.clamp(phoneRows[row.key] ?: row.default)
        if (value != base[index]) {
            base[index] = value
            moved = true
        }
    }
    val view = shownView(state, settings)
    return when {
        moved -> state.withSettingsAndBase(settings, base, view)
        settings != state.settings -> state.withSettings(settings, view)
        else -> state
    }
}

private fun reduceFxTabVisible(state: State, action: SetFxTabVisible): Result {
    val currentlyVisible = action.card in state.visibleFxTabs
    if (currentlyVisible == action.visible) return Result.NoChange
    val next = if (action.visible) state.visibleFxTabs + action.card else state.visibleFxTabs - action.card
    return Result.Applied(state.withVisibleFxTabs(next, presets = dirtyPresetOnUserEdit(state, action.source)))
}

private fun reduceShowFxTabs(state: State, action: SetShowFxTabs): Result =
    if (action.show == state.settings.showFxTabs) {
        Result.NoChange
    } else {
        applyShowSwitch(state, state.settings.copy(showFxTabs = action.show))
    }

private fun reduceShowPro(state: State, action: SetShowPro): Result =
    if (action.show == state.settings.showPro) {
        Result.NoChange
    } else {
        applyShowSwitch(state, state.settings.copy(showPro = action.show))
    }

private fun applyShowSwitch(state: State, settings: Settings): Result =
    Result.Applied(state.withSettings(settings, playView = shownView(state, settings)))

// Settings that hide the view on screen return the Play screen to Stage in the same step.
private fun shownView(state: State, settings: Settings): PlayView =
    if (state.playView.isShownBy(settings)) state.playView else PlayView.Stage

private fun reduceShowView(state: State, action: ShowView): Result =
    if (action.view == state.playView || !action.view.isShownBy(state.settings)) {
        Result.NoChange
    } else {
        Result.Applied(state.withPlayView(action.view))
    }

// Back takes the topmost layer first, then Quick or Pro to Stage; consumesBack gives the app root the same order.
private fun reduceBack(state: State): Result =
    when {
        !consumesBack(state) -> Result.NoChange
        state.layers.isNotEmpty() -> Result.Applied(state.withLayers(state.layers.dropLast(1)))
        else -> Result.Applied(state.withPlayView(PlayView.Stage))
    }

private fun reduceDemoPlaying(state: State, action: SetDemoPlaying): Result =
    when {
        !action.on -> reduceDemoOff(state)
        state.demoPlaying -> Result.NoChange
        !hitsPlay(state) || !isDemoLayout(state) -> Result.NoChange
        else ->
            Result.Applied(
                state.withDemoPlaying(
                    demoPlaying = true,
                    settings = state.settings.copy(demoPlayed = true),
                    layers = emptyList(),
                    playView = PlayView.Stage,
                ),
            )
    }

private fun reduceDemoOff(state: State): Result =
    when {
        !state.settings.demoPlayed ->
            Result.Applied(state.withDemoPlaying(demoPlaying = false, settings = state.settings.copy(demoPlayed = true)))
        state.demoPlaying -> Result.Applied(state.withDemoPlaying(false))
        else -> Result.NoChange
    }

private fun reducePadLayout(state: State, action: SetPadLayout): Result =
    if (action.layout == state.settings.padLayout) {
        Result.NoChange
    } else {
        Result.Applied(state.withSettings(state.settings.copy(padLayout = action.layout)))
    }

private fun reduceShowNoteLabels(state: State, action: SetShowNoteLabels): Result =
    if (action.show == state.settings.showNoteLabels) {
        Result.NoChange
    } else {
        Result.Applied(state.withSettings(state.settings.copy(showNoteLabels = action.show)))
    }

private fun reduceGestureSpan(state: State, action: SetGestureSpan): Result =
    if (action.span == state.settings.gestureSpan) {
        Result.NoChange
    } else {
        Result.Applied(state.withSettings(state.settings.copy(gestureSpan = action.span)))
    }

private fun reducePadShape(state: State, action: SetPadShape): Result =
    if (action.mode == state.settings.padShape) {
        Result.NoChange
    } else {
        Result.Applied(state.withSettings(state.settings.copy(padShape = action.mode)))
    }

// A switch or other value the action replaces as a whole: equal is NoChange.
private fun reduceSettings(state: State, settings: Settings): Result =
    if (settings == state.settings) Result.NoChange else Result.Applied(state.withSettings(settings))

private fun reduceFormInMs(state: State, action: SetFormInMs): Result {
    val ms = HitEnvelope.clampFormInMs(action.ms)
    return if (ms == state.settings.formInMs) Result.NoChange else Result.Applied(state.withSettings(state.settings.copy(formInMs = ms)))
}

private fun reduceFormOutMs(state: State, action: SetFormOutMs): Result {
    val ms = HitEnvelope.clampFormOutMs(action.ms)
    return if (ms == state.settings.formOutMs) Result.NoChange else Result.Applied(state.withSettings(state.settings.copy(formOutMs = ms)))
}

private fun reduceFormHits(state: State, action: SetFormHits): Result {
    val hits = PadShapeStyle.clampFormHits(action.hits)
    return if (hits == state.settings.formHits) {
        Result.NoChange
    } else {
        Result.Applied(state.withSettings(state.settings.copy(formHits = hits)))
    }
}

private fun reduceTranspose(state: State, action: SetTranspose): Result {
    val clamped = PitchMath.clampTranspose(action.semitones)
    return if (clamped == state.pitch.transpose) {
        Result.NoChange
    } else {
        Result.Applied(state.withPitch(state.pitch.copy(transpose = clamped), presets = dirtyPresetOnUserEdit(state, action.source)))
    }
}

private fun reduceOctave(state: State, action: SetOctave): Result {
    val clamped = PitchMath.clampOctave(action.octave)
    return if (clamped == state.pitch.octave) {
        Result.NoChange
    } else {
        Result.Applied(state.withPitch(state.pitch.copy(octave = clamped), presets = dirtyPresetOnUserEdit(state, action.source)))
    }
}

private fun reduceFineTuneCents(state: State, action: SetFineTuneCents): Result {
    val clamped = PitchMath.clampFineTuneCents(action.cents)
    return if (clamped == state.pitch.fineTuneCents) {
        Result.NoChange
    } else {
        Result.Applied(state.withPitch(state.pitch.copy(fineTuneCents = clamped), presets = dirtyPresetOnUserEdit(state, action.source)))
    }
}

private fun reduceParameter(state: State, action: SetParameter): Result {
    val index = action.id.index
    if (index < 0 || index >= state.rows.size || !action.value.isFinite()) return Result.Rejected
    val row = state.rows[index]
    val value = row.clamp(action.value)
    val clearLastOn = action.source == ActionSource.Preset && !state.lastOn(action.id).isNaN()
    return if (value == state.base(action.id) && !clearLastOn) {
        Result.NoChange
    } else {
        val base = state.copyBase()
        base[index] = value
        val presets = if (row.saved == RowSaved.Sound) dirtyPresetOnUserEdit(state, action.source) else state.presets
        if (clearLastOn) {
            val lastOn = state.copyLastOn()
            lastOn[index] = Float.NaN
            Result.Applied(state.with(base = base, lastOn = lastOn, presets = presets))
        } else {
            Result.Applied(state.with(base = base, presets = presets))
        }
    }
}

private fun reduceEffect(state: State, action: SetEffect): Result {
    val base = state.copyBase()
    val lastOn = state.copyLastOn()
    var anyChanged = false
    var anyPersistChanged = false
    for (index in base.indices) {
        val row = state.rows[index]
        // Off remembers the value a row has, its off value too, so On gives the effect back as it was.
        if (!action.on && remembersOffValue(row, action.effect)) lastOn[index] = base[index]
        val target = effectRowTarget(state, ParameterId(index), action)
        if (target.isNaN()) continue
        base[index] = target
        anyChanged = true
        if (row.saved == RowSaved.Sound) anyPersistChanged = true
    }
    if (!anyChanged) return Result.NoChange
    val presets = if (anyPersistChanged) dirtyPresetOnUserEdit(state, action.source) else state.presets
    return Result.Applied(state.with(base = base, lastOn = lastOn, presets = presets))
}

/** The value [action] gives the row [id]; NaN: it leaves the row as it is. */
private fun effectRowTarget(state: State, id: ParameterId, action: SetEffect): Float {
    val row = state.rows[id.index]
    val switch = row.switch
    if (row.effect != action.effect || switch !is RowSwitch.OffAt) return Float.NaN
    val value = state.base(id)
    return if (action.on) {
        if (value != switch.neutral) {
            Float.NaN
        } else {
            val parked = state.lastOn(id)
            val target = if (!parked.isNaN()) parked else switch.firstOn
            if (target == value) Float.NaN else target
        }
    } else {
        if (row.gate || value == switch.neutral) Float.NaN else switch.neutral
    }
}

/** A row that Off remembers: it has an off value and is not a gate row (Distortion Mix keeps its own rule). */
private fun remembersOffValue(row: ParameterRow, effect: Effect): Boolean =
    row.effect == effect && row.switch is RowSwitch.OffAt && !row.gate
