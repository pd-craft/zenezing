package com.pdcraft.zenezing.services.state.impl

import com.pdcraft.zenezing.domain.bank.BankId
import com.pdcraft.zenezing.domain.catalogue.RowSaved
import com.pdcraft.zenezing.domain.catalogue.clamp
import com.pdcraft.zenezing.domain.presets.PresetDocument
import com.pdcraft.zenezing.domain.presets.PresetName
import com.pdcraft.zenezing.domain.presets.clampPresetName
import com.pdcraft.zenezing.domain.presets.withinCatalogue
import com.pdcraft.zenezing.domain.presets.withinPinLimit
import com.pdcraft.zenezing.domain.statefile.StateFileCodec
import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.DeletePreset
import com.pdcraft.zenezing.services.state.api.DuplicatePreset
import com.pdcraft.zenezing.services.state.api.PlayView
import com.pdcraft.zenezing.services.state.api.PresetState
import com.pdcraft.zenezing.services.state.api.PresetsLoaded
import com.pdcraft.zenezing.services.state.api.RenamePreset
import com.pdcraft.zenezing.services.state.api.ResetPreset
import com.pdcraft.zenezing.services.state.api.SelectPreset
import com.pdcraft.zenezing.services.state.api.State
import com.pdcraft.zenezing.services.state.api.StateImported
import com.pdcraft.zenezing.services.state.api.canResetAllSounds
import com.pdcraft.zenezing.services.state.api.captureActivePreset
import com.pdcraft.zenezing.services.state.api.resettablePlayingSound

/** Increments [PresetState.dirtyRevision] only for user edits once a preset library is loaded. */
internal fun dirtyPresetOnUserEdit(state: State, source: ActionSource): PresetState {
    val presets = state.presets
    return if (source == ActionSource.User && presets.library != null) {
        presets.copy(dirtyRevision = presets.dirtyRevision + 1L)
    } else {
        presets
    }
}

/** Puts [bank] into the playing Sound in the library, so a [PresetName.Factory] name follows it at once. */
internal fun withActiveBank(presets: PresetState, bank: BankId): PresetState {
    val lib = presets.library ?: return presets
    return presets.copy(library = lib.copy(presets = lib.presets.map { if (it.id == lib.activeId) it.copy(bank = bank) else it }))
}

internal fun reducePresetsLoaded(state: State, action: PresetsLoaded): Result {
    val library = withinCatalogue(action.library, state.rows)
    val nextPresets =
        PresetState(library = library, dirtyRevision = 0L, switchRevision = 0L, factory = withinCatalogue(action.factory, state.rows))
    return Result.Applied(applyPresetDocument(state, library.activePreset(), nextPresets))
}

internal fun reduceStateImported(state: State, action: StateImported): Result {
    if (!areFinite(action.phoneRows)) return Result.Rejected
    val library = withinCatalogue(action.library, state.rows)
    val nextPresets =
        state.presets.copy(
            library = library,
            dirtyRevision = state.presets.dirtyRevision + 1L,
            switchRevision = state.presets.switchRevision + 1L,
        )
    val withLibrary = applyPresetDocument(state, library.activePreset(), nextPresets)
    return Result.Applied(withLoadedSettings(withLibrary, action.settings, action.phoneRows))
}

internal fun reduceSelectPreset(state: State, action: SelectPreset): Result {
    val currentLib = state.presets.library
    val capturedLib = if (currentLib != null && action.id != currentLib.activeId) captureActivePreset(state) else null
    val target = capturedLib?.presets?.firstOrNull { it.id == action.id }
    return if (capturedLib == null || target == null) {
        Result.NoChange
    } else {
        val switchedLib = capturedLib.copy(activeId = target.id)
        val nextPresets =
            state.presets.copy(
                library = switchedLib,
                switchRevision = state.presets.switchRevision + 1L,
            )
        Result.Applied(applyPresetDocument(state, target, nextPresets))
    }
}

internal fun reduceResetPreset(state: State, action: ResetPreset): Result {
    val lib = state.presets.library
    val factoryDoc = state.presets.factory?.presets?.firstOrNull { it.id == action.id }
    if (lib == null || factoryDoc == null || resettablePlayingSound(state)?.id != action.id) return Result.NoChange
    // The factory Sound may bring a pin back whose place another Sound took.
    val nextLib = lib.copy(presets = withinPinLimit(lib.presets.map { if (it.id == action.id) factoryDoc else it }))
    val nextPresets =
        state.presets.copy(
            library = nextLib,
            dirtyRevision = state.presets.dirtyRevision + 1L,
            switchRevision = state.presets.switchRevision + 1L,
        )
    return Result.Applied(applyPresetDocument(state, factoryDoc, nextPresets))
}

internal fun reduceResetAllPresets(state: State): Result {
    val lib = state.presets.library
    val factory = state.presets.factory
    if (lib == null || factory == null || !canResetAllSounds(state)) return Result.NoChange
    val nextPresets =
        state.presets.copy(
            library = factory,
            dirtyRevision = state.presets.dirtyRevision + 1L,
            switchRevision = state.presets.switchRevision + 1L,
        )
    return Result.Applied(applyPresetDocument(state, factory.activePreset(), nextPresets))
}

/** An import of what a start without a file gets, on the bare Stage; the demo stops here, since that Stage alone would let it play on. */
internal fun reduceResetToFactory(state: State): Result {
    val factory = state.presets.factory ?: return Result.NoChange
    val start = StateFileCodec.defaults(state.rows, factory)
    val bareStage = state.withDemoPlaying(demoPlaying = false, layers = emptyList(), playView = PlayView.Stage)
    return reduceStateImported(bareStage, StateImported(start.settings, start.phoneRows, start.library))
}

internal fun reduceRenamePreset(state: State, action: RenamePreset): Result {
    val lib = state.presets.library
    val target = lib?.presets?.firstOrNull { it.id == action.id }
    val newName = clampPresetName(action.newName).takeIf { it.isNotEmpty() }?.let(PresetName::Typed)
    return if (target == null || newName == null || target.name == newName) {
        Result.NoChange
    } else {
        val updated = lib.presets.map { if (it.id == action.id) it.copy(name = newName) else it }
        Result.Applied(
            state.withPresets(
                state.presets.copy(
                    library = lib.copy(presets = updated),
                    dirtyRevision = state.presets.dirtyRevision + 1L,
                ),
            ),
        )
    }
}

internal fun reduceDuplicatePreset(state: State, action: DuplicatePreset): Result {
    val capturedLib = captureActivePreset(state)
    val sourceIndex = capturedLib?.presets?.indexOfFirst { it.id == action.sourceId } ?: -1
    return if (capturedLib == null || sourceIndex < 0 || capturedLib.presets.any { it.id == action.newId }) {
        Result.NoChange
    } else {
        val source = capturedLib.presets[sourceIndex]
        val copy =
            source.copy(
                id = action.newId,
                name = PresetName.Default(lowestFreeDefaultNumber(capturedLib.presets)),
                pinned = false,
            )
        val nextList = ArrayList<PresetDocument>(capturedLib.presets.size + 1)
        nextList.addAll(capturedLib.presets.subList(0, sourceIndex + 1))
        nextList.add(copy)
        nextList.addAll(capturedLib.presets.subList(sourceIndex + 1, capturedLib.presets.size))
        Result.Applied(
            state.withPresets(
                state.presets.copy(
                    library = capturedLib.copy(presets = nextList),
                    dirtyRevision = state.presets.dirtyRevision + 1L,
                ),
            ),
        )
    }
}

internal fun reduceDeletePreset(state: State, action: DeletePreset): Result {
    val lib = state.presets.library?.takeUnless { it.presets.size <= 1 }
    val removeIndex = lib?.presets?.indexOfFirst { it.id == action.id } ?: -1
    return if (lib == null || removeIndex < 0) {
        Result.NoChange
    } else {
        val remaining = lib.presets.filterNot { it.id == action.id }
        if (action.id != lib.activeId) {
            Result.Applied(
                state.withPresets(
                    state.presets.copy(
                        library = lib.copy(presets = remaining),
                        dirtyRevision = state.presets.dirtyRevision + 1L,
                    ),
                ),
            )
        } else {
            val nextActive = remaining[removeIndex.coerceAtMost(remaining.lastIndex)]
            val nextLib = lib.copy(activeId = nextActive.id, presets = remaining)
            val nextPresets =
                state.presets.copy(
                    library = nextLib,
                    dirtyRevision = state.presets.dirtyRevision + 1L,
                    switchRevision = state.presets.switchRevision + 1L,
                )
            Result.Applied(applyPresetDocument(state, nextActive, nextPresets))
        }
    }
}

/**
 * Applies [doc] in one fixed order:
 * 1. Defaults for every row but the phone's ([RowSaved.Phone]), which stay untouched.
 * 2. Clamped values from [doc.rows] for [RowSaved.Sound] rows (so a default can never overwrite a loaded value).
 * 3. Clear all `lastOn` entries (`Float.NaN`) and end any live gesture (its finger's later moves change nothing).
 * 4. Apply [doc.visibleFxTabs], [doc.pitch], [doc.gestures], [doc.macros], [doc.macroStrengths], and request [doc.bank] when it
 *    differs from the current bank.
 */
private fun applyPresetDocument(state: State, doc: PresetDocument, nextPresets: PresetState): State {
    val base = state.copyBase()
    for (i in state.rows.indices) {
        val row = state.rows[i]
        if (row.saved != RowSaved.Phone) {
            base[i] = row.clamp(row.default)
        }
    }
    for (i in state.rows.indices) {
        val row = state.rows[i]
        if (row.saved == RowSaved.Sound) {
            doc.rows[row.key]?.let { base[i] = row.clamp(it) }
        }
    }
    val clearedLastOn = FloatArray(state.rows.size) { Float.NaN }
    val nextBank = nextBankLoading(state.bank, doc.bank) ?: state.bank
    return state.withAppliedPreset(
        base = base,
        lastOn = clearedLastOn,
        bank = nextBank,
        visibleFxTabs = doc.visibleFxTabs,
        pitch = doc.pitch,
        presets = nextPresets,
        gestureSlots = doc.gestures,
        macros = doc.macros,
        macroStrengths = doc.macroStrengths,
    )
}

private fun lowestFreeDefaultNumber(presets: List<PresetDocument>): Int {
    val used = HashSet<Int>()
    for (doc in presets) {
        val name = doc.name
        if (name is PresetName.Default) used.add(name.number)
    }
    var n = 1
    while (n in used) n++
    return n
}
