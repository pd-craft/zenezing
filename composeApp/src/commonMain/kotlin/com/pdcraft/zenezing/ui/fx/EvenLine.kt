package com.pdcraft.zenezing.ui.fx

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** The columns of Quick's tabs and of an open card's sliders beside the piano's keys, where the view area is short and wide. */
internal const val PIANO_COLUMNS = 2

/**
 * One line of up to [columns] equal cells; [cell] gives its item the modifier that sizes it. A line with fewer items keeps its end
 * empty. Weights, not a share of the width: two rounded halves of an odd pixel width would not fit beside each other.
 */
@Composable
internal fun <T> EvenLine(items: List<T>, columns: Int, cell: @Composable (item: T, cellModifier: Modifier) -> Unit) {
    Row(Modifier.fillMaxWidth()) {
        for (item in items) cell(item, Modifier.weight(1f))
        if (items.size < columns) Spacer(Modifier.weight((columns - items.size).toFloat()))
    }
}
