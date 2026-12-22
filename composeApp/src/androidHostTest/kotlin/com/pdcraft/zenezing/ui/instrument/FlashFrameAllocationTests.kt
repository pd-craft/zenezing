package com.pdcraft.zenezing.ui.instrument

import com.pdcraft.zenezing.domain.touch.PadConfig
import com.pdcraft.zenezing.domain.touch.PadIndex
import java.lang.management.ManagementFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The flash-frame trace runs per hit and in every draw of a running flash: nothing may allocate there;
 * JVM proxy for the phone's runtime.
 */
@Suppress("FunctionName")
class FlashFrameAllocationTests {
    private val threads = ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean
    private var written = 0L

    // Made once, as the engine holder does; sums instead of calling an engine.
    private val trace =
        FlashFrameTrace { pad, touchNanos, frameNanos, presentNanos ->
            written += pad.value + touchNanos + frameNanos + presentNanos
        }

    // Per pad: a hit, its frame, then the draws of its flash.
    private fun hitsAndDraws() {
        for (pad in 0 until PadConfig.MAX_PAD_COUNT) {
            trace.hit(PadIndex(pad), touchNanos = pad + 1L)
            trace.onFrame(frameNanos = pad + 2L, presentNanos = pad + 3L)
            repeat(DRAWS_PER_FLASH) { trace.drawn(PadIndex(pad)) }
        }
    }

    @Test
    fun HitFrameAndDraws_AllocateNothingAfterWarmUp() {
        threads.currentThreadAllocatedBytes
        repeat(WARM_UP_ROUNDS) { hitsAndDraws() }
        // The least over a few rounds, as in HitPathAllocationTests.
        var allocatedBytes = Long.MAX_VALUE
        repeat(MEASURED_ROUNDS) {
            val before = threads.currentThreadAllocatedBytes
            hitsAndDraws()
            allocatedBytes = minOf(allocatedBytes, threads.currentThreadAllocatedBytes - before)
        }
        assertEquals(0L, allocatedBytes)
        assertTrue(written > 0L)
    }

    private companion object {
        // As in HitPathAllocationTests: short, so no escape analysis hides a box.
        const val WARM_UP_ROUNDS = 3
        const val MEASURED_ROUNDS = 3
        const val DRAWS_PER_FLASH = 4
    }
}
