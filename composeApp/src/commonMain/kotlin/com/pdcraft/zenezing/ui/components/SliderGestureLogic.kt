package com.pdcraft.zenezing.ui.components

import kotlin.math.abs

/** Pure drag-axis decision for [SliderRow]: waits past [touchSlopPx], yields to vertical scroll, drags horizontally. */
internal enum class SliderDragAxis { Undecided, Horizontal, Vertical }

/** Decides drag axis once pointer travel from down exceeds [touchSlopPx]; 1 px jitter stays [SliderDragAxis.Undecided]. */
internal fun decideSliderDragAxis(dx: Float, dy: Float, touchSlopPx: Float): SliderDragAxis {
    val absX = abs(dx)
    val absY = abs(dy)
    val sqDist = dx * dx + dy * dy
    if (sqDist < touchSlopPx * touchSlopPx) return SliderDragAxis.Undecided
    return if (absY > absX) SliderDragAxis.Vertical else SliderDragAxis.Horizontal
}

/** Computes the next normalised slider position in `0f..1f` from [startPosition] and horizontal travel [dxPx] across [trackWidthPx]. */
internal fun draggedSliderPosition(startPosition: Float, dxPx: Float, trackWidthPx: Float): Float {
    if (trackWidthPx <= 1f) return startPosition.coerceIn(0f, 1f)
    return (startPosition + dxPx / trackWidthPx).coerceIn(0f, 1f)
}

/** Immutable record of the previous plain tap for double-tap-to-reset detection. */
internal data class TapRecord(
    val uptimeMs: Long,
    val x: Float,
    val y: Float,
)

/** Outcome of evaluating a completed plain tap against [previous]. */
internal data class DoubleTapCheck(
    val triggered: Boolean,
    val nextRecord: TapRecord?,
)

/**
 * Evaluates a [tap] against [previous]: triggers reset if within [maxIntervalMs] and [maxDistancePx],
 * clearing the record so a third tap never double-fires.
 */
internal fun evaluateSliderTap(
    previous: TapRecord?,
    tap: TapRecord,
    maxIntervalMs: Long,
    maxDistancePx: Float,
): DoubleTapCheck {
    if (previous != null) {
        val dt = tap.uptimeMs - previous.uptimeMs
        val dx = tap.x - previous.x
        val dy = tap.y - previous.y
        val withinTime = dt in 0L..maxIntervalMs
        val withinDistance = dx * dx + dy * dy <= maxDistancePx * maxDistancePx
        if (withinTime && withinDistance) {
            return DoubleTapCheck(triggered = true, nextRecord = null)
        }
    }
    return DoubleTapCheck(triggered = false, nextRecord = tap)
}
