package com.pdcraft.zenezing.ui.instrument

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Vertices
import androidx.compose.ui.graphics.colorspace.ColorSpace
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.drawscope.DrawContext
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.DrawStyle
import androidx.compose.ui.graphics.drawscope.DrawTransform
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.pdcraft.zenezing.domain.festive.FestiveRules
import com.pdcraft.zenezing.domain.festive.GarlandChase
import com.pdcraft.zenezing.domain.festive.HitEnvelope
import com.pdcraft.zenezing.domain.festive.PadForm
import com.pdcraft.zenezing.domain.festive.PadForms
import com.pdcraft.zenezing.domain.festive.PadShapeMode
import com.pdcraft.zenezing.domain.festive.PadShapeStyle
import com.pdcraft.zenezing.domain.festive.padShapeStyle
import com.pdcraft.zenezing.domain.settings.AnimationRate
import com.pdcraft.zenezing.domain.settings.ThemeMode
import com.pdcraft.zenezing.domain.time.AnimationGrid
import com.pdcraft.zenezing.domain.touch.HitStrength
import com.pdcraft.zenezing.domain.touch.PadIndex
import com.pdcraft.zenezing.ui.theme.WindowSizeClassBucket
import com.pdcraft.zenezing.ui.theme.themeValuesFor
import java.lang.management.ManagementFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * A frame of every festive effect (the hit effect's halo and sparkles, glowing form, snow and its step, sleigh, the garland's chase, its
 * all-lit end and its hit flash, and the icicle line), of the magic trail's step and dots, and of a moving pad shape with its frame
 * clock (no flash ring while it moves), beside a resting pad's glowing ring, allocates nothing, nor does a display frame's animation
 * grid check or a grid step of the hit clocks; JVM proxy for the phone.
 */
@Suppress("FunctionName")
class FestiveFrameAllocationTests {
    private val christmas = themeValuesFor(WindowSizeClassBucket.Compact, ThemeMode.Christmas)
    private val stage = christmas.stage!!
    private val padSkin = christmas.padSkin!!
    private val threads = ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean
    private val scope = CountingDrawScope(Size(STAGE_WIDTH, STAGE_HEIGHT))
    private val flakes = Array(FLAKE_FORMS) { Array<ImageBitmap>(FestiveRules.FLAKE_SIZES) { FakeImage(FLAKE_SIDE, FLAKE_SIDE) } }
    private val emblem = CountingPath()
    private val sleigh = FakeImage(SLEIGH_WIDTH, SLEIGH_HEIGHT)
    private val banner = FakeImage(BANNER_WIDTH, BANNER_HEIGHT)
    // The garland as the overlay builds it, on test arcs (the look's bulbs per arc, the test's arc width and sag).
    private val garland = christmas.garland!!
    private val garlandAnchors = garlandAnchorsX(0f, GARLAND_ARC_PX, GARLAND_ARCS)
    private val garlandPaths =
        GarlandPaths(
            garland,
            CountingPath(),
            Stroke(width = 1f),
            garlandBulbs(garlandAnchors, GARLAND_SAG_PX, garland.bulbsPerArc),
            garlandAnchors,
        )
    // The icicle line as the overlay draws it, on the Christmas look: its paths are CountingPaths, as the garland's wire is.
    private val icicles = IciclePaths(christmas.icicles!!, CountingPath(), CountingPath(), Stroke(width = 1f))
    private val snow = SnowField(SNOW_SLOTS, SEED).also { it.resize(STAGE_HEIGHT, DENSITY, FLAKE_SIDE.toFloat()) }
    private val trail = MagicTrail(TRAIL_DOTS, SEED)
    private val trailColors = listOf(Color.White, Color.Yellow, Color.Cyan)
    private var nowNs = 0L
    private val hitFrames = PadHitFrames(PADS)
    private var gridSteps = 0
    private var shownMs = 0f

    // A display frame's grid check, as nextGridStep makes it, at the default rate on a 60 Hz display.
    private fun displayFrame() {
        val previousNs = nowNs
        nowNs += FRAME_NS
        if (AnimationGrid.isStep(previousNs, nowNs, AnimationRate.DEFAULT.periodNs)) gridSteps++
    }

    // Made once per layout in the canvas's draw cache.
    private val glow = Brush.radialGradient(listOf(Color.Yellow, Color.Transparent), center = Offset(PAD_X, PAD_Y), radius = REACH)
    private val hitPaint = HitEffectPaint(christmas.hitEffect!!, arrayOf(glow), REACH, REACH, DOT)

    // One frame per step of each effect's progress, as the canvas, the stage and the snow layer draw them; the snow steps on a frame
    // clock, every pad's hit clock with it.
    private fun frames() {
        for (pad in 0 until PADS) {
            hitFrames.hit(pad, lengthMs = FestiveRules.HALO_MS)
            hitFrames.sparkle(pad, lengthMs = FestiveRules.SPARKLE_MS)
        }
        for (step in 0 until STEPS) {
            val progress = step.toFloat() / STEPS
            displayFrame()
            hitFrames.frame(nowNs)
            for (pad in 0 until PADS) shownMs += hitFrames.msSinceHit(pad) + hitFrames.msSinceSparkle(pad)
            snow.end(nowNs)
            snow.spawn(nowNs, TOTAL)
            snow.hit(nowNs, TOTAL)
            // A finger sliding two dot spacings per step, as the canvas's touch path and grid step see it.
            trail.finger(FINGER, PAD_X + step * 2 * TRAIL_SPACING, PAD_Y)
            trail.step(nowNs, TRAIL_SPACING)
            // Inside the halo's fade and the burst, so both draw on every frame.
            val hitMs = FestiveRules.HALO_RISE_MS + progress * (FestiveRules.HALO_MS - FestiveRules.HALO_RISE_MS)
            with(scope) {
                drawPath(emblem, Color.White, alpha = 1f - progress)
                drawHitEffect(
                    hitPaint,
                    pad = 0,
                    PAD_X,
                    PAD_Y,
                    hitMs = hitMs,
                    hitCounts = counts,
                    sparkles = true,
                    sparkleMs = progress * FestiveRules.SPARKLE_MS,
                    sparkleStrength = HitStrength.MAX,
                    sparkleSeed = step,
                )
                drawSnowField(snow, nowNs, flakes, fallingAlpha = 1f, baseAlpha = 1f)
                drawSleigh(sleigh, banner, stage, FestiveRules.sleighProgress(progress), bottomPx = SLEIGH_BOTTOM, trailSizePx = DOT)
                drawMagicTrail(trail, nowNs, DOT, REACH, trailColors)
                drawIciclePaths(icicles)
                // The chase's passes and its all-lit end, then a hit's flash on the bulb its total picks.
                drawGarland(garlandPaths, lit = false, chaseMs = step * GarlandChase.TOTAL_MS / STEPS, flashBulb = 0)
                val flashBulb = FestiveRules.garlandBulb(TOTAL + step, garlandPaths.bulbs.size)
                drawGarland(garlandPaths, lit = false, chaseMs = GarlandChase.TOTAL_MS, flashBulb = flashBulb)
            }
        }
    }

    init {
        // A minute of snow first, so flakes fall and lie while the takes run.
        repeat(FILL_FRAMES) {
            nowNs += FRAME_NS
            snow.end(nowNs)
            snow.spawn(nowNs, TOTAL)
        }
    }

    // Every played hit starts its flake (SnowMode.EveryHit, the default): the snow's frame step on a full field,
    // which drops the hits' flakes it has no slot for.
    @Test
    fun EffectFrames_AllocateNothingAfterWarmUp() {
        threads.currentThreadAllocatedBytes
        repeat(WARM_UP_ROUNDS) { frames() }
        // The minimum of several takes, as in StoreAllocationTests: on JDK 21 one take now and then shows a few hundred bytes more.
        var allocatedBytes = Long.MAX_VALUE
        repeat(TAKES) {
            scope.calls = 0
            val before = threads.currentThreadAllocatedBytes
            frames()
            allocatedBytes = minOf(allocatedBytes, threads.currentThreadAllocatedBytes - before)
        }
        assertEquals(0L, allocatedBytes)
        assertTrue(gridSteps > 0 && shownMs > 0f, "grid steps $gridSteps, hit clocks $shownMs")
        // Per frame: the glowing form, the halo, every sparkle, the flakes, the sleigh with its banner and its trail.
        val flakesShown = (0 until snow.capacity).count { snow.isUsed(it) }
        assertEquals(snow.capacity, flakesShown, "a full field")
        assertTrue(scope.calls >= STEPS * (2 + FestiveRules.SPARKLE_MAX + flakesShown + 2 + stage.trailDots), "draw calls ${scope.calls}")
    }

    // A moving pad as the canvas draws it each frame: its frame clock's step, its timeline's level, pop and glow, its outline morphed
    // and written, its skin and its glowing form (no flash ring while it moves); a resting pad's ring with its glow. The
    // hit clock is the canvas's; the pad turns from the square toward the form at the start of every take, and back (held through the
    // ride) on the next.
    private val skin = padSkinPaint(padSkin, pad = 0, midi = NOTE_MIDI, root = true, PAD_X, PAD_Y, PAD_SIDE, PAD_SIDE)
    private val rim = Stroke(RIM)
    private val square = PadForms.roundedSquare(CORNER)
    private val form = PadForms.radii(PadForm.Star)
    private val radii = FloatArray(PadForms.RADII)
    private val outline = CountingPath()
    private val turnFrames = PadShapeFrames(1)
    private val ring = Stroke(RING)
    private val flashGlow = christmas.pad.flashGlow!!
    private val ringGlow = RingGlow(Stroke(RING * 3f), flashGlow.nearAlpha, Stroke(RING * 6f), flashGlow.farAlpha)
    private val clocks =
        object : PadShapeClocks {
            override fun msSinceHit(pad: Int): Float = hitFrames.msSinceHit(pad)

            override fun msSinceTurn(pad: Int): Float = turnFrames.msSinceTurn(pad)
        }
    private var hits = 0
    private val counts =
        object : PadHitCounts {
            override fun count(pad: PadIndex): Int = hits

            override fun sinceCelebration(pad: PadIndex): Int = hits
        }
    private val timelines =
        PadShapeMode.entries.map {
            PadShapeTimeline(1, padShapeStyle(it, HitEnvelope.FORM_IN_DEFAULT_MS, HitEnvelope.FORM_OUT_DEFAULT_MS), counts, clocks)
        }

    private fun shapeFrames() {
        for (index in timelines.indices) {
            val timeline = timelines[index]
            // The form (and a pop or glow) on the first frame; the return to the square on the next take.
            hits = if (hits == 0) PadShapeStyle.FORM_HITS else 0
            if (timeline.hit(0, counts) != 0L) turnFrames.turn(0, timeline.turnHoldMs(0), timeline.turnMs(0))
            hitFrames.hit(0, lengthMs = FestiveRules.SPARKLE_MS)
            repeat(STEPS) {
                displayFrame()
                hitFrames.frame(nowNs)
                turnFrames.frame(nowNs)
                val flash = 1f - hitFrames.msSinceHit(0) / (STEPS * FRAME_MS)
                PadForms.morph(square, form, timeline.level(0), radii)
                PadForms.morph(radii, form, timeline.pop(0), radii)
                writeOutline(outline, radii, PAD_X, PAD_Y, PAD_SIDE / 2f, PAD_SIDE / 2f)
                with(scope) {
                    drawSkinnedPad(outline, skin, rim)
                    drawPath(emblem, padSkin.emblemColor, alpha = timeline.emblem(0))
                    drawFlashRing(emblem, Color.White, alpha = flash, ring, ringGlow)
                }
            }
        }
    }

    @Test
    fun ShapeFrames_AllocateNothingAfterWarmUp() {
        threads.currentThreadAllocatedBytes
        repeat(WARM_UP_ROUNDS) { shapeFrames() }
        var allocatedBytes = Long.MAX_VALUE
        repeat(TAKES) {
            scope.calls = 0
            val before = threads.currentThreadAllocatedBytes
            shapeFrames()
            allocatedBytes = minOf(allocatedBytes, threads.currentThreadAllocatedBytes - before)
        }
        assertEquals(0L, allocatedBytes)
        // Every outline: a move and a curve per radius; per frame the face, the top band, the corner shade, the rim, the form, and the
        // resting pad's ring with its two glow strokes.
        assertEquals(PadForms.RADII + 1, outline.segments)
        assertEquals(timelines.size * STEPS * SHAPE_DRAWS, scope.calls)
    }

    private companion object {
        // As in HitPathAllocationTests: short, so no escape analysis hides a box.
        const val WARM_UP_ROUNDS = 3
        const val TAKES = 5
        const val STEPS = 30
        const val PADS = 9
        const val STAGE_WIDTH = 1080f
        const val STAGE_HEIGHT = 1600f
        const val PAD_X = 300f
        const val PAD_Y = 400f
        const val REACH = 200f
        const val DOT = 6f
        const val FLAKE_SIDE = 32
        const val PAD_SIDE = 300f
        const val CORNER = 0.2f
        const val RIM = 2f
        const val FRAME_MS = 16.67f
        const val NOTE_MIDI = 36 // C2: its pitch class picks the face and band.
        // Per frame: the face, top band, corner shade, rim and form; a resting ring with its two glows.
        const val SHAPE_DRAWS = 8
        const val RING = 2f
        const val SEED = 7
        const val SNOW_SLOTS = 96 // The layer's own: FestiveSnow.kt SNOW_SLOTS.
        const val TRAIL_DOTS = 64
        const val TRAIL_SPACING = 20f
        const val FINGER = 1L
        const val DENSITY = 2.625f
        const val FRAME_NS = 16_666_667L
        const val FILL_FRAMES = 3_600
        // The cycle's last hit before a celebration: the most flakes, the fastest.
        const val TOTAL = FestiveRules.HITS_PER_CELEBRATION - 1L
        const val SLEIGH_WIDTH = 400
        const val SLEIGH_HEIGHT = 180
        const val BANNER_WIDTH = 240
        const val BANNER_HEIGHT = 68
        const val SLEIGH_BOTTOM = 1500f
        const val GARLAND_ARCS = 3
        const val GARLAND_ARC_PX = 100f
        const val GARLAND_SAG_PX = 16f
    }
}

/** Draws nothing and counts the draw calls; its transforms do nothing. */
private class CountingDrawScope(area: Size) : DrawScope {
    var calls = 0

    override val density = 1f
    override val fontScale = 1f
    override val layoutDirection = LayoutDirection.Ltr

    override val drawContext: DrawContext =
        object : DrawContext {
            override var size: Size
                get() = area
                set(_) = Unit
            override var canvas: Canvas
                get() = NoCanvas
                set(_) = Unit
            override val transform: DrawTransform = NoTransform(area)
        }

    override fun drawLine(
        brush: Brush,
        start: Offset,
        end: Offset,
        strokeWidth: Float,
        cap: StrokeCap,
        pathEffect: PathEffect?,
        alpha: Float,
        colorFilter: ColorFilter?,
        blendMode: BlendMode,
    ) {
        calls++
    }

    override fun drawLine(
        color: Color,
        start: Offset,
        end: Offset,
        strokeWidth: Float,
        cap: StrokeCap,
        pathEffect: PathEffect?,
        alpha: Float,
        colorFilter: ColorFilter?,
        blendMode: BlendMode,
    ) {
        calls++
    }

    override fun drawRect(
        brush: Brush,
        topLeft: Offset,
        size: Size,
        alpha: Float,
        style: DrawStyle,
        colorFilter: ColorFilter?,
        blendMode: BlendMode,
    ) {
        calls++
    }

    override fun drawRect(
        color: Color,
        topLeft: Offset,
        size: Size,
        alpha: Float,
        style: DrawStyle,
        colorFilter: ColorFilter?,
        blendMode: BlendMode,
    ) {
        calls++
    }

    override fun drawImage(
        image: ImageBitmap,
        topLeft: Offset,
        alpha: Float,
        style: DrawStyle,
        colorFilter: ColorFilter?,
        blendMode: BlendMode,
    ) {
        calls++
    }

    @Deprecated("The overload with a filter quality replaces it", level = DeprecationLevel.HIDDEN)
    override fun drawImage(
        image: ImageBitmap,
        srcOffset: IntOffset,
        srcSize: IntSize,
        dstOffset: IntOffset,
        dstSize: IntSize,
        alpha: Float,
        style: DrawStyle,
        colorFilter: ColorFilter?,
        blendMode: BlendMode,
    ) {
        calls++
    }

    override fun drawRoundRect(
        brush: Brush,
        topLeft: Offset,
        size: Size,
        cornerRadius: androidx.compose.ui.geometry.CornerRadius,
        alpha: Float,
        style: DrawStyle,
        colorFilter: ColorFilter?,
        blendMode: BlendMode,
    ) {
        calls++
    }

    override fun drawRoundRect(
        color: Color,
        topLeft: Offset,
        size: Size,
        cornerRadius: androidx.compose.ui.geometry.CornerRadius,
        style: DrawStyle,
        alpha: Float,
        colorFilter: ColorFilter?,
        blendMode: BlendMode,
    ) {
        calls++
    }

    override fun drawCircle(
        brush: Brush,
        radius: Float,
        center: Offset,
        alpha: Float,
        style: DrawStyle,
        colorFilter: ColorFilter?,
        blendMode: BlendMode,
    ) {
        calls++
    }

    override fun drawCircle(
        color: Color,
        radius: Float,
        center: Offset,
        alpha: Float,
        style: DrawStyle,
        colorFilter: ColorFilter?,
        blendMode: BlendMode,
    ) {
        calls++
    }

    override fun drawOval(
        brush: Brush,
        topLeft: Offset,
        size: Size,
        alpha: Float,
        style: DrawStyle,
        colorFilter: ColorFilter?,
        blendMode: BlendMode,
    ) {
        calls++
    }

    override fun drawOval(
        color: Color,
        topLeft: Offset,
        size: Size,
        alpha: Float,
        style: DrawStyle,
        colorFilter: ColorFilter?,
        blendMode: BlendMode,
    ) {
        calls++
    }

    override fun drawArc(
        brush: Brush,
        startAngle: Float,
        sweepAngle: Float,
        useCenter: Boolean,
        topLeft: Offset,
        size: Size,
        alpha: Float,
        style: DrawStyle,
        colorFilter: ColorFilter?,
        blendMode: BlendMode,
    ) {
        calls++
    }

    override fun drawArc(
        color: Color,
        startAngle: Float,
        sweepAngle: Float,
        useCenter: Boolean,
        topLeft: Offset,
        size: Size,
        alpha: Float,
        style: DrawStyle,
        colorFilter: ColorFilter?,
        blendMode: BlendMode,
    ) {
        calls++
    }

    override fun drawPath(
        path: Path,
        color: Color,
        alpha: Float,
        style: DrawStyle,
        colorFilter: ColorFilter?,
        blendMode: BlendMode,
    ) {
        calls++
    }

    override fun drawPath(
        path: Path,
        brush: Brush,
        alpha: Float,
        style: DrawStyle,
        colorFilter: ColorFilter?,
        blendMode: BlendMode,
    ) {
        calls++
    }

    override fun drawPoints(
        points: List<Offset>,
        pointMode: PointMode,
        color: Color,
        strokeWidth: Float,
        cap: StrokeCap,
        pathEffect: PathEffect?,
        alpha: Float,
        colorFilter: ColorFilter?,
        blendMode: BlendMode,
    ) {
        calls++
    }

    override fun drawPoints(
        points: List<Offset>,
        pointMode: PointMode,
        brush: Brush,
        strokeWidth: Float,
        cap: StrokeCap,
        pathEffect: PathEffect?,
        alpha: Float,
        colorFilter: ColorFilter?,
        blendMode: BlendMode,
    ) {
        calls++
    }
}

/** The canvas behind [NoTransform]'s save and restore: it keeps nothing. */
private object NoCanvas : Canvas {
    override fun save() = Unit

    override fun restore() = Unit

    override fun saveLayer(bounds: Rect, paint: Paint) = Unit

    override fun translate(dx: Float, dy: Float) = Unit

    override fun scale(sx: Float, sy: Float) = Unit

    override fun rotate(degrees: Float) = Unit

    override fun skew(sx: Float, sy: Float) = Unit

    override fun concat(matrix: Matrix) = Unit

    override fun clipRect(left: Float, top: Float, right: Float, bottom: Float, clipOp: ClipOp) = Unit

    override fun clipPath(path: Path, clipOp: ClipOp) = Unit

    override fun drawLine(p1: Offset, p2: Offset, paint: Paint) = Unit

    override fun drawRect(left: Float, top: Float, right: Float, bottom: Float, paint: Paint) = Unit

    override fun drawRoundRect(left: Float, top: Float, right: Float, bottom: Float, radiusX: Float, radiusY: Float, paint: Paint) = Unit

    override fun drawOval(left: Float, top: Float, right: Float, bottom: Float, paint: Paint) = Unit

    override fun drawCircle(center: Offset, radius: Float, paint: Paint) = Unit

    override fun drawArc(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        startAngle: Float,
        sweepAngle: Float,
        useCenter: Boolean,
        paint: Paint,
    ) = Unit

    override fun drawPath(path: Path, paint: Paint) = Unit

    override fun drawImage(image: ImageBitmap, topLeftOffset: Offset, paint: Paint) = Unit

    override fun drawImageRect(
        image: ImageBitmap,
        srcOffset: IntOffset,
        srcSize: IntSize,
        dstOffset: IntOffset,
        dstSize: IntSize,
        paint: Paint,
    ) = Unit

    override fun drawPoints(pointMode: PointMode, points: List<Offset>, paint: Paint) = Unit

    override fun drawRawPoints(pointMode: PointMode, points: FloatArray, paint: Paint) = Unit

    override fun drawVertices(vertices: Vertices, blendMode: BlendMode, paint: Paint) = Unit

    override fun enableZ() = Unit

    override fun disableZ() = Unit
}

/** A transform that changes nothing (the test counts calls, it draws nothing). */
private class NoTransform(override val size: Size) : DrawTransform {
    override val center: Offset get() = Offset(size.width / 2f, size.height / 2f)

    override fun inset(left: Float, top: Float, right: Float, bottom: Float) = Unit

    override fun clipRect(left: Float, top: Float, right: Float, bottom: Float, clipOp: ClipOp) = Unit

    override fun clipPath(path: Path, clipOp: ClipOp) = Unit

    override fun translate(left: Float, top: Float) = Unit

    override fun rotate(degrees: Float, pivot: Offset) = Unit

    override fun scale(scaleX: Float, scaleY: Float, pivot: Offset) = Unit

    override fun transform(matrix: Matrix) = Unit
}

/** An image of a size with no pixels: the effects only stamp it. */
private class FakeImage(override val width: Int, override val height: Int) : ImageBitmap {
    override val colorSpace: ColorSpace get() = ColorSpaces.Srgb
    override val hasAlpha = true
    override val config = ImageBitmapConfig.Argb8888

    override fun readPixels(buffer: IntArray, startX: Int, startY: Int, width: Int, height: Int, bufferOffset: Int, stride: Int) =
        error("no pixels in this test")

    override fun prepareToDraw() = Unit
}
