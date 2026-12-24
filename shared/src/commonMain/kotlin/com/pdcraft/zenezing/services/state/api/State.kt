package com.pdcraft.zenezing.services.state.api

import com.pdcraft.zenezing.domain.bank.BankDefinition
import com.pdcraft.zenezing.domain.catalogue.FxCardId
import com.pdcraft.zenezing.domain.catalogue.MacroStrengths
import com.pdcraft.zenezing.domain.catalogue.ParameterId
import com.pdcraft.zenezing.domain.catalogue.ParameterRow
import com.pdcraft.zenezing.domain.catalogue.clamp
import com.pdcraft.zenezing.domain.gesture.GestureSlots
import com.pdcraft.zenezing.domain.gesture.MacroPositions
import com.pdcraft.zenezing.domain.pitch.PitchState
import com.pdcraft.zenezing.domain.settings.Settings

/** The app state, immutable: `reduce` builds a new instance per applied action; values are indexed by the [ParameterId] of [rows]. */
// The arrays are never written after construction, so states share the ones an action leaves unchanged.
@Suppress("LongParameterList", "TooManyFunctions") // Flat immutable root state container with internal slice copy helpers.
class State internal constructor(
    val rows: List<ParameterRow>,
    private val base: FloatArray,
    private val lastOn: FloatArray,
    /** The open layers above the instrument, topmost last; back closes the last one. */
    val layers: List<Layer>,
    val bank: BankState,
    val settings: Settings,
    /** Cards shown as tabs in Tab view (strictly independent of On/Off; persisted per preset in wave 6). */
    val visibleFxTabs: Set<FxCardId>,
    /** Global voice-stage pitch settings (Transpose, Octave, Fine tune). */
    val pitch: PitchState = PitchState(),
    /** Universal preset library state and autosave dirty/switch revisions. */
    val presets: PresetState = PresetState(),
    /**
     * The manifest definition of the bank the engine plays, the last one applied; null before the first; a pending or failed request
     * leaves it. Set when a bank is applied: the loaded payload that carries it leaves [bank] then.
     */
    val engineBank: BankDefinition? = null,
    /** The Sound's four slide directions (saved in its preset). */
    val gestureSlots: GestureSlots = GestureSlots.OFF,
    /** The Sound's saved macro positions. */
    val macros: MacroPositions = MacroPositions(),
    /** The Sound's macro strength per effect (saved in its preset). */
    val macroStrengths: MacroStrengths = MacroStrengths.FULL,
    /** The live slide and its lanes; never saved. */
    val gesture: GestureState = GestureState.NONE,
    /** The newest celebration's index, 0 before the first; a new one starts the celebration. Never saved. */
    val celebration: Int = 0,
    /** The Play screen's view: Stage at start, never saved. */
    val playView: PlayView = PlayView.Stage,
    /** The demo song plays ([SetDemoPlaying]); only on the bare Stage, the 3 × 3 layout and with a playing bank. Never saved. */
    val demoPlaying: Boolean = false,
) {
    /** The value set for the row (by the user, a preset or the start state); what the engine gets is [output]. */
    fun base(id: ParameterId): Float = base[id.index]

    /** The value an effect switch-off parked for the row, NaN = none; brought back by the next switch-on. Never persisted. */
    fun lastOn(id: ParameterId): Float = lastOn[id.index]

    /** Whether both states hold the same base and parked values, without comparing them. */
    internal fun sharesValues(other: State): Boolean = base === other.base && lastOn === other.lastOn

    internal fun copyBase(): FloatArray = base.copyOf()

    internal fun copyLastOn(): FloatArray = lastOn.copyOf()

    internal fun with(base: FloatArray, lastOn: FloatArray = this.lastOn, presets: PresetState = this.presets): State =
        State(
            rows, base, lastOn, layers, bank, settings, visibleFxTabs, pitch, presets, engineBank, gestureSlots, macros, macroStrengths,
            gesture, celebration, playView, demoPlaying,
        )

    internal fun withLayers(layers: List<Layer>): State =
        State(
            rows, base, lastOn, layers, bank, settings, visibleFxTabs, pitch, presets, engineBank, gestureSlots, macros, macroStrengths,
            gesture, celebration, playView, demoPlaying,
        )

    internal fun withPlayView(playView: PlayView): State =
        State(
            rows, base, lastOn, layers, bank, settings, visibleFxTabs, pitch, presets, engineBank, gestureSlots, macros, macroStrengths,
            gesture, celebration, playView, demoPlaying,
        )

    internal fun withBank(
        bank: BankState,
        presets: PresetState = this.presets,
        engineBank: BankDefinition? = this.engineBank,
    ): State =
        State(
            rows, base, lastOn, layers, bank, settings, visibleFxTabs, pitch, presets, engineBank, gestureSlots, macros, macroStrengths,
            gesture, celebration, playView, demoPlaying,
        )

    internal fun withSettings(settings: Settings, playView: PlayView = this.playView): State =
        State(
            rows, base, lastOn, layers, bank, settings, visibleFxTabs, pitch, presets, engineBank, gestureSlots, macros, macroStrengths,
            gesture, celebration, playView, demoPlaying,
        )

    internal fun withSettingsAndBase(settings: Settings, base: FloatArray, playView: PlayView): State =
        State(
            rows, base, lastOn, layers, bank, settings, visibleFxTabs, pitch, presets, engineBank, gestureSlots, macros, macroStrengths,
            gesture, celebration, playView, demoPlaying,
        )

    internal fun withVisibleFxTabs(visibleFxTabs: Set<FxCardId>, presets: PresetState = this.presets): State =
        State(
            rows, base, lastOn, layers, bank, settings, visibleFxTabs, pitch, presets, engineBank, gestureSlots, macros, macroStrengths,
            gesture, celebration, playView, demoPlaying,
        )

    internal fun withPitch(pitch: PitchState, presets: PresetState = this.presets): State =
        State(
            rows, base, lastOn, layers, bank, settings, visibleFxTabs, pitch, presets, engineBank, gestureSlots, macros, macroStrengths,
            gesture, celebration, playView, demoPlaying,
        )

    internal fun withPresets(presets: PresetState): State =
        State(
            rows, base, lastOn, layers, bank, settings, visibleFxTabs, pitch, presets, engineBank, gestureSlots, macros, macroStrengths,
            gesture, celebration, playView, demoPlaying,
        )

    internal fun withGesture(gesture: GestureState): State =
        State(
            rows, base, lastOn, layers, bank, settings, visibleFxTabs, pitch, presets, engineBank, gestureSlots, macros, macroStrengths,
            gesture, celebration, playView, demoPlaying,
        )

    internal fun withGestureSlots(gestureSlots: GestureSlots, gesture: GestureState, presets: PresetState): State =
        State(
            rows, base, lastOn, layers, bank, settings, visibleFxTabs, pitch, presets, engineBank, gestureSlots, macros, macroStrengths,
            gesture, celebration, playView, demoPlaying,
        )

    internal fun withCelebration(celebration: Int): State =
        State(
            rows, base, lastOn, layers, bank, settings, visibleFxTabs, pitch, presets, engineBank, gestureSlots, macros, macroStrengths,
            gesture, celebration, playView, demoPlaying,
        )

    /** [demoPlaying] with the settings, layers and view that go with it. */
    internal fun withDemoPlaying(
        demoPlaying: Boolean,
        settings: Settings = this.settings,
        layers: List<Layer> = this.layers,
        playView: PlayView = this.playView,
    ): State =
        State(
            rows, base, lastOn, layers, bank, settings, visibleFxTabs, pitch, presets, engineBank, gestureSlots, macros, macroStrengths,
            gesture, celebration, playView, demoPlaying,
        )

    internal fun withMacros(macros: MacroPositions, presets: PresetState): State =
        State(
            rows, base, lastOn, layers, bank, settings, visibleFxTabs, pitch, presets, engineBank, gestureSlots, macros, macroStrengths,
            gesture, celebration, playView, demoPlaying,
        )

    internal fun withMacroStrengths(macroStrengths: MacroStrengths, presets: PresetState): State =
        State(
            rows, base, lastOn, layers, bank, settings, visibleFxTabs, pitch, presets, engineBank, gestureSlots, macros, macroStrengths,
            gesture, celebration, playView, demoPlaying,
        )

    @Suppress("LongParameterList") // Atomic preset apply updates sound, bank, gestures, macros, tabs, pitch, and preset slice together.
    internal fun withAppliedPreset(
        base: FloatArray,
        lastOn: FloatArray,
        bank: BankState,
        visibleFxTabs: Set<FxCardId>,
        pitch: PitchState,
        presets: PresetState,
        gestureSlots: GestureSlots,
        macros: MacroPositions,
        macroStrengths: MacroStrengths,
    ): State =
        State(
            rows, base, lastOn, layers, bank, settings, visibleFxTabs, pitch, presets, engineBank, gestureSlots, macros, macroStrengths,
            GestureState.NONE, celebration, playView, demoPlaying,
        )

    companion object {
        /** Every row at its clamped default, nothing parked, no gesture, no layer open, no bank requested, default settings. */
        fun initial(rows: List<ParameterRow>): State =
            State(
                rows = rows,
                base = FloatArray(rows.size) { rows[it].clamp(rows[it].default) },
                lastOn = FloatArray(rows.size) { Float.NaN },
                layers = emptyList(),
                bank = BankState.None,
                settings = Settings(),
                visibleFxTabs = FxCardId.DEFAULT_VISIBLE,
            )
    }
}
