package com.pdcraft.zenezing.domain.festive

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
        // Half a pass in, the front is at bulb 10: the trail holds bulbs 8 to 10.
        val lit = litBulbs(GarlandChase.SWEEP_MS / 2)
        assertEquals(listOf(8, 9, 10), lit)
        assertEquals(GarlandChase.TRAIL, lit.size)
    }

    @Test
    fun Lit_TrailReachesTheLastBulbAtTheFirstPassEnd() {
        assertEquals(listOf(bulbs - 3, bulbs - 2, bulbs - 1), litBulbs(GarlandChase.SWEEP_MS - 1))
    }

    @Test
    fun Lit_SecondPassRunsRightToLeft() {
        assertEquals(listOf(bulbs - 1), litBulbs(GarlandChase.SWEEP_MS))
        // Half the pass back, the front is at bulb 10 again, its trail behind it on the right.
        assertEquals(listOf(10, 11, 12), litBulbs(GarlandChase.SWEEP_MS + GarlandChase.SWEEP_MS / 2))
        assertEquals(listOf(0, 1, 2), litBulbs(2 * GarlandChase.SWEEP_MS - 1))
    }

    @Test
    fun Lit_ThirdPassLeftToRight_FourthRightToLeft() {
        assertEquals(listOf(0), litBulbs(2 * GarlandChase.SWEEP_MS))
        assertEquals(listOf(bulbs - 1), litBulbs(3 * GarlandChase.SWEEP_MS))
        assertEquals(listOf(0, 1, 2), litBulbs(4 * GarlandChase.SWEEP_MS - 1))
    }

    @Test
    fun Lit_AllLitThroughTheEndWindow() {
        val allLitStart = GarlandChase.PASSES * GarlandChase.SWEEP_MS
        val all = (0 until bulbs).toList()
        assertEquals(all, litBulbs(allLitStart))
        assertEquals(all, litBulbs(allLitStart + GarlandChase.ALL_LIT_MS / 2))
        assertEquals(all, litBulbs(GarlandChase.TOTAL_MS - 1))
    }

    @Test
    fun Chase_RunsUntilItsTotal() {
        assertTrue(GarlandChase.running(GarlandChase.TOTAL_MS - 1))
        assertFalse(GarlandChase.running(GarlandChase.TOTAL_MS))
    }
}
