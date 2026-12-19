package com.pdcraft.zenezing.ui.components

import com.pdcraft.zenezing.domain.festive.HitEnvelope
import com.pdcraft.zenezing.domain.festive.PadShapeStyle
import com.pdcraft.zenezing.domain.gesture.GestureSpan
import com.pdcraft.zenezing.domain.pitch.PitchMath
import com.pdcraft.zenezing.domain.settings.AnimationRate
import kotlin.test.Test
import kotlin.test.assertEquals

@Suppress("FunctionName")
class SliderPositionsTests {
    @Test
    fun StepPosition_FourEvenStops_FirstAtTheStartLastAtTheEnd() {
        val steps = GestureSpan.entries.size
        assertEquals(0f, stepPosition(GestureSpan.Short.ordinal, steps))
        assertEquals(1f / 3f, stepPosition(GestureSpan.Medium.ordinal, steps), 1e-6f)
        assertEquals(2f / 3f, stepPosition(GestureSpan.Long.ordinal, steps), 1e-6f)
        assertEquals(1f, stepPosition(GestureSpan.ExtraLong.ordinal, steps))
    }

    @Test
    fun StepIndexAt_NearestStop_ClampedOutsideTheBar() {
        assertEquals(0, stepIndexAt(-0.5f, 4))
        assertEquals(0, stepIndexAt(0.16f, 4))
        assertEquals(1, stepIndexAt(0.17f, 4))
        assertEquals(1, stepIndexAt(0.49f, 4))
        assertEquals(2, stepIndexAt(0.51f, 4))
        assertEquals(2, stepIndexAt(0.83f, 4))
        assertEquals(3, stepIndexAt(0.84f, 4))
        assertEquals(3, stepIndexAt(1.5f, 4))
        // Animation rate: five stops, 0.25 apart.
        assertEquals(AnimationRate.Hz30, AnimationRate.entries[stepIndexAt(0.2f, AnimationRate.entries.size)])
        assertEquals(AnimationRate.Hz90, AnimationRate.entries[stepIndexAt(0.9f, AnimationRate.entries.size)])
    }

    @Test
    fun StepIndexAt_EachStopsOwnPosition_GivesThatStop() {
        for (steps in 2..6) {
            for (index in 0 until steps) assertEquals(index, stepIndexAt(stepPosition(index, steps), steps))
        }
    }

    @Test
    fun SteppedSliderPosition_SnapsToTheNearestStop_ContinuousBelowTwoStops() {
        assertEquals(0.25f, steppedSliderPosition(0.3f, 5))
        assertEquals(1f, steppedSliderPosition(0.9f, 5))
        assertEquals(0.3f, steppedSliderPosition(0.3f, 0))
        assertEquals(1f, steppedSliderPosition(1.4f, 0))
    }

    @Test
    fun WholeValueAt_EndsGiveTheRangeEnds_EveryHitRoundTrips() {
        val min = PadShapeStyle.FORM_HITS_MIN
        val max = PadShapeStyle.FORM_HITS_MAX
        assertEquals(5, wholeValueAt(0f, min, max))
        assertEquals(30, wholeValueAt(1f, min, max))
        assertEquals(5, wholeValueAt(-1f, min, max))
        assertEquals(30, wholeValueAt(2f, min, max))
        for (hits in min..max) assertEquals(hits, wholeValueAt(wholeValuePosition(hits, min, max), min, max))
        assertEquals(0.2f, wholeValuePosition(PadShapeStyle.FORM_HITS, min, max), 1e-6f)
    }

    @Test
    fun WholeValueAt_OnAGrid_EndsAndMiddleOnTheGrid() {
        assertEquals(HitEnvelope.FORM_OUT_MIN_MS, wholeValueAt(0f, HitEnvelope.FORM_OUT_MIN_MS, HitEnvelope.FORM_OUT_MAX_MS, 10))
        assertEquals(HitEnvelope.FORM_OUT_MAX_MS, wholeValueAt(1f, HitEnvelope.FORM_OUT_MIN_MS, HitEnvelope.FORM_OUT_MAX_MS, 10))
        assertEquals(1_530, wholeValueAt(0.5f, 50, 3_000, 10))
        assertEquals(500, wholeValueAt(0.5f, 0, 1_000, 10))
        assertEquals(0, wholeValueAt(-1f, 0, 1_000, 10))
        assertEquals(1_000, wholeValueAt(2f, 0, 1_000, 10))
        var ms = HitEnvelope.FORM_IN_MIN_MS
        while (ms <= HitEnvelope.FORM_IN_MAX_MS) {
            val position = wholeValuePosition(ms, HitEnvelope.FORM_IN_MIN_MS, HitEnvelope.FORM_IN_MAX_MS)
            assertEquals(ms, wholeValueAt(position, HitEnvelope.FORM_IN_MIN_MS, HitEnvelope.FORM_IN_MAX_MS, 10))
            ms += 10
        }
        assertEquals(0.5f, wholeValuePosition(200, 0, 400))
    }

    @Test
    fun WholeValueAt_SignedRange_FineTuneRoundTrips() {
        val min = PitchMath.MIN_FINE_TUNE_CENTS
        val max = PitchMath.MAX_FINE_TUNE_CENTS
        assertEquals(0f, wholeValuePosition(-50, min, max), 1e-5f)
        assertEquals(0.5f, wholeValuePosition(0, min, max), 1e-5f)
        assertEquals(1f, wholeValuePosition(50, min, max), 1e-5f)
        assertEquals(1f, wholeValuePosition(80, min, max), 1e-5f)
        assertEquals(-50, wholeValueAt(0f, min, max))
        assertEquals(0, wholeValueAt(0.5f, min, max))
        assertEquals(50, wholeValueAt(1f, min, max))
    }
}
