package com.dpcraft.zenezing.domain.touch

import kotlin.test.Test
import kotlin.test.assertEquals

class GridHitTestTests {
    private fun padAt(x: Float, y: Float): PadIndex =
        GridHitTest.padAt(x = x, y = y, canvasWidth = CANVAS, canvasHeight = CANVAS, centreX = CENTRE_X, centreY = CENTRE_Y)

    @Test
    fun eachPadCentreHitsItsPadRowMajorFromTopLeft() {
        for (i in 0 until PadConfig.ROWS * PadConfig.COLUMNS) assertEquals(PadIndex(i), padAt(CENTRE_X[i], CENTRE_Y[i]), "pad $i")
        assertEquals(PadIndex(4), padAt(GRID_CENTRE, GRID_CENTRE), "canvas centre")
        assertEquals(PadIndex(2), padAt(CENTRE[2], CENTRE[0]), "top right")
        assertEquals(PadIndex(6), padAt(CENTRE[0], CENTRE[2]), "bottom left")
    }

    @Test
    fun outsideTheCanvasNoHit() {
        assertEquals(GridHitTest.NO_HIT, padAt(-0.5f, GRID_CENTRE))
        assertEquals(GridHitTest.NO_HIT, padAt(CANVAS + 0.5f, GRID_CENTRE))
        assertEquals(GridHitTest.NO_HIT, padAt(GRID_CENTRE, -0.5f))
        assertEquals(GridHitTest.NO_HIT, padAt(GRID_CENTRE, CANVAS + 0.5f))
        assertEquals(GridHitTest.NO_HIT, padAt(Float.NaN, GRID_CENTRE))
        assertEquals(PadIndex(0), padAt(0f, 0f), "the canvas edge counts as inside")
        assertEquals(PadIndex(8), padAt(CANVAS, CANVAS), "the canvas edge counts as inside")
    }

    @Test
    fun gapsAndMarginPlayTheNearestPad() {
        assertEquals(PadIndex(0), padAt(MARGIN / 2f, MARGIN / 2f), "top-left margin corner")
        assertEquals(PadIndex(5), padAt(CANVAS - MARGIN / 2f, GRID_CENTRE), "right margin")
        val gapLeft = MARGIN + PAD_SIZE
        assertEquals(PadIndex(3), padAt(gapLeft + 1f, GRID_CENTRE), "gap, nearer the left pad")
        assertEquals(PadIndex(4), padAt(gapLeft + GAP - 1f, GRID_CENTRE), "gap, nearer the centre pad")
        assertEquals(PadIndex(1), padAt(GRID_CENTRE, gapLeft + 1f), "gap, nearer the top pad")
    }

    @Test
    fun tieGoesToTheLowerIndex() {
        val midGap = MARGIN + PAD_SIZE + GAP / 2f
        assertEquals(PadIndex(0), padAt(midGap, CENTRE[0]), "between pads 0 and 1")
        assertEquals(PadIndex(0), padAt(midGap, midGap), "between pads 0, 1, 3 and 4")
        assertEquals(PadIndex(3), padAt(CENTRE[0], CANVAS - midGap), "between pads 3 and 6")
        assertEquals(PadIndex(7), padAt(CANVAS - midGap, CENTRE[2]), "between pads 7 and 8")
    }

    // A 2 × 4 grid (2 rows, 4 columns, cells of 100 on a 400 × 200 canvas): the hit test covers every pad the centres name, not only nine.
    @Test
    fun nonSquareGridHitsEveryPad() {
        val columns = 4
        val wideX = FloatArray(8) { (it % columns + 0.5f) * 100f }
        val wideY = FloatArray(8) { (it / columns + 0.5f) * 100f }
        fun wideAt(x: Float, y: Float) =
            GridHitTest.padAt(x = x, y = y, canvasWidth = 400f, canvasHeight = 200f, centreX = wideX, centreY = wideY)
        for (i in 0 until 8) assertEquals(PadIndex(i), wideAt(wideX[i], wideY[i]), "pad $i")
        assertEquals(PadIndex(7), wideAt(399f, 199f), "bottom-right corner")
        assertEquals(PadIndex(3), wideAt(399f, 1f), "top-right corner")
        assertEquals(PadIndex(4), wideAt(1f, 101f), "second row, first column")
        assertEquals(PadIndex(1), wideAt(150f, 100f), "row boundary: tie to the lower index")
        assertEquals(GridHitTest.NO_HIT, wideAt(401f, 100f))
    }

    @Test
    fun offsetGridInsideLargerSlotHitsNearestPad() {
        // 3x3 tablet grid (cell 400 -> 1200x1200) centred inside a 1600x1200 slot (offset x = 200).
        val centresX = FloatArray(PadConfig.ROWS * PadConfig.COLUMNS) { 200f + (it % 3 + 0.5f) * 400f }
        val centresY = FloatArray(PadConfig.ROWS * PadConfig.COLUMNS) { (it / 3 + 0.5f) * 400f }
        fun at(x: Float, y: Float) =
            GridHitTest.padAt(x, y, canvasWidth = 1600f, canvasHeight = 1200f, centreX = centresX, centreY = centresY)
        for (i in 0 until PadConfig.ROWS * PadConfig.COLUMNS) assertEquals(PadIndex(i), at(centresX[i], centresY[i]), "pad $i")
        assertEquals(PadIndex(0), at(10f, 10f), "left margin plays top-left pad")
        assertEquals(PadIndex(5), at(1590f, 600f), "right margin plays middle-right pad")
        assertEquals(GridHitTest.NO_HIT, at(-1f, 600f))
        assertEquals(GridHitTest.NO_HIT, at(1601f, 600f))
    }

    private companion object {
        // Square canvas: margin 10, pads 80, gaps 20 → side 300.
        const val MARGIN = 10f
        const val PAD_SIZE = 80f
        const val GAP = 20f
        const val CANVAS = 2 * MARGIN + PadConfig.COLUMNS * PAD_SIZE + (PadConfig.COLUMNS - 1) * GAP
        const val GRID_CENTRE = CANVAS / 2f
        val CENTRE = FloatArray(PadConfig.COLUMNS) { MARGIN + PAD_SIZE / 2f + it * (PAD_SIZE + GAP) }
        val CENTRE_X = FloatArray(PadConfig.ROWS * PadConfig.COLUMNS) { CENTRE[it % PadConfig.COLUMNS] }
        val CENTRE_Y = FloatArray(PadConfig.ROWS * PadConfig.COLUMNS) { CENTRE[it / PadConfig.COLUMNS] }
    }
}
