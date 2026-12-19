package com.dpcraft.zenezing.domain.time

import com.dpcraft.zenezing.domain.settings.AnimationRate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The animation grid on display frame times, stepped as the frame loops do (a loop from rest checks its first frame by isFirstStep). */
@Suppress("FunctionName")
class AnimationGridTests {
    @Test
    fun Period_OneSecondOverTheRate_InWholeNs() {
        assertEquals(66_666_666L, AnimationGrid.periodNs(15))
        assertEquals(33_333_333L, AnimationGrid.periodNs(30))
        assertEquals(22_222_222L, AnimationGrid.periodNs(45))
        assertEquals(16_666_666L, AnimationGrid.periodNs(60))
        assertEquals(11_111_111L, AnimationGrid.periodNs(90))
    }

    @Test
    fun Cell_CountsPeriodsFromZero() {
        assertEquals(0L, AnimationGrid.cell(0L, PERIOD_30))
        assertEquals(0L, AnimationGrid.cell(PERIOD_30 - 1, PERIOD_30))
        assertEquals(1L, AnimationGrid.cell(PERIOD_30, PERIOD_30))
        assertEquals(T0 / PERIOD_30, AnimationGrid.cell(T0, PERIOD_30))
        assertTrue(AnimationGrid.isStep(PERIOD_30 - 1, PERIOD_30, PERIOD_30))
        assertTrue(!AnimationGrid.isStep(PERIOD_30, 2 * PERIOD_30 - 1, PERIOD_30))
    }

    // Each rate on a 90 Hz and a 60 Hz display: steps a second = the rate, at most one a display frame.
    @Test
    fun EachRate_OnBothDisplays_StepsAtTheRateOrEveryFrame() {
        for (display in listOf(DISPLAY_90_NS, DISPLAY_60_NS)) {
            val displayHz = (secondsToNanos(1f) + display / 2) / display
            val frames = frames(display, SECONDS * displayHz.toInt())
            for (rate in AnimationRate.entries) {
                val steps = steps(frames, first = 0, rate.periodNs).size
                val expected = SECONDS * minOf(rate.hz.toLong(), displayHz)
                assertTrue(steps.toLong() in expected - 1..expected + 1,"${rate.hz} Hz on $displayHz Hz: $steps steps in $SECONDS s")
            }
        }
    }

    @Test
    fun Rate90_OnA90HzDisplay_StepsEveryFrame() {
        for (display in listOf(DISPLAY_90_NS, DISPLAY_90_NS + 1)) {
            val frames = frames(display, FRAMES)
            assertEquals((1 until FRAMES).toList(), steps(frames, first = 0, AnimationRate.Hz90.periodNs))
        }
    }

    @Test
    fun Rate90_OnA60HzDisplay_StepsEveryFrame() {
        val frames = frames(DISPLAY_60_NS, FRAMES)
        assertEquals((1 until FRAMES).toList(), steps(frames, first = 0, AnimationRate.Hz90.periodNs))
    }

    // 60 Hz on a 90 Hz display: 1.5 display frames a step, so the gaps alternate between one and two frames, 60 steps a second.
    @Test
    fun Rate60_OnA90HzDisplay_Uneven_AveragesSixty() {
        val frames = frames(DISPLAY_90_NS, SECONDS * 90)
        val steps = steps(frames, first = 0, AnimationRate.Hz60.periodNs)
        val gaps = steps.zipWithNext { a, b -> b - a }.toSet()
        assertEquals(setOf(1, 2), gaps)
        assertTrue(steps.size in SECONDS * 60 - 1..SECONDS * 60 + 1, "${steps.size} steps in $SECONDS s")
    }

    // Two loops started at different frames (one also as if woken from a sleep) step on the same frames: the later one on exactly the
    // earlier one's steps after its own first frame.
    @Test
    fun TwoLoops_StartedAtDifferentFrames_StepOnTheSameFrames() {
        for (display in listOf(DISPLAY_90_NS, DISPLAY_60_NS)) {
            val frames = frames(display, FRAMES)
            for (rate in AnimationRate.entries) {
                val early = steps(frames, first = 0, rate.periodNs)
                for (lateStart in LATE_STARTS) {
                    val late = steps(frames, first = lateStart, rate.periodNs)
                    assertEquals(early.filter { it > lateStart }, late, "${rate.hz} Hz, late loop from frame $lateStart")
                }
            }
        }
    }

    // A loop that starts from rest steps on its first frame when that frame is the first of its cell, so from that frame on exactly the
    // frames an earlier loop steps on.
    @Test
    fun LoopStartedFromRest_StepsOnItsFirstFrame_WhenFirstOfItsCell() {
        for (display in listOf(DISPLAY_90_NS, DISPLAY_60_NS)) {
            val frames = frames(display, FRAMES)
            for (rate in AnimationRate.entries) {
                val early = steps(frames, first = 0, rate.periodNs)
                for (lateStart in LATE_STARTS) {
                    val late = stepsFromRest(frames, first = lateStart, rate.periodNs, display)
                    assertEquals(early.filter { it >= lateStart }, late, "${rate.hz} Hz, loop from rest at frame $lateStart")
                }
            }
        }
    }

    // Every frame is a step at 90 Hz on a 90 Hz display, so a loop from rest steps on its first frame.
    @Test
    fun Rate90_OnA90HzDisplay_LoopFromRest_StepsOnItsFirstFrame() {
        val frames = frames(DISPLAY_90_NS, FRAMES)
        for (lateStart in LATE_STARTS) {
            assertTrue(AnimationGrid.isFirstStep(frames[lateStart], AnimationRate.Hz90.periodNs, DISPLAY_90_NS), "frame $lateStart")
        }
    }

    // A frame period read shorter than the display's (a 120 Hz mode while it runs at 60 Hz, or 0 when unknown) never adds a step.
    @Test
    fun ShorterFramePeriod_NeverAddsAStep() {
        val frames = frames(DISPLAY_60_NS, FRAMES)
        for (rate in AnimationRate.entries) {
            val early = steps(frames, first = 0, rate.periodNs).toSet()
            for (framePeriodNs in listOf(DISPLAY_120_NS, 0L)) {
                for (lateStart in LATE_STARTS) {
                    val late = stepsFromRest(frames, first = lateStart, rate.periodNs, framePeriodNs)
                    assertTrue(early.containsAll(late), "${rate.hz} Hz, frame period $framePeriodNs, from frame $lateStart")
                }
            }
        }
        assertTrue(!AnimationGrid.isFirstStep(frames[1], AnimationRate.Hz90.periodNs, 0L))
    }

    /** [count] display frames [intervalNs] apart from [T0]. */
    private fun frames(intervalNs: Long, count: Int): LongArray = LongArray(count) { T0 + it * intervalNs }

    /** The frames a loop steps on that starts at frame [first]: it compares each frame with the one before it, from its first on. */
    private fun steps(frames: LongArray, first: Int, periodNs: Long): List<Int> =
        (first + 1 until frames.size).filter { AnimationGrid.isStep(frames[it - 1], frames[it], periodNs) }

    /** The frames a loop from rest at frame [first] steps on: its first frame by [AnimationGrid.isFirstStep], then as [steps]. */
    private fun stepsFromRest(frames: LongArray, first: Int, periodNs: Long, framePeriodNs: Long): List<Int> =
        listOfNotNull(first.takeIf { AnimationGrid.isFirstStep(frames[it], periodNs, framePeriodNs) }) + steps(frames, first, periodNs)

    private companion object {
        // A phone's monotonic clock some hours after boot, not on a cell edge.
        const val T0 = 12_345_678_901_234L
        const val PERIOD_30 = 33_333_333L
        const val DISPLAY_90_NS = 11_111_111L
        const val DISPLAY_60_NS = 16_666_667L
        const val DISPLAY_120_NS = 8_333_333L
        const val SECONDS = 10
        const val FRAMES = 600
        val LATE_STARTS = listOf(1, 2, 7, 37, 101)
    }
}
