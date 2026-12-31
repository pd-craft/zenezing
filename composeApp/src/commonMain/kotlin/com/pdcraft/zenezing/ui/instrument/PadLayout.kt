package com.pdcraft.zenezing.ui.instrument

import com.pdcraft.zenezing.domain.touch.GridHitTest
import com.pdcraft.zenezing.domain.touch.HitStrength
import com.pdcraft.zenezing.domain.touch.PadConfig
import com.pdcraft.zenezing.domain.touch.PadIndex
import com.pdcraft.zenezing.domain.touch.PadLayoutMode
import com.pdcraft.zenezing.domain.touch.PadTiling
import com.pdcraft.zenezing.domain.touch.TouchField
import com.pdcraft.zenezing.ui.markers.gridLineMarker
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sqrt

private const val HALF = 0.5f

/** A regular hexagon's straight side, half of it, over its circumradius (the [PadLayout.hexShoulder] of an unstretched honeycomb). */
private const val REGULAR_HEX_SHOULDER = 0.5f

/**
 * Pad geometry of the pad canvas for one canvas size and layout, in canvas pixels: each pad is a [padWidth] × [padHeight] cell less
 * the gap, centred on its centre, outlined by its layout's [PadTiling]. Drawing and the hit test both read it; made once per size or
 * layout change, its per-hit functions allocate nothing. A hexagon's straight sides reach [hexShoulder] of its half extent across its
 * lines from its centre. As a [TouchField] each pad is a key of its own number.
 */
@Suppress("LongParameterList") // Flat arrays and scalars: the per-hit reads allocate nothing.
internal class PadLayout internal constructor(
    val width: Float,
    val height: Float,
    val padWidth: Float,
    val padHeight: Float,
    private val centreX: FloatArray,
    private val centreY: FloatArray,
    val hexShoulder: Float = REGULAR_HEX_SHOULDER,
) : TouchField {
    val padCount: Int get() = centreX.size

    fun centreX(pad: Int): Float = centreX[pad]

    fun centreY(pad: Int): Float = centreY[pad]

    override fun keyAt(x: Float, y: Float): Int = GridHitTest.padAt(x, y, width, height, centreX, centreY).value

    override fun padOf(key: Int): PadIndex = PadIndex(key)

    /** A pad is the loudest at its top: 0 = its top, 1 = its bottom; above or below the pad counts as that edge. */
    override fun heightAt(key: Int, y: Float): Float =
        HitStrength.padHeightFraction(y = y, padTop = centreY[key] - padHeight / 2f, padSide = padHeight)
}

/**
 * The pad layout of [mode] on a [width] × [height] canvas with [gap] pixels between neighbouring pads (half of it at the edge).
 * Rectangular layouts fill the square the 3 × 3 grid fills, centred: the canvas's smaller side, capped when [maxPadSide] is finite so a
 * 3 × 3 pad is at most [maxPadSide], split into rows × columns cells. Hexagonal ones fill the whole canvas with a honeycomb whose
 * hexagons are the cells the hit test gives its centres (nearest centre wins), so what is drawn is what plays.
 */
internal fun padLayout(
    width: Float,
    height: Float,
    gap: Float,
    mode: PadLayoutMode = PadLayoutMode.Grid3x3,
    maxPadSide: Float = Float.POSITIVE_INFINITY,
): PadLayout {
    val gridCells = maxOf(PadConfig.ROWS, PadConfig.COLUMNS)
    val square = if (maxPadSide.isFinite()) min(min(width, height), (maxPadSide + gap) * gridCells) else min(width, height)
    return when (mode.tiling) {
        PadTiling.Rect -> rectLayout(width, height, gap, mode, square)
        PadTiling.HexPointy, PadTiling.HexFlat -> hexLayout(width, height, gap, mode)
        PadTiling.Keys -> error("ZENEZING pads: ${mode.name} has piano keys, no pads to lay out")
    }
}

private fun rectLayout(width: Float, height: Float, gap: Float, mode: PadLayoutMode, square: Float): PadLayout {
    val columns = mode.lines.first()
    val rows = mode.lines.size
    val cellWidth = square / columns
    val cellHeight = square / rows
    val left = (width - square) / 2f
    val top = (height - square) / 2f
    return PadLayout(
        width = width,
        height = height,
        padWidth = (cellWidth - gap).coerceAtLeast(0f),
        padHeight = (cellHeight - gap).coerceAtLeast(0f),
        centreX = FloatArray(mode.padCount) { left + (mode.slotOf(it) + HALF) * cellWidth },
        centreY = FloatArray(mode.padCount) { top + (mode.lineOf(it) + HALF) * cellHeight },
    )
}

// "Along" runs along a line (x for the rows of pointy-top hexagons, y for the columns of flat-top ones), "across" from line to line;
// a shorter line is centred on the longest. With centres [along] apart in a line and lines [step] apart (the next line half a cell
// on), the nearest-centre cell is a hexagon: straight sides half-way to the line's neighbours, its ends on the bisectors of the
// next line's centres, [reach] from the centre. The longest line fills the along side; [step] solves "the lines fill the across side"
// (2 × reach + (lines − 1) × step = across side, the larger root). Past 2 × across / (lines + 1) the straight sides would vanish, so
// [along] stops there and the lines are centred. The gap moves every side in by half of it.
private fun hexLayout(width: Float, height: Float, gap: Float, mode: PadLayoutMode): PadLayout {
    val longest = mode.lines.max()
    val lineCount = mode.lines.size
    val pointy = mode.tiling == PadTiling.HexPointy
    val alongSide = if (pointy) width else height
    val acrossSide = if (pointy) height else width
    val along = min(alongSide / longest, 2f * acrossSide / (lineCount + 1))
    val step = (acrossSide + sqrt((acrossSide * acrossSide - lineCount * along * along).coerceAtLeast(0f))) / (2f * lineCount)
    val reach = (acrossSide - (lineCount - 1) * step) / 2f
    val alongStart = (alongSide - longest * along) / 2f
    val alongAt =
        FloatArray(mode.padCount) {
            alongStart + (longest - mode.lines[mode.lineOf(it)]) * along / 2f + (mode.slotOf(it) + HALF) * along
        }
    val acrossAt = FloatArray(mode.padCount) { reach + mode.lineOf(it) * step }
    // An end side lies on (along / 2) · a + step · c = reach · step; half the gap moves it in by its normal's length.
    val endSide = reach * step - gap / 2f * hypot(along / 2f, step)
    val halfAlong = ((along - gap) / 2f).coerceAtLeast(0f)
    // No step on a canvas of no size (the first frame, before its layout pass): 0 / 0 would hand a NaN to the pad's gradient.
    val reachInside = if (step > 0f) (endSide / step).coerceAtLeast(0f) else 0f
    val shoulder = ((endSide - along / 2f * halfAlong) / step).coerceIn(0f, reachInside)
    val alongSize = 2f * halfAlong
    val acrossSize = 2f * reachInside
    return PadLayout(
        width = width,
        height = height,
        padWidth = if (pointy) alongSize else acrossSize,
        padHeight = if (pointy) acrossSize else alongSize,
        centreX = if (pointy) alongAt else acrossAt,
        centreY = if (pointy) acrossAt else alongAt,
        hexShoulder = if (reachInside > 0f) shoulder / reachInside else REGULAR_HEX_SHOULDER,
    )
}

/**
 * Formats the `ZENEZING ui: grid` diagnostic line for [layout] placed at ([screenX], [screenY]); `side` is the pad's smaller dimension (the
 * square pad's side on the 3 × 3 grid, the layout the take tools read).
 */
internal fun gridMarker(screenX: Float, screenY: Float, layout: PadLayout): String =
    gridLineMarker(
        screenX,
        screenY,
        width = layout.width,
        height = layout.height,
        side = min(layout.padWidth, layout.padHeight),
        count = layout.padCount,
        x = layout::centreX,
        y = layout::centreY,
    )
