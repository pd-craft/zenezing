package com.dpcraft.zenezing.ui.components

import kotlin.test.Test
import kotlin.test.assertEquals

@Suppress("FunctionName")
class LineGlowTests {
    @Test
    fun ValueLineX_WhereTheFillEnds_ClampedToTheBar() {
        assertEquals(0f, valueLineX(WIDTH, 0f))
        assertEquals(50f, valueLineX(WIDTH, 0.25f), TOLERANCE)
        assertEquals(WIDTH, valueLineX(WIDTH, 1f))
        assertEquals(0f, valueLineX(WIDTH, -0.5f))
        assertEquals(WIDTH, valueLineX(WIDTH, 1.5f))
    }

    // Quadratic like the C pad's glory: the peak on the line, a quarter of it halfway, nothing at the reach and beyond.
    @Test
    fun GlowAlphaAt_PeakOnTheLine_QuadraticToNothingAtTheReach() {
        assertEquals(PEAK, glowAlphaAt(PEAK, 0f), TOLERANCE)
        assertEquals(PEAK / 4f, glowAlphaAt(PEAK, 0.5f), TOLERANCE)
        assertEquals(PEAK * 0.0625f, glowAlphaAt(PEAK, 0.75f), TOLERANCE)
        assertEquals(0f, glowAlphaAt(PEAK, 1f), TOLERANCE)
        assertEquals(0f, glowAlphaAt(PEAK, 2f), TOLERANCE)
        assertEquals(PEAK, glowAlphaAt(PEAK, -1f), TOLERANCE)
    }

    private companion object {
        const val WIDTH = 200f
        const val PEAK = 0.8f
        const val TOLERANCE = 1e-4f
    }
}
