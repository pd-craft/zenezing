package com.pdcraft.zenezing.ui.app

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import com.pdcraft.zenezing.domain.touch.PianoShown
import com.pdcraft.zenezing.services.state.api.ShownPiano
import com.pdcraft.zenezing.ui.theme.AppTheme

/**
 * The heights the theme gives the view area and the keys of [piano] in [safeHeight]: the app root asks them whether the view shows, the
 * scaffold lays both out. [favouritesRow]: the favourites have their own row, not the strip. A layout of pads has no keys.
 */
@Composable
internal fun shownPianoHeights(piano: ShownPiano, safeHeight: Dp, favouritesRow: Boolean): PianoHeights {
    val theme = AppTheme.values
    val freeDp =
        pianoFreeHeightDp(
            safeHeightDp = safeHeight.value,
            stripDp = theme.sizes.controlRowWithCaption.value,
            favouritesRowDp = if (favouritesRow) theme.sizes.favouritesRow.value else 0f,
        )
    return when (piano) {
        ShownPiano.None -> PianoHeights(viewDp = freeDp, keysDp = 0f)
        is ShownPiano.Keys ->
            pianoHeights(
                freeDp = freeDp,
                rows = pianoRows(piano.shown),
                viewOpen = piano.viewOpen,
                maxKeyDp = theme.piano.longestKey.value,
                // The view area's floor is the inline FX panel's, under the Christmas roof as in arrangementFor.
                minViewDp = theme.sizes.minFxPanelHeight.value + theme.roofHeight.value,
            )
    }
}

/** The rows of keys in [shown], as `PianoKeys.rowCount` (shared code) counts them: the arrangement sizes the keys before any exist. */
private fun pianoRows(shown: PianoShown): Int =
    when (shown) {
        PianoShown.TwoRows -> 2
        PianoShown.Wide, PianoShown.Dense, PianoShown.Kit -> 1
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
