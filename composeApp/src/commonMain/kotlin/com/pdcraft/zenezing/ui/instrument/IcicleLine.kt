package com.pdcraft.zenezing.ui.instrument

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.pdcraft.zenezing.ui.theme.IcicleLook
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random

// The shape numbers of the design mockup's icicle line, in dp as the mockup draws them; the lengths are shares of the look's
// maxLength. One fixed seed: the bottom line hangs the same icicles.
private const val ICICLE_SEED = 1225
private const val HALF = 0.5f
private const val LEDGE_START_DP = 3.5f
private const val LEDGE_DIP_DP = -0.5f
private const val LEDGE_DIP_RANGE_DP = 1.5f
private const val LEDGE_END_DP = 1.5f
private const val LEDGE_END_RANGE_DP = 1.5f
private const val ICICLE_INSET_DP = 3f
private const val ICICLE_START_RANGE_DP = 6f
private const val ICICLE_STEP_MIN_DP = 5f
private const val ICICLE_STEP_RANGE_DP = 13f
private const val HALF_MIN_DP = 1.1f
private const val HALF_RANGE_DP = 0.9f
private const val HALF_EDGE_DP = 0.8f
private const val HALF_MAX_DP = HALF_MIN_DP + HALF_RANGE_DP + HALF_EDGE_DP
private const val BEND_RANGE_DP = 2.4f
private const val SHORT_BASE = 0.07f
private const val SHORT_EDGE = 0.14f
private const val LONG_CHANCE_BASE = 0.12f
private const val LONG_CHANCE_EDGE = 0.68f
private const val LONG_BASE = 0.07f
private const val LONG_RANGE = 0.29f
private const val LONG_EDGE = 0.64f
private const val LONG_CURVE_SHARE = 0.6f
private const val STREAK_START_DP = 1f
private const val STREAK_OFFSET_SHARE = 0.35f
private const val STREAK_BEND_SHARE = 0.6f
private const val STREAK_END_SHARE = 0.8f

/** One icicle: its top centre under the ledge, its half width at the top, its length, its bend, and whether it is long. */
internal data class Icicle(val xDp: Float, val halfWidthDp: Float, val lengthDp: Float, val bendDp: Float, val long: Boolean)

/** The icicles along a bar [widthDp] wide; edge icicles (within [edgeShare] of the width) run longer, up to [maxLengthDp]. */
internal fun icicleLayout(widthDp: Float, maxLengthDp: Float, edgeShare: Float, seed: Int): List<Icicle> {
    val random = Random(seed)
    val icicles = ArrayList<Icicle>()
    var xDp = ICICLE_INSET_DP + random.nextFloat() * ICICLE_START_RANGE_DP
    while (xDp < widthDp - ICICLE_INSET_DP) {
        val edge = max(0f, 1f - min(xDp, widthDp - xDp) / (widthDp * edgeShare))
        val long = random.nextFloat() < LONG_CHANCE_BASE + LONG_CHANCE_EDGE * edge
        val lengthShare =
            if (long) LONG_BASE + random.nextFloat() * (LONG_RANGE + LONG_EDGE * edge)
            else (SHORT_BASE + SHORT_EDGE * edge) * random.nextFloat()
        val halfWidthDp = HALF_MIN_DP + HALF_RANGE_DP * random.nextFloat() + if (long) HALF_EDGE_DP * edge else 0f
        val bendDp = if (long) (random.nextFloat() - HALF) * BEND_RANGE_DP else 0f
        val icicle = Icicle(xDp, halfWidthDp, lengthShare * maxLengthDp, bendDp, long)
        icicles += icicle
        // The next icicle starts at least both half widths on, so neighbours never overlap (the next one is at most HALF_MAX_DP wide).
        xDp += max(ICICLE_STEP_MIN_DP + ICICLE_STEP_RANGE_DP * random.nextFloat(), halfWidthDp + HALF_MAX_DP)
    }
    return icicles
}

/** One quadratic of the ledge's wavy top: its control and end points in dp from the bar's left edge. */
internal data class LedgeBump(val controlXDp: Float, val controlYDp: Float, val endXDp: Float, val endYDp: Float)

/** The ledge's bumps: [widthDp] / [bumpSpacingDp] of them, rounded, each with a seeded dip and top. */
internal fun ledgeBumps(widthDp: Float, bumpSpacingDp: Float, seed: Int): List<LedgeBump> {
    val random = Random(seed)
    val count = (widthDp / bumpSpacingDp).roundToInt()
    val stepDp = widthDp / count
    return List(count) { k ->
        LedgeBump(
            controlXDp = (k + HALF) * stepDp,
            controlYDp = LEDGE_DIP_DP + LEDGE_DIP_RANGE_DP * random.nextFloat(),
            endXDp = (k + 1) * stepDp,
            endYDp = LEDGE_END_DP + LEDGE_END_RANGE_DP * random.nextFloat(),
        )
    }
}

/** An icicle line's paths for one bar width, built once per size: the ledge and icicles (filled) and the streaks (stroked). */
internal class IciclePaths(val look: IcicleLook, val body: Path, val streaks: Path, val streakStroke: Stroke)

/** The icicle line of [look] across [widthPx], its ledge at the top edge: the ledge, then the icicles hanging from its lower edge. */
internal fun Density.icicleLinePaths(look: IcicleLook, widthPx: Float): IciclePaths {
    val ledgeBottomPx = look.ledgeHeight.toPx()
    val body = Path()
    val streaks = Path()
    body.moveTo(0f, LEDGE_START_DP.dp.toPx())
    for (bump in ledgeBumps(widthPx.toDp().value, look.bumpSpacing.value, ICICLE_SEED)) {
        body.quadraticTo(bump.controlXDp.dp.toPx(), bump.controlYDp.dp.toPx(), bump.endXDp.dp.toPx(), bump.endYDp.dp.toPx())
    }
    body.lineTo(widthPx, ledgeBottomPx)
    body.lineTo(0f, ledgeBottomPx)
    body.close()
    for (icicle in icicleLayout(widthPx.toDp().value, look.maxLength.value, look.edgeShare, ICICLE_SEED)) {
        if (icicle.long) addBentIcicle(body, streaks, icicle, ledgeBottomPx) else addTaper(body, icicle, ledgeBottomPx)
    }
    return IciclePaths(look, body, streaks, Stroke(width = look.streakWidth.toPx(), cap = StrokeCap.Round))
}

// A short icicle: a plain taper to a point.
private fun Density.addTaper(body: Path, icicle: Icicle, topPx: Float) {
    val xPx = icicle.xDp.dp.toPx()
    val halfPx = icicle.halfWidthDp.dp.toPx()
    body.moveTo(xPx - halfPx, topPx)
    body.lineTo(xPx + halfPx, topPx)
    body.lineTo(xPx, topPx + icicle.lengthDp.dp.toPx())
    body.close()
}

// A long icicle: both edges curve through one control point toward the bent tip, so it tapers, and a streak follows the curve.
private fun Density.addBentIcicle(body: Path, streaks: Path, icicle: Icicle, topPx: Float) {
    val xPx = icicle.xDp.dp.toPx()
    val halfPx = icicle.halfWidthDp.dp.toPx()
    val lengthPx = icicle.lengthDp.dp.toPx()
    val bendPx = icicle.bendDp.dp.toPx()
    val controlX = xPx + bendPx * HALF
    val controlY = topPx + lengthPx * LONG_CURVE_SHARE
    body.moveTo(xPx - halfPx, topPx)
    body.quadraticTo(controlX, controlY, xPx + bendPx, topPx + lengthPx)
    body.quadraticTo(controlX, controlY, xPx + halfPx, topPx)
    body.close()
    streaks.moveTo(xPx - halfPx * STREAK_OFFSET_SHARE, topPx + STREAK_START_DP.dp.toPx())
    streaks.quadraticTo(controlX, controlY, xPx + bendPx * STREAK_BEND_SHARE, topPx + lengthPx * STREAK_END_SHARE)
}

/** Draws an icicle line's paths: the ledge and icicles in the look's colour, the streaks over them. */
internal fun DrawScope.drawIciclePaths(paths: IciclePaths) {
    drawPath(paths.body, color = paths.look.color, alpha = paths.look.ledgeAlpha)
    drawPath(paths.streaks, color = paths.look.streak, alpha = paths.look.streakAlpha, style = paths.streakStroke)
}

/** The icicle line across the width of [modifier], [look]'s height. An overlay with no pointer input: what lies under it still plays. */
@Composable
internal fun IcicleLine(look: IcicleLook, modifier: Modifier = Modifier) {
    Box(
        // An offscreen layer: a frame that only animates the pads composites the line, not its icicle paths.
        modifier.fillMaxWidth().height(look.lineHeight).graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen).drawWithCache {
            val paths = icicleLinePaths(look, size.width)
            onDrawBehind { drawIciclePaths(paths) }
        },
    )
}
