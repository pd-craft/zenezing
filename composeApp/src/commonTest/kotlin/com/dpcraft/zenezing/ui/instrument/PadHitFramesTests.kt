package com.dpcraft.zenezing.ui.instrument

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The pad canvas's hit clocks, stepped by hand as its frame loop does on the grid's steps. */
@Suppress("FunctionName")
class PadHitFramesTests {
    private val frames = PadHitFrames(PADS)

    @Test
    fun NoHit_NothingRuns_EveryClockIdle() {
        assertFalse(frames.frame(T0))
        for (pad in 0 until PADS) assertEquals(PadHitFrames.IDLE_MS, frames.msSinceHit(pad))
    }

    // The effect starts on the step after the hit (0 until then) and runs until its length is up; then the clock is idle.
    @Test
    fun AHit_StartsOnTheNextStep_AndEndsWhenItsLengthIsUp() {
        frames.hit(PAD, lengthMs = 220)
        assertEquals(0f, frames.msSinceHit(PAD))
        assertTrue(frames.frame(T0))
        assertEquals(0f, frames.msSinceHit(PAD))
        assertTrue(frames.frame(T0 + 33 * MS))
        assertEquals(33f, frames.msSinceHit(PAD), TOLERANCE)
        assertTrue(frames.frame(T0 + 219 * MS))
        assertFalse(frames.frame(T0 + 220 * MS))
        assertEquals(PadHitFrames.IDLE_MS, frames.msSinceHit(PAD))
        assertEquals(PadHitFrames.IDLE_MS, frames.msSinceHit(OTHER))
    }

    // A hit again before its effect ended starts over on the next step, with its new length.
    @Test
    fun AHitAgain_StartsOverOnTheNextStep() {
        frames.hit(PAD, lengthMs = 1_800)
        frames.frame(T0)
        frames.frame(T0 + 100 * MS)
        frames.hit(PAD, lengthMs = 1_100)
        assertEquals(0f, frames.msSinceHit(PAD))
        assertTrue(frames.frame(T0 + 133 * MS))
        assertEquals(0f, frames.msSinceHit(PAD))
        assertTrue(frames.frame(T0 + 1_232 * MS))
        assertFalse(frames.frame(T0 + 1_233 * MS))
    }

    // Several pads: frames while any effect runs, each on its own clock.
    @Test
    fun SeveralPads_RunUntilTheLastEnds() {
        frames.hit(PAD, lengthMs = 220)
        frames.frame(T0)
        frames.hit(OTHER, lengthMs = 1_100)
        assertTrue(frames.frame(T0 + 100 * MS))
        assertEquals(100f, frames.msSinceHit(PAD), TOLERANCE)
        assertEquals(0f, frames.msSinceHit(OTHER))
        assertTrue(frames.frame(T0 + 300 * MS))
        assertEquals(PadHitFrames.IDLE_MS, frames.msSinceHit(PAD))
        assertEquals(200f, frames.msSinceHit(OTHER), TOLERANCE)
        assertFalse(frames.frame(T0 + 1_200 * MS))
    }

    // A burst starts on the step after its hit and plays to its end: hits during it neither restart nor extend it.
    @Test
    fun ASparkle_RunsToItsEnd_HitsDuringItDoNotRestartIt() {
        assertTrue(frames.sparkle(PAD, lengthMs = 1_800))
        assertEquals(0f, frames.msSinceSparkle(PAD))
        frames.frame(T0)
        frames.frame(T0 + 500 * MS)
        assertFalse(frames.sparkle(PAD, lengthMs = 1_800))
        frames.hit(PAD, lengthMs = 220)
        assertTrue(frames.frame(T0 + 533 * MS))
        assertEquals(533f, frames.msSinceSparkle(PAD), TOLERANCE)
        assertEquals(0f, frames.msSinceHit(PAD))
        assertTrue(frames.frame(T0 + 1_799 * MS))
        assertFalse(frames.frame(T0 + 1_800 * MS))
        assertEquals(PadHitFrames.IDLE_MS, frames.msSinceSparkle(PAD))
    }

    // Two hits before one step: the first one's burst stands.
    @Test
    fun ASecondHitBeforeTheStep_DoesNotStartAnotherBurst() {
        assertTrue(frames.sparkle(PAD, lengthMs = 1_800))
        assertFalse(frames.sparkle(PAD, lengthMs = 1_800))
        assertTrue(frames.sparkle(OTHER, lengthMs = 1_800))
    }

    // A hit after the burst ended starts a new one on the next step.
    @Test
    fun AHitAfterTheBurstEnded_StartsANewOne() {
        frames.sparkle(PAD, lengthMs = 1_800)
        frames.frame(T0)
        frames.frame(T0 + 1_800 * MS)
        assertTrue(frames.sparkle(PAD, lengthMs = 1_800))
        assertTrue(frames.frame(T0 + 1_833 * MS))
        assertEquals(0f, frames.msSinceSparkle(PAD))
        frames.frame(T0 + 1_866 * MS)
        assertEquals(33f, frames.msSinceSparkle(PAD), TOLERANCE)
    }

    private companion object {
        const val PADS = 9
        const val PAD = 4
        const val OTHER = 0
        const val MS = 1_000_000L
        const val T0 = 5_000 * MS
        const val TOLERANCE = 1e-3f
    }
}
