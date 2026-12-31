package com.pdcraft.zenezing.domain.touch

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PianoViewTests {
    @Test
    fun theButtonStepsThroughEveryViewAndBack() {
        assertEquals(PianoView.Dense, PianoView.Wide.next())
        assertEquals(PianoView.TwoRows, PianoView.Dense.next())
        assertEquals(PianoView.Wide, PianoView.TwoRows.next())
    }

    // The persisted names are fixed.
    @Test
    fun wireKeysAreTheFileFormats() {
        assertEquals(listOf("wide", "dense", "two_rows"), PianoView.entries.map { it.wireKey })
    }

    @Test
    fun aPitchedSoundShowsTheChosenViewButTwoRowsOnlyWhileNoViewIsOpen() {
        fun shown(view: PianoView, viewOpen: Boolean) = pianoShown(view, viewOpen = viewOpen, pitched = true)
        assertEquals(PianoShown.Wide, shown(PianoView.Wide, viewOpen = false))
        assertEquals(PianoShown.Wide, shown(PianoView.Wide, viewOpen = true))
        assertEquals(PianoShown.Dense, shown(PianoView.Dense, viewOpen = false))
        assertEquals(PianoShown.Dense, shown(PianoView.Dense, viewOpen = true))
        assertEquals(PianoShown.TwoRows, shown(PianoView.TwoRows, viewOpen = false))
        assertEquals(PianoShown.Dense, shown(PianoView.TwoRows, viewOpen = true))
    }

    @Test
    fun aKitShowsItsOwnKeysInEveryView() {
        for (view in PianoView.entries) {
            for (viewOpen in listOf(false, true)) {
                assertEquals(PianoShown.Kit, pianoShown(view, viewOpen = viewOpen, pitched = false), "$view, open $viewOpen")
            }
        }
    }

    @Test
    fun onlyTheTwoRowsViewHasTwoRows() {
        assertEquals(listOf(PianoShown.TwoRows), PianoShown.entries.filter { it.rows == 2 })
        assertEquals(listOf(PianoShown.Wide, PianoShown.Dense, PianoShown.Kit), PianoShown.entries.filter { it.rows == 1 })
    }

    @Test
    fun blackKeysAreShorterWhereARowHasHalfTheHeight() {
        val full = pianoBlackShare(PianoShown.Wide, viewOpen = false)
        assertEquals(full, pianoBlackShare(PianoShown.Dense, viewOpen = false))
        assertTrue(pianoBlackShare(PianoShown.TwoRows, viewOpen = false) < full, "two rows")
        assertTrue(pianoBlackShare(PianoShown.Wide, viewOpen = true) < full, "wide, a view open")
        assertTrue(pianoBlackShare(PianoShown.Dense, viewOpen = true) < full, "dense, a view open")
    }
}
