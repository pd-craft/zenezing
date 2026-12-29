package com.pdcraft.zenezing.ui.components

import kotlin.math.roundToInt

// Value <-> position maps of the slider rows: a position is 0..1 along the bar, the start at 0.

/** [position] on the nearest of [steps] evenly spaced stops, both ends included; unchanged (within 0..1) when [steps] < 2. */
internal fun steppedSliderPosition(position: Float, steps: Int): Float {
    val clamped = position.coerceIn(0f, 1f)
    if (steps < 2) return clamped
    return stepPosition(stepIndexAt(clamped, steps), steps)
}

/** The index of the stop nearest [position] among [steps] evenly spaced stops, the first at 0. */
internal fun stepIndexAt(position: Float, steps: Int): Int = (position.coerceIn(0f, 1f) * (steps - 1)).roundToInt().coerceIn(0, steps - 1)

/** The position of stop [index] among [steps] evenly spaced stops. */
internal fun stepPosition(index: Int, steps: Int): Float = if (steps < 2) 0f else index.coerceIn(0, steps - 1).toFloat() / (steps - 1)

/** The whole value at [position], straight over [min]..[max], on the multiples of [grid], within the range. */
internal fun wholeValueAt(position: Float, min: Int, max: Int, grid: Int = 1): Int {
    val value = min + position.coerceIn(0f, 1f) * (max - min)
    return ((value / grid).roundToInt() * grid).coerceIn(min, max)
}

/** The position of [value] over [min]..[max], clamped to the bar. */
internal fun wholeValuePosition(value: Int, min: Int, max: Int): Float = ((value - min).toFloat() / (max - min)).coerceIn(0f, 1f)
