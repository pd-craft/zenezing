package com.pdcraft.zenezing.ui.components

import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import com.pdcraft.zenezing.ui.theme.SliderGlow
import kotlin.math.abs

// Evenly spaced colours per side of a glow; the gradient between them is smooth.
private const val GLOW_STOPS_PER_SIDE = 8

/** The x of a bar's value line, where its fill ends: [position] (clamped to 0..1) along [widthPx]. */
internal fun valueLineX(widthPx: Float, position: Float): Float = widthPx * position.coerceIn(0f, 1f)

/** A glow's alpha at [share] of its reach from the line (0 on it, 1 at the reach): [peak] falling off quadratically, as the C pad's. */
internal fun glowAlphaAt(peak: Float, share: Float): Float {
    val left = 1f - share.coerceIn(0f, 1f)
    return peak * left * left
}

/** A glow's paints at one density, made once per look and size. */
internal class LineGlowPaint(val glow: Brush, val reachPx: Float, val core: Brush, val coreReachPx: Float)

internal fun CacheDrawScope.lineGlowPaint(look: SliderGlow): LineGlowPaint {
    val reachPx = look.reach.toPx()
    val coreReachPx = look.coreReach.toPx()
    return LineGlowPaint(
        glow = glowBrush(look.glow, look.glowAlpha, reachPx),
        reachPx = reachPx,
        core = glowBrush(look.core, 1f, coreReachPx),
        coreReachPx = coreReachPx,
    )
}

// Across 2 × reachPx centred on x = 0; drawn moved to its line.
private fun glowBrush(color: Color, peak: Float, reachPx: Float): Brush {
    val colors = List(2 * GLOW_STOPS_PER_SIDE + 1) { i ->
        color.copy(alpha = glowAlphaAt(peak, abs(i - GLOW_STOPS_PER_SIDE).toFloat() / GLOW_STOPS_PER_SIDE))
    }
    return Brush.horizontalGradient(colors, startX = -reachPx, endX = reachPx)
}

/** The glow around a vertical line at [lineX] over the whole height. Allocates nothing. */
internal fun DrawScope.drawLineGlow(lineX: Float, paint: LineGlowPaint) {
    translate(left = lineX) {
        drawRect(paint.glow, topLeft = Offset(-paint.reachPx, 0f), size = Size(2f * paint.reachPx, size.height))
        drawRect(paint.core, topLeft = Offset(-paint.coreReachPx, 0f), size = Size(2f * paint.coreReachPx, size.height))
    }
}
