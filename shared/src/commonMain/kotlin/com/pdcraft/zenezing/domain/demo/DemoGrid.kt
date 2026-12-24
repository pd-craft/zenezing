package com.pdcraft.zenezing.domain.demo

import com.pdcraft.zenezing.domain.touch.GridHitTest
import com.pdcraft.zenezing.domain.touch.PadIndex

/** The pads in the window ([layout]) and the pad canvas around them, in window px: a down anywhere on the canvas plays a pad. */
data class DemoGrid(val layout: DemoLayout, val leftPx: Float, val topPx: Float, val widthPx: Float, val heightPx: Float) {
    /** The pad a down at ([xPx], [yPx]) plays, by the app's own hit test; [GridHitTest.NO_HIT] off the canvas. */
    fun padAt(xPx: Float, yPx: Float): PadIndex =
        GridHitTest.padAt(
            x = xPx - leftPx,
            y = yPx - topPx,
            canvasWidth = widthPx,
            canvasHeight = heightPx,
            centreX = FloatArray(layout.padLeftPx.size) { layout.padLeftPx[it] - leftPx + layout.padWidthPx / 2f },
            centreY = FloatArray(layout.padTopPx.size) { layout.padTopPx[it] - topPx + layout.padHeightPx / 2f },
        )
}
