package com.pdcraft.zenezing.domain.time

/**
 * The shared time grid every decorative motion steps on: cells of one period (1 s / rate) counted from 0 on the frame clock, so
 * independent frame loops step on the same display frames, the first in each cell, and never add up to a higher rate.
 */
object AnimationGrid {
    /** One cell of the grid at [rateHz], in ns. */
    fun periodNs(rateHz: Int): Long = secondsToNanos(1f) / rateHz

    /** The cell holding the display frame at [frameNs]. */
    fun cell(frameNs: Long, periodNs: Long): Long = frameNs.floorDiv(periodNs)

    /** Whether the display frame at [frameNs] is a step: it enters a later cell than the display frame before it, at [previousFrameNs]. */
    fun isStep(previousFrameNs: Long, frameNs: Long, periodNs: Long): Boolean = cell(frameNs, periodNs) != cell(previousFrameNs, periodNs)

    /**
     * Whether a loop's first display frame, at [frameNs], is a step: the display frame before it, [framePeriodNs] earlier, lay in an
     * earlier cell. A [framePeriodNs] shorter than the display's real one never makes a step another loop has not made (0: never a step).
     */
    fun isFirstStep(frameNs: Long, periodNs: Long, framePeriodNs: Long): Boolean = isStep(frameNs - framePeriodNs, frameNs, periodNs)
}
