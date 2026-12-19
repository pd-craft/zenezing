package com.pdcraft.zenezing.ui.components

import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import com.pdcraft.zenezing.ui.theme.FrostLook
import kotlin.math.roundToInt

/**
 * The Christmas frost bar: a frosted fill to the value line, and still flakes and specks in the empty glass up to the value text, growing
 * toward it. The flakes are the pattern of the bar's [SliderSkin.prepare] seed, so each slider shows its own. There is no thumb.
 */
class FrostSliderSkin(private val look: FrostLook) : SliderSkin {
    override fun CacheDrawScope.prepare(valueClearance: Dp, flakeSeed: Int): SliderBarPaint {
        val widthPx = size.width
        val heightPx = size.height
        val valueClearancePx = valueClearance.toPx()
        val startPx = look.nameClearance.toPx()
        val endPx = widthPx - valueClearancePx
        val px =
            FrostPx(
                flakeMin = look.flakeMin.toPx(),
                flakeMax = look.flakeMax.toPx(),
                speckRadiusMin = look.speckRadiusMin.toPx(),
                speckRadiusMax = look.speckRadiusMax.toPx(),
                flakeSpacing = look.flakeSpacing.toPx(),
            )
        val layout = frostFlakeLayout(FrostField(startPx, endPx, heightPx), look, px, flakeSeed)
        // At least one px: an unmeasured bar is zero-sized, and an image cannot be.
        val field = ImageBitmap(widthPx.roundToInt().coerceAtLeast(1), heightPx.roundToInt().coerceAtLeast(1))
        CanvasDrawScope().draw(this, layoutDirection, Canvas(field), size) {
            val images = HashMap<Pair<Int, FlakeForm>, ImageBitmap>()
            for (i in layout.flakeX.indices) {
                val diameter = layout.flakeSizePx[i].roundToInt()
                val form = frostFlakeForm(layout.flakeSizePx[i].toDp(), i, look)
                val image = images.getOrPut(diameter to form) { flakeImage(form, diameter, look.flake, this@prepare) }
                val topLeft = Offset(layout.flakeX[i] - diameter / 2f, layout.flakeY[i] - diameter / 2f)
                drawImage(image, topLeft = topLeft, alpha = layout.flakeAlpha[i])
            }
            for (i in layout.speckX.indices) {
                drawCircle(
                    color = look.speck.copy(alpha = layout.speckAlpha[i]),
                    radius = layout.speckRadiusPx[i],
                    center = Offset(layout.speckX[i], layout.speckY[i]),
                )
            }
        }
        return FrostBarPaint(
            fill =
                Brush.verticalGradient(
                    0f to look.fillTop,
                    look.fillMiddleAt to look.fillMiddle,
                    1f to look.fillBottom,
                    endY = heightPx,
                ),
            field = field,
        )
    }

    override fun DrawScope.drawFill(paint: SliderBarPaint, lineX: Float, plainFill: Color) {
        val frost = paint as FrostBarPaint
        if (lineX > 0f) drawRect(brush = frost.fill, size = Size(lineX, size.height))
        drawImage(frost.field)
    }
}

/** The frost bar's cached layers: the fill and the flake field. */
private class FrostBarPaint(val fill: Brush, val field: ImageBitmap) : SliderBarPaint
