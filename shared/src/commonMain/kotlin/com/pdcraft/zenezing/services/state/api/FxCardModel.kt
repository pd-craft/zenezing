@file:Suppress("MatchingDeclarationName") // Holds FxCardState and the card-list selectors.

package com.pdcraft.zenezing.services.state.api

import com.pdcraft.zenezing.domain.catalogue.Effect
import com.pdcraft.zenezing.domain.catalogue.EffectChip
import com.pdcraft.zenezing.domain.catalogue.FoundRow
import com.pdcraft.zenezing.domain.catalogue.FxCardId
import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.catalogue.ParameterId
import com.pdcraft.zenezing.domain.catalogue.ParameterRow
import com.pdcraft.zenezing.domain.catalogue.RowSwitch
import com.pdcraft.zenezing.domain.catalogue.isOffAtMaxCard
import com.pdcraft.zenezing.domain.gesture.MacroLink

/** Derived view model for one FX panel item: a Pro head item or a card of the signal-path list. */
data class FxCardState(
    val id: FxCardId,
    /** True when the card has an On/Off switch (at least one catalogue row with a neutral/off value). */
    val hasSwitch: Boolean,
    /** Saved activity state: [isEffectOn] for switchable cards, [anyAwayFromOff] for Input, false for Pitch, Output and the head items. */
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

/** Builds every FX panel item for [state]: the head items, then the 13 signal-path cards. Cold path. */
fun cardsFor(
    rows: List<ParameterRow>,
    state: State,
    allChips: List<EffectChip> = ParameterCatalogue.chips,
): List<FxCardState> {
    val cards = ArrayList<FxCardState>(FxCardId.entries.size)
    val rest = state.withGesture(GestureState.NONE)
    for (cardId in FxCardId.entries) {
        val effect = cardId.effect
        val rowIds = if (effect is Effect) rowIdsFor(rows, effect) else emptyList()
        val hasSwitch = rowIds.any { rows[it.index].switch is RowSwitch.OffAt }
        val on =
            when {
                effect !is Effect -> false
                hasSwitch -> isEffectOn(state, effect)
                isOffAtMaxCard(rows, effect) -> anyAwayFromOff(state, effect)
                else -> false
            }
        val cardChips = allChips.filter { it.effect == effect }
        val picked = if (cardChips.isEmpty()) -1 else pickedChipIndex(state, cardChips)
        cards.add(
            FxCardState(
                id = cardId,
                hasSwitch = hasSwitch,
                on = on,
                sounding = effect is Effect && isSounding(state, effect),
                visible = cardId in state.visibleFxTabs,
                rowIds = rowIds,
                chips = cardChips,
                pickedChipIndex = picked,
                resting = rowIds.map { id -> if (rows[id.index].macro is MacroLink) output(rest, id) else state.base(id) },
            ),
        )
    }
    return cards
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
        val found = ParameterCatalogue.find(state.rows, entry.first)
        found is FoundRow.At && state.base(found.id) == entry.second
    }

private fun rowIdsFor(rows: List<ParameterRow>, effect: Effect): List<ParameterId> {
    val ids = ArrayList<ParameterId>()
    for (index in rows.indices) {
        if (rows[index].effect == effect) ids.add(ParameterId(index))
    }
    return ids
}
