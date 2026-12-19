package com.dpcraft.zenezing.ui.instrument

import com.dpcraft.zenezing.domain.festive.FestiveRules
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@Suppress("FunctionName")
class MagicTrailTests {
    // A finger at (x, 0) seen on a grid step at [nowNs].
    private fun MagicTrail.slideTo(xPx: Float, nowNs: Long, pointerId: Long = FINGER) {
        finger(pointerId, xPx, 0f)
        step(nowNs, SPACING_PX)
    }

    @Test
    fun FirstStep_OnlyStartsThePath() {
        val trail = MagicTrail(CAPACITY, SEED)
        trail.slideTo(0f, 0L)
        assertEquals(0, trail.filled)
        assertTrue(trail.isDone(0L))
    }

    // Dots every spacing along the segment, the last at the path's new end; the rest of the segment carries into the next step.
    @Test
    fun Step_SpawnsAlongTheSegment_ByWholeSpacings() {
        val trail = MagicTrail(CAPACITY, SEED)
        trail.slideTo(0f, 0L)
        trail.slideTo(SPACING_PX * 3.5f, STEP_NS)
        assertEquals(3, trail.filled)
        for (slot in 0 until 3) {
            assertEquals(SPACING_PX * (slot + 1), trail.xPx(slot, STEP_NS, REACH_PX), absoluteTolerance = PLACE_TOLERANCE)
            assertEquals(0f, trail.yPx(slot, STEP_NS, REACH_PX), absoluteTolerance = PLACE_TOLERANCE)
        }
        trail.slideTo(SPACING_PX * 4f, 2 * STEP_NS)
        assertEquals(4, trail.filled)
        assertEquals(SPACING_PX * 4f, trail.xPx(3, 2 * STEP_NS, REACH_PX), absoluteTolerance = PLACE_TOLERANCE)
    }

    // Wave 8 P32: every move of the driving finger counts, the event that wakes the trail's loop from a resting finger.
    @Test
    fun Finger_CountsEveryMove() {
        val trail = MagicTrail(CAPACITY, SEED)
        assertEquals(0, trail.moves)
        trail.finger(FINGER, 0f, 0f)
        trail.finger(FINGER, 1f, 0f)
        assertEquals(2, trail.moves)
    }

    // Owner 2026-12-17: a dot flies apart and is gone MAGIC_TRAIL_MS after it spawned, within its reach.
    @Test
    fun Dot_FliesWithinReach_AndFadesOutAtItsLifeEnd() {
        val trail = MagicTrail(CAPACITY, SEED)
        trail.slideTo(0f, 0L)
        trail.slideTo(SPACING_PX, STEP_NS)
        val lifeNs = FestiveRules.MAGIC_TRAIL_MS * NS_PER_MS
        assertFalse(trail.isDone(STEP_NS + lifeNs - 1))
        assertEquals(0f, trail.alpha(0, STEP_NS + lifeNs))
        assertTrue(trail.isDone(STEP_NS + lifeNs))
        val dx = trail.xPx(0, STEP_NS + lifeNs, REACH_PX) - SPACING_PX
        val dy = trail.yPx(0, STEP_NS + lifeNs, REACH_PX)
        val flown = kotlin.math.sqrt(dx * dx + dy * dy)
        assertTrue(flown > 0f && flown <= REACH_PX * REACH_TOLERANCE, "flown $flown of $REACH_PX")
    }

    // A fling longer than the ring spreads the ring's dots over it; the next step's dots overwrite the oldest.
    @Test
    fun FullRing_DropsTheOldest_NeverGrows() {
        val trail = MagicTrail(CAPACITY, SEED)
        trail.slideTo(0f, 0L)
        trail.slideTo(SPACING_PX * CAPACITY * 2, STEP_NS)
        assertEquals(CAPACITY, trail.filled)
        assertEquals(SPACING_PX * CAPACITY * 2, trail.xPx(CAPACITY - 1, STEP_NS, REACH_PX), absoluteTolerance = PLACE_TOLERANCE)
        trail.slideTo(SPACING_PX * (CAPACITY * 2 + 1), 2 * STEP_NS)
        assertEquals(CAPACITY, trail.filled)
        assertEquals(SPACING_PX * (CAPACITY * 2 + 1), trail.xPx(0, 2 * STEP_NS, REACH_PX), absoluteTolerance = PLACE_TOLERANCE)
    }

    // A lift or another finger starts a new path: no dots across the jump.
    @Test
    fun LiftOrNewFinger_StartsANewPath() {
        val trail = MagicTrail(CAPACITY, SEED)
        trail.slideTo(0f, 0L)
        trail.lift()
        trail.slideTo(SPACING_PX * 5, STEP_NS)
        assertEquals(0, trail.filled)
        trail.slideTo(SPACING_PX * 10, 2 * STEP_NS, pointerId = FINGER + 1)
        assertEquals(0, trail.filled)
        trail.slideTo(SPACING_PX * 11, 3 * STEP_NS, pointerId = FINGER + 1)
        assertEquals(1, trail.filled)
    }

    // Owner 2026-12-18: a moving finger leaves dots for the burst's first 3 s only; after standing still 1 s, a move starts a new burst.
    @Test
    fun Burst_DotsForItsLength_AgainAfterTheFingerStoodStill() {
        val trail = MagicTrail(CAPACITY, SEED)
        val burstNs = FestiveRules.MAGIC_TRAIL_BURST_MS * NS_PER_MS
        val lifeNs = FestiveRules.MAGIC_TRAIL_MS * NS_PER_MS
        var nowNs = 0L
        var xPx = 0f
        trail.slideTo(xPx, nowNs)
        while (nowNs < burstNs + lifeNs) {
            nowNs += STEP_NS
            xPx += SPACING_PX
            trail.slideTo(xPx, nowNs)
            if (nowNs < burstNs) assertFalse(trail.isDone(nowNs), "moving at $nowNs")
        }
        assertTrue(trail.isDone(nowNs), "still moving past the burst: no dot")
        val stillNs = nowNs + FestiveRules.MAGIC_TRAIL_REARM_MS * NS_PER_MS
        trail.slideTo(xPx, stillNs)
        trail.slideTo(xPx + SPACING_PX, stillNs + STEP_NS)
        assertFalse(trail.isDone(stillNs + STEP_NS), "a move after standing still starts a new burst")
        assertEquals(3_000, FestiveRules.MAGIC_TRAIL_BURST_MS)
        assertEquals(1_000, FestiveRules.MAGIC_TRAIL_REARM_MS)
    }

    // A dot fades in from its start opacity over 200 ms, then out to its life's end at 1.2 times the linear fade.
    @Test
    fun Dot_FadesIn_ThenOutWithTheBoost() {
        val trail = MagicTrail(CAPACITY, SEED)
        trail.slideTo(0f, 0L)
        trail.slideTo(SPACING_PX, STEP_NS)
        val fadeInNs = FestiveRules.MAGIC_TRAIL_FADE_IN_MS * NS_PER_MS
        val lifeNs = FestiveRules.MAGIC_TRAIL_MS * NS_PER_MS
        assertEquals(START_ALPHA, trail.alpha(0, STEP_NS))
        assertEquals(0.625f, trail.alpha(0, STEP_NS + fadeInNs / 2), absoluteTolerance = PLACE_TOLERANCE)
        assertEquals(1f, trail.alpha(0, STEP_NS + fadeInNs))
        assertEquals(0.6f, trail.alpha(0, STEP_NS + (fadeInNs + lifeNs) / 2), absoluteTolerance = PLACE_TOLERANCE)
        assertEquals(0f, trail.alpha(0, STEP_NS + lifeNs))
        assertEquals(200, FestiveRules.MAGIC_TRAIL_FADE_IN_MS)
    }

    // A dot grows over its life, slowly at first, from 3.25 times its base radius at the spawn to 12 times at the end.
    @Test
    fun Dot_GrowsOverItsLife() {
        val trail = MagicTrail(CAPACITY, SEED)
        trail.slideTo(0f, 0L)
        trail.slideTo(SPACING_PX, STEP_NS)
        val lifeNs = FestiveRules.MAGIC_TRAIL_MS * NS_PER_MS
        assertEquals(6.5f, trail.radiusPx(0, STEP_NS, 2f))
        assertEquals(10.875f, trail.radiusPx(0, STEP_NS + lifeNs / 2, 2f), absoluteTolerance = PLACE_TOLERANCE)
        assertEquals(24f, trail.radiusPx(0, STEP_NS + lifeNs, 2f))
    }

    private companion object {
        const val CAPACITY = 8
        const val SEED = 1225
        const val FINGER = 3L
        const val SPACING_PX = 10f
        const val REACH_PX = 30f
        const val STEP_NS = 22_222_222L
        const val NS_PER_MS = 1_000_000L
        const val PLACE_TOLERANCE = 0.01f
        const val REACH_TOLERANCE = 1.001f
        const val START_ALPHA = 0.25f
    }
}
