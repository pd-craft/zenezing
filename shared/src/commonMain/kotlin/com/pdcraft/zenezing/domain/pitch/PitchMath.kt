package com.pdcraft.zenezing.domain.pitch

import kotlin.math.pow

/** Global pitch settings owned by the store; defaults are all 0 (no shift). */
data class PitchState(
    val transpose: Int = 0,
    val octave: Int = 0,
    val fineTuneCents: Int = 0,
) {
    init {
        require(transpose in PitchMath.MIN_TRANSPOSE..PitchMath.MAX_TRANSPOSE) { "transpose out of range: $transpose" }
        require(octave in PitchMath.MIN_OCTAVE..PitchMath.MAX_OCTAVE) { "octave out of range: $octave" }
        require(fineTuneCents in PitchMath.MIN_FINE_TUNE_CENTS..PitchMath.MAX_FINE_TUNE_CENTS) {
            "fineTuneCents out of range: $fineTuneCents"
        }
    }
}

/**
 * Pure pitch maths (ranges, semitone/cent ratios, global latched shift, live fine-tune ratio, note → Hz, sounding MIDI).
 * Zero allocations; key and scale are intentionally out of scope.
 */
object PitchMath {
    const val MIN_TRANSPOSE = -6
    const val MAX_TRANSPOSE = 6
    const val MIN_OCTAVE = -1
    const val MAX_OCTAVE = 1
    const val MIN_FINE_TUNE_CENTS = -50
    const val MAX_FINE_TUNE_CENTS = 50

    /** Concert pitch: MIDI note [CONCERT_A_MIDI] (A4) sounds at this frequency. */
    const val CONCERT_A_HZ = 440.0
    const val CONCERT_A_MIDI = 69

    private const val SEMITONES_PER_OCTAVE = 12
    private const val SEMITONES_PER_OCTAVE_D = 12.0
    private const val CENTS_PER_OCTAVE_D = 1200.0

    fun clampTranspose(semitones: Int): Int = semitones.coerceIn(MIN_TRANSPOSE, MAX_TRANSPOSE)

    fun clampOctave(octave: Int): Int = octave.coerceIn(MIN_OCTAVE, MAX_OCTAVE)

    fun clampFineTuneCents(cents: Int): Int = cents.coerceIn(MIN_FINE_TUNE_CENTS, MAX_FINE_TUNE_CENTS)

    fun semitonesToRatio(semitones: Double): Float = 2.0.pow(semitones / SEMITONES_PER_OCTAVE_D).toFloat()

    fun centsToRatio(cents: Double): Float = 2.0.pow(cents / CENTS_PER_OCTAVE_D).toFloat()

    /** Total latched semitone shift from Transpose and Octave (no key shift). */
    fun globalShiftSemitones(pitch: PitchState): Int = pitch.transpose + pitch.octave * SEMITONES_PER_OCTAVE

    /** Global latched resampling ratio applied at note-on. */
    fun globalShiftRatio(pitch: PitchState): Float {
        val semitones = globalShiftSemitones(pitch)
        return if (semitones == 0) 1f else semitonesToRatio(semitones.toDouble())
    }

    /** Live fine-tune resampling ratio (±50 cents). */
    fun fineTuneRatio(fineTuneCents: Int): Float =
        if (fineTuneCents == 0) 1f else centsToRatio(fineTuneCents.toDouble())

    /** Sounding MIDI note of a pad whose recorded/bank note is [baseMidi] (fine tune does not change note name). */
    fun soundingMidi(baseMidi: Int, pitch: PitchState): Int = baseMidi + globalShiftSemitones(pitch)

    /** Equal-temperament frequency in Hz for [midi] with optional [fineTuneCents] applied. */
    fun noteHz(midi: Int, fineTuneCents: Int = 0): Float =
        (CONCERT_A_HZ * 2.0.pow((midi - CONCERT_A_MIDI) / SEMITONES_PER_OCTAVE_D)).toFloat() * fineTuneRatio(fineTuneCents)
}
