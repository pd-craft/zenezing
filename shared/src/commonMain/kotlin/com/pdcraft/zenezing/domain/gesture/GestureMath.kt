package com.pdcraft.zenezing.domain.gesture

import kotlin.math.abs
import kotlin.math.max

/** The slide's pure maths: travel from the hit point, slot values, glide back. Start values, tuned on the phone. */
object GestureMath {
    /** Dead zone around the hit point; a start guess (about 2.5 mm), set from the B1 drift measurement. */
    const val ZONE_DP = 16f

    /** The dead width grows by this times the offset on the other axis (tan 20°), so a curved slide keeps to one axis. */
    const val WIDENING = 0.36f

    /** Travel past the dead width that gives full travel, at the Short gesture length; [GestureSpan] scales it. */
    const val SPAN_DP = 75f

    /** Release below this is Off: an instant return, no glide computed. */
    const val GLIDE_MIN_MS = 10

    const val GLIDE_MAX_MS = 600

    const val PITCH_BEND_MAX_SEMITONES = 12f

    /** A start value; wave 20 sets the factory default. */
    const val PITCH_BEND_DEFAULT_SEMITONES = 2f

    const val MACRO_AMOUNT_DEFAULT_PERCENT = 100f

    const val PERCENT = 100f

    /** The most a lane moves either way. */
    const val FULL_TRAVEL = 1f

    private const val NS_PER_MS = 1_000_000L

    /**
     * Signed travel 0..1 along one axis from the signed offset [along] (dp, from the hit point) and the offset [across] on the other
     * axis: nothing inside the dead width max([ZONE_DP], [WIDENING] × |across|), then linear to full at [spanDp] past it.
     */
    fun travel(along: Float, across: Float, spanDp: Float): Float {
        val dead = max(ZONE_DP, WIDENING * abs(across))
        val t = (abs(along) - dead) / spanDp
        // Negated, so NaN is 0 too: the offsets of two finite points far apart can both be infinite.
        if (!(t > 0f)) return 0f
        val clamped = if (t > FULL_TRAVEL) FULL_TRAVEL else t
        return if (along < 0f) -clamped else clamped
    }

    /** A glide back from [from] after [elapsedNs] of [durationMs]: linear, exactly 0 at the end. */
    fun glide(from: Float, elapsedNs: Long, durationMs: Int): Float {
        val durationNs = durationMs * NS_PER_MS
        return when {
            elapsedNs >= durationNs -> 0f
            elapsedNs <= 0L -> from
            else -> from * (1f - elapsedNs.toFloat() / durationNs.toFloat())
        }
    }

    /** The most a slot's Amount may be: semitones for pitch bend, else percent. */
    fun amountTop(target: GestureTarget): Float = if (target is GestureTarget.PitchBend) PITCH_BEND_MAX_SEMITONES else PERCENT

    /** [amount] within 0..[amountTop]; the caller refuses NaN and infinities first. */
    fun clampAmount(target: GestureTarget, amount: Float): Float = amount.coerceIn(0f, amountTop(target))

    /** The Release [ms] stands for: Off below [GLIDE_MIN_MS], else a glide of at most [GLIDE_MAX_MS]. */
    fun releaseOf(ms: Int): GestureRelease =
        if (ms < GLIDE_MIN_MS) GestureRelease.Off else GestureRelease.Glide(ms.coerceAtMost(GLIDE_MAX_MS))

    /** The Amount a new target starts with when [target] changes kind (macro ↔ pitch bend); else [current]. */
    fun amountFor(previous: GestureTarget, target: GestureTarget, current: Float): Float {
        val wasBend = previous is GestureTarget.PitchBend
        val isBend = target is GestureTarget.PitchBend
        return when {
            wasBend == isBend -> current
            isBend -> PITCH_BEND_DEFAULT_SEMITONES
            else -> MACRO_AMOUNT_DEFAULT_PERCENT
        }
    }
}
