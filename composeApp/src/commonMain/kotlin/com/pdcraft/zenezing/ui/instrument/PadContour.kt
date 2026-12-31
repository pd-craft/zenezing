package com.pdcraft.zenezing.ui.instrument

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import com.pdcraft.zenezing.domain.touch.PadTiling
import kotlin.math.hypot
import kotlin.math.min

/** A pad's outline: adds the shape of a [width] × [height] pad centred on ([centreX], [centreY]) to [path]. Cold path (drawWithCache). */
internal fun interface PadContour {
    fun addTo(path: Path, centreX: Float, centreY: Float, width: Float, height: Float)
}

// A pointy-top hexagon's corners clockwise from the top, as fractions of its width (x) and of its height (y) from its centre, the
// side corners' y times the shoulder; a flat-top hexagon's are the same with x and y swapped.
private val HEX_ALONG = floatArrayOf(0f, 0.5f, 0.5f, 0f, -0.5f, -0.5f)
private val HEX_ACROSS = floatArrayOf(-0.5f, -0.5f, 0.5f, 0.5f, 0.5f, -0.5f)

// A rounded hexagon corner starts at most this fraction of each side away from the corner, so every side keeps a straight part.
private const val CORNER_CUT_MAX_SIDE = 0.3f

/** The pad outlines of the pad tilings. */
internal object PadContours {
    /** A rectangle with [cornerRadius] (pixels) corners. */
    fun rect(cornerRadius: Float): PadContour =
        PadContour { path, centreX, centreY, width, height ->
            val halfWidth = width / 2f
            val halfHeight = height / 2f
            path.addRoundRect(
                RoundRect(centreX - halfWidth, centreY - halfHeight, centreX + halfWidth, centreY + halfHeight, CornerRadius(cornerRadius)),
            )
        }

    /** The outline of [tiling]'s pads: [cornerRadius] rounds the corners, [hexShoulder] shapes a hexagon ([PadLayout.hexShoulder]). */
    fun of(tiling: PadTiling, cornerRadius: Float, hexShoulder: Float): PadContour =
        when (tiling) {
            PadTiling.Rect -> rect(cornerRadius)
            PadTiling.HexPointy, PadTiling.HexFlat -> {
                val pointy = tiling == PadTiling.HexPointy
                PadContour { path, centreX, centreY, width, height ->
                    val corners = FloatArray(HEX_ALONG.size * 2)
                    for (corner in 0 until HEX_ALONG.size) {
                        val along = HEX_ALONG[corner]
                        val across = HEX_ACROSS[corner] * if (along == 0f) 1f else hexShoulder
                        corners[2 * corner] = centreX + width * if (pointy) along else across
                        corners[2 * corner + 1] = centreY + height * if (pointy) across else along
                    }
                    roundedPolygon(path, corners, cornerRadius)
                }
            }
            PadTiling.Keys -> error("ZENEZING pads: piano keys have no pad outline")
        }

    /** The closed polygon through [corners] (x, y pairs), each corner rounded by a curve starting up to [cornerRadius] before it. */
    private fun roundedPolygon(path: Path, corners: FloatArray, cornerRadius: Float) {
        val count = corners.size / 2
        for (corner in 0 until count) {
            val x = corners[2 * corner]
            val y = corners[2 * corner + 1]
            val before = (corner + count - 1) % count
            val after = (corner + 1) % count
            val inX = corners[2 * before] - x
            val inY = corners[2 * before + 1] - y
            val outX = corners[2 * after] - x
            val outY = corners[2 * after + 1] - y
            val inLength = hypot(inX, inY)
            val outLength = hypot(outX, outY)
            val cut = min(cornerRadius, CORNER_CUT_MAX_SIDE * min(inLength, outLength))
            val startX = if (inLength > 0f) x + inX * cut / inLength else x
            val startY = if (inLength > 0f) y + inY * cut / inLength else y
            if (corner == 0) path.moveTo(startX, startY) else path.lineTo(startX, startY)
            val endX = if (outLength > 0f) x + outX * cut / outLength else x
            val endY = if (outLength > 0f) y + outY * cut / outLength else y
            path.quadraticTo(x, y, endX, endY)
        }
        path.close()
    }
}
