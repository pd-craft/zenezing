package com.pdcraft.zenezing.ui.instrument

import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.festive.FestiveRules
import com.pdcraft.zenezing.domain.festive.NoPadShape
import com.pdcraft.zenezing.domain.festive.PadShapeStyle
import com.pdcraft.zenezing.domain.gesture.GestureSpan
import com.pdcraft.zenezing.domain.gesture.SlideEffect
import com.pdcraft.zenezing.domain.pitch.NO_MIDI
import com.pdcraft.zenezing.domain.pitch.PadNoteRole
import com.pdcraft.zenezing.domain.pitch.noteName
import com.pdcraft.zenezing.domain.pitch.padNoteRole
import com.pdcraft.zenezing.domain.settings.AnimationRate
import com.pdcraft.zenezing.domain.settings.Settings
import com.pdcraft.zenezing.domain.touch.HitStrength
import com.pdcraft.zenezing.domain.touch.PadConfig
import com.pdcraft.zenezing.domain.touch.PadIndex
import com.pdcraft.zenezing.domain.touch.PadLayoutMode
import com.pdcraft.zenezing.ui.markers.UiLineWriter
import com.pdcraft.zenezing.ui.markers.UiLog
import com.pdcraft.zenezing.ui.theme.AppColors
import com.pdcraft.zenezing.ui.theme.AppPadGeometry
import com.pdcraft.zenezing.ui.theme.AppTheme

/** The flash progress of a pad at rest (0 = just hit). */
private const val FLASH_DONE = 1f

// The C glow's bands, each across the rim both ways: enough that the falloff shows no step.
private const val ROOT_GLOW_BANDS = 6

internal val FULL_VELOCITY_RANGE =
    VelocityRangeProvider {
        HitStrength.packVelocityRange(HitStrength.MIN, HitStrength.MAX) or
            HitStrength.packLayerStarts(Settings.DEFAULT_MEDIUM_FROM, Settings.DEFAULT_LOUD_FROM)
    }

internal val DEFAULT_VOLUME_RANGE = VolumeRangeProvider { ParameterCatalogue.defaultHitVolumeDb }

/** No gesture listener: the canvas only plays. */
internal object NoGestures : GestureListener {
    override fun onGestureStart(pointerId: Long, xDp: Float, yDp: Float) = Unit

    override fun onGestureMove(pointerId: Long, xDp: Float, yDp: Float) = Unit

    override fun onGestureEnd(pointerId: Long, xDp: Float, yDp: Float) = Unit
}

internal val NO_GESTURE: () -> GestureView? = { null }

/** Hits per pad so far and since the last celebration, read in draw and after a played hit (the screen root's view of the hit counter). */
internal interface PadHitCounts {
    fun count(pad: PadIndex): Int

    fun sinceCelebration(pad: PadIndex): Int
}

private object NoHitCounts : PadHitCounts {
    override fun count(pad: PadIndex): Int = 0

    override fun sinceCelebration(pad: PadIndex): Int = 0
}

/**
 * The pad canvas: the pads of [mode], drawn and hit through one [PadLayout]. Each pad's face shows its note's role in [padNotes] (one per
 * pad, [NO_MIDI] = unpitched) and, when [showNoteLabels], its note name. Each new finger down runs hit test → strength → [onPadDown]; a
 * played hit flashes a ring of the pad's outline, wider for a stronger hit. A hit's finger then slides: its moves and every lift go to
 * [gestures]; while [gesture] is live the [slideEffect] is drawn: a thin crosshair at its hit point and a trail to its travel, full
 * at [gestureSpan], or dots along the finger's path that fly apart and fade ([gesture] is read on the touch path and on grid steps,
 * never in draw). A theme with a pad skin skins each pad by its pitch class, and its [shapeStyle] shapes the pads (a glowing form, an
 * outline that springs into the form, or a rest outline that turns into the form with the hits since the last celebration); one with a
 * hit effect adds to every played hit a halo, fainter as the pad's [hitCounts] rise, and sparkles by its strength (unless [sparkles] is
 * off). Every hit effect, shape motion and the gesture overlay step on the animation grid at [animationRate]; a hit's effect starts on
 * the next step. Reads no store. [uiLog] (debug and measure builds) gets the grid line; [traceFlash] (the trace on) gets
 * each played hit's first drawn flash frame.
 */
@Suppress("CyclomaticComplexMethod", "LongMethod", "LoopWithTooManyJumpStatements", "LongParameterList")
// Per-frame drawWithCache kept inline with flat continue guards to avoid allocations and deep nesting; the parameters are the
// canvas's slot values from the screen root.
@Composable
internal fun PadCanvas(
    onPadDown: PadDownListener,
    traceFlash: FlashFrameWriter?,
    uiLog: UiLog?,
    mode: PadLayoutMode,
    padNotes: List<Int>,
    showNoteLabels: Boolean,
    sparkles: Boolean,
    modifier: Modifier = Modifier,
    velocityRange: VelocityRangeProvider = FULL_VELOCITY_RANGE,
    volumeRange: VolumeRangeProvider = DEFAULT_VOLUME_RANGE,
    gestures: GestureListener = NoGestures,
    gesture: () -> GestureView? = NO_GESTURE,
    gestureSpan: GestureSpan = GestureSpan.DEFAULT,
    hitCounts: PadHitCounts = NoHitCounts,
    shapeStyle: PadShapeStyle = NoPadShape,
    animationRate: AnimationRate = AnimationRate.DEFAULT,
    slideEffect: SlideEffect = SlideEffect.DEFAULT,
) {
    val theme = AppTheme.values
    val padSkin = theme.padSkin
    val hitEffect = theme.hitEffect
    val colors = theme.colors
    val geometry = theme.pad
    var size by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    val gapPx = with(density) { geometry.gap.toPx() }
    val maxPadSidePx = with(density) { geometry.maxPadSide.toPx() }
    val layout =
        remember(size, gapPx, maxPadSidePx, mode) {
            padLayout(width = size.width.toFloat(), height = size.height.toFloat(), gap = gapPx, mode = mode, maxPadSide = maxPadSidePx)
        }
    val cornerPx = with(density) { geometry.cornerRadius.toPx() }
    // Each pad's outline, shared by the pads' layer and the flash rings.
    val outlines =
        remember(layout, cornerPx) {
            val contour = PadContours.of(mode.tiling, cornerPx, layout.hexShoulder)
            Array(layout.padCount) { pad ->
                Path().also { contour.addTo(it, layout.centreX(pad), layout.centreY(pad), layout.padWidth, layout.padHeight) }
            }
        }
    val textMeasurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall
    // The note names, shared by the pads' layer and a moving pad drawn over it.
    val labels =
        remember(textMeasurer, labelStyle, padNotes, showNoteLabels, layout) {
            Array<TextLayoutResult?>(layout.padCount) { pad ->
                val midi = padNotes.getOrElse(pad) { NO_MIDI }
                if (showNoteLabels && midi != NO_MIDI) textMeasurer.measure(noteName(midi), labelStyle) else null
            }
        }
    val rims = drawsRims(mode)
    // Each pad's skin by its pitch class, made with the layout; none without a pad skin.
    val skins =
        remember(layout, padSkin, padNotes) {
            padSkin?.let { look ->
                Array(layout.padCount) { pad ->
                    val midi = padNotes.getOrElse(pad) { NO_MIDI }
                    padSkinPaint(
                        look,
                        pad,
                        midi,
                        root = padNoteRole(midi) == PadNoteRole.Root,
                        centreX = layout.centreX(pad),
                        centreY = layout.centreY(pad),
                        width = layout.padWidth,
                        height = layout.padHeight,
                    )
                }
            }
        }
    // Internal state: the fingers down, and per pad its last hit's effect (its hit clock, ends by itself) and the strength it shows,
    // and its sparkle burst (its own clock, as a running burst plays to its end) with the strength and seed it was placed from. The hit
    // clock runs every other part: the flash ring over the first padFlashMs, the hit effect's halo over FestiveRules.HALO_MS and the pad
    // shape's envelope.
    // Per pad too, the pad shapes' frame clock (when its outline level last set off toward a new rest step, a celebration turning
    // every pad at once, so it cannot be the hit's clock; which pads move or hold), made again with the shapes. One frame loop steps
    // both on the animation grid.
    val pointers = remember { PointerTable(POINTER_SLOTS) }
    val hitFrames = remember { PadHitFrames(PadConfig.MAX_PAD_COUNT) }
    val frames = remember(layout, padNotes, shapeStyle, padSkin != null) { PadShapeFrames(PadConfig.MAX_PAD_COUNT) }
    val currentFrames = rememberUpdatedState(frames)
    val currentPace = rememberGridPace(animationRate)
    val scope = rememberCoroutineScope()
    val frameLoop = remember { PadFrameLoop(scope, hitFrames, currentFrames, currentPace) }
    val slide = rememberSlideOverlay(slideEffect, gesture, animationRate)
    val clocks =
        remember(frames) {
            object : PadShapeClocks {
                override fun msSinceHit(pad: Int): Float = hitFrames.msSinceHit(pad)

                override fun msSinceTurn(pad: Int): Float = frames.msSinceTurn(pad)
            }
        }
    // The pad shapes, with a pad skin only. The moving pads are left out of the pads' layer and drawn over it; held ones stay in it at
    // their held outline. Internal animation state, reset with the shapes.
    val shapes =
        remember(layout, outlines, padNotes, shapeStyle, padSkin != null, cornerPx, clocks) {
            if (padSkin == null || shapeStyle == NoPadShape) {
                null
            } else {
                PadShapes(layout, padNotes, outlines, cornerPx, shapeStyle, hitCounts, clocks)
            }
        }
    val flashStrength = remember { IntArray(PadConfig.MAX_PAD_COUNT) }
    val sparkleStrength = remember { IntArray(PadConfig.MAX_PAD_COUNT) }
    val sparkleSeeds = remember { IntArray(PadConfig.MAX_PAD_COUNT) }
    val flashMs = theme.motion.padFlashMs
    // Read on the touch path: a sparkles change does not restart it.
    val effectMs = rememberUpdatedState(FestiveRules.hitEffectMs(flashMs, hitEffect != null || shapes != null, shapeStyle.longestMs))
    val burstMs = rememberUpdatedState(FestiveRules.burstMs(hitEffect != null, sparkles))
    val gridLine = remember(uiLog) { uiLog?.let(::UiLineWriter) }
    val flashTrace = remember(traceFlash) { traceFlash?.let(::FlashFrameTrace) }
    val flashFrames = remember(flashTrace) { flashTrace?.let(::nextFrameTimes) }
    if (flashFrames != null) DisposableEffect(flashFrames) { onDispose { flashFrames.cancel() } }
    // After a hit's note: the flash's coroutine may allocate. The keys leave out what changes only together with one of them.
    val onPlayed =
        remember(layout, flashTrace, shapes) {
            PlayedHitListener { key, pad, strength, eventTimeNanos ->
                if (flashTrace != null && flashFrames != null) {
                    flashTrace.hit(pad, eventTimeNanos)
                    flashFrames.request()
                }
                flashStrength[key] = strength
                // A burst only when none runs on the pad; the touch time places its sparkles.
                if (burstMs.value > 0 && hitFrames.sparkle(key, burstMs.value)) {
                    sparkleStrength[key] = strength
                    sparkleSeeds[key] = eventTimeNanos.toInt()
                }
                if (shapes != null) {
                    // Before the clocks restart: the hit and every pad it turns (the form, a celebration's return) go on
                    // from where they are; every other pad's clock runs on.
                    val turned = shapes.hit(key, hitCounts)
                    for (other in 0 until layout.padCount) {
                        if (turned and (1L shl other) == 0L) continue
                        frames.turn(other, shapes.timeline.turnHoldMs(other), shapes.timeline.turnMs(other))
                    }
                    val popMs = shapes.timeline.popMs(key)
                    if (popMs > 0f) frames.pop(key, popMs)
                }
                hitFrames.hit(key, effectMs.value)
                frameLoop.wake()
            }
        }
    val downs =
        remember(layout, onPadDown, velocityRange, volumeRange, onPlayed) {
            PadDowns(layout, pointers, onPadDown, velocityRange, volumeRange, onPlayed)
        }
    val placement =
        if (gridLine == null) {
            Modifier
        } else {
            Modifier.onGloballyPositioned {
                val at = it.positionOnScreen()
                gridLine.write(gridMarker(at.x, at.y, layout))
            }
        }
    Spacer(
        modifier
            .onSizeChanged { size = it }
            .then(placement)
            .padTouch(downs, layout, pointers, gestures, gesture, slide.trail)
            .drawWithCache {
                // Reading the flashes and the gesture here redraws only this layer; the pads below stay in their layer.
                val ring = Stroke(geometry.flashWidth.toPx())
                val ringSpread = geometry.flashSpread
                val glow =
                    geometry.flashGlow?.let {
                        RingGlow(Stroke(it.nearWidth.toPx()), it.nearAlpha, Stroke(it.farWidth.toPx()), it.farAlpha)
                    }
                val rim = Stroke(geometry.rimWidth.toPx())
                val rootRim = Stroke(geometry.rootRimWidth.toPx())
                val rootGlow = rootGlow(geometry)
                val labelBelowCentre = geometry.labelBelowCentre
                val slidePaint = SlidePaint(this, slideEffect, gestureSpan, geometry, colors)
                // The hit effect's paints, made with the layout; none without a hit effect.
                val hitPaint = hitEffect?.let { hitEffectPaint(it, layout) }
                onDrawWithContent {
                    drawContent()
                    drawSlideOverlay(slide, slidePaint)
                    // The moving pads first, over the layer that leaves them out, so every hit effect draws over them.
                    val movingPads = if (shapes != null) frames.movingPads() else 0L
                    val heldPads = if (shapes != null) frames.heldPads else 0L
                    if (shapes != null && skins != null && movingPads != 0L) {
                        for (pad in 0 until layout.padCount) {
                            if (movingPads and (1L shl pad) == 0L) continue
                            val outline = shapes.movingOutline(pad)
                            val root = padNoteRole(padNotes.getOrElse(pad) { NO_MIDI }) == PadNoteRole.Root
                            drawSkinnedPad(outline, skins[pad], rim = if (root) rootRim else if (rims) rim else null)
                            if (root) drawRootGlow(outline, skins[pad].rim, rootGlow)
                            labels[pad]?.let { drawPadLabel(it, layout, pad, skins[pad].label, labelBelowCentre) }
                        }
                    }
                    for (pad in 0 until layout.padCount) {
                        val centreX = layout.centreX(pad)
                        val centreY = layout.centreY(pad)
                        val elapsedMs = hitFrames.msSinceHit(pad)
                        if (padSkin != null && shapes != null) {
                            val glow = shapes.timeline.emblem(pad)
                            if (glow > 0f) drawPath(shapes.emblem(pad), padSkin.emblemColor, alpha = padSkin.emblemAlpha * glow)
                        }
                        if (hitPaint != null) {
                            drawHitEffect(
                                hitPaint,
                                pad,
                                centreX,
                                centreY,
                                hitMs = elapsedMs,
                                hitCounts = hitCounts,
                                sparkles = sparkles,
                                sparkleMs = hitFrames.msSinceSparkle(pad),
                                sparkleStrength = sparkleStrength[pad],
                                sparkleSeed = sparkleSeeds[pad],
                            )
                        }
                        val progress = elapsedMs / flashMs
                        if (progress >= FLASH_DONE) continue
                        val bit = 1L shl pad
                        // No ring on a moving outline: a new shape every step, it stuttered on fast hits.
                        if (movingPads and bit == 0L) {
                            val scale = 1f + ringSpread * flashStrength[pad] / HitStrength.MAX * progress
                            val outline = shapes?.outline(pad, moving = false, held = heldPads and bit != 0L) ?: outlines[pad]
                            withTransform({ scale(scaleX = scale, scaleY = scale, pivot = Offset(centreX, centreY)) }) {
                                drawFlashRing(outline, colors.padFlash, alpha = 1f - progress, ring, glow)
                            }
                        }
                        flashTrace?.drawn(PadIndex(pad))
                    }
                }
            }
            // The pads at rest in their own offscreen layer, drawn again only when size, layout, notes or labels change, and with the
            // festive shapes when a pad starts or stops moving or a rest outline changes.
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithCache {
                val rim = Stroke(geometry.rimWidth.toPx())
                val rootRim = Stroke(geometry.rootRimWidth.toPx())
                val rootGlow = rootGlow(geometry)
                val labelBelowCentre = geometry.labelBelowCentre
                val roles = Array(layout.padCount) { padNoteRole(padNotes.getOrElse(it) { NO_MIDI }) }
                onDrawBehind {
                    // Read in draw, not in the cache: a change redraws the layer and keeps its paints. The held pads change only
                    // with a rest outline or a moving pad, so a plain read.
                    val movingPads = if (shapes != null) frames.movingPads() else 0L
                    val heldPads = if (shapes != null) frames.heldPads else 0L
                    val _ = if (shapes != null) frames.turnSteps() else 0
                    for (pad in 0 until layout.padCount) {
                        if (movingPads and (1L shl pad) != 0L) continue
                        val outline = shapes?.restOutline(pad, held = heldPads and (1L shl pad) != 0L) ?: outlines[pad]
                        val role = roles[pad]
                        val root = role == PadNoteRole.Root
                        val rimStroke = if (root) rootRim else if (rims) rim else null
                        val skin = skins?.get(pad)
                        if (skin != null) {
                            drawSkinnedPad(outline, skin, rimStroke)
                        } else {
                            drawPath(outline, faceColor(role, colors))
                            if (rimStroke != null) drawPath(outline, rimColor(role, colors), style = rimStroke)
                        }
                        val label = labels[pad] ?: continue
                        drawPadLabel(label, layout, pad, skin?.label ?: colors.padLabel, labelBelowCentre)
                    }
                    // The C glows after every face, so no neighbour drawn later covers the part outside the rim.
                    for (pad in 0 until layout.padCount) {
                        if (movingPads and (1L shl pad) != 0L || roles[pad] != PadNoteRole.Root) continue
                        val outline = shapes?.restOutline(pad, held = heldPads and (1L shl pad) != 0L) ?: outlines[pad]
                        drawRootGlow(outline, skins?.get(pad)?.rim ?: rimColor(PadNoteRole.Root, colors), rootGlow)
                    }
                }
            },
    )
}

// A pad's note name, its centre [belowCentre] of the pad's height below the pad's centre.
private fun DrawScope.drawPadLabel(label: TextLayoutResult, layout: PadLayout, pad: Int, color: Color, belowCentre: Float) {
    val labelX = layout.centreX(pad) - label.size.width / 2f
    val labelY = layout.centreY(pad) + layout.padHeight * belowCentre - label.size.height / 2f
    drawText(label, color, topLeft = Offset(labelX, labelY))
}

// The 3 × 3 layouts keep their pads' rims; the others show their pads by face alone (owner's choice of look), except a C pad,
// whose rim and glow show on every layout.
private fun drawsRims(mode: PadLayoutMode): Boolean = mode.is3x3

// A C pad's glow as overlapping strokes along its outline, widths stepping evenly to twice the reach, each at its alpha from
// glowBandAlphas: the light falls off from the rim and fades to near nothing at the end.
private class RootGlow(val bands: Array<Stroke>, val alphas: FloatArray)

private fun Density.rootGlow(geometry: AppPadGeometry): RootGlow {
    // Its faint end may pass the canvas edge.
    val reachPx = minOf(geometry.rootGlowReach, geometry.gap * geometry.rootGlowGapShare).toPx()
    return RootGlow(
        Array(ROOT_GLOW_BANDS) { Stroke(2f * reachPx * (it + 1) / ROOT_GLOW_BANDS) },
        glowBandAlphas(geometry.rootGlowAlpha, ROOT_GLOW_BANDS),
    )
}

// A C pad's glory in its rim colour, as far out from the rim as in (a light growing weaker, not bands).
private fun DrawScope.drawRootGlow(outline: Path, color: Color, glow: RootGlow) {
    for (band in glow.bands.indices) drawPath(outline, color, alpha = glow.alphas[band], style = glow.bands[band])
}

private fun faceColor(role: PadNoteRole, colors: AppColors): Color =
    when (role) {
        PadNoteRole.Root -> colors.padRootFace
        PadNoteRole.Accidental -> colors.padAccidentalFace
        PadNoteRole.Natural, PadNoteRole.Unpitched -> colors.padFace
    }

private fun rimColor(role: PadNoteRole, colors: AppColors): Color =
    when (role) {
        PadNoteRole.Root -> colors.padRootRim
        PadNoteRole.Accidental -> colors.padAccidentalRim
        PadNoteRole.Natural, PadNoteRole.Unpitched -> colors.padRim
    }
