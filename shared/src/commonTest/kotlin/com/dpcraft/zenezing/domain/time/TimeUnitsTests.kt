package com.dpcraft.zenezing.domain.time

import kotlin.test.Test
import kotlin.test.assertEquals

@Suppress("FunctionName")
class TimeUnitsTests {
    @Test
    fun Millis_ScaleToNanos() {
        assertEquals(1_000_000L, millisToNanos(1L))
        // An uptime of 30 days in ms, past the Int range: scaled in Long.
        assertEquals(2_592_000_000_000_000L, millisToNanos(2_592_000_000L))
    }

    @Test
    fun Nanos_ScaleToMillisAndSeconds() {
        assertEquals(2L, nanosToMillis(2_999_999L))
        assertEquals(1.5f, nanosToSeconds(1_500_000_000L))
        assertEquals(1_500_000_000L, secondsToNanos(1.5f))
    }

    @Test
    fun FractionalMillis_ScaleToNanosAndBack() {
        assertEquals(1_500_000L, millisFloatToNanos(1.5f))
        assertEquals(16.5f, nanosToMillisFloat(16_500_000L))
    }
}
