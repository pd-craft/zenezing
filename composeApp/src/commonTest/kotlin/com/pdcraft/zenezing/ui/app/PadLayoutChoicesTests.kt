package com.pdcraft.zenezing.ui.app

import com.pdcraft.zenezing.domain.touch.PadLayoutMode
import kotlin.test.Test
import kotlin.test.assertEquals

@Suppress("FunctionName")
class PadLayoutChoicesTests {
    @Test
    fun ThreeByThreeRow_ScaleCurrent_RowAndDropdownKeepTheScale() {
        assertEquals(PadLayoutMode.Grid3x3, rowOf(PadLayoutMode.Hijaz))
        assertEquals(PadLayoutMode.Hijaz, threeByThreeChoice(PadLayoutMode.Hijaz))
    }

    @Test
    fun ThreeByThreeRow_SquareCurrent_RowAndDropdownShowTheSquare() {
        assertEquals(PadLayoutMode.Grid3x3, rowOf(PadLayoutMode.Grid3x3))
        assertEquals(PadLayoutMode.Grid3x3, threeByThreeChoice(PadLayoutMode.Grid3x3))
    }

    @Test
    fun ThreeByThreeRow_MelodyCurrent_RowIsMelodyAndTheTapPicksTheSquare() {
        assertEquals(PadLayoutMode.Major15, rowOf(PadLayoutMode.Major15))
        assertEquals(PadLayoutMode.Grid3x3, threeByThreeChoice(PadLayoutMode.Major15))
    }
}
