package com.pdcraft.zenezing.domain.bank

import com.pdcraft.zenezing.domain.pitch.NO_MIDI
import com.pdcraft.zenezing.domain.pitch.PitchMath
import com.pdcraft.zenezing.domain.pitch.PitchState

/** A Resonator string's tuning in Hz: [midi] sounding at [pitch] in equal temperament; 0 (silent) for [NO_MIDI]. Allocates nothing. */
fun resonatorHz(midi: Int, pitch: PitchState): Float =
    if (midi == NO_MIDI) 0f else PitchMath.noteHz(PitchMath.soundingMidi(midi, pitch), pitch.fineTuneCents)
