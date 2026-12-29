package com.pdcraft.zenezing.ui.instrument

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Density
import com.pdcraft.zenezing.domain.festive.FestiveRules
import com.pdcraft.zenezing.domain.festive.GarlandChase
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import com.pdcraft.zenezing.domain.settings.AnimationRate
import com.pdcraft.zenezing.domain.time.nanosToMillis
import com.pdcraft.zenezing.domain.touch.PadLayoutMode
import com.pdcraft.zenezing.domain.touch.PadTiling
import com.pdcraft.zenezing.ui.theme.AppTheme
import com.pdcraft.zenezing.ui.theme.GarlandLook
import com.pdcraft.zenezing.ui.theme.IcicleLook

private const val HALF = 0.5f

// The hit flash's one clock in its PadHitFrames.
private const val FLASH_CLOCK = 0

// drawGarland's flashed bulb when no flash runs.
private const val NO_BULB = -1

/** One bulb: its point on its arc (px, the wire line at y = 0) and its slot, which picks its colour (the same order on every arc). */
internal data class GarlandBulb(val x: Float, val y: Float, val slot: Int)

/** The garland's paths for one pad layout, built once per size: the wire through the arcs with its stroke, the bulbs and the anchors' x. */
internal class GarlandPaths(
    val look: GarlandLook,
    val wire: Path,
    val wireStroke: Stroke,
    val bulbs: List<GarlandBulb>,
    val anchorsX: FloatArray,
)

/** The quadratic's control y of an arc: twice the sag, so the apex sits at the sag. */
internal fun garlandControlY(sagPx: Float): Float = 2f * sagPx

/** The y of an arc at [t] (0 at its start, 1 at its end) below the wire line y = 0: 0 at both ends, [sagPx] at the apex. */
internal fun garlandArcY(t: Float, sagPx: Float): Float = 2f * t * (1f - t) * garlandControlY(sagPx)

/** The anchors of [columns] arcs, one arc per pad column: the first at [centreX0] - [dx] / 2, then [dx] apart. */
internal fun garlandAnchorsX(centreX0: Float, dx: Float, columns: Int): FloatArray =
    FloatArray(columns + 1) { k -> centreX0 - dx / 2f + k * dx }

/** [bulbsPerArc] bulbs evenly along each arc between neighbouring anchors. */
internal fun garlandBulbs(anchors: FloatArray, sagPx: Float, bulbsPerArc: Int): List<GarlandBulb> {
    val bulbs = ArrayList<GarlandBulb>()
    for (arc in 0 until anchors.size - 1) {
        val x0 = anchors[arc]
        val x1 = anchors[arc + 1]
        val controlX = (x0 + x1) / 2f
        for (slot in 0 until bulbsPerArc) {
            val t = (slot + HALF) / bulbsPerArc
            val x = (1f - t) * (1f - t) * x0 + 2f * t * (1f - t) * controlX + t * t * x1
            bulbs += GarlandBulb(x, garlandArcY(t, sagPx), slot)
        }
    }
    return bulbs
}

/**
 * The festive overlay over the pads: the bottom icicle line hung [GarlandLook.above] over the top pad row and, on a rectangular layout,
 * the garland arcs under it. Draws only, with no pointer input, so the pads under it still play. The lit state and the chase are read
 * in the draw phase: a change of the lit state or a chase step redraws it. The bulbs light when a snow run starts ([snowRun] counts
 * runs) and go out [GarlandChase.LIT_MS] later. A new [celebration] runs the chase on the arcs ([GarlandChase]). Each new [hits]
 * count flashes the bulb [FestiveRules.garlandBulb] picks from [hitTotal] for the pad flash's length, unless the chase or the snow
 * run's light shows.
 */
// One input each (layout, icicles, garland, snow run, celebration, hits, hit total, rate): a holder would group unrelated inputs.
@Suppress("LongParameterList")
@Composable
internal fun PadsOverlay(
    mode: PadLayoutMode,
    icicles: IcicleLook?,
    garland: GarlandLook?,
    snowRun: () -> Int,
    celebration: Int,
    hits: () -> Int,
    hitTotal: HitTotal,
    animationRate: AnimationRate,
    modifier: Modifier = Modifier,
) {
    val geometry = AppTheme.values.pad
    val flashMs = AppTheme.values.motion.padFlashMs
    // Internal state: the chase's time since the celebration, read in the draw phase. The arcs exist on a rectangular layout only, so
    // the chase runs only then: no frames for a layout without them.
    val drawnGarland = garland?.takeIf { mode.tiling == PadTiling.Rect }
    val pace = rememberGridPace(animationRate)
    val chaseMs = remember { mutableIntStateOf(GarlandChase.TOTAL_MS) }
    // Internal state: whether the bulbs are lit, set by a snow run's start and cleared after its delay; read in the draw phase only.
    val lit = remember { mutableStateOf(false) }
    // The snow run last lit: the run showing when the overlay first composes counts as lit already, so a recomposition lights nothing.
    val run = snowRun()
    val litRun = remember { IntArray(1).also { it[0] = run } }
    LaunchedEffect(run) {
        if (run <= litRun[0]) return@LaunchedEffect
        litRun[0] = run
        if (drawnGarland == null) return@LaunchedEffect
        lit.value = true
        delay(GarlandChase.LIT_MS.toLong())
        lit.value = false
    }
    // The celebration last ridden: the one showing when the overlay first composes counts as ridden, so a recomposition starts no chase.
    val ridden = remember { IntArray(1).also { it[0] = celebration } }
    LaunchedEffect(celebration) {
        if (celebration <= ridden[0]) return@LaunchedEffect
        ridden[0] = celebration
        if (drawnGarland != null) runChase(chaseMs, pace)
    }
    // Internal state: the hit flash's clock; its draw reads the clock and the hit total.
    val flashClock = rememberHitFlash(hits, listens = drawnGarland != null, flashMs, animationRate)
    // Its own offscreen layer: a pad-effect frame composites its cached texture, and a chase step re-renders only this layer.
    Box(
        modifier.graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen).drawWithCache {
            // The same padLayout call as PadCanvas (PadCanvas.kt, its layout remember), on this overlay's size, which is the pad canvas's.
            val layout =
                padLayout(
                    width = size.width,
                    height = size.height,
                    gap = geometry.gap.toPx(),
                    mode = mode,
                    maxPadSide = geometry.maxPadSide.toPx(),
                )
            val groundPx = layout.centreY(0) - layout.padHeight / 2f - (garland?.above?.toPx() ?: 0f)
            val iciclePaths = icicles?.let { icicleLinePaths(it, size.width) }
            val garlandPaths = drawnGarland?.let { buildGarland(layout, mode.lines.first(), it) }
            onDrawBehind {
                translate(top = groundPx) {
                    iciclePaths?.let { drawIciclePaths(it) }
                    garlandPaths?.let {
                        val flashing = flashClock.msSinceHit(FLASH_CLOCK) < flashMs
                        val flashBulb = if (flashing) FestiveRules.garlandBulb(hitTotal.total(), it.bulbs.size) else NO_BULB
                        drawGarland(it, lit.value, chaseMs.intValue, flashBulb)
                    }
                }
            }
        },
    )
}

// A hit flash's clock for [hits], each lasting [flashMs], stepped at [animationRate] by the pad canvas's frame loop with no pad shapes:
// frames only while a flash runs. Only while it [listens] (a drawn garland) do hits start one, so no frames for a layout without arcs.
// The count is read in a snapshot flow, not in composition: a hit starts a flash without recomposing the overlay.
@Composable
private fun rememberHitFlash(hits: () -> Int, listens: Boolean, flashMs: Int, animationRate: AnimationRate): PadHitFrames {
    val pace = rememberGridPace(animationRate)
    val clock = remember { PadHitFrames(1) }
    val scope = rememberCoroutineScope()
    val loop = remember { PadFrameLoop(scope, clock, mutableStateOf(PadShapeFrames(0)), pace) }
    if (listens) {
        LaunchedEffect(hits, flashMs) {
            snapshotFlow(hits).drop(1).collect {
                clock.hit(FLASH_CLOCK, flashMs)
                loop.wake()
            }
        }
    }
    return clock
}

// The chase's frames: grid steps from its first until its total has passed, each writing the time since the celebration.
private suspend fun runChase(chaseMs: MutableIntState, pace: State<GridPace>) {
    val startNs = nextGridStep(NO_FRAME, pace.value)
    var nowNs = startNs
    var elapsedMs = 0
    chaseMs.intValue = elapsedMs
    while (GarlandChase.running(elapsedMs)) {
        nowNs = nextGridStep(nowNs, pace.value)
        elapsedMs = nanosToMillis(nowNs - startNs).toInt()
        chaseMs.intValue = elapsedMs
    }
}

// The arcs of [columns] pad columns of [layout], from the first column's left edge across the whole row.
private fun Density.buildGarland(layout: PadLayout, columns: Int, look: GarlandLook): GarlandPaths {
    val sagPx = look.sag.toPx()
    val anchors = garlandAnchorsX(layout.centreX(0), layout.centreX(1) - layout.centreX(0), columns)
    val wire = Path()
    wire.moveTo(anchors[0], 0f)
    for (arc in 1 until anchors.size) {
        wire.quadraticTo((anchors[arc - 1] + anchors[arc]) / 2f, garlandControlY(sagPx), anchors[arc], 0f)
    }
    return GarlandPaths(look, wire, Stroke(width = look.wireWidth.toPx()), garlandBulbs(anchors, sagPx, look.bulbsPerArc), anchors)
}

// The wire, a glow under each bulb when on, the bulbs (dim while off) and a dot at each anchor. While the chase runs ([chaseMs] below
// its total) the bulbs follow it and neither [lit] nor [flashBulb] (a hit's flash, or NO_BULB) is read; while [lit] every bulb is on.
internal fun DrawScope.drawGarland(paths: GarlandPaths, lit: Boolean, chaseMs: Int, flashBulb: Int) {
    val look = paths.look
    val radiusXPx = look.bulbRadiusX.toPx()
    val radiusYPx = look.bulbRadiusY.toPx()
    val chasing = GarlandChase.running(chaseMs)
    drawPath(paths.wire, color = look.wire, style = paths.wireStroke)
    // An index loop: a for-in over the bulbs allocates an iterator on every frame of the chase.
    for (i in paths.bulbs.indices) {
        val bulb = paths.bulbs[i]
        val colour = look.lights[bulb.slot % look.lights.size]
        val on = if (chasing) GarlandChase.lit(i, paths.bulbs.size, chaseMs) else lit || i == flashBulb
        if (on) drawCircle(colour, look.glowRadius.toPx(), Offset(bulb.x, bulb.y + radiusYPx), alpha = look.litGlowAlpha)
        drawOval(
            colour,
            topLeft = Offset(bulb.x - radiusXPx, bulb.y),
            size = Size(2f * radiusXPx, 2f * radiusYPx),
            alpha = if (on) 1f else look.dimBulbAlpha,
        )
    }
    for (x in paths.anchorsX) drawCircle(look.anchor, look.anchorRadius.toPx(), Offset(x, 0f))
}
