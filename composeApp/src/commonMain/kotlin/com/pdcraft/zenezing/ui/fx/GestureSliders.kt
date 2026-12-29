package com.pdcraft.zenezing.ui.fx

import com.pdcraft.zenezing.domain.catalogue.MacroStrengths
import com.pdcraft.zenezing.domain.gesture.GestureMath
import com.pdcraft.zenezing.domain.gesture.GestureRelease
import com.pdcraft.zenezing.domain.gesture.GestureTarget
import kotlin.math.ceil
import kotlin.math.roundToInt

/** The largest share of the track one snapping end may take (a very narrow track). */
private const val MAX_END_SNAP = 0.25f

/** The share of a [trackWidthDp] track each [snapDp] snapping end takes; the largest share before the track is measured. */
internal fun releaseSnap(trackWidthDp: Float, snapDp: Float): Float =
    if (trackWidthDp <= 0f) MAX_END_SNAP else (snapDp / trackWidthDp).coerceAtMost(MAX_END_SNAP)

/** The Release at slider [position] 0..1: Off within [snap] of the start, Hold within it of the end, whole ms 10–600 between. */
internal fun releaseAt(position: Float, snap: Float): GestureRelease {
    val t = (position - snap) / (1f - 2f * snap)
    val span = GestureMath.GLIDE_MAX_MS - GestureMath.GLIDE_MIN_MS
    return when {
        position < snap -> GestureRelease.Off
        position > 1f - snap -> GestureRelease.Hold
        else -> GestureRelease.Glide(GestureMath.GLIDE_MIN_MS + (t * span).roundToInt())
    }
}

/** The slider position of [release]: 0 for Off, 1 for Hold, the 10–600 ms glide between the snapping ends. */
internal fun releasePosition(release: GestureRelease, snap: Float): Float =
    when (release) {
        GestureRelease.Off -> 0f
        GestureRelease.Hold -> 1f
        is GestureRelease.Glide -> {
            val span = GestureMath.GLIDE_MAX_MS - GestureMath.GLIDE_MIN_MS
            // Held inside the snapping ends, so rounding never turns 10 or 600 ms into Off or Hold.
            (snap + (release.ms - GestureMath.GLIDE_MIN_MS).toFloat() / span * (1f - 2f * snap)).coerceIn(snap, 1f - snap)
        }
    }

/** The stops a screen reader moves the Release by: as many as keep one step longer than a snapping end, which holds a shorter one. */
internal fun releaseReaderSteps(snap: Float): Int = ceil(1f / snap).toInt()

/** The Amount at slider [position] 0..1: whole percent for a macro, whole semitones 0–12 for pitch bend. */
internal fun amountAt(target: GestureTarget, position: Float): Float =
    (position.coerceIn(0f, 1f) * GestureMath.amountTop(target)).roundToInt().toFloat()

internal fun amountPosition(target: GestureTarget, amount: Float): Float = amount / GestureMath.amountTop(target)

/** An effect's macro strength at slider [position] 0..1: whole percent 0–100. */
internal fun strengthAt(position: Float): Float = (position.coerceIn(0f, 1f) * MacroStrengths.FULL_PERCENT).roundToInt().toFloat()

internal fun strengthPosition(percent: Float): Float = percent / MacroStrengths.FULL_PERCENT
