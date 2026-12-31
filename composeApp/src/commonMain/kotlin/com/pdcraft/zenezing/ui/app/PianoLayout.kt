@file:Suppress("MatchingDeclarationName") // Holds the piano's heights, their functions and the layout that uses them.

package com.pdcraft.zenezing.ui.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import com.pdcraft.zenezing.domain.presets.PresetLibrary

/** The heights in dp of the piano's view area and of its keys: together they fill the height the strip and the favourites row leave. */
internal data class PianoHeights(val viewDp: Float, val keysDp: Float) {
    /** Whether the keys leave the view area any room: without it the view is not composed. */
    val hasView: Boolean get() = viewDp > 0f
}

/** The height in dp for the view area and the keys: the safe height less the [stripDp] and, with its own row, the favourites row. */
internal fun pianoFreeHeightDp(safeHeightDp: Float, stripDp: Float, favouritesRowDp: Float): Float =
    (safeHeightDp - stripDp - favouritesRowDp).coerceAtLeast(0f)

/**
 * Splits [freeDp] between the view area and the keys of [rows] rows (see [PianoHeights]). Closed: the keys take the smaller of [freeDp]
 * and [rows] × [maxKeyDp]; when the view would be under [minViewDp], the keys take all of [freeDp] and the view is 0. Open (Quick or Pro):
 * the keys take the smaller of half of [freeDp] and [maxKeyDp], and the view the rest.
 */
internal fun pianoHeights(freeDp: Float, rows: Int, viewOpen: Boolean, maxKeyDp: Float, minViewDp: Float): PianoHeights {
    val free = freeDp.coerceAtLeast(0f)
    if (viewOpen) {
        val keys = minOf(free / 2f, maxKeyDp)
        return PianoHeights(viewDp = free - keys, keysDp = keys)
    }
    val keys = minOf(free, rows * maxKeyDp)
    val view = free - keys
    return if (view < minViewDp) PianoHeights(viewDp = 0f, keysDp = free) else PianoHeights(viewDp = view, keysDp = keys)
}

@Suppress("LongParameterList") // Internal arrangement slot helper.
@Composable
internal fun PianoLayout(
    keysHeight: Dp,
    viewShown: Boolean,
    sideInsets: SideInsets,
    header: @Composable () -> Unit,
    viewArea: @Composable () -> Unit,
    instrument: @Composable () -> Unit,
    favourites: (@Composable (columns: Int) -> Unit)?,
) {
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth()) { header() }
        Box(Modifier.fillMaxWidth().weight(1f)) { if (viewShown) viewArea() }
        // The keys keep clear of the system Back zone by each side's own inset. The zone is at the physical edges, so the sides are
        // absolute, not start/end; the strip and the view keep the full width.
        Box(
            Modifier.fillMaxWidth().height(keysHeight).absolutePadding(left = sideInsets.left, right = sideInsets.right),
            contentAlignment = Alignment.Center,
        ) { instrument() }
        if (favourites != null) Box(Modifier.fillMaxWidth()) { favourites(PresetLibrary.MAX_PINNED_PRESETS) }
    }
}
