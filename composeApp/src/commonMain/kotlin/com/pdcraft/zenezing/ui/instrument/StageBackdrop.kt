package com.pdcraft.zenezing.ui.instrument

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import com.pdcraft.zenezing.ui.components.drawArt
import com.pdcraft.zenezing.ui.components.firArt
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

/** The Stage scene's still backdrop: a night sky, a few still stars and a row of firs on the ledge, drawn once per size. */
@Composable
fun StageBackdrop(look: StageLook, modifier: Modifier = Modifier) {
    Spacer(
        modifier.fillMaxSize().drawWithCache {
            val sky = Brush.verticalGradient(0f to look.skyTop, 1f to look.skyBottom, startY = 0f, endY = size.height)
            val fir = firArt(look.firColor, look.firSnow).prepared()
            val twinkle = twinkleArt(look.starColor).prepared()
            val firHeightPx = look.firHeight.toPx()
            val starRadiusPx = look.starRadius.toPx()
            val twinkleSizePx = look.twinkleSize.toPx()
            onDrawBehind {
                drawRect(sky)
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
            }
        },
    )
}
