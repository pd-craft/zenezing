package com.pdcraft.zenezing.domain.touch

/**
 * Touch field of the pad grid: the nearest pad centre wins, so gaps and margins play a pad; runs on pointer-down, so nothing here
 * allocates.
 */
object GridHitTest {
    /** No pad: the touch is outside the canvas; a sentinel instead of null, because a nullable [PadIndex] is boxed. */
    val NO_HIT = PadIndex(NO_KEY)

    /**
     * Pad for a touch at ([x], [y]) on a canvas spanning 0..[canvasWidth] × 0..[canvasHeight] (its edge counts as inside), with the pad
     * centres in [centreX] / [centreY] (row-major, one per pad, same coordinate space). Ties go to the lower index; NaN gives [NO_HIT].
     */
    @Suppress("LongParameterList") // Flat primitive parameters avoid wrapper allocation on the note path.
    fun padAt(
        x: Float,
        y: Float,
        canvasWidth: Float,
        canvasHeight: Float,
        centreX: FloatArray,
        centreY: FloatArray,
    ): PadIndex {
        if (!inBounds(x, canvasWidth) || !inBounds(y, canvasHeight)) return NO_HIT
        var winner = NO_HIT.value
        var best = Float.MAX_VALUE
        for (i in 0 until centreX.size) {
            val dx = x - centreX[i]
            val dy = y - centreY[i]
            val distSq = dx * dx + dy * dy
            if (distSq < best) {
                best = distSq
                winner = i
            }
        }
        return PadIndex(winner)
    }

    private fun inBounds(coord: Float, limit: Float): Boolean = coord >= 0f && coord <= limit
}
