package com.pdcraft.zenezing.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import com.pdcraft.zenezing.ui.theme.AppTheme

private const val LOGO_GRID = 3
private const val LOGO_CELL_GAP_RATIO = 0.14f
private const val LOGO_CORNER_RATIO = 0.2f

/** A geometric 3 × 3 pad mark at the About logo size, its centre pad lit: a placeholder, not the launcher's art. */
@Composable
fun PadGridMark(modifier: Modifier = Modifier) {
    val theme = AppTheme.values
    val colors = theme.colors
    Canvas(modifier.size(theme.sizes.aboutLogo)) {
        val gap = size.minDimension * LOGO_CELL_GAP_RATIO
        val cell = (size.minDimension - gap * (LOGO_GRID - 1)) / LOGO_GRID
        val corner = CornerRadius(cell * LOGO_CORNER_RATIO)
        val rim = Stroke(theme.pad.rimWidth.toPx())
        val cellSize = Size(cell, cell)
        for (r in 0 until LOGO_GRID) {
            for (c in 0 until LOGO_GRID) {
                val topLeft = Offset(c * (cell + gap), r * (cell + gap))
                val face = if (r == 1 && c == 1) colors.padFlash else colors.padFace
                drawRoundRect(face, topLeft, cellSize, corner)
                drawRoundRect(colors.padRim, topLeft, cellSize, corner, style = rim)
            }
        }
    }
}
