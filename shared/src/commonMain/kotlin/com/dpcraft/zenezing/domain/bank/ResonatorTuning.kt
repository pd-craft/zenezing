package com.dpcraft.zenezing.domain.bank

import com.dpcraft.zenezing.domain.pitch.NO_MIDI
import com.dpcraft.zenezing.domain.pitch.PitchMath
import com.dpcraft.zenezing.domain.pitch.PitchState
import com.dpcraft.zenezing.domain.touch.PadConfig

/** Concert pitch: MIDI note [CONCERT_A_MIDI] sounds at this frequency. */
const val CONCERT_A_HZ = PitchMath.CONCERT_A_HZ

/** MIDI note number of concert A (A4). */
const val CONCERT_A_MIDI = PitchMath.CONCERT_A_MIDI

/** A Resonator string's tuning in Hz: [midi] sounding at [pitch] in equal temperament; 0 (silent) for [NO_MIDI]. Allocates nothing. */
fun resonatorHz(midi: Int, pitch: PitchState): Float =
    if (midi == NO_MIDI) 0f else PitchMath.noteHz(PitchMath.soundingMidi(midi, pitch), pitch.fineTuneCents)

/**
 * The Resonator's tunings in Hz (lane k = string k, [PadConfig.PAD_BUS_COUNT] of them) for the base notes [stringMidi]
 * (resonatorStrings), so the Resonator rings at the layout's current notes. Not on the note path.
 */
fun resonatorTuningHz(stringMidi: IntArray, pitch: PitchState = PitchState()): FloatArray {
    require(stringMidi.size == PadConfig.PAD_BUS_COUNT) {
        "ZENEZING bank: ${stringMidi.size} string notes, expected ${PadConfig.PAD_BUS_COUNT}"
    }
    return FloatArray(stringMidi.size) { resonatorHz(stringMidi[it], pitch) }
}
