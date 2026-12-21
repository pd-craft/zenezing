package com.pdcraft.zenezing.ui.components

import com.pdcraft.zenezing.ui.theme.FrostLook
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.random.Random

// A flake's size comes in this many steps, so the skin draws one image per step and stamps it.
private const val FLAKE_SIZE_STEPS = 8
// A flake's keep chance rises from KEEP_START of the look's flakeKeep at the free share's end to all of it at the field's end, as
// share^KEEP_EXPONENT: the larger flakes toward the end are turned away more often as touching, so the rising chance holds the
// flakes per length about level along the field (owner 2026-12-21: evenly spread; FrostFlakesTests holds every tenth past the free
// share within 15 % of the mean).
private const val KEEP_START = 0.4f
private const val KEEP_EXPONENT = 3f

/** A frost bar's lengths in px at the bar's density; the layout takes px so it holds no unit conversion. */
internal class FrostPx(
    val flakeMin: Float,
    val flakeMax: Float,
    val speckRadiusMin: Float,
    val speckRadiusMax: Float,
    val flakeSpacing: Float,
)

/** A frost bar's still flakes and specks in px: centres, sizes and alphas. Built once per bar size. */
@Suppress("LongParameterList") // Flat immutable layout record: one array per flake and speck field.
internal class FrostFlakeLayout(
    val flakeX: FloatArray,
    val flakeY: FloatArray,
    val flakeSizePx: FloatArray,
    val flakeAlpha: FloatArray,
    val speckX: FloatArray,
    val speckY: FloatArray,
    val speckRadiusPx: FloatArray,
    val speckAlpha: FloatArray,
)

/** A frost bar's field in px: the bar's height and the track from [startPx] to [endPx] that the flakes fill. */
internal class FrostField(val startPx: Float, val endPx: Float, val heightPx: Float)

/**
 * The still flakes and specks of [field], the same for the same [seed]. The first [FrostLook.emptyShare] of the field stays free,
 * flakes grow toward its end at about one density, and no flake leaves the field or touches another.
 */
internal fun frostFlakeLayout(field: FrostField, look: FrostLook, px: FrostPx, seed: Int): FrostFlakeLayout {
    val startPx = field.startPx
    val heightPx = field.heightPx
    val end = max(field.endPx, startPx)
    val span = end - startPx
    val freeEndPx = startPx + look.emptyShare * span
    val shareSpanPx = end - freeEndPx
    val random = Random(seed)
    val flakes = FlakeBuffer(look.tries)
    repeat(look.tries) {
        val x = startPx + random.nextFloat() * span
        val y = random.nextFloat() * heightPx
        val share = if (shareSpanPx > 0f) ((x - freeEndPx) / shareSpanPx).coerceIn(0f, 1f) else 0f
        val keep = random.nextFloat() < look.flakeKeep * (KEEP_START + (1f - KEEP_START) * share.pow(KEEP_EXPONENT)) && x > freeEndPx
        val grade = (share * (FLAKE_SIZE_STEPS - 1)).roundToInt() / (FLAKE_SIZE_STEPS - 1f)
        val sizePx = px.flakeMin + (px.flakeMax - px.flakeMin) * grade
        val radius = sizePx / 2f
        val inField = x - radius >= startPx && x + radius <= end
        if (keep && inField && !flakes.touches(x, y, radius, px.flakeSpacing)) {
            flakes.add(x, y, sizePx, look.flakeAlphaMin + (look.flakeAlphaMax - look.flakeAlphaMin) * grade)
        }
    }
    val specks = look.specks
    val speckX = FloatArray(specks)
    val speckY = FloatArray(specks)
    val speckRadius = FloatArray(specks)
    val speckAlpha = FloatArray(specks)
    for (i in 0 until specks) {
        speckX[i] = startPx + random.nextFloat() * span
        speckY[i] = random.nextFloat() * heightPx
        speckRadius[i] = px.speckRadiusMin + (px.speckRadiusMax - px.speckRadiusMin) * random.nextFloat()
        speckAlpha[i] = look.speckAlphaMin + (look.speckAlphaMax - look.speckAlphaMin) * random.nextFloat()
    }
    return FrostFlakeLayout(
        flakeX = flakes.x.copyOf(flakes.count),
        flakeY = flakes.y.copyOf(flakes.count),
        flakeSizePx = flakes.sizePx.copyOf(flakes.count),
        flakeAlpha = flakes.alpha.copyOf(flakes.count),
        speckX = speckX,
        speckY = speckY,
        speckRadiusPx = speckRadius,
        speckAlpha = speckAlpha,
    )
}

/** The flakes accepted so far, in arrays of the layout's capacity; a candidate is tested against them. */
private class FlakeBuffer(capacity: Int) {
    val x = FloatArray(capacity)
    val y = FloatArray(capacity)
    val sizePx = FloatArray(capacity)
    val alpha = FloatArray(capacity)
    var count = 0
        private set

    /** Whether a flake of [radius] at ([centreX], [centreY]) would come within [spacing] of an accepted flake's edge. */
    fun touches(centreX: Float, centreY: Float, radius: Float, spacing: Float): Boolean {
        for (i in 0 until count) {
            val dx = centreX - x[i]
            val dy = centreY - y[i]
            val least = radius + sizePx[i] / 2f + spacing
            if (dx * dx + dy * dy < least * least) return true
        }
        return false
    }

    fun add(centreX: Float, centreY: Float, diameterPx: Float, alphaValue: Float) {
        x[count] = centreX
        y[count] = centreY
        sizePx[count] = diameterPx
        alpha[count] = alphaValue
        count++
    }
}
