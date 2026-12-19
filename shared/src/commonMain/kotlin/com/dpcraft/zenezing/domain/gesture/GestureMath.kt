package com.dpcraft.zenezing.domain.gesture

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

    private const val NS_PER_MS = 1_000_000L

    /**
     * Signed travel 0..1 along one axis from the signed offset [along] (dp, from the hit point) and the offset [across] on the other
     * axis: nothing inside the dead width max([ZONE_DP], [WIDENING] × |across|), then linear to full at [spanDp] past it.
     */
    fun travel(along: Float, across: Float, spanDp: Float): Float {
        val dead = max(ZONE_DP, WIDENING * abs(across))
        val t = (abs(along) - dead) / spanDp
        if (t <= 0f) return 0f
        val clamped = if (t > 1f) 1f else t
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

    /** [slot] with its Amount clamped to its target's range and its Release to Off, 10–600 ms or Hold. */
    fun clamp(slot: GestureSlot): GestureSlot {
        val top = if (slot.target is GestureTarget.PitchBend) PITCH_BEND_MAX_SEMITONES else PERCENT
        val amount = if (slot.amount.isNaN() || slot.amount < 0f) 0f else if (slot.amount > top) top else slot.amount
        val release =
            when (val r = slot.release) {
                GestureRelease.Off, GestureRelease.Hold -> r
                is GestureRelease.Glide ->
                    if (r.ms < GLIDE_MIN_MS) GestureRelease.Off else GestureRelease.Glide(r.ms.coerceAtMost(GLIDE_MAX_MS))
            }
        return if (amount == slot.amount && release == slot.release) slot else slot.copy(amount = amount, release = release)
    }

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
