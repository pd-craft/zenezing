package com.pdcraft.zenezing.services.state.api

import com.pdcraft.zenezing.domain.bank.BankId
import com.pdcraft.zenezing.domain.catalogue.RowSaved
import com.pdcraft.zenezing.domain.presets.PresetDocument
import com.pdcraft.zenezing.domain.presets.PresetLibrary

/**
 * Universal preset library slice in [State].
 * [library] is null only before initial [PresetsLoaded]; [dirtyRevision] increments on every user edit or library mutation
 * that must be autosaved; [switchRevision] increments on every preset switch, which is autosaved too.
 * [factory] is the bundled factory library: read-only, set by [PresetsLoaded] only, never persisted.
 */
data class PresetState(
    val library: PresetLibrary? = null,
    val dirtyRevision: Long = 0L,
    val switchRevision: Long = 0L,
    val factory: PresetLibrary? = null,
)

/**
 * Pure selector capturing the current sound in [state] into the active [PresetDocument] of [State.presets].
 * Returns null before [PresetsLoaded].
 */
fun captureActivePreset(state: State): PresetLibrary? {
    val lib = state.presets.library ?: return null
    val activeBank = currentBankId(state.bank)
    return lib.copy(
        presets = lib.presets.map { doc -> if (doc.id == lib.activeId) captureDocument(doc, state, activeBank ?: doc.bank) else doc },
    )
}

/** The playing Sound when its id is a factory id; else null. */
fun resettablePlayingSound(state: State): PresetDocument? {
    val lib = state.presets.library
    val factory = state.presets.factory
    return if (lib != null && factory != null && factory.presets.any { it.id == lib.activeId }) lib.activePreset() else null
}

/** Reset all Sounds is offered once the library and the factory are loaded. */
fun canResetAllSounds(state: State): Boolean = state.presets.library != null && state.presets.factory != null

/** Captures the current sound in [state] into a copy of [base]. */
internal fun captureDocument(base: PresetDocument, state: State, bank: BankId): PresetDocument {
    val rows = LinkedHashMap<String, Float>()
    for (i in state.rows.indices) {
        val row = state.rows[i]
        if (row.saved == RowSaved.Sound) {
            val value = state.base(com.pdcraft.zenezing.domain.catalogue.ParameterId(i))
            if (value.isFinite()) rows[row.key] = value
        }
    }
    return base.copy(
        bank = bank,
        rows = rows,
        visibleFxTabs = state.visibleFxTabs,
        pitch = state.pitch,
        gestures = state.gestureSlots,
        macros = state.macros,
        macroStrengths = state.macroStrengths,
    )
}

internal fun currentBankId(bank: BankState): BankId? =
    when (bank) {
        BankState.None -> null
        is BankState.Loading -> bank.bank
        is BankState.Loaded -> bank.bank.id
        is BankState.Ready -> bank.bank
        is BankState.Failed -> bank.bank
    }
