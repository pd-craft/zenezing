package com.dpcraft.zenezing.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import com.dpcraft.zenezing.ui.theme.ButtonLook
import kotlin.math.ceil

// A stitch is a V inside its tile: the arms' top ends and the point, as fractions of the tile's width and height.
private const val STITCH_ARM_X = 0.7f / 8f
private const val STITCH_ARM_Y = 0.7f / 6f
private const val STITCH_POINT_Y = 5.2f / 6f

/** A button's face behind its content: its container fill, or its knit (wool, a stitch band at each edge, an edge line) when it has one. */
internal fun Modifier.buttonFace(look: ButtonLook, shape: Shape): Modifier =
    // A knit face in its own offscreen layer: a frame that only animates the pads composites it, not its stitch paths
    // (bisect 2026-12-18, Pixel 7: the knit faces cost RenderThread about 3.5 points while playing).
    (if (look.knit != null) graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen) else this).drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val knit = look.knit
        if (knit == null) {
            val container = look.container
            onDrawBehind { drawOutline(outline, container) }
        } else {
            val base = Brush.verticalGradient(0f to knit.top, 1f to knit.bottom, startY = 0f, endY = size.height)
            val stitches =
                stitchBands(
                    width = size.width,
                    height = size.height,
                    tileWidth = knit.stitchWidth.toPx(),
                    tileHeight = knit.stitchHeight.toPx(),
                    inset = knit.stitchInset.toPx(),
                )
            val stitchStroke = Stroke(width = knit.stitchLineWidth.toPx())
            val edgeStroke = Stroke(width = knit.edgeWidth.toPx())
            onDrawBehind {
                drawOutline(outline, base)
                drawPath(stitches, knit.stitch, alpha = knit.stitchAlpha, style = stitchStroke)
                drawOutline(outline, knit.edge, style = edgeStroke)
            }
        }
    }

/** The stitches of the top band and the bottom band: one V per tile along each, [inset] in from its edge of the face. */
private fun stitchBands(width: Float, height: Float, tileWidth: Float, tileHeight: Float, inset: Float): Path {
    val columns = ceil(width / tileWidth).toInt() + 1
    return Path().apply {
        addStitchRow(columns, tileWidth, tileHeight, top = inset)
        addStitchRow(columns, tileWidth, tileHeight, top = height - inset - tileHeight)
    }
}

/** One row of V stitches: [columns] tiles of [tileWidth] by [tileHeight], their top at [top]. */
private fun Path.addStitchRow(columns: Int, tileWidth: Float, tileHeight: Float, top: Float) {
    for (column in 0 until columns) {
        val left = column * tileWidth
        moveTo(left + STITCH_ARM_X * tileWidth, top + STITCH_ARM_Y * tileHeight)
        lineTo(left + tileWidth / 2f, top + STITCH_POINT_Y * tileHeight)
        lineTo(left + (1f - STITCH_ARM_X) * tileWidth, top + STITCH_ARM_Y * tileHeight)
    }
}
