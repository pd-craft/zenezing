package com.pdcraft.zenezing.ui.instrument

import com.pdcraft.zenezing.domain.touch.PadIndex
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@Suppress("FunctionName")
class FlashFrameTraceTests {
    private val written = mutableListOf<List<Long>>()
    private val trace =
        FlashFrameTrace { pad, touchNanos, frameNanos, presentNanos ->
            written += listOf(pad.value.toLong(), touchNanos, frameNanos, presentNanos)
        }

    // The flash starts on the animation grid's next step: each frame until the draw moves the hit's times to it, so the record names
    // the frame that drew the flash; after the draw no frame is wanted.
    @Test
    fun Hit_TakesTheFrameThatDrawsItAndIsWrittenOnce() {
        trace.hit(PadIndex(3), touchNanos = 1_000L)
        assertTrue(trace.onFrame(frameNanos = 8_000L, presentNanos = 25_000L))
        assertTrue(trace.onFrame(frameNanos = 16_000L, presentNanos = 33_000L))
        trace.drawn(PadIndex(3))
        trace.drawn(PadIndex(3)) // the flash's later frames write nothing
        assertFalse(trace.onFrame(frameNanos = 24_000L, presentNanos = 41_000L))
        assertEquals(listOf(listOf(3L, 1_000L, 16_000L, 33_000L)), written)
    }

    @Test
    fun Pads_KeepTheirOwnFramesAndARehitKeepsTheLatest() {
        trace.hit(PadIndex(0), touchNanos = 1_000L)
        trace.onFrame(frameNanos = 8_000L, presentNanos = 25_000L)
        trace.hit(PadIndex(8), touchNanos = 9_000L)
        trace.hit(PadIndex(0), touchNanos = 10_000L) // before pad 0 was drawn: only this hit is traced
        trace.onFrame(frameNanos = 16_000L, presentNanos = 33_000L)
        trace.drawn(PadIndex(8))
        trace.drawn(PadIndex(0))
        trace.drawn(PadIndex(4)) // never hit
        assertEquals(listOf(listOf(8L, 9_000L, 16_000L, 33_000L), listOf(0L, 10_000L, 16_000L, 33_000L)), written)
    }

    @Test
    fun Draw_BeforeTheFrameTimesWritesThemAsUnknown() {
        trace.hit(PadIndex(5), touchNanos = 1_000L)
        trace.drawn(PadIndex(5))
        assertFalse(trace.onFrame(frameNanos = 8_000L, presentNanos = 25_000L))
        trace.drawn(PadIndex(5))
        assertEquals(listOf(listOf(5L, 1_000L, 0L, 0L)), written)
    }
}
