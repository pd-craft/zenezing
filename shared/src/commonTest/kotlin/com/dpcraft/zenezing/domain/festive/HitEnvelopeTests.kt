package com.dpcraft.zenezing.domain.festive

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

@Suppress("FunctionName")
class HitEnvelopeTests {
    private val envelope = HitEnvelope(FORM_IN_MS, FORM_OUT_MS)

    @Test
    fun FromRest_RisesAtOneOverFormIn_ThenFallsAtOneOverFormOut() {
        assertEquals(0f, envelope.at(0f, 0f))
        assertEquals(0.5f, envelope.at(0f, FORM_IN_MS / 2f), absoluteTolerance = TOLERANCE)
        assertEquals(1f, envelope.at(0f, FORM_IN_MS.toFloat()), absoluteTolerance = TOLERANCE)
        assertEquals(0.75f, envelope.at(0f, FORM_IN_MS + FORM_OUT_MS / 4f), absoluteTolerance = TOLERANCE)
        assertEquals(0f, envelope.at(0f, (FORM_IN_MS + FORM_OUT_MS).toFloat()), absoluteTolerance = TOLERANCE)
        assertEquals(0f, envelope.at(0f, Float.MAX_VALUE))
        assertEquals((FORM_IN_MS + FORM_OUT_MS).toFloat(), envelope.endMs(0f))
    }

    // The owner's example: at 0.9 a hit adds only the last 0.1, at the same slope, so it peaks a tenth of form-in later.
    @Test
    fun AHit_StartsFromTheCurrentValue_NotFromZero() {
        assertEquals(0.9f, envelope.at(0.9f, 0f), absoluteTolerance = TOLERANCE)
        assertEquals(0.95f, envelope.at(0.9f, FORM_IN_MS * 0.05f), absoluteTolerance = TOLERANCE)
        assertEquals(1f, envelope.at(0.9f, FORM_IN_MS * 0.1f), absoluteTolerance = TOLERANCE)
        assertEquals(0.5f, envelope.at(0.9f, FORM_IN_MS * 0.1f + FORM_OUT_MS / 2f), absoluteTolerance = TOLERANCE)
        assertEquals(FORM_IN_MS * 0.1f + FORM_OUT_MS, envelope.endMs(0.9f), absoluteTolerance = TOLERANCE)
    }

    @Test
    fun TheValue_NeverPassesOne() {
        var ms = 0f
        while (ms < FORM_IN_MS + FORM_OUT_MS) {
            for (start in listOf(0f, 0.3f, 0.99f, 1f, 1.5f)) assertEquals(true, envelope.at(start, ms) <= 1f, "start $start at $ms ms")
            ms += 1f
        }
        assertEquals(1f, envelope.at(1.5f, 0f))
        assertEquals(1f, envelope.at(1f, 0f))
    }

    @Test
    fun ZeroFormIn_JumpsToOne() {
        val instant = HitEnvelope(formInMs = 0, formOutMs = FORM_OUT_MS)
        assertEquals(1f, instant.at(0f, 0f))
        assertEquals(0.5f, instant.at(0f, FORM_OUT_MS / 2f), absoluteTolerance = TOLERANCE)
        assertEquals(FORM_OUT_MS.toFloat(), instant.endMs(0f))
    }

    @Test
    fun Times_OutsideTheirRanges_AreRefusedAndClamped() {
        assertFailsWith<IllegalArgumentException> { HitEnvelope(HitEnvelope.FORM_IN_MAX_MS + 1, FORM_OUT_MS) }
        assertFailsWith<IllegalArgumentException> { HitEnvelope(FORM_IN_MS, HitEnvelope.FORM_OUT_MIN_MS - 1) }
        assertEquals(0, HitEnvelope.clampFormInMs(-5))
        assertEquals(3_000, HitEnvelope.clampFormInMs(5_000))
        assertEquals(2_000, HitEnvelope.clampFormInMs(2_000))
        assertEquals(50, HitEnvelope.clampFormOutMs(0))
        assertEquals(3_000, HitEnvelope.clampFormOutMs(9_000))
    }

    @Test
    fun Defaults_AreTheOwnersValues() {
        assertEquals(1_200, HitEnvelope.FORM_IN_DEFAULT_MS)
        assertEquals(3_000, HitEnvelope.FORM_IN_MAX_MS)
        assertEquals(3_000, HitEnvelope.FORM_OUT_DEFAULT_MS)
    }

    private companion object {
        const val FORM_IN_MS = 200
        const val FORM_OUT_MS = 1_000
        const val TOLERANCE = 1e-4f
    }
}
