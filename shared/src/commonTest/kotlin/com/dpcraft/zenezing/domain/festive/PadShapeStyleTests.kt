package com.dpcraft.zenezing.domain.festive

import com.dpcraft.zenezing.domain.festive.PadShapeStyle.Companion.FORM_HITS
import com.dpcraft.zenezing.domain.festive.PadShapeStyle.Companion.GLOW_HITS
import com.dpcraft.zenezing.domain.festive.PadShapeStyle.Companion.GLOW_IN_MS
import com.dpcraft.zenezing.domain.festive.PadShapeStyle.Companion.GLOW_OUT_MS
import com.dpcraft.zenezing.domain.festive.PadShapeStyle.Companion.STEP_FORM
import com.dpcraft.zenezing.domain.festive.PadShapeStyle.Companion.STEP_SQUARE
import com.dpcraft.zenezing.domain.touch.PadLayoutMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertSame

@Suppress("FunctionName")
class PadShapeStyleTests {
    private val envelope = HitEnvelope(FORM_IN_MS, FORM_OUT_MS)

    // The glow's own times, whatever the Settings' form-in and form-out (owner 2026-12-17, P13).
    private val glow = HitEnvelope(1_000, 700)

    private fun style(mode: PadShapeMode) = padShapeStyle(mode, FORM_IN_MS, FORM_OUT_MS)

    @Test
    fun TheGlowTimes_AreFixed_OneSecondInAndSevenHundredMsOut() {
        assertEquals(1_000, GLOW_IN_MS)
        assertEquals(700, GLOW_OUT_MS)
        assertEquals(4, GLOW_HITS)
        assertEquals(10, FORM_HITS)
    }

    @Test
    fun Off_ChangesNothing() {
        val off = style(PadShapeMode.Off)
        assertSame(NoPadShape, off)
        assertEquals(STEP_SQUARE, off.restStep(100))
        assertEquals(0f, off.popAmount(0f, MID_MS))
        assertEquals(0f, off.emblemAmount(1, 0f, MID_MS))
        assertEquals(0f, off.popMs(0f))
        assertEquals(0f, off.levelMs(1f, STEP_SQUARE))
        assertEquals(0f, off.levelHoldMs(1f, STEP_SQUARE))
        assertEquals(0f, off.longestMs)
    }

    @Test
    fun Glow_TheEmblemFollowsTheFixedGlow_AtAnyHitCount_TheOutlineRests() {
        val glowMode = style(PadShapeMode.Glow)
        for (hits in listOf(1, 5, 10, 50)) assertEquals(glow.at(0.4f, MID_MS), glowMode.emblemAmount(hits, 0.4f, MID_MS))
        assertEquals(1f, glowMode.emblemAmount(1, 0f, GLOW_IN_MS.toFloat()))
        // Not the Settings' form-in: at FORM_IN_MS the glow is still rising.
        assertEquals(FORM_IN_MS / 1_000f, glowMode.emblemAmount(1, 0f, FORM_IN_MS.toFloat()), TOLERANCE)
        assertEquals(0.5f, glowMode.emblemAmount(1, 0f, GLOW_IN_MS + GLOW_OUT_MS / 2f), TOLERANCE)
        assertEquals(0f, glowMode.popAmount(0f, FORM_IN_MS.toFloat()))
        assertEquals(STEP_SQUARE, glowMode.restStep(100))
        assertEquals(0f, glowMode.popMs(0f))
        assertEquals(glow.at(0.4f, MID_MS), glowMode.envelope(0.4f, MID_MS))
        assertEquals((GLOW_IN_MS + GLOW_OUT_MS).toFloat(), glowMode.longestMs)
    }

    @Test
    fun Pop_TheOutlineFollowsTheSettingsEnvelope_AndMovesUntilItEnds() {
        val pop = style(PadShapeMode.Pop)
        assertEquals(envelope.at(0.4f, MID_MS), pop.popAmount(0.4f, MID_MS))
        assertEquals(1f, pop.popAmount(0f, FORM_IN_MS.toFloat()))
        assertEquals(0f, pop.emblemAmount(1, 0f, FORM_IN_MS.toFloat()))
        assertEquals(STEP_SQUARE, pop.restStep(100))
        assertEquals(envelope.endMs(0.4f), pop.popMs(0.4f))
        assertEquals(envelope.at(0.4f, MID_MS), pop.envelope(0.4f, MID_MS))
        assertEquals(envelope.endMs(0f), pop.longestMs)
    }

    // Grow: the square until the tenth hit since the celebration, then the form in one blend over form-in; no glow (owner 2026-12-17).
    @Test
    fun Grow_TurnsIntoTheFormAtTheTenthHit_InOneBlendOverFormIn_WithoutGlow() {
        val grow = style(PadShapeMode.ByHits)
        for (hits in 0 until FORM_HITS) assertEquals(STEP_SQUARE, grow.restStep(hits), "hit $hits")
        assertEquals(STEP_FORM, grow.restStep(FORM_HITS))
        assertEquals(STEP_FORM, grow.restStep(100))
        assertEquals(0f, grow.level(0f, STEP_FORM, 0f))
        assertEquals(0.5f, grow.level(0f, STEP_FORM, FORM_IN_MS / 2f))
        assertEquals(1f, grow.level(0f, STEP_FORM, FORM_IN_MS * 2f))
        assertEquals(FORM_IN_MS.toFloat(), grow.levelMs(0f, STEP_FORM))
        assertEquals(0f, grow.levelHoldMs(0f, STEP_FORM))
        assertEquals(0f, grow.levelMs(1f, STEP_FORM))
        assertEquals(0f, grow.popMs(0f))
        assertEquals(0f, grow.popAmount(0f, MID_MS))
        for (hits in 0..FORM_HITS + 1) assertEquals(0f, grow.emblemAmount(hits, 0f, MID_MS), "hit $hits")
    }

    // Glow + grow, hits 1–4: the form glows per hit with the fixed glow.
    @Test
    fun GlowAndGrow_HitsOneToFour_GlowPerHit() {
        val both = style(PadShapeMode.GlowByHits)
        for (hits in 1..GLOW_HITS) {
            assertEquals(glow.at(0f, MID_MS), both.emblemAmount(hits, 0f, MID_MS), "hit $hits")
            assertEquals(0f, both.emblemAmount(hits, 0f, (GLOW_IN_MS + GLOW_OUT_MS).toFloat()), "hit $hits")
            assertEquals(STEP_SQUARE, both.restStep(hits))
        }
        assertEquals(glow.at(0.3f, MID_MS), both.envelope(0.3f, MID_MS))
    }

    // The Settings' form hit moves the turn and the steady light's steps (wave 8 P29): at 6, hit 5 is half, hit 6 the form.
    @Test
    fun FormHits_FromSettings_MovesTheTurnAndTheLightSteps() {
        val grow = padShapeStyle(PadShapeMode.ByHits, FORM_IN_MS, FORM_OUT_MS, formHits = 6)
        assertEquals(STEP_SQUARE, grow.restStep(5))
        assertEquals(STEP_FORM, grow.restStep(6))
        val both = padShapeStyle(PadShapeMode.GlowByHits, FORM_IN_MS, FORM_OUT_MS, formHits = 6)
        val afterGlowMs = (GLOW_IN_MS + GLOW_OUT_MS).toFloat()
        assertEquals(0.5f, both.emblemAmount(5, 0f, afterGlowMs), TOLERANCE)
        assertEquals(1f, both.emblemAmount(6, 0.2f, 0f))
        assertEquals(STEP_FORM, both.restStep(6))
        assertEquals(5, PadShapeStyle.FORM_HITS_MIN)
        assertEquals(30, PadShapeStyle.FORM_HITS_MAX)
        assertEquals(5, PadShapeStyle.clampFormHits(0))
    }

    // Hits 5–10: a steady light rising 1/6 per hit (hit 5 → 1/6 … hit 10 → 6/6) with each hit's glow on top, clamped at full.
    @Test
    fun GlowAndGrow_HitsFiveToNine_ASteadyLightRisingASixthPerHit_TheHitGlowOnTop() {
        val both = style(PadShapeMode.GlowByHits)
        val afterGlowMs = (GLOW_IN_MS + GLOW_OUT_MS).toFloat()
        for (hits in GLOW_HITS + 1 until FORM_HITS) {
            val steady = (hits - GLOW_HITS) / 6f
            assertEquals(steady, both.emblemAmount(hits, 0f, afterGlowMs), TOLERANCE, "hit $hits at rest")
            assertEquals(steady, both.emblemAmount(hits, 0f, 0f), TOLERANCE, "hit $hits at the hit")
            assertEquals(minOf(1f, steady + glow.at(0f, MID_MS)), both.emblemAmount(hits, 0f, MID_MS), TOLERANCE, "hit $hits")
            assertEquals(STEP_SQUARE, both.restStep(hits))
        }
        assertEquals(1f / 6f, both.emblemAmount(5, 0f, afterGlowMs), TOLERANCE)
        assertEquals(1f, both.emblemAmount(9, 0f, GLOW_IN_MS.toFloat()))
    }

    // Hit 10: the inner form fades out from full over 700 ms while the outline turns into the form; after it, no inner form.
    @Test
    fun GlowAndGrow_TheTenthHit_FadesTheInnerFormOver700Ms_AndTurnsTheOutline() {
        val both = style(PadShapeMode.GlowByHits)
        assertEquals(1f, both.emblemAmount(FORM_HITS, 0.2f, 0f))
        assertEquals(0.5f, both.emblemAmount(FORM_HITS, 0.2f, GLOW_OUT_MS / 2f), TOLERANCE)
        assertEquals(0f, both.emblemAmount(FORM_HITS, 0.2f, GLOW_OUT_MS.toFloat()))
        assertEquals(STEP_FORM, both.restStep(FORM_HITS))
        assertEquals(0.5f, both.level(0f, STEP_FORM, FORM_IN_MS / 2f))
        for (hits in listOf(FORM_HITS + 1, 50, 119)) {
            assertEquals(0f, both.emblemAmount(hits, 0f, MID_MS), "hit $hits")
            assertEquals(STEP_FORM, both.restStep(hits))
        }
        assertEquals(0f, both.popAmount(0f, MID_MS))
        assertEquals((GLOW_IN_MS + GLOW_OUT_MS).toFloat(), both.longestMs)
    }

    @Test
    fun ZeroFormIn_TheFormIsAtOnce() {
        val instant = padShapeStyle(PadShapeMode.ByHits, formInMs = 0, formOutMs = FORM_OUT_MS)
        assertEquals(1f, instant.level(0f, STEP_FORM, 0f))
        assertEquals(0f, instant.levelMs(0f, STEP_FORM))
    }

    // A level in flight goes on from where it is, at the form-in slope, never past the target (follow-up 1).
    @Test
    fun ALevelInFlight_GoesOnFromWhereItIs_NoJump_NeverPastTheTarget() {
        val grow = style(PadShapeMode.ByHits)
        val now = 0.4f
        assertEquals(now, grow.level(now, STEP_FORM, 0f), TOLERANCE)
        assertEquals(now + 0.25f, grow.level(now, STEP_FORM, FORM_IN_MS * 0.25f), TOLERANCE)
        assertEquals(STEP_FORM.toFloat(), grow.level(now, STEP_FORM, FORM_IN_MS * 10f))
        assertEquals((STEP_FORM - now) * FORM_IN_MS, grow.levelMs(now, STEP_FORM), TOLERANCE)
        var ms = 0f
        while (ms < FORM_IN_MS * 3f) {
            val level = grow.level(now, STEP_FORM, ms)
            assertEquals(true, level in now..STEP_FORM.toFloat(), "level $level at $ms ms")
            ms += 1f
        }
    }

    // A celebration: the form is held while the sleigh rides, then back to the square the whole way in one form-out, from wherever the
    // outline is (owner 2026-12-17).
    @Test
    fun TheLevelFalls_AfterTheSleighRide_TheWholeWayInOneFormOut_FromWhereItIs() {
        for (mode in listOf(PadShapeMode.ByHits, PadShapeMode.GlowByHits)) {
            val grow = style(mode)
            assertEquals(1f, grow.level(1f, STEP_SQUARE, 0f))
            assertEquals(1f, grow.level(1f, STEP_SQUARE, RIDE_MS.toFloat()))
            assertEquals(0.5f, grow.level(1f, STEP_SQUARE, RIDE_MS + FORM_OUT_MS / 2f), TOLERANCE)
            assertEquals(0f, grow.level(1f, STEP_SQUARE, RIDE_MS + FORM_OUT_MS.toFloat()), TOLERANCE)
            assertEquals(0f, grow.level(1f, STEP_SQUARE, RIDE_MS + FORM_OUT_MS * 5f))
            assertEquals((RIDE_MS + FORM_OUT_MS).toFloat(), grow.levelMs(1f, STEP_SQUARE))
            assertEquals(RIDE_MS.toFloat(), grow.levelHoldMs(1f, STEP_SQUARE))
            // Mid-blend at 0.4: held through the ride, then back from 0.4, never below the square.
            assertEquals(0.4f, grow.level(0.4f, STEP_SQUARE, RIDE_MS.toFloat()), TOLERANCE)
            assertEquals(RIDE_MS + 0.4f * FORM_OUT_MS, grow.levelMs(0.4f, STEP_SQUARE), TOLERANCE)
            assertEquals(0f, grow.level(0.4f, STEP_SQUARE, RIDE_MS + FORM_OUT_MS.toFloat()))
        }
    }

    // One instance per Settings value: equal Settings, equal styles; another time, another style.
    @Test
    fun EqualSettings_GiveEqualStyles() {
        for (mode in PadShapeMode.entries) assertEquals(style(mode), style(mode))
        assertNotSame(style(PadShapeMode.Pop), style(PadShapeMode.Pop))
        assertEquals(false, style(PadShapeMode.Pop) == padShapeStyle(PadShapeMode.Pop, FORM_IN_MS, FORM_OUT_MS + 10))
    }

    @Test
    fun OtherLayouts_KeepTheGlowOnly() {
        for (mode in PadShapeMode.entries) assertEquals(mode, mode.forLayout(PadLayoutMode.Grid3x3))
        assertEquals(PadShapeMode.Off, PadShapeMode.Pop.forLayout(PadLayoutMode.WickiFull))
        assertEquals(PadShapeMode.Off, PadShapeMode.ByHits.forLayout(PadLayoutMode.Major15))
        assertEquals(PadShapeMode.Glow, PadShapeMode.GlowByHits.forLayout(PadLayoutMode.HarmonicFull))
        assertEquals(PadShapeMode.Glow, PadShapeMode.Glow.forLayout(PadLayoutMode.WickiCompact))
    }

    @Test
    fun WireKeys_ReadBack_UnknownIsTheDefaultGlowByHits() {
        for (mode in PadShapeMode.entries) assertEquals(mode, PadShapeMode.fromWireKey(mode.wireKey))
        assertEquals(PadShapeMode.GlowByHits, PadShapeMode.fromWireKey("star"))
        assertEquals(PadShapeMode.GlowByHits, PadShapeMode.fromWireKey(null))
        assertEquals(PadShapeMode.GlowByHits, PadShapeMode.DEFAULT)
    }

    private companion object {
        const val FORM_IN_MS = 200
        const val FORM_OUT_MS = 1_000
        const val MID_MS = 600f
        const val TOLERANCE = 1e-4f
        const val RIDE_MS = FestiveRules.SLEIGH_RIDE_MS
    }
}
