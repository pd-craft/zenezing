package com.pdcraft.zenezing.domain.pitch

import kotlin.test.Test
import kotlin.test.assertEquals

@Suppress("FunctionName")
class PadNoteTests {
    @Test
    fun NoteName_SharpSpellingWithOctave() {
        assertEquals(listOf("C4", "C#4", "G3", "C#3", "C#6", "B5", "A4"), listOf(60, 61, 55, 49, 85, 83, 69).map { noteName(it) })
    }

    @Test
    fun PitchName_LeavesOutTheOctave() {
        assertEquals(listOf("C", "C#", "G", "B"), listOf(60, 49, 55, 83).map { pitchName(it) })
    }

    @Test
    fun Role_RootNaturalAccidentalUnpitched() {
        assertEquals(
            listOf(PadNoteRole.Root, PadNoteRole.Accidental, PadNoteRole.Natural, PadNoteRole.Accidental, PadNoteRole.Natural),
            listOf(72, 66, 64, 70, 71).map { padNoteRole(it) },
        )
        assertEquals(PadNoteRole.Root, padNoteRole(48))
        assertEquals(PadNoteRole.Unpitched, padNoteRole(NO_MIDI))
    }
}
