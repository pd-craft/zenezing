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
import com.pdcraft.zenezing.services.state.api.SetFullScreenSnow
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
import com.pdcraft.zenezing.services.state.api.SetFormOutMs
import com.pdcraft.zenezing.services.state.api.SetGestureSpan
import com.pdcraft.zenezing.services.state.api.SetLayerStarts
import com.pdcraft.zenezing.services.state.api.SetMacro
import com.pdcraft.zenezing.services.state.api.SetMacroStrength
import com.pdcraft.zenezing.services.state.api.SetOctave
import com.pdcraft.zenezing.services.state.api.SetParameter
import com.pdcraft.zenezing.services.state.api.SetPadLayout
import com.pdcraft.zenezing.services.state.api.SetShowFxTabs
import com.pdcraft.zenezing.services.state.api.SetPadShape
import com.pdcraft.zenezing.services.state.api.SetPianoView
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
import com.pdcraft.zenezing.services.state.api.StateImported
import com.pdcraft.zenezing.domain.catalogue.ParameterRow
import com.pdcraft.zenezing.domain.time.nanosToMillis
import com.pdcraft.zenezing.services.state.api.SetLanguage

private const val MS_PER_S = 1000L
private const val MS_DIGITS = 3

/**
 * The log as logcat lines, a header then one line per entry, oldest first; ages are seconds before [nowNs]. Debug and measure builds only.
 */
fun actionLogLines(log: ActionLog, rows: List<ParameterRow>, nowNs: Long): List<String> {
    val lines = ArrayList<String>(log.count + 1)
    lines.add("ZENEZING store: action log, ${log.count} of ${log.capacity} entries, oldest first")
    for (i in 0 until log.count) {
        val target = actionTarget(log.action(i), rows)
        val result = if (log.isApplied(i)) "Applied" else "Rejected"
        val age = secondsText(nanosToMillis(nowNs - log.timeNs(i)))
        lines.add("ZENEZING store: -$age s ${log.action(i).source.name} $target ${log.old(i)} -> ${log.new(i)} $result")
    }
    return lines
}

/** The action's name and what it is about, never a user's text. */
@Suppress("CyclomaticComplexMethod") // Exhaustive dispatch over sealed Action subtypes.
internal fun actionTarget(action: Action, rows: List<ParameterRow>): String =
    when (action) {
        is SetParameter -> "SetParameter ${rows.getOrNull(action.id.index)?.key ?: "#${action.id.index}"}"
        is SetEffect -> "SetEffect ${action.effect.name}"
        is OpenLayer -> "OpenLayer ${action.layer.name}"
        is Back -> "Back"
        is ShowView -> "ShowView ${action.view.name}"
        is SelectBank -> "SelectBank ${action.bank.value}"
        is BankLoaded -> "BankLoaded ${action.bank.id.value}"
        is BankLoadFailed -> "BankLoadFailed ${action.bank.value} ${action.reason.name}"
        is BankApplied -> "BankApplied"
        is PadHit -> "PadHit ${action.pad.value}"
        is Celebrate -> "Celebrate ${action.index}"
        is SetDemoPlaying -> "SetDemoPlaying ${if (action.on) "on" else "off"} ${action.cause.name}"
        is SetTheme -> "SetTheme ${action.theme.name}"
        is SetLanguage -> "SetLanguage ${action.language.wireKey}"
        is SetVelocityRange -> "SetVelocityRange ${action.minVelocity}..${action.maxVelocity}"
        is SetLayerStarts -> "SetLayerStarts ${action.mediumFrom} ${action.loudFrom}"
        is SettingsLoaded -> "SettingsLoaded ${action.settings.theme.name}"
        is SetFxTabVisible -> "SetFxTabVisible ${action.card.key}"
        is SetShowFxTabs -> "SetShowFxTabs"
        is SetShowPro -> "SetShowPro"
        is SetPadLayout -> "SetPadLayout ${action.layout.wireKey}"
        is SetPianoView -> "SetPianoView ${action.view.wireKey}"
        is SetShowNoteLabels -> "SetShowNoteLabels"
        is SetGestureSpan -> "SetGestureSpan ${action.span.name}"
        is SetPadShape -> "SetPadShape ${action.mode.wireKey}"
        is SetFormInMs -> "SetFormInMs"
        is SetFormOutMs -> "SetFormOutMs"
        is SetFormHits -> "SetFormHits"
        is SetSparkles -> "SetSparkles"
        is SetCpuReadout -> "SetCpuReadout"
        is SetFullScreenSnow -> "SetFullScreenSnow"
        is SetSnowMode -> "SetSnowMode ${action.mode.wireKey}"
        is SetStageBackground -> "SetStageBackground ${action.background.wireKey}"
        is SetAnimationRate -> "SetAnimationRate ${action.rate.hz}"
        is SetSlideEffect -> "SetSlideEffect ${action.effect.wireKey}"
        is SetTranspose -> "SetTranspose"
        is SetOctave -> "SetOctave"
        is SetFineTuneCents -> "SetFineTuneCents"
        is PresetsLoaded -> "PresetsLoaded ${action.library.activeId.value}"
        is StateImported -> "StateImported ${action.library.activeId.value}"
        is SelectPreset -> "SelectPreset ${action.id.value}"
        is ResetPreset -> "ResetPreset ${action.id.value}"
        is ResetAllPresets -> "ResetAllPresets"
        is ResetToFactory -> "ResetToFactory"
        is RenamePreset -> "RenamePreset ${action.id.value}"
        is DuplicatePreset -> "DuplicatePreset ${action.sourceId.value}"
        is DeletePreset -> "DeletePreset ${action.id.value}"
        is SetGestureSlot -> "SetGestureSlot ${action.direction.key}"
        is SetMacro -> "SetMacro ${action.macro.key}"
        is SetMacroStrength -> "SetMacroStrength ${action.effect.name}"
        is GestureStarted -> "GestureStarted ${action.pointerId}"
        is GestureMoved -> "GestureMoved ${action.pointerId}"
        is GestureEnded -> "GestureEnded ${action.pointerId}"
        is GestureStopped -> "GestureStopped"
        is GestureTick -> "GestureTick"
    }

private fun secondsText(ms: Long): String = "${ms / MS_PER_S}.${(ms % MS_PER_S).toString().padStart(MS_DIGITS, '0')}"
