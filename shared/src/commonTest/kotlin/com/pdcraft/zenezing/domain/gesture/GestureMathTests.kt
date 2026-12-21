package com.pdcraft.zenezing.domain.gesture

import com.pdcraft.zenezing.domain.gesture.GestureMath.SPAN_DP
import com.pdcraft.zenezing.domain.gesture.GestureMath.WIDENING
import com.pdcraft.zenezing.domain.gesture.GestureMath.ZONE_DP
import kotlin.test.Test
import kotlin.test.assertEquals

@Suppress("FunctionName")
class GestureMathTests {
    @Test
    fun Travel_NothingInsideTheZone_FullAtZonePlusSpan_ClampedBeyond() {
        assertEquals(0f, GestureMath.travel(ZONE_DP, 0f, SPAN_DP))
        assertEquals(0f, GestureMath.travel(-ZONE_DP, 0f, SPAN_DP))
        assertEquals(0.5f, GestureMath.travel(ZONE_DP + SPAN_DP / 2f, 0f, SPAN_DP), 1e-6f)
        assertEquals(1f, GestureMath.travel(ZONE_DP + SPAN_DP, 0f, SPAN_DP), 1e-6f)
        assertEquals(1f, GestureMath.travel(ZONE_DP + SPAN_DP * 3f, 0f, SPAN_DP))
    }

    @Test
    fun Travel_SignFollowsTheSide_CrossingTheHitPointPassesThroughZero() {
        val inside = ZONE_DP / 2f
        assertEquals(-0.5f, GestureMath.travel(-(ZONE_DP + SPAN_DP / 2f), 0f, SPAN_DP), 1e-6f)
        assertEquals(0f, GestureMath.travel(inside, 0f, SPAN_DP))
        assertEquals(0f, GestureMath.travel(-inside, 0f, SPAN_DP))
        assertEquals(0.2f, GestureMath.travel(ZONE_DP + SPAN_DP * 0.2f, 0f, SPAN_DP), 1e-6f)
    }

    @Test
    fun Travel_DeadWidthWidensWithTheOtherAxis() {
        // A curved slide 100 dp up drifts 30 dp sideways: the dead width is 36 dp, so the side axis stays still.
        val across = 100f
        assertEquals(0f, GestureMath.travel(30f, across, SPAN_DP))
        assertEquals((50f - WIDENING * across) / SPAN_DP, GestureMath.travel(50f, across, SPAN_DP), 1e-6f)
        // Near the hit point the fixed zone holds.
        assertEquals((20f - ZONE_DP) / SPAN_DP, GestureMath.travel(20f, 10f, SPAN_DP), 1e-6f)
    }

    @Test
    fun Travel_PerGestureLength_FullAtItsMultipleOfTheSpan() {
        val multiples = mapOf(GestureSpan.Short to 1f, GestureSpan.Medium to 1.5f, GestureSpan.Long to 2f, GestureSpan.ExtraLong to 2.5f)
        assertEquals(GestureSpan.entries.toSet(), multiples.keys)
        for ((span, times) in multiples) {
            val spanDp = span.spanDp
            assertEquals(SPAN_DP * times, spanDp, 1e-4f, "$span span")
            assertEquals(1f / times, GestureMath.travel(ZONE_DP + SPAN_DP, 0f, spanDp), 1e-6f, "$span at one span")
            assertEquals(1f, GestureMath.travel(ZONE_DP + SPAN_DP * times, 0f, spanDp), 1e-6f, "$span full")
            assertEquals(-0.5f, GestureMath.travel(-(ZONE_DP + SPAN_DP * times / 2f), 0f, spanDp), 1e-6f, "$span half back")
        }
    }

    @Test
    fun GestureSpan_DefaultMedium_WireKeysRoundTrip_UnknownReadsDefault() {
        assertEquals(GestureSpan.Medium, GestureSpan.DEFAULT)
        for (span in GestureSpan.entries) assertEquals(span, GestureSpan.fromWireKey(span.wireKey))
        assertEquals(GestureSpan.Medium, GestureSpan.fromWireKey(null))
        assertEquals(GestureSpan.Medium, GestureSpan.fromWireKey("normal"))
    }

    @Test
    fun Glide_LinearFromStart_ExactlyZeroAtTheEnd() {
        assertEquals(0.8f, GestureMath.glide(0.8f, 0L, 100))
        assertEquals(0.4f, GestureMath.glide(0.8f, 50_000_000L, 100), 1e-6f)
        assertEquals(0f, GestureMath.glide(0.8f, 100_000_000L, 100))
        assertEquals(0f, GestureMath.glide(-0.8f, 200_000_000L, 100))
    }

    @Test
    fun Clamp_AmountPerTarget_ReleaseOffBelowTenMs() {
        val space = GestureTarget.MacroTarget(Macro.Space)
        val bend = GestureTarget.PitchBend(reverse = false)
        assertEquals(100f, GestureMath.clamp(GestureSlot(space, 150f)).amount)
        assertEquals(12f, GestureMath.clamp(GestureSlot(bend, 30f)).amount)
        assertEquals(0f, GestureMath.clamp(GestureSlot(space, -5f)).amount)
        assertEquals(0f, GestureMath.clamp(GestureSlot(space, Float.NaN)).amount)
        assertEquals(GestureRelease.Off, GestureMath.clamp(GestureSlot(space, release = GestureRelease.Glide(9))).release)
        assertEquals(GestureRelease.Glide(10), GestureMath.clamp(GestureSlot(space, release = GestureRelease.Glide(10))).release)
        assertEquals(GestureRelease.Glide(450), GestureMath.clamp(GestureSlot(space, release = GestureRelease.Glide(450))).release)
        assertEquals(GestureRelease.Glide(600), GestureMath.clamp(GestureSlot(space, release = GestureRelease.Glide(900))).release)
    }

    @Test
    fun AmountFor_ResetsOnlyWhenTheKindChanges() {
        val space = GestureTarget.MacroTarget(Macro.Space)
        val bend = GestureTarget.PitchBend(reverse = true)
        assertEquals(GestureMath.PITCH_BEND_DEFAULT_SEMITONES, GestureMath.amountFor(space, bend, 40f))
        assertEquals(GestureMath.MACRO_AMOUNT_DEFAULT_PERCENT, GestureMath.amountFor(bend, space, 5f))
        assertEquals(40f, GestureMath.amountFor(space, GestureTarget.MacroTarget(Macro.Tone), 40f))
    }
}
