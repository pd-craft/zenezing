package com.pdcraft.zenezing.domain.pitch

import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals

@Suppress("FunctionName")
class PitchMathTests {
    @Test
    fun Ratios_MatchEqualTemperamentFormulas() {
        assertEquals(1f, PitchMath.globalShiftRatio(PitchState()))
        assertEquals(2f, PitchMath.semitonesToRatio(12.0), 1e-6f)
        assertEquals(0.5f, PitchMath.semitonesToRatio(-12.0), 1e-6f)
        assertEquals(2.0.pow(7.0 / 12.0).toFloat(), PitchMath.semitonesToRatio(7.0), 1e-6f)
        assertEquals(1f, PitchMath.fineTuneRatio(0))
        assertEquals(2.0.pow(50.0 / 1200.0).toFloat(), PitchMath.fineTuneRatio(50), 1e-6f)
        assertEquals(2.0.pow(-50.0 / 1200.0).toFloat(), PitchMath.fineTuneRatio(-50), 1e-6f)
        assertEquals(
            2.0.pow(15.0 / 12.0).toFloat(),
            PitchMath.globalShiftRatio(PitchState(transpose = 3, octave = 1)),
            1e-6f,
        )
    }

    @Test
    fun SoundingMidiAndNoteHz_ApplyTransposeOctaveAndFineTune() {
        val baseA4 = 69
        assertEquals(440f, PitchMath.noteHz(baseA4), 1e-4f)
        assertEquals(81, PitchMath.soundingMidi(baseA4, PitchState(transpose = 0, octave = 1)))
        assertEquals(880f, PitchMath.noteHz(81), 1e-3f)
        val shifted = PitchState(transpose = -2, octave = 0, fineTuneCents = 50)
        assertEquals(67, PitchMath.soundingMidi(baseA4, shifted))
        assertEquals(
            (440.0 * 2.0.pow(-2.0 / 12.0) * 2.0.pow(50.0 / 1200.0)).toFloat(),
            PitchMath.noteHz(67, 50),
            1e-3f,
        )
    }
}
