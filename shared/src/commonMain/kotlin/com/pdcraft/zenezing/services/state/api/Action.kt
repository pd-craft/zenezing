package com.pdcraft.zenezing.services.state.api

import com.pdcraft.zenezing.domain.bank.BankFailure
import com.pdcraft.zenezing.domain.bank.BankId
import com.pdcraft.zenezing.domain.catalogue.Effect
import com.pdcraft.zenezing.domain.catalogue.FxCardId
import com.pdcraft.zenezing.domain.catalogue.ParameterId
import com.pdcraft.zenezing.domain.festive.PadShapeMode
import com.pdcraft.zenezing.domain.festive.SnowMode
import com.pdcraft.zenezing.domain.festive.StageBackground
import com.pdcraft.zenezing.domain.gesture.GestureDirection
import com.pdcraft.zenezing.domain.gesture.GestureSlot
import com.pdcraft.zenezing.domain.gesture.GestureSpan
import com.pdcraft.zenezing.domain.gesture.Macro
import com.pdcraft.zenezing.domain.gesture.SlideEffect
import com.pdcraft.zenezing.domain.presets.PresetId
import com.pdcraft.zenezing.domain.presets.PresetLibrary
import com.pdcraft.zenezing.domain.settings.AnimationRate
import com.pdcraft.zenezing.domain.settings.AppLanguage
import com.pdcraft.zenezing.domain.settings.Settings
import com.pdcraft.zenezing.domain.settings.ThemeMode
import com.pdcraft.zenezing.domain.touch.PadIndex
import com.pdcraft.zenezing.domain.touch.PadLayoutMode
import com.pdcraft.zenezing.domain.touch.PianoView

/** Who sent an action; the source decides whether a change marks the active preset dirty for autosave. */
enum class ActionSource { User, Engine, Loader, Settings }

/** The store's one input type; every action carries its source. */
sealed interface Action {
    val source: ActionSource
}

/** Sets a row's base value; the reducer clamps it to the row and rejects NaN and infinities. */
data class SetParameter(val id: ParameterId, val value: Float, override val source: ActionSource) : Action

/** Switches an effect off (its rows with an off value are remembered and set to it) or on (they get their remembered value back). */
// Off remembers a row already at its off value too, and leaves a gate row as it is. On gives a row with nothing remembered its
// first-on value, and leaves a row that is away from its off value.
data class SetEffect(val effect: Effect, val on: Boolean, override val source: ActionSource) : Action

/** Opens [layer] on top; NoChange while it is already open. */
data class OpenLayer(val layer: Layer, override val source: ActionSource) : Action

/** Closes the topmost layer; NoChange with none open (the app shell then leaves back to the system). */
data class Back(override val source: ActionSource) : Action

/**
 * Picks the bank to play: a new bank request, whose load starts at once; a newer pick wins over a load still running. NoChange for
 * the bank already loading or ready.
 */
data class SelectBank(val bank: BankId, override val source: ActionSource) : Action

/** A bank load's result; it owns the decoded clips until the sink registers them (a stale one is freed by the store, never applied). */
class BankLoaded(val bank: BankPayload, val request: RequestId) : Action {
    override val source = ActionSource.Loader
}

/** A bank request failed (on the loader, or in the engine when the sink handed it over). */
data class BankLoadFailed(val bank: BankId, val reason: BankFailure, val request: RequestId, override val source: ActionSource) : Action

/** The audio sink handed the loaded bank of [request] to the engine: hits play from here. */
data class BankApplied(val request: RequestId, override val source: ActionSource) : Action

/**
 * [pad] played a note: sent after its `noteOn` (the note path goes to the engine first); it changes no state, the store counts it in
 * its [HitCounter].
 */
data class PadHit(val pad: PadIndex, override val source: ActionSource) : Action

/**
 * A hit earned celebration [index]: it ended a Christmas song, or was the `FestiveRules.HITS_PER_CELEBRATION`th since the last
 * celebration; NoChange for an older index.
 */
data class Celebrate(val index: Int, override val source: ActionSource) : Action

/**
 * Why the demo song starts or stops; for the action log only. A view, layer, layout or bank change stops it in the reducer. PadsMoved:
 * the pads' places in the window changed. TakeEnd: the take ended or could not be read.
 */
enum class DemoCause { FirstStart, PlayButton, HelpPage, Touch, LeftApp, PadsMoved, TakeEnd }

/**
 * Starts or stops the demo song. On: closes the open layers, shows Stage and sets `Settings.demoPlayed`; NoChange while no bank plays,
 * off the demo's layout, and while it plays already. Off before its first start gives that start up: it sets `Settings.demoPlayed` too.
 */
data class SetDemoPlaying(val on: Boolean, val cause: DemoCause) : Action {
    override val source = ActionSource.User
}

/** Switches the app theme immediately. */
data class SetTheme(val theme: ThemeMode, override val source: ActionSource) : Action

/** Sets the language of the app's texts (a phone setting). */
data class SetLanguage(val language: AppLanguage, override val source: ActionSource) : Action

/** Sets the pad velocity range (clamped to 1–127 and ordered so min <= max; equal values give fixed velocity). */
data class SetVelocityRange(val minVelocity: Int, val maxVelocity: Int, override val source: ActionSource) : Action

/** Sets where the medium and the loud sample layer start (clamped so the soft and the medium layer each keep a strength). */
data class SetLayerStarts(val mediumFrom: Int, val loudFrom: Int, override val source: ActionSource) : Action

/**
 * The saved phone settings and RowSaved.Phone rows by row key (a missing one: its default), loaded once before the first frame. Rejected
 * when a row's value is not finite.
 */
data class SettingsLoaded(val settings: Settings, val phoneRows: Map<String, Float>) : Action {
    override val source = ActionSource.Settings
}

/** Shows or hides [card] in the FX Tab view strip (strictly independent of On/Off). */
data class SetFxTabVisible(val card: FxCardId, val visible: Boolean, override val source: ActionSource) : Action

/** Shows or hides Quick's header segment (the Settings switch); hiding it while Quick is on screen returns to Stage. */
data class SetShowFxTabs(val show: Boolean, override val source: ActionSource) : Action

/** Shows [view] on the Play screen: NoChange for the view on screen, and for a view its Settings switch hides. */
data class ShowView(val view: PlayView, override val source: ActionSource) : Action

/** Shows or hides Pro's header segment (the Settings switch); hiding it while Pro is on screen returns to Stage. */
data class SetShowPro(val show: Boolean, override val source: ActionSource) : Action

/** Switches the pad layout (a phone setting: presets and banks keep it). */
data class SetPadLayout(val layout: PadLayoutMode, override val source: ActionSource) : Action

/** Sets the piano view the player chose (a phone setting: presets and banks keep it). */
data class SetPianoView(val view: PianoView, override val source: ActionSource) : Action

/** Shows or hides the note names on the pads. */
data class SetShowNoteLabels(val show: Boolean, override val source: ActionSource) : Action

/** Sets the gesture length (a phone setting: presets keep it). */
data class SetGestureSpan(val span: GestureSpan, override val source: ActionSource) : Action

/** Sets the festive look's pad shape (a phone setting). */
data class SetPadShape(val mode: PadShapeMode, override val source: ActionSource) : Action

/** Sets the pad shape's form-in time (clamped to its range). */
data class SetFormInMs(val ms: Int, override val source: ActionSource) : Action

/** Sets the pad shape's form-out time (clamped to its range). */
data class SetFormOutMs(val ms: Int, override val source: ActionSource) : Action

/** Sets the hit that turns a pad into its form (clamped to its range). */
data class SetFormHits(val hits: Int, override val source: ActionSource) : Action

/** Turns the festive look's sparkle burst on a hit on or off (a phone setting). */
data class SetSparkles(val on: Boolean, override val source: ActionSource) : Action

/** Sets what the pads draw while a finger slides (a phone setting). */
data class SetSlideEffect(val effect: SlideEffect, override val source: ActionSource) : Action

/** Sets the rate every decorative motion steps at (a phone setting). */
data class SetAnimationRate(val rate: AnimationRate, override val source: ActionSource) : Action

/** Turns the play screen's CPU readout on or off (debug and measure builds). */
data class SetCpuReadout(val on: Boolean, override val source: ActionSource) : Action

/** Turns the Christmas snow over the whole window on or off (off: the Stage scene's area only; a phone setting). */
data class SetFullScreenSnow(val on: Boolean, override val source: ActionSource) : Action

/** Sets which flakes the Christmas snow drops (a phone setting). */
data class SetSnowMode(val mode: SnowMode, override val source: ActionSource) : Action

/** Sets what the Christmas Stage shows behind its snow: the drawn sky or an owner image (a phone setting). */
data class SetStageBackground(val background: StageBackground, override val source: ActionSource) : Action

/** Sets global Transpose in semitones (clamped to −6..+6). */
data class SetTranspose(val semitones: Int, override val source: ActionSource) : Action

/** Sets global Octave shift (clamped to −1..+1). */
data class SetOctave(val octave: Int, override val source: ActionSource) : Action

/** Sets live Fine tune in cents (clamped to −50..+50). */
data class SetFineTuneCents(val cents: Int, override val source: ActionSource) : Action

/** Start-up library: installs [library] and the bundled [factory] one, applies the active preset. */
data class PresetsLoaded(val library: PresetLibrary, val factory: PresetLibrary) : Action {
    override val source = ActionSource.Loader
}

/**
 * A state file's settings, phone rows and library (Settings' Import state, the `state` start extra): applied as [SettingsLoaded] and
 * [PresetsLoaded] apply theirs (the factory stays the bundled one), but marked changed so they are saved. NoChange before [PresetsLoaded].
 */
data class StateImported(val settings: Settings, val phoneRows: Map<String, Float>, val library: PresetLibrary) : Action {
    override val source = ActionSource.Settings
}

/** Switches to preset [id] (no-op when already active); captures edits on the outgoing preset and applies [id]. */
data class SelectPreset(val id: PresetId, override val source: ActionSource) : Action

/** Resets Sound [id], the playing one, to its bundled factory values; NoChange for any other Sound. */
data class ResetPreset(val id: PresetId, override val source: ActionSource) : Action

/** Replaces the library with the factory file as it ships, its active Sound included; own Sounds are deleted. */
data class ResetAllPresets(override val source: ActionSource) : Action

/** Settings, phone rows and Sounds as a first start has them, on the bare Stage; own Sounds are deleted, session counters stay. */
data class ResetToFactory(override val source: ActionSource) : Action

/** Renames [id] to a trimmed, surrogate-safe `Typed` name of at most 12 code points. */
data class RenamePreset(val id: PresetId, val newName: String, override val source: ActionSource) : Action

/** Duplicates [sourceId] into [newId] right after it with the lowest free `Default(n)` name, unpinned. */
data class DuplicatePreset(val sourceId: PresetId, val newId: PresetId, override val source: ActionSource) : Action

/** Deletes [id] (NoChange for the last remaining preset); activates its neighbour when [id] was active. */
data class DeletePreset(val id: PresetId, override val source: ActionSource) : Action

/** Sets one slide direction of the Sound (its type keeps Amount and Release in range); a target change clears that axis's held value. */
data class SetGestureSlot(val direction: GestureDirection, val slot: GestureSlot, override val source: ActionSource) : Action

/** Sets a macro's saved position in the Sound (clamped to 0..1). */
data class SetMacro(val macro: Macro, val position: Float, override val source: ActionSource) : Action

/** Sets how much of its rows' travel the macros may move [effect] in the Sound ([percent] clamped to 0..100). */
data class SetMacroStrength(val effect: Effect, val percent: Float, override val source: ActionSource) : Action

/**
 * The finger [pointerId] hit a pad at ([xDp], [yDp]) in the pad canvas: with no gesture finger down it becomes the gesture finger and
 * held or gliding values clear; else NoChange (other fingers only play). Coordinates that are not finite are rejected.
 */
data class GestureStarted(val pointerId: Long, val xDp: Float, val yDp: Float, override val source: ActionSource) : Action

/**
 * The finger [pointerId] is at ([xDp], [yDp]): the lanes follow its offset from the hit point; NoChange for any other finger. Coordinates
 * that are not finite are rejected.
 */
data class GestureMoved(val pointerId: Long, val xDp: Float, val yDp: Float, override val source: ActionSource) : Action

/** The finger [pointerId] lifted or was cancelled: each lane follows its Release; NoChange for any other finger. */
data class GestureEnded(val pointerId: Long, override val source: ActionSource) : Action

/** The live slide ends as its finger's lift would end it, whichever finger that is (stop, focus loss, its canvas leaves or moves). */
data class GestureStopped(override val source: ActionSource) : Action

/** A frame at [frameNs] while a lane glides back: the glide advances (its first frame sets its start). */
data class GestureTick(val frameNs: Long, override val source: ActionSource) : Action
