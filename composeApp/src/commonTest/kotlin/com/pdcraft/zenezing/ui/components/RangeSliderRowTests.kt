package com.pdcraft.zenezing.ui.components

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

    // With a gap the lower end stays that far below the upper: the layer starts keep a medium strength between them.
    @Test
    fun CoercedRange_KeepsTheGap() {
        assertEquals(59..60, coercedRange(60f, 60f, minBound = 2, maxBound = 127, minUpperBound = 3, minGap = 1))
        assertEquals(2..3, coercedRange(1f, 2f, minBound = 2, maxBound = 127, minUpperBound = 3, minGap = 1))
        assertEquals(126..127, coercedRange(127f, 127f, minBound = 2, maxBound = 127, minUpperBound = 3, minGap = 1))
        assertEquals(43..86, coercedRange(43f, 86f, minBound = 2, maxBound = 127, minUpperBound = 3, minGap = 1))
    }
}
