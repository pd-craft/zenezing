package com.dpcraft.zenezing.ui.instrument

import com.dpcraft.zenezing.domain.festive.FestiveRules
import com.dpcraft.zenezing.domain.festive.HitEnvelope
import com.dpcraft.zenezing.domain.festive.PadShapeMode
import com.dpcraft.zenezing.domain.festive.PadShapeStyle.Companion.FORM_HITS
import com.dpcraft.zenezing.domain.festive.PadShapeStyle.Companion.GLOW_HITS
import com.dpcraft.zenezing.domain.festive.PadShapeStyle.Companion.GLOW_IN_MS
import com.dpcraft.zenezing.domain.festive.PadShapeStyle.Companion.GLOW_OUT_MS
import com.dpcraft.zenezing.domain.festive.PadShapeStyle.Companion.STEP_FORM
import com.dpcraft.zenezing.domain.festive.PadShapeStyle.Companion.STEP_SQUARE
import com.dpcraft.zenezing.domain.festive.padShapeStyle
import com.dpcraft.zenezing.domain.touch.PadIndex
import kotlin.test.Test
import kotlin.test.assertEquals

/** The pads' shape timeline with the canvas's clocks and the hit counter played by hand (the canvas restarts a clock at 0). */
@Suppress("FunctionName")
class PadShapeTimelineTests {
    private val sinceCelebration = IntArray(PADS)
    private val sinceHit = FloatArray(PADS) { IDLE_MS }
    private val sinceTurn = FloatArray(PADS) { IDLE_MS }
    private val glow = HitEnvelope(GLOW_IN_MS, GLOW_OUT_MS)

    private val counts =
        object : PadHitCounts {
            override fun count(pad: PadIndex): Int = sinceCelebration[pad.value]

            override fun sinceCelebration(pad: PadIndex): Int = sinceCelebration[pad.value]
        }
    private val clocks =
        object : PadShapeClocks {
            override fun msSinceHit(pad: Int): Float = sinceHit[pad]

            override fun msSinceTurn(pad: Int): Float = sinceTurn[pad]
        }

    private fun timeline(mode: PadShapeMode) = PadShapeTimeline(PADS, padShapeStyle(mode, FORM_IN_MS, FORM_OUT_MS), counts, clocks)

    // As the store and the canvas do: count, then the timeline's hit, then the canvas restarts the clocks.
    private fun PadShapeTimeline.play(pad: Int, celebration: Boolean = false): Long {
        sinceCelebration[pad]++
        if (celebration) sinceCelebration.fill(0)
        val turned = hit(pad, counts)
        sinceHit[pad] = 0f
        for (other in 0 until PADS) if (turned and (1L shl other) != 0L) sinceTurn[other] = 0f
        return turned
    }

    private fun pass(ms: Float) {
        for (pad in 0 until PADS) {
            sinceHit[pad] += ms
            sinceTurn[pad] += ms
        }
    }

    // Grow: nine hits leave the square; the tenth turns it into the form in one blend over form-in, held after it.
    @Test
    fun TheTenthHit_TurnsTheOutlineIntoTheForm_InOneBlendOverFormIn() {
        val shapes = timeline(PadShapeMode.ByHits)
        repeat(FORM_HITS - 1) { assertEquals(0L, shapes.play(PAD)) }
        assertEquals(STEP_SQUARE, shapes.target(PAD))
        assertEquals(1L shl PAD, shapes.play(PAD))
        assertEquals(STEP_FORM, shapes.target(PAD))
        assertEquals(0f, shapes.startLevel(PAD))
        assertEquals(0f, shapes.level(PAD))
        assertEquals(FORM_IN_MS.toFloat(), shapes.turnMs(PAD))
        assertEquals(0f, shapes.turnHoldMs(PAD))
        pass(FORM_IN_MS / 2f)
        assertEquals(0.5f, shapes.level(PAD), TOLERANCE)
        pass(FORM_IN_MS.toFloat())
        assertEquals(1f, shapes.level(PAD))
        // Later hits keep the form: no turn.
        repeat(20) { assertEquals(0L, shapes.play(PAD)) }
        assertEquals(1f, shapes.level(PAD))
        assertEquals(0f, shapes.emblem(PAD))
    }

    // A hit while the form blends in keeps the outline where it is; it goes on at the form-in slope.
    @Test
    fun AHitDuringTheBlend_GoesOnFromWhereTheShapeIs() {
        val shapes = timeline(PadShapeMode.GlowByHits)
        repeat(FORM_HITS) { shapes.play(PAD) }
        pass(FORM_IN_MS * 0.3f)
        val before = shapes.level(PAD)
        assertEquals(0.3f, before, TOLERANCE)
        assertEquals(0L, shapes.play(PAD))
        assertEquals(before, shapes.level(PAD), TOLERANCE)
        pass(FORM_IN_MS * 0.2f)
        assertEquals(0.5f, shapes.level(PAD), TOLERANCE)
    }

    // A celebration takes every turned pad back to the square: held while the sleigh rides, then over one form-out, each from its
    // current shape (owner 2026-12-17); after it the count starts again and hits 1–4 glow again.
    @Test
    fun TheCelebration_HoldsThroughTheRide_ThenBlendsBackOverFormOut_ThenHitsGlowAgain() {
        val shapes = timeline(PadShapeMode.GlowByHits)
        repeat(FORM_HITS) { shapes.play(PAD) }
        pass(FORM_IN_MS * 3f)
        repeat(FORM_HITS) { shapes.play(OTHER) }
        pass(FORM_IN_MS * 0.5f)
        assertEquals(1f, shapes.level(PAD))
        assertEquals(0.5f, shapes.level(OTHER), TOLERANCE)
        val turned = shapes.play(THIRD, celebration = true)
        assertEquals((1L shl PAD) or (1L shl OTHER), turned)
        assertEquals(STEP_SQUARE, shapes.target(PAD))
        // No jump: both start where they were and hold through the ride.
        assertEquals(1f, shapes.startLevel(PAD))
        assertEquals(0.5f, shapes.startLevel(OTHER), TOLERANCE)
        assertEquals((RIDE_MS + FORM_OUT_MS).toFloat(), shapes.turnMs(PAD))
        assertEquals(RIDE_MS.toFloat(), shapes.turnHoldMs(PAD))
        assertEquals(RIDE_MS + FORM_OUT_MS / 2f, shapes.turnMs(OTHER), TOLERANCE)
        pass(RIDE_MS.toFloat())
        assertEquals(1f, shapes.level(PAD), TOLERANCE)
        assertEquals(0.5f, shapes.level(OTHER), TOLERANCE)
        pass(FORM_OUT_MS / 2f)
        assertEquals(0.5f, shapes.level(PAD), TOLERANCE)
        assertEquals(0f, shapes.level(OTHER), TOLERANCE)
        pass(FORM_OUT_MS.toFloat())
        assertEquals(0f, shapes.level(PAD))
        // The count starts again: the first hit glows.
        assertEquals(0L, shapes.play(PAD))
        pass(GLOW_IN_MS.toFloat())
        assertEquals(1f, shapes.emblem(PAD), TOLERANCE)
    }

    // Glow + grow by the hits since the celebration: hits 1–4 glow, 5–9 a steady light plus the glow, 10 fades the inner form.
    @Test
    fun GlowAndGrow_TheInnerFormFollowsTheHitCount() {
        val shapes = timeline(PadShapeMode.GlowByHits)
        val afterGlowMs = (GLOW_IN_MS + GLOW_OUT_MS).toFloat()
        repeat(GLOW_HITS) {
            shapes.play(PAD)
            pass(GLOW_IN_MS / 2f)
            assertEquals(glow.at(0f, GLOW_IN_MS / 2f), shapes.emblem(PAD), TOLERANCE)
            pass(afterGlowMs)
            assertEquals(0f, shapes.emblem(PAD))
        }
        shapes.play(PAD)
        pass(afterGlowMs)
        assertEquals(1f / 6f, shapes.emblem(PAD), TOLERANCE)
        // A hit on another pad leaves this pad's steady light alone.
        shapes.play(OTHER)
        assertEquals(1f / 6f, shapes.emblem(PAD), TOLERANCE)
        repeat(FORM_HITS - GLOW_HITS - 2) { shapes.play(PAD) }
        pass(afterGlowMs)
        assertEquals(5f / 6f, shapes.emblem(PAD), TOLERANCE)
        assertEquals(1L shl PAD, shapes.play(PAD))
        assertEquals(1f, shapes.emblem(PAD))
        pass(GLOW_OUT_MS / 2f)
        assertEquals(0.5f, shapes.emblem(PAD), TOLERANCE)
        pass(GLOW_OUT_MS.toFloat())
        assertEquals(0f, shapes.emblem(PAD))
        // A celebration on another pad puts the steady light out with the count.
        repeat(GLOW_HITS + 2) { shapes.play(THIRD) }
        pass(afterGlowMs)
        assertEquals(2f / 6f, shapes.emblem(THIRD), TOLERANCE)
        shapes.play(OTHER, celebration = true)
        assertEquals(0f, shapes.emblem(THIRD))
    }

    // Pop: a hit on another pad never cuts a pad's running form-out; a hit on the same pad goes on from the current value.
    @Test
    fun TheEnvelope_RunsOnThroughOtherPadsHits_AndGoesOnFromItsValueOnItsOwn() {
        val shapes = timeline(PadShapeMode.Pop)
        shapes.play(PAD)
        assertEquals(HitEnvelope(FORM_IN_MS, FORM_OUT_MS).endMs(0f), shapes.popMs(PAD))
        pass(FORM_IN_MS + FORM_OUT_MS / 2f)
        assertEquals(0.5f, shapes.pop(PAD), TOLERANCE)
        shapes.play(OTHER)
        assertEquals(0.5f, shapes.pop(PAD), TOLERANCE)
        shapes.play(PAD)
        assertEquals(0.5f, shapes.pop(PAD), TOLERANCE)
        assertEquals(HitEnvelope(FORM_IN_MS, FORM_OUT_MS).endMs(0.5f), shapes.popMs(PAD), TOLERANCE)
        pass(FORM_IN_MS / 4f)
        assertEquals(0.75f, shapes.pop(PAD), TOLERANCE)
    }

    // Glow: the fixed glow, whatever the form-in.
    @Test
    fun TheGlow_FollowsTheFixedGlow() {
        val shapes = timeline(PadShapeMode.Glow)
        assertEquals(0f, shapes.emblem(PAD))
        shapes.play(PAD)
        pass(FORM_IN_MS.toFloat())
        assertEquals(FORM_IN_MS.toFloat() / GLOW_IN_MS, shapes.emblem(PAD), TOLERANCE)
        pass((GLOW_IN_MS - FORM_IN_MS).toFloat())
        assertEquals(1f, shapes.emblem(PAD), TOLERANCE)
        assertEquals(0f, shapes.pop(PAD))
        assertEquals(0f, shapes.popMs(PAD))
    }

    private companion object {
        const val PADS = 9
        const val PAD = 4
        const val OTHER = 0
        const val THIRD = 8
        const val FORM_IN_MS = 200
        const val FORM_OUT_MS = 1_000
        const val IDLE_MS = Float.MAX_VALUE
        const val TOLERANCE = 1e-3f
        const val RIDE_MS = FestiveRules.SLEIGH_RIDE_MS
    }
}
