@file:Suppress("MatchingDeclarationName") // Holds CardLine and the function that builds a card's lines, named for the lines.

package com.pdcraft.zenezing.ui.fx

import com.pdcraft.zenezing.domain.catalogue.OffOn
import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.catalogue.ParameterId
import com.pdcraft.zenezing.domain.catalogue.ParameterRow
import com.pdcraft.zenezing.domain.catalogue.ParameterUnit

/** One line of an effect card and the control its row or rows get; an index is a place in the card's row ids. */
internal sealed interface CardLine {
    /** Neighbouring sliders, at most the card's column count, in order. */
    data class Sliders(val indices: List<Int>) : CardLine

    /** An Off/On row: a switch at full width, wherever it is saved. */
    data class Switch(val index: Int) : CardLine

    /** Any other choice row: a segmented control at full width. */
    data class Choice(val index: Int) : CardLine

    /** The Input Volume's two rows as one range slider, drawn where its min row stands. */
    data class VolumeRange(val min: ParameterId, val max: ParameterId) : CardLine
}

/** The card's lines in order, which control each row of [rowIds] gets: up to [columns] neighbouring sliders share a line. */
internal fun cardLines(rows: List<ParameterRow>, rowIds: List<ParameterId>, columns: CardColumns): List<CardLine> {
    val lines = ArrayList<CardLine>()
    for (index in rowIds.indices) {
        val id = rowIds[index]
        val row = rows[id.index]
        when {
            row.choices == OffOn.entries -> lines.add(CardLine.Switch(index))
            row.unit == ParameterUnit.Choice -> lines.add(CardLine.Choice(index))
            row.key == ParameterCatalogue.KEY_INPUT_VOLUME_MIN ->
                lines.add(CardLine.VolumeRange(id, ParameterCatalogue.idOf(rows, ParameterCatalogue.KEY_INPUT_VOLUME_MAX)))
            // The max row has no line of its own: the range is one control, drawn where its min row stands.
            row.key == ParameterCatalogue.KEY_INPUT_VOLUME_MAX -> Unit
            else -> lines.addSlider(index, columns)
        }
    }
    return lines
}

/** Adds the slider at [index] to the last line while that one holds sliders and has room, else as a new line. */
private fun MutableList<CardLine>.addSlider(index: Int, columns: CardColumns) {
    val last = lastOrNull()
    if (last is CardLine.Sliders && last.indices.size < columns.count) {
        this[lastIndex] = CardLine.Sliders(last.indices + index)
    } else {
        add(CardLine.Sliders(listOf(index)))
    }
}
