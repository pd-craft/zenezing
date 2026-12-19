package com.dpcraft.zenezing.ui.instrument

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@Suppress("FunctionName")
class IcicleLineTests {
    private val seeds = 0 until SEED_COUNT

    @Test
    fun Icicles_NeverOverlap() {
        for (seed in seeds) {
            val icicles = icicleLayout(WIDTH_DP, MAX_LENGTH_DP, EDGE_SHARE, seed)
            for (i in 0 until icicles.size - 1) {
                val gap = icicles[i + 1].xDp - icicles[i].xDp
                assertTrue(gap >= icicles[i].halfWidthDp + icicles[i + 1].halfWidthDp, "seed $seed, icicle $i")
            }
        }
    }

    @Test
    fun Icicles_NoLongerThanTheLookMax() {
        for (seed in seeds) {
            for (icicle in icicleLayout(WIDTH_DP, MAX_LENGTH_DP, EDGE_SHARE, seed)) {
                assertTrue(icicle.lengthDp <= MAX_LENGTH_DP, "seed $seed, length ${icicle.lengthDp}")
            }
        }
    }

    @Test
    fun Icicles_EdgesLongerThanTheMiddle() {
        for (seed in seeds) {
            val icicles = icicleLayout(WIDTH_DP, MAX_LENGTH_DP, EDGE_SHARE, seed)
            val edge = icicles.filter { it.xDp < WIDTH_DP * EDGE_SHARE || it.xDp > WIDTH_DP * (1f - EDGE_SHARE) }
            val middle = icicles - edge.toSet()
            assertTrue(edge.map { it.lengthDp }.average() > middle.map { it.lengthDp }.average(), "seed $seed")
        }
    }

    @Test
    fun LedgeBumps_CountFromTheWidth() {
        // 360 / 14 = 25.7 rounds to 26 bumps; 100 / 14 = 7.1 rounds to 7.
        assertEquals(26, ledgeBumps(360f, 14f, SEED).size)
        assertEquals(7, ledgeBumps(100f, 14f, SEED).size)
    }

    private companion object {
        const val SEED = 1225
        const val SEED_COUNT = 20
        const val WIDTH_DP = 360f
        const val MAX_LENGTH_DP = 28f
        const val EDGE_SHARE = 0.3f
    }
}
