package com.dpcraft.zenezing.domain.festive

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@Suppress("FunctionName")
class GarlandChaseTests {
    private val bulbs = 21

    private fun litBulbs(elapsedMs: Int): List<Int> = (0 until bulbs).filter { GarlandChase.lit(it, bulbs, elapsedMs) }

    @Test
    fun Lit_AtTheStart_OnlyTheLeftmostBulb() {
        assertEquals(listOf(0), litBulbs(0))
    }

    @Test
    fun Lit_TrailRunsLeftToRight_TrailBulbsLit() {
        // Half a sweep in, the front is at bulb 10: the trail holds bulbs 8 to 10.
        val lit = litBulbs(GarlandChase.SWEEP_MS / 2)
        assertEquals(listOf(8, 9, 10), lit)
        assertEquals(GarlandChase.TRAIL, lit.size)
    }

    @Test
    fun Lit_TrailReachesTheLastBulbAtTheSweepEnd() {
        assertEquals(listOf(bulbs - 3, bulbs - 2, bulbs - 1), litBulbs(GarlandChase.SWEEP_MS - 1))
    }

    @Test
    fun Lit_SecondSweepStartsAgainAtTheFirstBulb() {
        assertEquals(listOf(0), litBulbs(GarlandChase.SWEEP_MS))
    }

    @Test
    fun Lit_AllBlinkTogetherAfterTheSweeps() {
        val blinkStart = GarlandChase.SWEEPS * GarlandChase.SWEEP_MS
        assertEquals((0 until bulbs).toList(), litBulbs(blinkStart))
        assertEquals(emptyList<Int>(), litBulbs(blinkStart + GarlandChase.BLINK_MS))
        assertEquals((0 until bulbs).toList(), litBulbs(blinkStart + 2 * GarlandChase.BLINK_MS))
    }

    @Test
    fun Chase_RunsUntilItsTotal() {
        assertEquals(4_800, GarlandChase.TOTAL_MS)
        assertTrue(GarlandChase.running(GarlandChase.TOTAL_MS - 1))
        assertFalse(GarlandChase.running(GarlandChase.TOTAL_MS))
    }
}
