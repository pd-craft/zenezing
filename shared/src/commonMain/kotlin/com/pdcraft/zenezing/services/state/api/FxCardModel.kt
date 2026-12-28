@file:Suppress("MatchingDeclarationName") // Holds FxCardState, its rows-only part and the card-list selectors.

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
    /** Whether the card appears as a tab in Tab view (strictly independent of [on]). */
    val visible: Boolean,
    val rowIds: List<ParameterId>,
    val chips: List<EffectChip>,
    /** Index into [chips] of the first chip whose rows all match their chip values, or -1. */
    val pickedChipIndex: Int,
    /** Each row's value at rest (no slide): its base, or its value at the saved macro positions; in [rowIds] order. */
    val resting: List<Float>,
)

/** The part of an FX panel item that depends on the rows only: the same for every state with those rows. */
data class FxCardStatic(
    val id: FxCardId,
    val hasSwitch: Boolean,
    val rowIds: List<ParameterId>,
    val chips: List<EffectChip>,
)

/** The rows-only part of every FX panel item: the head items, then the 13 signal-path cards. Cold path. */
fun staticCardsFor(
    rows: List<ParameterRow>,
    allChips: List<EffectChip> = ParameterCatalogue.chips,
): List<FxCardStatic> {
    val cards = ArrayList<FxCardStatic>(FxCardId.entries.size)
    for (cardId in FxCardId.entries) {
        val effect = cardId.effect
        val rowIds = if (effect is Effect) rowIdsFor(rows, effect) else emptyList()
        cards.add(
            FxCardStatic(
                id = cardId,
                hasSwitch = rowIds.any { rows[it.index].switch is RowSwitch.OffAt },
                rowIds = rowIds,
                chips = allChips.filter { it.effect == effect },
            ),
        )
    }
    return cards
}

/** The FX panel items of [statics] for [state]: the values that follow base values, macros, strengths and visible tabs. Cold path. */
fun cardsFor(statics: List<FxCardStatic>, state: State): List<FxCardState> {
    val cards = ArrayList<FxCardState>(statics.size)
    val rest = state.withGesture(GestureState.NONE)
    val rows = state.rows
    for (card in statics) {
        val effect = card.id.effect
        val on =
            when {
                effect !is Effect -> false
                card.hasSwitch -> isEffectOn(state, effect)
                isOffAtMaxCard(rows, effect) -> anyAwayFromOff(state, effect)
                else -> false
            }
        val picked = if (card.chips.isEmpty()) -1 else pickedChipIndex(state, card.chips)
        cards.add(
            FxCardState(
                id = card.id,
                hasSwitch = card.hasSwitch,
                on = on,
                visible = card.id in state.visibleFxTabs && card.id !in FxCardId.PRO_ONLY,
                rowIds = card.rowIds,
                chips = card.chips,
                pickedChipIndex = picked,
                resting = card.rowIds.map { id -> if (rows[id.index].macro is MacroLink) output(rest, id) else state.base(id) },
            ),
        )
    }
    return cards
}

/** Whether [a] and [b] give the same card values; the live gesture is not compared, no card value reads it. */
fun sharesCardValues(a: State, b: State): Boolean =
    a.rows === b.rows && a.sharesValues(b) && a.macros == b.macros && a.macroStrengths == b.macroStrengths &&
        a.visibleFxTabs == b.visibleFxTabs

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
