package com.pdcraft.zenezing.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.pdcraft.zenezing.ui.theme.ButtonLook
import com.pdcraft.zenezing.ui.theme.ChosenFrameLook
import com.pdcraft.zenezing.ui.theme.ChosenFrameStyle
import kotlin.math.ceil

/** The chosen frame's opacity at the start of its flash: the pads' flash ring's at a hit. */
internal const val CHOSEN_FRAME_FLASH_ALPHA = 1f

// A stitch is a V pointing at its edge of the face inside its tile: its arms' open ends across the tile (the owner's seam reference,
// 2026-12-21), and the depths of its point and of its arms' ends from the tile's edge side, as fractions of the tile's height.
private const val STITCH_ARM_X = 2.5f / 11f
private const val STITCH_POINT_DEPTH = 0.8f / 6f
private const val STITCH_ARM_DEPTH = 5.3f / 6f

/** A button's face behind its content: its container fill, or its knit (wool, a seam at each edge, an edge line) when it has one. */
internal fun Modifier.buttonFace(look: ButtonLook, shape: Shape): Modifier =
    // A knit face opens an offscreen layer that also holds what the button draws after it (its glyph and text): a frame that only
    // animates the pads composites it, not its seam paths (bisect 2026-12-18, Pixel 7: the knit faces cost RenderThread about 3.5
    // points while playing). The chosen frame draws outside it (chosenFrame).
    (if (look.knit != null) graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen) else this).drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val knit = look.knit
        if (knit == null) {
            val container = look.container
            onDrawBehind { drawOutline(outline, container) }
        } else {
            val base = Brush.verticalGradient(0f to knit.top, 1f to knit.bottom, startY = 0f, endY = size.height)
            val tileWidth = knit.stitchWidth.toPx()
            val columns = ceil(size.width / tileWidth).toInt() + 1
            val notchY = knit.bandDepth.toPx()
            val tipY = notchY + knit.toothDepth.toPx()
            val rowTop = notchY + knit.stitchGap.toPx()
            val tileHeight = knit.stitchHeight.toPx()
            val bands =
                Path().apply {
                    addBand(columns, tileWidth, edgeY = 0f, notchY = notchY, tipY = tipY)
                    addBand(columns, tileWidth, edgeY = size.height, notchY = size.height - notchY, tipY = size.height - tipY)
                }
            val pointY = rowTop + STITCH_POINT_DEPTH * tileHeight
            val armY = rowTop + STITCH_ARM_DEPTH * tileHeight
            val stitches =
                Path().apply {
                    addStitchRow(columns, tileWidth, pointY = pointY, armY = armY)
                    addStitchRow(columns, tileWidth, pointY = size.height - pointY, armY = size.height - armY)
                }
            val stitchStroke = Stroke(width = knit.stitchLineWidth.toPx())
            val edgeStroke = Stroke(width = knit.edgeWidth.toPx())
            onDrawBehind {
                drawOutline(outline, base)
                drawPath(bands, knit.band)
                drawPath(stitches, knit.stitch, style = stitchStroke)
                drawOutline(outline, knit.edge, style = edgeStroke)
            }
        }
    }

/** One seam band along the edge at [edgeY]: solid to [notchY], then a tooth per tile of [tileWidth], its tip at [tipY] on a tile side. */
private fun Path.addBand(columns: Int, tileWidth: Float, edgeY: Float, notchY: Float, tipY: Float) {
    moveTo(0f, edgeY)
    for (column in 0 until columns) {
        val left = column * tileWidth
        lineTo(left, tipY)
        lineTo(left + tileWidth / 2f, notchY)
    }
    lineTo(columns * tileWidth, tipY)
    lineTo(columns * tileWidth, edgeY)
    close()
}

/** One row of stitches, one per tile of [tileWidth]: each V's point at [pointY] under a notch, its arms' open ends at [armY]. */
private fun Path.addStitchRow(columns: Int, tileWidth: Float, pointY: Float, armY: Float) {
    for (column in 0 until columns) {
        val left = column * tileWidth
        moveTo(left + STITCH_ARM_X * tileWidth, armY)
        lineTo(left + tileWidth / 2f, pointY)
        lineTo(left + (1f - STITCH_ARM_X) * tileWidth, armY)
    }
}

/**
 * A chosen button's [frame] with its line at the opacity [alpha] gives (read in the draw, so its flash redraws only the frame), placed
 * before the button's clip so it draws outside the face's layer: its glow behind the button (only the part outside the face shows), its
 * line over the face's edge.
 */
internal fun Modifier.chosenFrame(frame: ChosenFrameLook, shape: Shape, alpha: () -> Float): Modifier =
    // The pads' flash ring draws two flat glow strokes (FestiveDraw.drawFlashRing); here they read as steps (owner phone check
    // 2026-12-21, second round), so the glow is a stack of rings at most a pixel apart, recorded once per size into its own offscreen
    // layer: each frame composites that one texture at the flash's alpha instead of drawing strokes.
    drawWithCache {
        val style = frame.style
        val outline = shape.createOutline(size, layoutDirection, this)
        val line = Stroke(width = style.width.toPx())
        val reachPx = style.glowReach.toPx()
        val rings = ceil(reachPx).toInt()
        val ringAlphas = glowRingAlphas(style.glowAlpha, rings)
        // One pixel more than the reach holds the outer ring's anti-aliased edge.
        val margin = rings + 1
        val glow = obtainGraphicsLayer()
        glow.compositingStrategy = LayerCompositingStrategy.Offscreen
        glow.topLeft = IntOffset(-margin, -margin)
        glow.record(size = IntSize(ceil(size.width).toInt() + 2 * margin, ceil(size.height).toInt() + 2 * margin)) {
            translate(left = margin.toFloat(), top = margin.toFloat()) {
                for (ring in 0 until rings) {
                    val halfWidth = reachPx * (ring + 1) / rings
                    drawOutline(outline, frame.color, alpha = ringAlphas[ring], style = Stroke(width = 2f * halfWidth))
                }
            }
        }
        onDrawWithContent {
            val opacity = alpha()
            glow.alpha = chosenFrameGlowAlpha(opacity, style)
            drawLayer(glow)
            drawContent()
            drawOutline(outline, frame.color, alpha = opacity, style = line)
        }
    }

/**
 * The opacities of [rings] strokes centred on an outline, ring k reaching (k + 1) / [rings] of the glow's reach out, that stack (source
 * over) to [glowAlphaAt] of [peak] at k / [rings] of the reach: the slider glow's quadratic fade in steps of one ring.
 */
internal fun glowRingAlphas(peak: Float, rings: Int): FloatArray {
    val alphas = FloatArray(rings)
    // What the rings outside the current one let through: one minus their stacked opacity.
    var throughOuter = 1f
    for (ring in rings - 1 downTo 0) {
        val through = 1f - glowAlphaAt(peak, ring.toFloat() / rings)
        alphas[ring] = 1f - through / throughOuter
        throughOuter = through
    }
    return alphas
}

/**
 * The share of its full glow a chosen frame shows while its line is at [lineAlpha]: all of it at the flash, falling with the line to
 * the frame's settled glow share once the line has settled.
 */
internal fun chosenFrameGlowAlpha(lineAlpha: Float, style: ChosenFrameStyle): Float {
    val flash = ((lineAlpha - style.settledAlpha) / (CHOSEN_FRAME_FLASH_ALPHA - style.settledAlpha)).coerceIn(0f, 1f)
    return style.settledGlowAlpha + (1f - style.settledGlowAlpha) * flash
}

/**
 * The opacity of [frame] (null: no frame, nothing runs) for a button that is [selected]: each choice flashes it to
 * [CHOSEN_FRAME_FLASH_ALPHA] and fades it to the frame's settled opacity over its flash time, as the pads' flash ring fades, and it
 * stays there while chosen; one finite animation per choice. A button shown already chosen starts settled; an unchosen one is at 0.
 */
@Composable
internal fun rememberChosenFrameAlpha(selected: Boolean, frame: ChosenFrameLook?): Animatable<Float, AnimationVector1D> {
    val settledAlpha = frame?.style?.settledAlpha ?: 0f
    val alpha = remember { Animatable(if (selected) settledAlpha else 0f) }
    LaunchedEffect(selected, settledAlpha) {
        when {
            !selected || frame == null -> alpha.snapTo(0f)
            alpha.value == 0f -> {
                alpha.snapTo(CHOSEN_FRAME_FLASH_ALPHA)
                // Linear, as the pads' ring fades by its progress.
                alpha.animateTo(settledAlpha, tween(durationMillis = frame.style.flashMs, easing = LinearEasing))
            }
            else -> alpha.snapTo(settledAlpha)
        }
    }
    return alpha
}
