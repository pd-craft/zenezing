package com.pdcraft.zenezing.domain.pitch

/** No note: an unpitched pad, or a Resonator string left silent. */
const val NO_MIDI = -1

private const val SEMITONES_PER_OCTAVE = 12

// MIDI 60 is C4: octave = midi / 12 − 1.
private const val OCTAVE_OFFSET = 1
private val SHARP_NAMES = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
private val ACCIDENTALS = setOf(1, 3, 6, 8, 10)

/** A pad's tonal role, from its note alone (never stored): it picks the pad's face. */
enum class PadNoteRole { Unpitched, Root, Natural, Accidental }

/** [midi]'s role: C is the root (the layouts are in C), a black-key note an accidental; [NO_MIDI] unpitched. */
fun padNoteRole(midi: Int): PadNoteRole =
    when {
        midi == NO_MIDI -> PadNoteRole.Unpitched
        midi % SEMITONES_PER_OCTAVE == 0 -> PadNoteRole.Root
        midi % SEMITONES_PER_OCTAVE in ACCIDENTALS -> PadNoteRole.Accidental
        else -> PadNoteRole.Natural
    }

/** [midi]'s name in sharp spelling with its octave (60 → `C4`, 66 → `F#4`; a MIDI note, never [NO_MIDI]). Cold path. */
fun noteName(midi: Int): String = pitchName(midi) + octaveOf(midi)

/** [midi]'s name in sharp spelling without its octave (66 → `F#`; a MIDI note, never [NO_MIDI]). */
fun pitchName(midi: Int): String = SHARP_NAMES[pitchClass(midi)]

/** [midi]'s pitch class, 0 = C … 11 = B (a MIDI note, never [NO_MIDI]). */
fun pitchClass(midi: Int): Int = midi % SEMITONES_PER_OCTAVE

/** [midi]'s octave, 60 = C4 (a MIDI note, never [NO_MIDI]). */
fun octaveOf(midi: Int): Int = midi / SEMITONES_PER_OCTAVE - OCTAVE_OFFSET
