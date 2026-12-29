package com.pdcraft.zenezing.services.state.api

import com.pdcraft.zenezing.domain.catalogue.ParameterId
import com.pdcraft.zenezing.domain.catalogue.RowSaved
import com.pdcraft.zenezing.domain.presets.PresetDocument
import com.pdcraft.zenezing.domain.presets.PresetLibrary

/** The app's Sounds: both libraries come with [PresetsLoaded], never one without the other. */
sealed interface Sounds {
    /** Before [PresetsLoaded]. */
    data object NotLoaded : Sounds

    /**
     * [library] is the player's, saved; its playing Sound is as last captured, its live rows, pitch, gestures and macros are [State]'s
     * ([captureActivePreset]), only its bank is kept equal. [factory] is the bundled one: read-only, set by [PresetsLoaded] only, never
     * persisted.
     */
    data class Loaded(val library: PresetLibrary, val factory: PresetLibrary) : Sounds
}

/**
 * Universal preset library slice in [State].
 * [dirtyRevision] increments on every user edit or library mutation that must be autosaved; [switchRevision] increments on every preset
 * switch, which is autosaved too.
 */
data class PresetState(
    val sounds: Sounds = Sounds.NotLoaded,
    val dirtyRevision: Long = 0L,
    val switchRevision: Long = 0L,
)

/** [library], the one of [state], with the current sound in [state] captured into its active [PresetDocument]. */
fun captureActivePreset(state: State, library: PresetLibrary): PresetLibrary {
    return library.copy(presets = library.presets.map { doc -> if (doc.id == library.activeId) captureDocument(doc, state) else doc })
}

/** Reset is offered for a playing Sound whose id is a factory id. */
fun canResetPlayingSound(state: State): Boolean =
    when (val sounds = state.presets.sounds) {
        Sounds.NotLoaded -> false
        is Sounds.Loaded -> sounds.factory.presets.any { it.id == sounds.library.activeId }
    }

/** Reset all Sounds is offered once they are loaded. */
fun canResetAllSounds(state: State): Boolean = state.presets.sounds is Sounds.Loaded

/** Captures the current sound in [state] into a copy of [base]. */
private fun captureDocument(base: PresetDocument, state: State): PresetDocument {
    val bank = state.bank
    val rows = LinkedHashMap<String, Float>()
    for (i in state.rows.indices) {
        val row = state.rows[i]
        if (row.saved == RowSaved.Sound) {
            rows[row.key] = state.base(ParameterId(i))
        }
    }
    return base.copy(
        bank = if (bank is BankState.Requested) bank.bankId else base.bank,
        rows = rows,
        visibleFxTabs = state.visibleFxTabs,
        pitch = state.pitch,
        gestures = state.gestureSlots,
        macros = state.macros,
        macroStrengths = state.macroStrengths,
    )
}
