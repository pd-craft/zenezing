package com.pdcraft.zenezing.services.state.impl

import com.pdcraft.zenezing.services.state.api.Action
import com.pdcraft.zenezing.services.state.api.Back
import com.pdcraft.zenezing.services.state.api.BankApplied
import com.pdcraft.zenezing.services.state.api.BankLoadFailed
import com.pdcraft.zenezing.services.state.api.BankLoaded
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
import com.pdcraft.zenezing.services.state.api.PresetsLoaded
import com.pdcraft.zenezing.services.state.api.RenamePreset
import com.pdcraft.zenezing.services.state.api.ResetAllPresets
import com.pdcraft.zenezing.services.state.api.ResetPreset
import com.pdcraft.zenezing.services.state.api.ResetToFactory
import com.pdcraft.zenezing.services.state.api.SelectBank
import com.pdcraft.zenezing.services.state.api.SelectPreset
import com.pdcraft.zenezing.services.state.api.SetAnimationRate
import com.pdcraft.zenezing.services.state.api.SetCpuReadout
import com.pdcraft.zenezing.services.state.api.SetDemoPlaying
import com.pdcraft.zenezing.services.state.api.SetEffect
import com.pdcraft.zenezing.services.state.api.SetFineTuneCents
import com.pdcraft.zenezing.services.state.api.SetFormHits
import com.pdcraft.zenezing.services.state.api.SetFormInMs
import com.pdcraft.zenezing.services.state.api.SetFormOutMs
import com.pdcraft.zenezing.services.state.api.SetFullScreenSnow
import com.pdcraft.zenezing.services.state.api.SetFxTabVisible
import com.pdcraft.zenezing.services.state.api.SetGestureSlot
import com.pdcraft.zenezing.services.state.api.SetGestureSpan
import com.pdcraft.zenezing.services.state.api.SetLanguage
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
import com.pdcraft.zenezing.services.state.api.isEffectOn

/** What the action log shows as old and new: the row's base, the effect's activity as 1 or 0, or the number of open layers. */
@Suppress("CyclomaticComplexMethod") // Exhaustive dispatch over sealed Action subtypes.
internal fun loggedValue(state: State, action: Action): Float =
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
        -> soundCount(state.presets.sounds).toFloat()
        is SetGestureSlot -> state.gestureSlots.of(action.direction).amount
        is SetMacro -> state.macros.of(action.macro)
        is SetMacroStrength -> state.macroStrengths.percent(action.effect)
        is GestureStarted, is GestureEnded, is GestureStopped -> state.gesture.x
        // Never logged: one per frame while sliding or gliding would push every other action out of the ring.
        is GestureMoved, is GestureTick -> Float.NaN
    }

private const val VELOCITY_LOG_SCALE = 1000

private fun soundCount(sounds: Sounds): Int =
    when (sounds) {
        Sounds.NotLoaded -> 0
        is Sounds.Loaded -> sounds.library.presets.size
    }

// The value a rejected action asked for; NaN where it is not one number.
internal fun requestedValue(action: Action): Float =
    when (action) {
        is SetParameter -> action.value
        is SetEffect -> if (action.on) 1f else 0f
        is OpenLayer, is Back, is SelectBank, is BankLoaded, is BankLoadFailed, is BankApplied, is PadHit, is Celebrate,
        is SetTheme, is SetVelocityRange, is SettingsLoaded, is SetFxTabVisible, is SetShowFxTabs, is SetPadLayout, is SetShowNoteLabels,
        is SetLayerStarts,
        is SetTranspose, is SetOctave, is SetFineTuneCents, is PresetsLoaded, is SelectPreset,
        is RenamePreset, is DuplicatePreset, is DeletePreset, is ResetPreset, is ResetAllPresets, is ResetToFactory,
        is SetGestureSlot, is GestureStarted, is GestureMoved, is GestureEnded, is GestureStopped, is GestureTick,
        is SetGestureSpan,
        is SetPadShape, is SetFormInMs, is SetFormOutMs, is SetFormHits, is SetSparkles, is SetCpuReadout, is SetAnimationRate,
        is SetSlideEffect, is ShowView, is SetShowPro, is SetFullScreenSnow, is SetStageBackground, is StateImported,
        is SetDemoPlaying, is SetSnowMode, is SetLanguage,
        -> Float.NaN
        is SetMacro -> action.position
        is SetMacroStrength -> action.percent
    }

/** What a refusal is reported once per: each action [reduce] can reject, and the others together (a state type refused their value). */
internal enum class RefusalKind { Parameter, Macro, MacroStrength, GestureStart, GestureMove, Hit, Load, Other }

@Suppress("ElseCaseInsteadOfExhaustiveWhen") // An action reduce never rejects has no kind of its own.
internal fun refusalKind(action: Action): RefusalKind =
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
