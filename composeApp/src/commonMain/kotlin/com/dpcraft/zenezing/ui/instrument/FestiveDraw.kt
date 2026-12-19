package com.dpcraft.zenezing.ui.instrument

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.dpcraft.zenezing.domain.festive.FestiveRules
import com.dpcraft.zenezing.domain.touch.HitStrength
import com.dpcraft.zenezing.domain.touch.PadIndex
import com.dpcraft.zenezing.ui.components.BANNER_BAND_TOP
import com.dpcraft.zenezing.ui.components.BANNER_BAND_UNITS
import com.dpcraft.zenezing.ui.components.BANNER_CAP_HEIGHT
import com.dpcraft.zenezing.ui.components.BANNER_CAP_WIDTH
import com.dpcraft.zenezing.ui.components.FlakeForm
import com.dpcraft.zenezing.ui.components.bannerCapArt
import com.dpcraft.zenezing.ui.components.drawArt
import com.dpcraft.zenezing.ui.components.prepared
import com.dpcraft.zenezing.ui.components.sleighArt
import com.dpcraft.zenezing.ui.theme.HitEffectLook
import com.dpcraft.zenezing.ui.theme.StageLook
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.sin

// The festive effects' drawing. The art is drawn once into images (per size and colour); a frame only stamps images and draws
// circles, with nothing allocated.

private const val TWO_PI = (2.0 * PI).toFloat()

// The banner's text starts this far (band units) past the end cap's edge; the middle is the text with the same gap on each side.
private const val BANNER_TEXT_GAP_UNITS = 3f
// The middle runs this far (band units) under each cap's band, so no seam shows where two antialiased edges meet.
private const val BANNER_SEAM_UNITS = 1f

// The snowflake forms the snowfall mixes; its images are one set per form, each set one per size step.
internal val FLAKE_FORMS = FlakeForm.entries.size

/** The sleigh with Santa and two reindeer, riding to the right, [widthPx] wide in [look]'s colour, drawn once; the ride moves it. */
internal fun sleighImage(widthPx: Int, look: StageLook, density: Density): ImageBitmap {
    val art = sleighArt(look.sleighColor).prepared()
    val heightPx = (widthPx * art.viewportHeight / art.viewportWidth).toInt().coerceAtLeast(1)
    val image = ImageBitmap(widthPx, heightPx)
    CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(image), Size(widthPx.toFloat(), heightPx.toFloat())) {
        drawArt(art, Offset.Zero, size.width)
    }
    return image
}

/** A hit effect's paints for one pad layout, made in the canvas's draw cache: [look], its halo gradient per pad and its reaches in px. */
internal class HitEffectPaint(
    val look: HitEffectLook,
    val glows: Array<Brush>,
    val haloReachPx: Float,
    val sparkleReachPx: Float,
    val sparkleSizePx: Float,
)

/** [look]'s paints over [layout]: one halo gradient per pad, the reaches in pad half-sides turned into px. */
internal fun Density.hitEffectPaint(look: HitEffectLook, layout: PadLayout): HitEffectPaint {
    val halfSide = maxOf(layout.padWidth, layout.padHeight) / 2f
    val haloReachPx = halfSide * look.haloReach
    val glows =
        Array(layout.padCount) { pad ->
            Brush.radialGradient(
                listOf(look.haloColor, Color.Transparent),
                center = Offset(layout.centreX(pad), layout.centreY(pad)),
                radius = haloReachPx,
            )
        }
    return HitEffectPaint(look, glows, haloReachPx, halfSide * look.sparkleReach, look.sparkleSize.toPx())
}

/** [pad]'s halo [hitMs] after its hit (fainter as its [hitCounts] rise) and, with [sparkles] on, its running burst; allocates nothing. */
@Suppress("LongParameterList") // Flat draw inputs, so a frame allocates nothing.
internal fun DrawScope.drawHitEffect(
    paint: HitEffectPaint,
    pad: Int,
    centreX: Float,
    centreY: Float,
    hitMs: Float,
    hitCounts: PadHitCounts,
    sparkles: Boolean,
    sparkleMs: Float,
    sparkleStrength: Int,
    sparkleSeed: Int,
) {
    val look = paint.look
    if (hitMs < FestiveRules.HALO_MS) {
        val halo = FestiveRules.haloStrength(hitMs)
        if (halo > 0f) {
            val level = FestiveRules.haloLevel(hitCounts.count(PadIndex(pad)))
            drawHalo(paint.glows[pad], centreX, centreY, paint.haloReachPx, level, halo, look.haloAlpha, look.haloLowReach)
        }
    }
    if (sparkles && sparkleMs < FestiveRules.SPARKLE_MS) {
        val soft = look.sparkleSoftReach
        drawSparkles(
            seed = sparkleSeed,
            count = FestiveRules.sparkleCount(sparkleStrength),
            centreX = centreX,
            centreY = centreY,
            reachPx = paint.sparkleReachPx * (soft + (1f - soft) * sparkleStrength / HitStrength.MAX),
            sizePx = paint.sparkleSizePx,
            endSize = look.sparkleEndSize,
            progress = sparkleMs / FestiveRules.SPARKLE_MS,
            color = look.sparkleColor,
        )
    }
}

/** One pad's halo: [glow] (a radial gradient made once per pad) at [level] 0..1 and [strength] 0..1 (its rise and fade). */
// Level 0 shows lowReach of the reach at full opacity, level 1 all of the reach at FestiveRules.HALO_FLOOR of it.
@Suppress("LongParameterList") // Flat draw inputs, so a frame allocates nothing.
internal fun DrawScope.drawHalo(
    glow: Brush,
    centreX: Float,
    centreY: Float,
    reachPx: Float,
    level: Float,
    strength: Float,
    maxAlpha: Float,
    lowReach: Float,
) {
    val scale = lowReach + (1f - lowReach) * level
    val alpha = maxAlpha * strength * FestiveRules.haloOpacity(level)
    withTransform({ scale(scaleX = scale, scaleY = scale, pivot = Offset(centreX, centreY)) }) {
        drawCircle(glow, radius = reachPx, center = Offset(centreX, centreY), alpha = alpha)
    }
}

/** [image] centred on ([centreX], [centreY]) at [alpha]. */
internal fun DrawScope.drawCentred(image: ImageBitmap, centreX: Float, centreY: Float, alpha: Float) {
    drawImage(image, topLeft = Offset(centreX - image.width / 2f, centreY - image.height / 2f), alpha = alpha)
}

/** The festive flash ring's soft glow: the ring's path drawn again under it with wider, fainter strokes (no blur: cheap to draw). */
internal class RingGlow(val near: Stroke, val nearAlpha: Float, val far: Stroke, val farAlpha: Float)

/** A pad's flash ring along [outline] in [color] at [alpha], over its [glow] when given. Allocates nothing. */
internal fun DrawScope.drawFlashRing(outline: Path, color: Color, alpha: Float, ring: Stroke, glow: RingGlow?) {
    if (glow != null) {
        drawPath(outline, color, alpha = alpha * glow.farAlpha, style = glow.far)
        drawPath(outline, color, alpha = alpha * glow.nearAlpha, style = glow.near)
    }
    drawPath(outline, color, alpha = alpha, style = ring)
}

/** A burst of [count] sparkles from ([centreX], [centreY]) out to [reachPx] at [progress] 0..1, shrinking to [endSize] of [sizePx]. */
@Suppress("LongParameterList") // Flat draw inputs, so a frame allocates nothing.
internal fun DrawScope.drawSparkles(
    seed: Int,
    count: Int,
    centreX: Float,
    centreY: Float,
    reachPx: Float,
    sizePx: Float,
    endSize: Float,
    progress: Float,
    color: Color,
) {
    val radius = sizePx * (1f - (1f - endSize) * progress)
    val alpha = 1f - progress
    for (i in 0 until count) {
        val x = centreX + reachPx * FestiveRules.sparkleDx(seed, i, count, progress)
        val y = centreY + reachPx * FestiveRules.sparkleDy(seed, i, count, progress)
        drawCircle(color, radius = radius, center = Offset(x, y), alpha = alpha)
    }
}

/** [field]'s flakes at [nowNs] from [flakes] (per form, then per size step): falling at [fallingAlpha] of [baseAlpha], landed at it. */
internal fun DrawScope.drawSnowField(
    field: SnowField,
    nowNs: Long,
    flakes: Array<Array<ImageBitmap>>,
    fallingAlpha: Float,
    baseAlpha: Float,
) {
    for (slot in 0 until field.capacity) {
        if (!field.isUsed(slot)) continue
        val alpha = field.fade(slot, nowNs) * if (field.isLanded(slot, nowNs)) baseAlpha else baseAlpha * fallingAlpha
        if (alpha > 0f) drawFlake(field, slot, nowNs, flakes, alpha)
    }
}

private fun DrawScope.drawFlake(field: SnowField, slot: Int, nowNs: Long, flakes: Array<Array<ImageBitmap>>, alpha: Float) {
    val serial = field.serial(slot)
    val step = FestiveRules.flakeSize(field.seed, serial)
    val form = FestiveRules.flakeForm(field.seed, serial, FLAKE_FORMS)
    val movedNs = field.movedNs(slot, nowNs)
    val x = FestiveRules.flakeX(field.seed, serial, movedNs) * size.width
    val y = field.yPx(slot, nowNs)
    // Turns while it falls and lies still once landed (movedNs stops then).
    rotate(FestiveRules.flakeAngleDeg(field.seed, serial, movedNs), pivot = Offset(x, y)) {
        drawCentred(flakes[form][step], x, y, alpha)
    }
}

/** The banner's ribbon in [look]'s colours, with [text] laid on its middle; drawn once per celebration. */
internal fun bannerImage(text: TextLayoutResult, look: StageLook, density: Density): ImageBitmap {
    val bandPx = ceil(with(density) { look.bannerHeight.toPx() }).toInt().coerceAtLeast(1)
    val unitPx = bandPx / BANNER_BAND_UNITS
    val capPx = BANNER_CAP_WIDTH * unitPx
    val middlePx = text.size.width + 2f * BANNER_TEXT_GAP_UNITS * unitPx
    val widthPx = ceil(2f * capPx + middlePx).toInt()
    val heightPx = ceil(BANNER_CAP_HEIGHT * unitPx).toInt()
    val cap = bannerCapArt(look.bannerColor, look.bannerShade).prepared()
    val bandTopPx = BANNER_BAND_TOP * unitPx
    val image = ImageBitmap(widthPx, heightPx)
    CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(image), Size(widthPx.toFloat(), heightPx.toFloat())) {
        drawRect(
            look.bannerColor,
            topLeft = Offset(capPx - BANNER_SEAM_UNITS * unitPx, bandTopPx),
            size = Size(middlePx + 2f * BANNER_SEAM_UNITS * unitPx, bandPx.toFloat()),
        )
        drawArt(cap, Offset.Zero, capPx)
        drawArt(cap, Offset(widthPx - capPx, 0f), capPx, mirrored = true)
        drawText(
            text,
            look.bannerTextColor,
            topLeft = Offset(capPx + BANNER_TEXT_GAP_UNITS * unitPx, bandTopPx + (bandPx - text.size.height) / 2f),
        )
    }
    return image
}

/** The sleigh at [progress] 0..1 of its ride on [bottomPx], towing [banner] and trailing [look]'s dots. */
@Suppress("LongParameterList") // Flat draw inputs, so a frame allocates nothing.
internal fun DrawScope.drawSleigh(
    sleigh: ImageBitmap,
    banner: ImageBitmap,
    look: StageLook,
    progress: Float,
    bottomPx: Float,
    trailSizePx: Float,
) {
    val w = sleigh.width.toFloat()
    val h = sleigh.height.toFloat()
    val bannerW = banner.width.toFloat()
    val gapPx = look.bannerGap.toPx()
    val trainW = w + gapPx + bannerW
    val x = -trainW + progress * (size.width + trainW) + bannerW + gapPx
    val y = bottomPx - h + h * look.sleighBob * sin(TWO_PI * look.sleighBobCycles * progress)
    val dots = look.trailDots
    for (i in 1..dots) {
        val trailX = x - i * w * look.trailSpacing
        val trailY = y + h + h * look.trailWobble * i * sin(look.trailWobblePhase * i + TWO_PI * progress)
        drawCircle(look.trailColor, radius = trailSizePx, center = Offset(trailX, trailY), alpha = 1f - i.toFloat() / (dots + 1))
    }
    drawImage(banner, topLeft = Offset(x - gapPx - bannerW, y + (h - banner.height) / 2f))
    drawImage(sleigh, topLeft = Offset(x, y))
}
