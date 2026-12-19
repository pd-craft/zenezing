@file:Suppress("MatchingDeclarationName") // Holds FxCardState and the card-list selectors.

package com.dpcraft.zenezing.services.state.api

import com.dpcraft.zenezing.domain.catalogue.Effect
import com.dpcraft.zenezing.domain.catalogue.EffectChip
import com.dpcraft.zenezing.domain.catalogue.FxCardId
import com.dpcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.dpcraft.zenezing.domain.catalogue.ParameterId
import com.dpcraft.zenezing.domain.catalogue.ParameterRow
import com.dpcraft.zenezing.domain.catalogue.isOffAtMaxCard

/** Derived view model for one FX card in the signal-path list. */
data class FxCardState(
    val id: FxCardId,
    /** True when the card has an On/Off switch (at least one catalogue row with a neutral/off value). */
    val hasSwitch: Boolean,
    /** Saved activity state: [isEffectOn] for switchable cards, [anyAwayFromOff] for Input, false for Pitch/Output. */
    val on: Boolean,
    /** True while a row of the card's effect sounds away from its base ([isSounding]; never saved): the header's live mark. */
    val sounding: Boolean,
    /** Whether the card appears as a tab in Tab view (strictly independent of [on]). */
    val visible: Boolean,
    val rowIds: List<ParameterId>,
    val chips: List<EffectChip>,
    /** Index into [chips] of the first chip whose rows all match their chip values, or -1. */
    val pickedChipIndex: Int,
    /** Each row's value at rest (no slide): its base, or its value at the saved macro positions; in [rowIds] order. */
    val resting: List<Float>,
)

/** Builds the 13 signal-path cards for [state]. Cold path. */
fun cardsFor(
    rows: List<ParameterRow>,
    state: State,
    allChips: List<EffectChip> = ParameterCatalogue.chips,
): List<FxCardState> {
    val cards = ArrayList<FxCardState>(FxCardId.entries.size)
    val rest = state.withGesture(GestureState.NONE)
    for (cardId in FxCardId.entries) {
        val effect = cardId.effect
        val rowIds = rowIdsFor(rows, effect)
        val hasSwitch = effect != null && rowIds.any { rows[it.index].neutral != null }
        val on =
            when {
                effect == null -> false
                hasSwitch -> isEffectOn(state, effect)
                isOffAtMaxCard(rows, effect) -> anyAwayFromOff(state, effect)
                else -> false
            }
        val cardChips = if (effect == null) emptyList() else allChips.filter { it.effect == effect }
        val picked = if (cardChips.isEmpty()) -1 else pickedChipIndex(state, cardChips)
        cards.add(
            FxCardState(
                id = cardId,
                hasSwitch = hasSwitch,
                on = on,
                sounding = effect != null && isSounding(state, effect),
                visible = cardId in state.visibleFxTabs,
                rowIds = rowIds,
                chips = cardChips,
                pickedChipIndex = picked,
                resting = rowIds.map { id -> if (rows[id.index].macro != null) output(rest, id) else state.base(id) },
            ),
        )
    }
    return cards
}

/** Count of switchable effects currently on in [state]; excludes Pitch, Input, and Output. */
fun activeEffectCount(state: State): Int {
    var count = 0
    for (cardId in FxCardId.entries) {
        val effect = cardId.effect ?: continue
        if (isEffectOn(state, effect)) count++
    }
    return count
}

/** Index into [chips] of the first chip whose rows all hold its exact values in [state], or -1. */
fun pickedChipIndex(state: State, chips: List<EffectChip>): Int {
    for (i in chips.indices) {
        if (chipMatches(state, chips[i])) return i
    }
    return -1
}

private fun chipMatches(state: State, chip: EffectChip): Boolean =
    chip.values.all { entry ->
        val id = ParameterCatalogue.find(state.rows, entry.first)
        id != null && state.base(id) == entry.second
    }

private fun rowIdsFor(rows: List<ParameterRow>, effect: Effect?): List<ParameterId> {
    if (effect == null) return emptyList()
    val ids = ArrayList<ParameterId>()
    for (index in rows.indices) {
        if (rows[index].effect == effect) ids.add(ParameterId(index))
    }
    return ids
}
