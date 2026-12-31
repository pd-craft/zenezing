package com.pdcraft.zenezing.ui.instrument

import androidx.compose.ui.unit.IntRect
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@Suppress("FunctionName")
class CanvasMovedTests {
    private val before = IntRect(left = 40, top = 900, right = 1040, bottom = 1900)

    @Test
    fun CanvasMoved_NotAtTheFirstLayoutNorWhereItStood() {
        assertFalse(canvasMoved(IntRect.Zero, before), "first layout")
        assertFalse(canvasMoved(before, before.copy()), "laid out again in place")
    }

    // One edge each is a new size; all by the same distance, a new place alone.
    @Test
    fun CanvasMoved_WhenItsPlaceOrItsSizeChanges() {
        assertTrue(canvasMoved(before, before.copy(left = 41)), "left")
        assertTrue(canvasMoved(before, before.copy(top = 1100)), "top")
        assertTrue(canvasMoved(before, before.copy(right = 1041)), "right")
        assertTrue(canvasMoved(before, before.copy(bottom = 1700)), "bottom")
        assertTrue(canvasMoved(before, before.translate(translateX = 0, translateY = 200)), "place alone")
        assertTrue(canvasMoved(before, IntRect.Zero), "nothing left")
    }
}
