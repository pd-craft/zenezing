package com.dpcraft.zenezing.ui.instrument

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import com.dpcraft.zenezing.domain.settings.AnimationRate
import com.dpcraft.zenezing.domain.time.AnimationGrid

/** [nextGridStep]'s "no display frame seen": a loop that just started or woke from a sleep. */
internal const val NO_FRAME = Long.MIN_VALUE

/** [shortestFramePeriodNs] when the display is unknown: a loop from rest then waits for its first step. */
internal const val UNKNOWN_FRAME_PERIOD_NS = 0L

/** The display's shortest frame period in ns, from its highest refresh mode: never longer than the frame it runs. */
@Composable
internal expect fun shortestFramePeriodNs(): Long

/** The grid's cell period at the chosen rate and the display's [shortestFramePeriodNs]: what [nextGridStep] steps by. */
internal data class GridPace(val periodNs: Long, val framePeriodNs: Long)

/** The grid pace at [rate] on this display, for frame loops that read it on each step. */
@Composable
internal fun rememberGridPace(rate: AnimationRate): State<GridPace> {
    val framePeriodNs = shortestFramePeriodNs()
    return rememberUpdatedState(remember(rate, framePeriodNs) { GridPace(rate.periodNs, framePeriodNs) })
}

/**
 * The time of the next step of the animation grid ([AnimationGrid]) at [pace]: the first display frame in a later cell than the
 * display frame before it. [seenNs] is the display frame this loop saw last, right before this call (its last step); [NO_FRAME] when
 * it saw none, as at its start or after a sleep: then its first frame is a step only when the display frame a frame period before it
 * lay in an earlier cell, as another loop may have stepped in this one. So every decorative loop steps on the same frames, one a cell;
 * the frames in between pass with no state written, so they draw nothing.
 */
internal suspend fun nextGridStep(seenNs: Long, pace: GridPace): Long {
    var previousNs = seenNs
    if (seenNs == NO_FRAME) {
        previousNs = withFrameNanos { it }
        if (AnimationGrid.isFirstStep(previousNs, pace.periodNs, pace.framePeriodNs)) return previousNs
    }
    while (true) {
        val nowNs = withFrameNanos { it }
        if (AnimationGrid.isStep(previousNs, nowNs, pace.periodNs)) return nowNs
        previousNs = nowNs
    }
}
