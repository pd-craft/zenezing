@file:Suppress("MatchingDeclarationName") // Holds Result and reduce() together.

package com.pdcraft.zenezing.services.state.impl

import com.pdcraft.zenezing.services.state.api.Action
import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.Back
import com.pdcraft.zenezing.services.state.api.BankApplied
import com.pdcraft.zenezing.services.state.api.BankLoadFailed
import com.pdcraft.zenezing.services.state.api.BankLoaded
import com.pdcraft.zenezing.services.state.api.BankState
import com.pdcraft.zenezing.services.state.api.Celebrate
import com.pdcraft.zenezing.services.state.api.DeletePreset
import com.pdcraft.zenezing.services.state.api.DuplicatePreset
import com.pdcraft.zenezing.services.state.api.GestureEnded
import com.pdcraft.zenezing.services.state.api.GestureMoved
import com.pdcraft.zenezing.services.state.api.GestureStarted
import com.pdcraft.zenezing.services.state.api.GestureTick
import com.pdcraft.zenezing.services.state.api.OpenLayer
import com.pdcraft.zenezing.services.state.api.PadHit
import com.pdcraft.zenezing.services.state.api.PlayView
import com.pdcraft.zenezing.services.state.api.PresetsLoaded
import com.pdcraft.zenezing.services.state.api.RenamePreset
import com.pdcraft.zenezing.services.state.api.ResetAllPresets
import com.pdcraft.zenezing.services.state.api.ResetPreset
import com.pdcraft.zenezing.services.state.api.RequestId
import com.pdcraft.zenezing.services.state.api.SelectBank
import com.pdcraft.zenezing.services.state.api.SelectPreset
import com.pdcraft.zenezing.services.state.api.SetEffect
import com.pdcraft.zenezing.services.state.api.SetFineTuneCents
import com.pdcraft.zenezing.services.state.api.SetFxTabVisible
import com.pdcraft.zenezing.services.state.api.SetGestureSlot
import com.pdcraft.zenezing.services.state.api.SetAnimationRate
import com.pdcraft.zenezing.services.state.api.SetCpuReadout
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
import com.pdcraft.zenezing.services.state.api.SetSparkles
import com.pdcraft.zenezing.services.state.api.SetStageBackground
import com.pdcraft.zenezing.services.state.api.SetTheme
import com.pdcraft.zenezing.services.state.api.SetTranspose
import com.pdcraft.zenezing.services.state.api.SetVelocityRange
import com.pdcraft.zenezing.services.state.api.SettingsLoaded
import com.pdcraft.zenezing.services.state.api.ShowView
import com.pdcraft.zenezing.services.state.api.State
import com.pdcraft.zenezing.services.state.api.StateImported
import com.pdcraft.zenezing.services.state.api.consumesBack
import com.pdcraft.zenezing.services.state.api.isShownBy
import com.pdcraft.zenezing.domain.bank.BankId
import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.catalogue.ParameterId
import com.pdcraft.zenezing.domain.catalogue.clamp
import com.pdcraft.zenezing.domain.festive.HitEnvelope
import com.pdcraft.zenezing.domain.festive.PadShapeStyle
import com.pdcraft.zenezing.domain.pitch.PitchMath
import com.pdcraft.zenezing.domain.settings.Settings
import com.pdcraft.zenezing.domain.touch.HitStrength

/** Outcome of [reduce]; only [Applied] carries a new state, so a no-change or a rejection allocates nothing. */
sealed interface Result {
    class Applied(val state: State) : Result

    data object NoChange : Result

    data object Rejected : Result
}

/** The store's rules: pure, never writes [state]. */
@Suppress("CyclomaticComplexMethod") // Exhaustive dispatch over sealed Action subtypes.
fun reduce(state: State, action: Action): Result =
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
        is PadHit -> Result.NoChange
        is Celebrate ->
            if (action.index <= state.celebration) Result.NoChange else Result.Applied(state.withCelebration(action.index))
        is SetTheme -> reduceTheme(state, action)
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
        is SetStageBackground -> reduceSettings(state, state.settings.copy(stageBackground = action.background))
        is SetAnimationRate -> reduceSettings(state, state.settings.copy(animationRate = action.rate))
        is SetSlideEffect -> reduceSettings(state, state.settings.copy(slideEffect = action.effect))
        is SetTranspose -> reduceTranspose(state, action)
        is SetOctave -> reduceOctave(state, action)
        is SetFineTuneCents -> reduceFineTuneCents(state, action)
        is PresetsLoaded -> reducePresetsLoaded(state, action)
        is StateImported -> reduceStateImported(state, action)
        is SelectPreset -> reduceSelectPreset(state, action)
        is ResetPreset -> reduceResetPreset(state, action)
        is ResetAllPresets -> reduceResetAllPresets(state)
        is RenamePreset -> reduceRenamePreset(state, action)
        is DuplicatePreset -> reduceDuplicatePreset(state, action)
        is DeletePreset -> reduceDeletePreset(state, action)
        is SetGestureSlot -> reduceGestureSlot(state, action)
        is SetMacro -> reduceMacro(state, action)
        is SetMacroStrength -> reduceMacroStrength(state, action)
        is GestureStarted -> reduceGestureStarted(state, action)
        is GestureMoved -> reduceGestureMoved(state, action)
        is GestureEnded -> reduceGestureEnded(state, action)
        is GestureTick -> reduceGestureTick(state, action)
    }

/** A loaded bank for any request but the one loading now: the store frees its clips instead of dispatching it, and [reduce] drops it. */
fun isStaleBankResult(state: State, result: BankLoaded): Boolean {
    val bank = state.bank
    return bank !is BankState.Loading || bank.request != result.request
}

/** Returns the next [BankState.Loading] for [target], or null when [target] is already loading, loaded, or ready. */
internal fun nextBankLoading(current: BankState, target: BankId): BankState? {
    val active =
        when (current) {
            BankState.None -> null
            is BankState.Loading -> current.bank
            is BankState.Loaded -> current.bank.id
            is BankState.Ready -> current.bank
            // A failed bank may be picked again: the files may have become readable (a retry).
            is BankState.Failed -> null
        }
    return if (active == target) null else BankState.Loading(target, RequestId(current.request.value + 1))
}

private fun reduceSelectBank(state: State, action: SelectBank): Result {
    val nextBank = nextBankLoading(state.bank, action.bank) ?: return Result.NoChange
    return Result.Applied(
        state.withBank(
            nextBank,
            presets = renameFactoryActive(dirtyPresetOnUserEdit(state, action.source), action.bank),
        ),
    )
}

private fun reduceBankFailed(state: State, action: BankLoadFailed): Result {
    val bank = state.bank
    val pending = (bank is BankState.Loading || bank is BankState.Loaded) && bank.request == action.request
    return if (pending) {
        Result.Applied(state.withBank(BankState.Failed(action.bank, action.reason, action.request)))
    } else {
        Result.NoChange
    }
}

private fun reduceBankApplied(state: State, action: BankApplied): Result {
    val bank = state.bank
    if (bank !is BankState.Loaded || bank.request != action.request) return Result.NoChange
    return Result.Applied(state.withBank(BankState.Ready(bank.bank.id, bank.request), engineBank = bank.bank.definition))
}

private fun reduceTheme(state: State, action: SetTheme): Result =
    if (action.theme == state.settings.theme) {
        Result.NoChange
    } else {
        Result.Applied(state.withSettings(state.settings.copy(theme = action.theme)))
    }

private fun reduceVelocityRange(state: State, action: SetVelocityRange): Result {
    val max = action.maxVelocity.coerceIn(Settings.MIN_MAX_VELOCITY, HitStrength.MAX)
    val min = action.minVelocity.coerceIn(HitStrength.MIN, max)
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
    val next = withLoadedSettings(state, action.settings, action.lowCut, action.limiter)
    return if (next === state) Result.NoChange else Result.Applied(next)
}

/** [state] with loaded or imported [settings] and the two phone output rows (null keeps a row); the same instance when equal. */
internal fun withLoadedSettings(state: State, settings: Settings, lowCut: Float?, limiter: Float?): State {
    val max = settings.maxVelocity.coerceIn(Settings.MIN_MAX_VELOCITY, HitStrength.MAX)
    val min = settings.minVelocity.coerceIn(HitStrength.MIN, max)
    val loadedSettings = settings.copy(minVelocity = min, maxVelocity = max)
    var base: FloatArray? = null
    base = applyOptionalRow(state, base, ParameterCatalogue.KEY_OUTPUT_LOW_CUT, lowCut)
    base = applyOptionalRow(state, base, ParameterCatalogue.KEY_OUTPUT_LIMITER, limiter)
    return when {
        loadedSettings == state.settings && base == null -> state
        base == null -> state.withSettings(loadedSettings)
        else -> state.withSettingsAndBase(loadedSettings, base)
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

// A switch that hides the view on screen returns the Play screen to Stage in the same step.
private fun applyShowSwitch(state: State, settings: Settings): Result {
    val view = if (state.playView.isShownBy(settings)) state.playView else PlayView.Stage
    return Result.Applied(state.withSettings(settings, playView = view))
}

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

private fun applyOptionalRow(state: State, currentBase: FloatArray?, key: String, raw: Float?): FloatArray? {
    val id = if (raw != null && raw.isFinite()) ParameterCatalogue.find(state.rows, key) else null
    val clamped = if (id != null && raw != null) state.rows[id.index].clamp(raw) else Float.NaN
    return if (id == null || clamped == state.base(id)) {
        currentBase
    } else {
        (currentBase ?: state.copyBase()).also { it[id.index] = clamped }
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
        val presets = if (row.persist) dirtyPresetOnUserEdit(state, action.source) else state.presets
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
    var base: FloatArray? = null
    var lastOn: FloatArray? = null
    var anyPersistChanged = false
    for (index in 0 until state.rows.size) {
        val row = state.rows[index]
        val neutral = row.neutral
        if (row.effect == action.effect && neutral != null) {
            val id = ParameterId(index)
            val target = effectRowTarget(state, id, neutral, action.on)
            if (!target.isNaN()) {
                if (!action.on) {
                    val newLastOn = lastOn ?: state.copyLastOn().also { lastOn = it }
                    newLastOn[index] = state.base(id)
                }
                val newBase = base ?: state.copyBase().also { base = it }
                newBase[index] = target
                if (row.persist) anyPersistChanged = true
            }
        }
    }
    val changedBase = base ?: return Result.NoChange
    val parked = lastOn
    val presets = if (anyPersistChanged) dirtyPresetOnUserEdit(state, action.source) else state.presets
    return Result.Applied(
        if (parked == null) {
            state.with(base = changedBase, presets = presets)
        } else {
            state.with(base = changedBase, lastOn = parked, presets = presets)
        },
    )
}

private fun effectRowTarget(state: State, id: ParameterId, neutral: Float, on: Boolean): Float {
    val row = state.rows[id.index]
    val value = state.base(id)
    return if (on) {
        if (value != neutral) {
            Float.NaN
        } else {
            val parked = state.lastOn(id)
            val target = if (!parked.isNaN()) parked else row.firstOn ?: Float.NaN
            if (target == value) Float.NaN else target
        }
    } else {
        if (row.gate || value == neutral) Float.NaN else neutral
    }
}
