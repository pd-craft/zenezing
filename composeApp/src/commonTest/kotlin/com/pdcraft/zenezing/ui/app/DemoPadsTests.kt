package com.pdcraft.zenezing.ui.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.pdcraft.zenezing.ui.instrument.padLayout
import kotlin.test.Test
import kotlin.test.assertEquals

@Suppress("FunctionName")
class DemoPadsTests {
    // A portrait phone's pad area, 40 px in and 300 px down in the window: cells 360 px, pads 336 px (gap 24 px), the grid centred.
    private val area = Rect(Offset(40f, 300f), Size(1080f, 1500f))

    @Test
    fun Pads_StandInTheWindow_WhereTheCanvasDrawsThem() {
        val pads = demoLayout(area, gapPx = 24f, maxPadSidePx = Float.POSITIVE_INFINITY, pxPerDp = 3f)
        assertEquals(336f, pads.padWidthPx)
        assertEquals(336f, pads.padHeightPx)
        assertEquals(3f, pads.pxPerDp)
        for (pad in 0 until 9) {
            assertEquals(floatArrayOf(52f, 412f, 772f)[pad % 3], pads.padLeftPx[pad], "left of pad $pad")
            assertEquals(floatArrayOf(522f, 882f, 1242f)[pad / 3], pads.padTopPx[pad], "top of pad $pad")
        }
    }

    @Test
    fun EachPadsMiddle_PlaysThatPad_AlsoWithCappedPads() {
        val capPx = 240f
        val pads = demoLayout(area, gapPx = 24f, maxPadSidePx = capPx, pxPerDp = 3f)
        assertEquals(capPx, pads.padWidthPx)
        val canvas = padLayout(width = area.width, height = area.height, gap = 24f, maxPadSide = capPx)
        for (pad in 0 until 9) {
            val x = pads.padLeftPx[pad] + pads.padWidthPx / 2f - area.left
            val y = pads.padTopPx[pad] + pads.padHeightPx / 2f - area.top
            assertEquals(pad, canvas.padAt(x, y).value)
        }
    }
}
