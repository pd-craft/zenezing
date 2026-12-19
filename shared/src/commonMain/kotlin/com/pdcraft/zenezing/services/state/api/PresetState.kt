package com.pdcraft.zenezing.services.state.api

import com.pdcraft.zenezing.domain.bank.BankId
import com.pdcraft.zenezing.domain.presets.PresetDocument
import com.pdcraft.zenezing.domain.presets.PresetLibrary

/**
 * Universal preset library slice in [State].
 * [library] is null only before initial [PresetsLoaded]; [dirtyRevision] increments on every user edit or library mutation
 * that must be autosaved; [switchRevision] increments on every preset switch so pending edits flush immediately.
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
 * Preserves unknown row keys, unknown tab keys, and `unknownFields` on the active preset.
 * Returns null before [PresetsLoaded].
 */
fun captureActivePreset(state: State): PresetLibrary? {
    val lib = state.presets.library
    return when {
        lib == null -> null
        lib.readOnlyNewerSchema -> lib
        else -> {
            val activeBank = currentBankId(state.bank)
            lib.copy(
                presets =
                    lib.presets.map { doc ->
                        if (doc.id == lib.activeId) captureDocument(doc, state, activeBank ?: doc.bank) else doc
                    },
            )
        }
    }
}

/** The playing Sound when a reset can be saved ([canResetAllSounds]) and the playing id is a factory id; else null. */
fun resettablePlayingSound(state: State): PresetDocument? {
    // The library passes only where a reset can be saved (canResetAllSounds); the factory check gives the smart cast.
    val lib = state.presets.library?.takeIf { canResetAllSounds(state) }
    val factory = state.presets.factory
    return if (lib != null && factory != null && factory.presets.any { it.id == lib.activeId }) lib.activePreset() else null
}

/** Reset all Sounds is offered when the library is writable and the factory is loaded. */
fun canResetAllSounds(state: State): Boolean {
    val lib = state.presets.library ?: return false
    return !lib.readOnlyNewerSchema && state.presets.factory != null
}

/** Captures the current sound in [state] into a copy of [base], preserving unknown keys and opaque fields. */
internal fun captureDocument(base: PresetDocument, state: State, bank: BankId): PresetDocument {
    val rows = LinkedHashMap<String, Float>()
    val knownKeys = HashSet<String>(state.rows.size)
    for (i in state.rows.indices) {
        val row = state.rows[i]
        knownKeys.add(row.key)
        if (row.persist) {
            val value = state.base(com.pdcraft.zenezing.domain.catalogue.ParameterId(i))
            if (value.isFinite()) rows[row.key] = value
        }
    }
    // Preserve any unknown future row keys from the existing document.
    for ((k, v) in base.rows) {
        if (k !in knownKeys && v.isFinite()) rows[k] = v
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
