package com.pdcraft.zenezing.ui.instrument

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import com.pdcraft.zenezing.ui.components.drawArt
import com.pdcraft.zenezing.ui.components.firArt
import com.pdcraft.zenezing.ui.components.glowAlphaAt
import com.pdcraft.zenezing.ui.components.prepared
import com.pdcraft.zenezing.ui.components.twinkleArt
import com.pdcraft.zenezing.ui.theme.StageLook

// The still backdrop's layout, as shares of the stage's box: each star's x and y, and the firs' heights (scales of the look's fir height).
private val STAR_PLACES =
    floatArrayOf(
        0.08f, 0.12f, 0.22f, 0.05f, 0.35f, 0.20f, 0.50f, 0.09f, 0.63f,
        0.25f, 0.78f, 0.07f, 0.90f, 0.18f, 0.16f, 0.30f, 0.70f, 0.34f,
    )
private val STAR_COUNT = STAR_PLACES.size / 2
// Every third star twinkles, the rest stay dots.
private const val TWINKLE_EVERY = 3
private const val FIR_COUNT = 7
private val FIR_SCALE = floatArrayOf(1f, 0.8f, 1.15f)
// Evenly spaced colours of the moon's halo gradient from its centre out to its reach: enough that the quadratic falloff shows no ring.
internal const val MOON_GLOW_STOPS = 33

/** The moon's centre in a sky [widthPx] wide: [fromRightPx] in from its right edge, [fromTopPx] down from its top. */
internal fun moonCentre(widthPx: Float, fromRightPx: Float, fromTopPx: Float): Offset = Offset(widthPx - fromRightPx, fromTopPx)

/**
 * The moon halo's [stops] evenly spaced colours from the moon's centre out to [reachPx] past its rim at [radiusPx]: [glow] at [peak]
 * alpha up to the rim, then falling off quadratically to 0 at the reach.
 */
internal fun moonGlowColors(glow: Color, peak: Float, radiusPx: Float, reachPx: Float, stops: Int): List<Color> {
    val outerPx = radiusPx + reachPx
    return List(stops) { i ->
        val fromRimPx = outerPx * i / (stops - 1) - radiusPx
        glow.copy(alpha = glowAlphaAt(peak, fromRimPx / reachPx))
    }
}

/** The Stage scene's still backdrop: a night sky, a haloed full moon, a few still stars and firs on the ledge, drawn once per size. */
@Composable
internal fun StageBackdrop(look: StageLook, modifier: Modifier = Modifier) {
    Spacer(
        modifier.fillMaxSize().drawWithCache {
            val sky = Brush.verticalGradient(0f to look.skyTop, 1f to look.skyBottom, startY = 0f, endY = size.height)
            val fir = firArt(look.firColor, look.firSnow).prepared()
            val twinkle = twinkleArt(look.starColor).prepared()
            val firHeightPx = look.firHeight.toPx()
            val starRadiusPx = look.starRadius.toPx()
            val twinkleSizePx = look.twinkleSize.toPx()
            val moon = look.moon
            val moonRadiusPx = moon.radius.toPx()
            val moonReachPx = moon.glowReach.toPx()
            val moonAt = moonCentre(size.width, moon.centreFromRight.toPx(), moon.centreFromTop.toPx())
            val halo =
                Brush.radialGradient(
                    moonGlowColors(moon.glow, moon.glowAlpha, moonRadiusPx, moonReachPx, MOON_GLOW_STOPS),
                    center = moonAt,
                    radius = moonRadiusPx + moonReachPx,
                )
            val face = Brush.radialGradient(0f to moon.face, 1f to moon.rim, center = moonAt, radius = moonRadiusPx)
            onDrawBehind {
                drawRect(sky)
                // The halo stays in the sky's box: the full-screen snow's host draws this backdrop unclipped.
                clipRect { drawCircle(halo, moonRadiusPx + moonReachPx, moonAt) }
                for (i in 0 until FIR_COUNT) {
                    val heightPx = firHeightPx * FIR_SCALE[i % FIR_SCALE.size]
                    val widthPx = heightPx * fir.viewportWidth / fir.viewportHeight
                    val centreX = (i + 0.5f) / FIR_COUNT * size.width
                    // The ledge is the box's bottom: each fir stands on it.
                    drawArt(fir, Offset(centreX - widthPx / 2f, size.height - heightPx), widthPx)
                }
                for (i in 0 until STAR_COUNT) {
                    val centreX = size.width * STAR_PLACES[2 * i]
                    val centreY = size.height * STAR_PLACES[2 * i + 1]
                    if (i % TWINKLE_EVERY == 0) {
                        val half = twinkleSizePx / 2f
                        drawArt(twinkle, Offset(centreX - half, centreY - half), twinkleSizePx)
                    } else {
                        drawCircle(look.starColor, starRadiusPx, Offset(centreX, centreY))
                    }
                }
                // After the stars: a star behind the moon is hidden by it.
                drawCircle(face, moonRadiusPx, moonAt)
            }
        },
    )
}
