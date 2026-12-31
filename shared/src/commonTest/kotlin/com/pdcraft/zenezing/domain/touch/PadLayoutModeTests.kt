package com.pdcraft.zenezing.domain.touch

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@Suppress("FunctionName")
class PadLayoutModeTests {
    @Test
    fun Layouts_PadCountsFitThePadSlots() {
        assertEquals(listOf(9, 15, 9, 9, 9, 9, 18, 33, 18, 32, 36), PadLayoutMode.entries.map { it.padCount })
        for (layout in PadLayoutMode.entries) assertTrue(layout.padCount <= PadConfig.MAX_PAD_COUNT, layout.name)
    }

    // Major15 has three rows too, the hexagon layouts have lines of three: neither is 3 × 3.
    @Test
    fun Is3x3_OnlyThreeRectangularRowsOfThree() {
        val expected =
            listOf(PadLayoutMode.Grid3x3, PadLayoutMode.Pentatonic, PadLayoutMode.Hijaz, PadLayoutMode.Onoleo, PadLayoutMode.Aegean)
        assertEquals(expected, PadLayoutMode.entries.filter { it.is3x3 })
    }

    // The persisted names are fixed.
    @Test
    fun WireKeys_AreTheFileFormats() {
        assertEquals(
            listOf(
                "grid_3x3", "major_15", "pentatonic", "hijaz", "onoleo", "aegean",
                "wicki_compact", "wicki_full", "harmonic_compact", "harmonic_full", "piano",
            ),
            PadLayoutMode.entries.map { it.wireKey },
        )
    }

    // The preview notes' pad: the middle line's middle pad (Grid3x3: pad 4, the 3 × 3 centre).
    @Test
    fun CentrePad_MiddleOfTheMiddleLine() {
        assertEquals(listOf(4, 7, 4, 4, 4, 4, 8, 16, 8, 15, 17), PadLayoutMode.entries.map { it.centrePad.value })
    }

    @Test
    fun LineAndSlot_RunLineByLine() {
        val wicki = PadLayoutMode.WickiFull
        assertEquals(listOf(0 to 0, 0 to 6, 1 to 0, 1 to 5, 4 to 6), listOf(0, 6, 7, 12, 32).map { wicki.lineOf(it) to wicki.slotOf(it) })
        val harmonic = PadLayoutMode.HarmonicCompact
        assertEquals(listOf(0 to 3, 1 to 0, 4 to 3), listOf(3, 4, 17).map { harmonic.lineOf(it) to harmonic.slotOf(it) })
    }
}
