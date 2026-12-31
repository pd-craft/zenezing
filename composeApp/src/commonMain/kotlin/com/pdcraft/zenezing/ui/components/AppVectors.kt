package com.pdcraft.zenezing.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.toPath
import androidx.compose.ui.unit.dp
import com.pdcraft.zenezing.ui.theme.ArtInk

// The app's vector art, built once. Path data is copied from the approved SVG designs, one ImageVector per shape. An Icon takes its
// tint at the draw site, so its art is drawn in ArtInk (opaque, so the tint shows) and carries no colour of its own. The flakes are
// drawn into their caches in their own colours (drawArt): a VectorPainter needs a composition, a cache has none.

private const val GLYPH_VIEWPORT = 24f
private val InkBrush = SolidColor(ArtInk)

// The line glyphs: 2 units wide with round ends, 2 dp at the 24 dp glyph size (AppSizes.glyph).
private const val GLYPH_STROKE = 2f
private const val GEAR =
    "M9.96 4.37 L10.43 1.52 L13.57 1.52 L14.04 4.37 L15.95 5.16 L18.31 3.48 L20.52 5.69 L18.84 8.05 L19.63 9.96 L22.48 10.43 " +
        "L22.48 13.57 L19.63 14.04 L18.84 15.95 L20.52 18.31 L18.31 20.52 L15.95 18.84 L14.04 19.63 L13.57 22.48 L10.43 22.48 " +
        "L9.96 19.63 L8.05 18.84 L5.69 20.52 L3.48 18.31 L5.16 15.95 L4.37 14.04 L1.52 13.57 L1.52 10.43 L4.37 9.96 L5.16 8.05 " +
        "L3.48 5.69 L5.69 3.48 L8.05 5.16 Z"
private const val GEAR_HUB = "M8.7 12 A3.3 3.3 0 1 0 15.3 12 A3.3 3.3 0 1 0 8.7 12 Z"
private const val EYE_OUTLINE = "M2.5 12 Q12 2.8 21.5 12 Q12 21.2 2.5 12 Z"
private const val EYE_PUPIL = "M9 12 A3 3 0 1 0 15 12 A3 3 0 1 0 9 12 Z"
private const val EYE_SLASH = "M4.5 19.5 L19.5 4.5"
private const val CHEVRON_RIGHT = "M9.5 6 L15.5 12 L9.5 18"
private const val CHEVRON_DOWN = "M6 9.5 L12 15.5 L18 9.5"
private const val PLAY = "M8.5 5.5 L18.5 12 L8.5 18.5 Z"
private const val STOP = "M7 7 H17 V17 H7 Z"
private const val GRID_3X3_FRAME =
    "M5.5 3.5 H18.5 Q20.5 3.5 20.5 5.5 V18.5 Q20.5 20.5 18.5 20.5 H5.5 Q3.5 20.5 3.5 18.5 V5.5 Q3.5 3.5 5.5 3.5 Z"
private const val GRID_3X3_LINES = "M9.17 3.5 V20.5 M14.83 3.5 V20.5 M3.5 9.17 H20.5 M3.5 14.83 H20.5"
private const val PIANO_WIDE = "M3 5 H21 V19 H3 Z M9 5 V19 M15 5 V19"
private const val PIANO_DENSE = "M3 5 H21 V19 H3 Z M6.6 5 V19 M10.2 5 V19 M13.8 5 V19 M17.4 5 V19"
private const val PIANO_TWO_ROWS = "M3 4 H21 V11 H3 Z M3 13 H21 V20 H3 Z M9 4 V11 M15 4 V11 M9 13 V20 M15 13 V20"

/** The header's Settings gear: a ring with eight teeth and a hub ring. */
internal val GearIcon: ImageVector =
    vectorArt("gear", GLYPH_VIEWPORT) {
        line(GEAR)
        line(GEAR_HUB)
    }

/** An eye open: its outline and a pupil ring. */
internal val EyeIcon: ImageVector =
    vectorArt("eye", GLYPH_VIEWPORT) {
        line(EYE_OUTLINE)
        line(EYE_PUPIL)
    }

/** An eye with a slash: hidden. */
internal val EyeOffIcon: ImageVector =
    vectorArt("eye-off", GLYPH_VIEWPORT) {
        line(EYE_OUTLINE)
        line(EYE_SLASH)
    }

/** A chevron pointing right: a card closed, a row that opens a page. */
internal val ChevronRightIcon: ImageVector = vectorArt("chevron-right", GLYPH_VIEWPORT) { line(CHEVRON_RIGHT) }

/** A chevron pointing down: a card open, a list open. */
internal val ChevronDownIcon: ImageVector = vectorArt("chevron-down", GLYPH_VIEWPORT) { line(CHEVRON_DOWN) }

/** A triangle pointing right: play. */
internal val PlayIcon: ImageVector = vectorArt("play", GLYPH_VIEWPORT) { line(PLAY) }

/** A square: stop. */
internal val StopIcon: ImageVector = vectorArt("stop", GLYPH_VIEWPORT) { line(STOP) }

/** The pad layout of a 3 × 3 grid of pads, the glyph of every rectangle layout at this size. */
internal val Grid3x3Icon: ImageVector =
    vectorArt("grid-3x3", GLYPH_VIEWPORT) {
        line(GRID_3X3_FRAME)
        line(GRID_3X3_LINES)
    }

/** The pad layout of hexagons with pointed tops, in rows. */
internal val HexRowsIcon: ImageVector =
    vectorArt("hex-rows", GLYPH_VIEWPORT) {
        line("M12 2.9 L16.33 5.4 L16.33 10.4 L12 12.9 L7.67 10.4 L7.67 5.4 Z")
        line("M7.67 10.4 L12 12.9 L12 17.9 L7.67 20.4 L3.34 17.9 L3.34 12.9 Z")
        line("M16.33 10.4 L20.66 12.9 L20.66 17.9 L16.33 20.4 L12 17.9 L12 12.9 Z")
    }

/** The pad layout of hexagons with flat tops, in columns. */
internal val HexColsIcon: ImageVector =
    vectorArt("hex-cols", GLYPH_VIEWPORT) {
        line("M12.9 12 L10.4 16.33 L5.4 16.33 L2.9 12 L5.4 7.67 L10.4 7.67 Z")
        line("M20.4 7.67 L17.9 12 L12.9 12 L10.4 7.67 L12.9 3.34 L17.9 3.34 Z")
        line("M20.4 16.33 L17.9 20.66 L12.9 20.66 L10.4 16.33 L12.9 12 L17.9 12 Z")
    }

/** The piano's wide view: one row of keys, two lines between three of them. */
internal val PianoWideIcon: ImageVector = vectorArt("piano-wide", GLYPH_VIEWPORT) { line(PIANO_WIDE) }

/** The piano's dense view: one row of narrow keys. */
internal val PianoDenseIcon: ImageVector = vectorArt("piano-dense", GLYPH_VIEWPORT) { line(PIANO_DENSE) }

/** The piano's two-rows view: one row of keys above another. */
internal val PianoTwoRowsIcon: ImageVector = vectorArt("piano-two-rows", GLYPH_VIEWPORT) { line(PIANO_TWO_ROWS) }

/** A line of [d] in the ink, round-capped and round-joined. */
private fun ImageVector.Builder.line(d: String) {
    addPath(
        addPathNodes(d),
        stroke = InkBrush,
        strokeLineWidth = GLYPH_STROKE,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    )
}

/** An art of [viewport] units square, built by [build] (an ImageVector, or a [PreparedArt] for a draw cache). */
internal fun vectorArt(name: String, viewport: Float, build: ImageVector.Builder.() -> Unit): ImageVector =
    vectorArt(name, viewport, viewport, build)

/** An art of [viewportWidth] by [viewportHeight] units, built by [build]. */
internal fun vectorArt(name: String, viewportWidth: Float, viewportHeight: Float, build: ImageVector.Builder.() -> Unit): ImageVector =
    ImageVector
        .Builder(
            name = name,
            defaultWidth = viewportWidth.dp,
            defaultHeight = viewportHeight.dp,
            viewportWidth = viewportWidth,
            viewportHeight = viewportHeight,
        ).apply(build)
        .build()

/** A filled path of [d] in [brush] at [alpha], filled by [fillType] (even-odd where a shape's holes need it). */
internal fun ImageVector.Builder.filled(d: String, brush: Brush, alpha: Float = 1f, fillType: PathFillType = PathFillType.NonZero) {
    addPath(addPathNodes(d), pathFillType = fillType, fill = brush, fillAlpha = alpha)
}

/** A path of [d] stroked in [brush] at [alpha], [width] wide with round joins. */
internal fun ImageVector.Builder.stroked(d: String, width: Float, cap: StrokeCap, brush: Brush, alpha: Float = 1f) {
    addPath(
        addPathNodes(d),
        stroke = brush,
        strokeAlpha = alpha,
        strokeLineWidth = width,
        strokeLineCap = cap,
        strokeLineJoin = StrokeJoin.Round,
    )
}

/** An art's paths made once, for [drawArt]: its viewport, and each path with its fill and stroke brushes and its stroke style. */
internal class PreparedArt(
    val viewportWidth: Float,
    val viewportHeight: Float,
    val nodes: List<VectorPath>,
    val paths: List<Path>,
    val strokes: List<Stroke>,
)

/** This art's paths, converted here, in a draw cache, rather than in each draw. */
internal fun ImageVector.prepared(): PreparedArt {
    val nodes = root.filterIsInstance<VectorPath>()
    return PreparedArt(
        viewportWidth = viewportWidth,
        viewportHeight = viewportHeight,
        nodes = nodes,
        paths = nodes.map { node -> node.pathData.toPath().apply { fillType = node.pathFillType } },
        strokes =
            nodes.map { node ->
                Stroke(width = node.strokeLineWidth, miter = node.strokeLineMiter, cap = node.strokeLineCap, join = node.strokeLineJoin)
            },
    )
}

/** [art] drawn [width] px wide at [topLeft] in its own colours, its height by its aspect; [mirrored] flips it left to right. */
internal fun DrawScope.drawArt(art: PreparedArt, topLeft: Offset, width: Float, mirrored: Boolean = false) {
    val factor = width / art.viewportWidth
    val flip = if (mirrored) -1f else 1f
    val left = if (mirrored) topLeft.x + width else topLeft.x
    withTransform({
        translate(left, topLeft.y)
        scale(flip * factor, factor, pivot = Offset.Zero)
    }) {
        for (i in art.paths.indices) {
            val node = art.nodes[i]
            node.fill?.let { drawPath(art.paths[i], it, alpha = node.fillAlpha) }
            node.stroke?.let { drawPath(art.paths[i], it, alpha = node.strokeAlpha, style = art.strokes[i]) }
        }
    }
}
