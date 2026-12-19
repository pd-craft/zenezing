package com.dpcraft.zenezing.ui.components

import kotlin.test.Test
import kotlin.test.assertEquals

@Suppress("FunctionName")
class RangeSliderRowTests {
    @Test
    fun CoercedRange_RoundsAndKeepsBothEndsInTheirBounds() {
        assertEquals(1..127, coercedRange(0.4f, 200f, minBound = 1, maxBound = 127, minUpperBound = 2))
        assertEquals(20..110, coercedRange(19.6f, 110.4f, minBound = 1, maxBound = 127, minUpperBound = 2))
        // The upper end never drops under its floor; the lower end follows it down.
        assertEquals(20..20, coercedRange(100f, 5f, minBound = 1, maxBound = 127, minUpperBound = 20))
        assertEquals(50..50, coercedRange(100.6f, 50f, minBound = 1, maxBound = 127, minUpperBound = 20))
    }
}
