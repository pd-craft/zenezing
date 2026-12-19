package com.dpcraft.zenezing.services.state.impl

import com.dpcraft.zenezing.domain.bank.BankId
import com.dpcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.dpcraft.zenezing.domain.catalogue.clamp
import com.dpcraft.zenezing.domain.presets.FactoryPresets
import com.dpcraft.zenezing.domain.presets.PresetDocument
import com.dpcraft.zenezing.domain.presets.PresetName
import com.dpcraft.zenezing.domain.presets.clampPresetName
import com.dpcraft.zenezing.services.state.api.ActionSource
import com.dpcraft.zenezing.services.state.api.DeletePreset
import com.dpcraft.zenezing.services.state.api.DuplicatePreset
import com.dpcraft.zenezing.services.state.api.PlayView
import com.dpcraft.zenezing.services.state.api.PresetState
import com.dpcraft.zenezing.services.state.api.PresetsLoaded
import com.dpcraft.zenezing.services.state.api.RenamePreset
import com.dpcraft.zenezing.services.state.api.ResetPreset
import com.dpcraft.zenezing.services.state.api.SelectPreset
import com.dpcraft.zenezing.services.state.api.State
import com.dpcraft.zenezing.services.state.api.StateImported
import com.dpcraft.zenezing.services.state.api.canResetAllSounds
import com.dpcraft.zenezing.services.state.api.captureActivePreset
import com.dpcraft.zenezing.services.state.api.isShownBy
import com.dpcraft.zenezing.services.state.api.resettablePlayingSound

/** Increments [PresetState.dirtyRevision] only for writable user edits once a preset library is loaded. */
internal fun dirtyPresetOnUserEdit(state: State, source: ActionSource): PresetState {
    val presets = state.presets
    val lib = presets.library
    return if (source == ActionSource.User && lib != null && !lib.readOnlyNewerSchema) {
        presets.copy(dirtyRevision = presets.dirtyRevision + 1L)
    } else {
        presets
    }
}

/** Names the playing Sound after [bank] when its name is a factory name; a typed or default name is kept. */
internal fun renameFactoryActive(presets: PresetState, bank: BankId): PresetState {
    val lib = presets.library?.takeUnless { it.readOnlyNewerSchema }
    if (lib == null || lib.activePreset().name !is PresetName.Factory) return presets
    return presets.copy(
        library = lib.copy(presets = lib.presets.map { if (it.id == lib.activeId) it.copy(name = PresetName.Factory(bank)) else it }),
    )
}

internal fun reducePresetsLoaded(state: State, action: PresetsLoaded): Result {
    val library = FactoryPresets.fillUpFavourites(action.library, action.factory)
    val nextPresets =
        PresetState(library = library, dirtyRevision = 0L, switchRevision = 0L, factory = action.factory)
    return Result.Applied(applyPresetDocument(state, library.activePreset(), nextPresets))
}

// The library gets the start-up load's fill-up, so an import gives the state a restart with the same files would give; both revisions
// move on, so PresetPersistence saves at once; settings changes reach SettingsPersistence as on any edit. A hidden view goes to Stage.
internal fun reduceStateImported(state: State, action: StateImported): Result {
    val factory = state.presets.factory
    val library = if (factory == null) action.library else FactoryPresets.fillUpFavourites(action.library, factory)
    val nextPresets =
        state.presets.copy(
            library = library,
            dirtyRevision = state.presets.dirtyRevision + 1L,
            switchRevision = state.presets.switchRevision + 1L,
        )
    val withLibrary = applyPresetDocument(state, library.activePreset(), nextPresets)
    val lowCut = action.lowCut ?: catalogueDefault(state, ParameterCatalogue.KEY_OUTPUT_LOW_CUT)
    val limiter = action.limiter ?: catalogueDefault(state, ParameterCatalogue.KEY_OUTPUT_LIMITER)
    val imported = withLoadedSettings(withLibrary, action.settings, lowCut, limiter)
    return Result.Applied(
        if (imported.playView.isShownBy(imported.settings)) imported else imported.withSettings(imported.settings, PlayView.Stage),
    )
}

// A state file's missing key reads as its default (the format), unlike a start-up load, where a missing row keeps the phone's value.
private fun catalogueDefault(state: State, key: String): Float? =
    ParameterCatalogue.find(state.rows, key)?.let { state.rows[it.index].default }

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
    val nextLib = lib.copy(presets = lib.presets.map { if (it.id == action.id) factoryDoc else it })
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

internal fun reduceRenamePreset(state: State, action: RenamePreset): Result {
    val lib = state.presets.library?.takeUnless { it.readOnlyNewerSchema }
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
    val capturedLib = captureActivePreset(state)?.takeUnless { it.readOnlyNewerSchema }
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
    val lib = state.presets.library?.takeUnless { it.readOnlyNewerSchema || it.presets.size <= 1 }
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
 * 1. Defaults for every Persist row and every latch row (Reverb Freeze); phone-owned non-persist rows stay untouched.
 * 2. Finite, clamped values from [doc.rows] for Persist rows (so a default can never overwrite a loaded value).
 * 3. Clear all `lastOn` entries (`Float.NaN`) and end any live gesture (its finger's later moves change nothing).
 * 4. Apply [doc.visibleFxTabs], [doc.pitch], [doc.gestures], [doc.macros], [doc.macroStrengths], and request [doc.bank] when it
 *    differs from the current bank.
 */
private fun applyPresetDocument(state: State, doc: PresetDocument, nextPresets: PresetState): State {
    val base = state.copyBase()
    for (i in state.rows.indices) {
        val row = state.rows[i]
        if (row.persist || row.latch) {
            base[i] = row.clamp(row.default)
        }
    }
    for (i in state.rows.indices) {
        val row = state.rows[i]
        if (row.persist) {
            val raw = doc.rows[row.key]
            if (raw != null && raw.isFinite()) {
                base[i] = row.clamp(raw)
            }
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
