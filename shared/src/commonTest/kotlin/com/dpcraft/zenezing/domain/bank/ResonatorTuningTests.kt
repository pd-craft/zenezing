package com.dpcraft.zenezing.domain.bank

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

@Suppress("FunctionName")
class ResonatorTuningTests {
    // The Mid Handpan's pads in grid order (F4 A4 G4 / D4 D3 E4 / Bb3 A3 C4): A4 and A3 are exact, the rest equal-tempered.
    @Test
    fun ResonatorTuning_FromTheSoundingNotes() {
        val hz = resonatorTuningHz(intArrayOf(65, 69, 67, 62, 50, 64, 58, 57, 60))
        val expected = floatArrayOf(349.2282f, 440f, 391.9954f, 293.6648f, 146.8324f, 329.6276f, 233.0819f, 220f, 261.6256f)
        for (pad in expected.indices) assertEquals(expected[pad], hz[pad], 1e-3f, "pad $pad")
        assertEquals(440f, hz[1])
        assertEquals(220f, hz[7])
    }

    @Test
    fun ResonatorTuning_NeedsNinePads() {
        assertFailsWith<IllegalArgumentException> { resonatorTuningHz(intArrayOf(69)) }
    }
}
