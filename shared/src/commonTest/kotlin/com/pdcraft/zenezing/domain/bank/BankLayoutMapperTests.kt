package com.pdcraft.zenezing.domain.bank

import com.pdcraft.zenezing.domain.pitch.NO_MIDI
import com.pdcraft.zenezing.domain.pitch.PitchState
import com.pdcraft.zenezing.domain.touch.BANK_LAYOUT_SIZE
import com.pdcraft.zenezing.domain.touch.HitStrength
import com.pdcraft.zenezing.domain.touch.LAYERS_PER_PAD
import com.pdcraft.zenezing.domain.touch.PadConfig
import com.pdcraft.zenezing.domain.touch.PadLayoutMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

@Suppress("FunctionName")
class BankLayoutMapperTests {
    private fun bank(test: TestBank): BankDefinition = assertIs<ManifestParse.Parsed>(parseManifest(manifestJson(test))).banks.single()

    // Each layout's notes in its pad order (rows from the top, columns from the left), from the design's interval tables.
    @Test
    fun LayoutNotes_EveryLayoutsExactNotes() {
        val expected =
            mapOf(
                // C major from G3: bottom row G3 A3 B3, then C4 D4 E4, top F4 G4 A4.
                PadLayoutMode.Grid3x3 to listOf(65, 67, 69, 60, 62, 64, 55, 57, 59),
                // C major from E3: A4–E5 / C4–G4 / E3–B3, C4 the first pad of the middle row.
                PadLayoutMode.Major15 to listOf(69, 71, 72, 74, 76, 60, 62, 64, 65, 67, 52, 53, 55, 57, 59),
                // The scales, three rows of three like the grid: top row first, the lowest note at the bottom-left.
                PadLayoutMode.Pentatonic to listOf(69, 72, 74, 62, 64, 67, 55, 57, 60),
                PadLayoutMode.Hijaz to listOf(65, 67, 70, 60, 61, 64, 48, 55, 58),
                PadLayoutMode.Onoleo to listOf(67, 68, 72, 60, 64, 65, 48, 55, 56),
                PadLayoutMode.Aegean to listOf(66, 67, 71, 59, 60, 64, 48, 52, 55),
                // Wicki-Hayden from F3: +2 right, +7 up-right, +12 two rows up.
                PadLayoutMode.WickiCompact to listOf(77, 79, 81, 83, 72, 74, 76, 65, 67, 69, 71, 60, 62, 64, 53, 55, 57, 59),
                PadLayoutMode.WickiFull to
                    listOf(
                        73, 75, 77, 79, 81, 83, 85,
                        68, 70, 72, 74, 76, 78,
                        61, 63, 65, 67, 69, 71, 73,
                        56, 58, 60, 62, 64, 66,
                        49, 51, 53, 55, 57, 59, 61,
                    ),
                // Harmonic Table from F3, columns top to bottom: +7 up, +4 up-right, −3 down-right.
                PadLayoutMode.HarmonicCompact to listOf(74, 67, 60, 53, 71, 64, 57, 75, 68, 61, 54, 72, 65, 58, 76, 69, 62, 55),
                PadLayoutMode.HarmonicFull to
                    listOf(
                        80, 73, 66, 59, 52,
                        77, 70, 63, 56,
                        81, 74, 67, 60, 53,
                        78, 71, 64, 57,
                        82, 75, 68, 61, 54,
                        79, 72, 65, 58,
                        83, 76, 69, 62, 55,
                    ),
                // The piano's keys from C3 to B5, a semitone each.
                PadLayoutMode.Piano to (48..83).toList(),
            )
        for (layout in PadLayoutMode.entries) assertEquals(expected.getValue(layout), layoutNotes(layout), layout.name)
    }

    // Major15 is the carol range: C major E3 to E5, every note once; the chromatic layouts hold every semitone of their range.
    @Test
    fun LayoutNotes_RangesAndChromaticCoverage() {
        assertEquals(listOf(52, 53, 55, 57, 59, 60, 62, 64, 65, 67, 69, 71, 72, 74, 76), layoutNotes(PadLayoutMode.Major15).sorted())
        assertEquals((52..83).toList(), layoutNotes(PadLayoutMode.HarmonicFull).sorted())
        val wicki = layoutNotes(PadLayoutMode.WickiFull)
        assertEquals(listOf(49, 85), listOf(wicki.min(), wicki.max()))
        for (midi in 55..79) assertTrue(midi in wicki, "WickiFull lacks $midi")
    }

    // A 9-pad pitched bank on the 3 × 3 grid plays C major from G3 like any pitched bank, C4 the first pad of the middle row.
    @Test
    fun NineTunedPadsOnTheGrid_PlayCMajor() {
        val definition = bank(TestBank("t"))
        val files = bankFiles(definition)
        val notes = padNotes(definition, PadLayoutMode.Grid3x3)
        assertEquals(layoutNotes(PadLayoutMode.Grid3x3), notes)
        assertEquals(60, notes[3])
        val layout = bankLayout(definition, files, PadLayoutMode.Grid3x3)
        val entry = layout[3 * LAYERS_PER_PAD + HitStrength.MEDIUM]
        assertEquals("t/n60-medium.wav", files[entry.fileIndex].file)
        assertEquals(0, entry.shiftSemitones)
        assertEquals(LayoutEntry(NO_FILE, gain = 0f, shiftSemitones = 0), layout[9 * LAYERS_PER_PAD])
        assertEquals(BANK_LAYOUT_SIZE, layout.size)
    }

    // A pitched bank that does not fill the 3 × 3 grid plays C major from G3 there.
    @Test
    fun OtherPadCountOnTheGrid_PlaysCMajor() {
        val definition = bank(TestBank("four", padCount = 4))
        assertEquals(layoutNotes(PadLayoutMode.Grid3x3), padNotes(definition, PadLayoutMode.Grid3x3))
    }

    // Every other pad plays, per layer, the recording nearest its note (60, 62, 64, 66 or 68), shifted to it; a tie takes the lower.
    @Test
    fun NearestRecording_ShiftMath() {
        val definition = bank(TestBank("t"))
        val files = bankFiles(definition)
        fun played(layout: PadLayoutMode, pad: Int, layer: Int = HitStrength.LOUD): Pair<String, Int> {
            val entry = bankLayout(definition, files, layout)[pad * LAYERS_PER_PAD + layer]
            return files[entry.fileIndex].file to entry.shiftSemitones
        }
        assertEquals("t/n60-loud.wav" to -8, played(PadLayoutMode.Major15, 10)) // E3
        assertEquals("t/n68-loud.wav" to 8, played(PadLayoutMode.Major15, 4)) // E5
        assertEquals("t/n60-loud.wav" to 0, played(PadLayoutMode.Major15, 5)) // C4
        assertEquals("t/n60-loud.wav" to 1, played(PadLayoutMode.WickiFull, 32)) // C#4: 60 and 62 tie
        assertEquals("t/n62-loud.wav" to 1, played(PadLayoutMode.WickiFull, 14)) // D#4: 62 and 64 tie
        assertEquals("t/n64-soft.wav" to 1, played(PadLayoutMode.WickiFull, 15, HitStrength.SOFT)) // F4
        assertEquals("t/n60-loud.wav" to -12, played(PadLayoutMode.Piano, 0)) // C3
        assertEquals("t/n68-loud.wav" to 15, played(PadLayoutMode.Piano, 35)) // B5
        // The slots after the layout's 33 pads are silent.
        assertEquals(NO_FILE, bankLayout(definition, files, PadLayoutMode.WickiFull)[33 * LAYERS_PER_PAD].fileIndex)
    }

    // An unpitched kit keeps its own pads in its own slots on every layout, with no notes.
    @Test
    fun UnpitchedKit_PassesThroughEveryLayout() {
        val definition = bank(TestBank("kit", pitched = false))
        val files = bankFiles(definition)
        val native = bankLayout(definition, files, PadLayoutMode.Grid3x3)
        for (layout in PadLayoutMode.entries) {
            assertEquals(List(layout.padCount) { NO_MIDI }, padNotes(definition, layout), layout.name)
            assertEquals(native, bankLayout(definition, files, layout), layout.name)
        }
        assertEquals(1, native[1 * LAYERS_PER_PAD].shiftSemitones)
    }

    // The Resonator's nine strings: C major triads for a pitched bank (every layout is in C), none for a kit.
    @Test
    fun ResonatorStrings_NineTriadsOrNone() {
        val tuned = bank(TestBank("t"))
        val triads = listOf(48, 52, 55, 60, 64, 67, 72, 76, 79)
        assertEquals(triads, resonatorStrings(tuned))
        val kit = bank(TestBank("kit", pitched = false))
        assertEquals(List(PadConfig.PAD_BUS_COUNT) { NO_MIDI }, resonatorStrings(kit))
        val hz = resonatorStrings(kit).map { resonatorHz(it, PitchState(transpose = 2)) }
        assertEquals(List(PadConfig.PAD_BUS_COUNT) { 0f }, hz)
        assertEquals(PadConfig.PAD_BUS_COUNT, triads.size)
    }
}
