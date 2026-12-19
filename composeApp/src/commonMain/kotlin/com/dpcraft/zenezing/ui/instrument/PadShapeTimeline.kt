package com.dpcraft.zenezing.ui.instrument

import com.dpcraft.zenezing.domain.festive.PadShapeStyle
import com.dpcraft.zenezing.domain.touch.PadIndex

/** The pad canvas's per-pad clocks the shapes read, in ms (primitives in and out). */
internal interface PadShapeClocks {
    /** Since [pad]'s last hit (its hit effect's clock). */
    fun msSinceHit(pad: Int): Float

    /** Since [pad]'s outline level last set off toward a new target. */
    fun msSinceTurn(pad: Int): Float
}

/**
 * Each pad's shape over time for the festive look: the envelope value its last hit started from, its hits since the last celebration,
 * and its outline level heading for the rest step those hits give. A new target (the form, or a celebration's return to the square) sets
 * the level off from where it is now, so nothing jumps; a hit that brings no new target leaves a running level and every other pad alone.
 */
// main thread only (touch handler and draw).
internal class PadShapeTimeline(
    private val padCount: Int,
    private val style: PadShapeStyle,
    counts: PadHitCounts,
    private val clocks: PadShapeClocks,
) {
    private val valueAtHit = FloatArray(padCount)
    private val hits = IntArray(padCount)
    private val levelStart = FloatArray(padCount)
    private val levelTarget = IntArray(padCount)

    init {
        for (pad in 0 until padCount) {
            hits[pad] = counts.sinceCelebration(PadIndex(pad))
            levelTarget[pad] = style.restStep(hits[pad])
            levelStart[pad] = levelTarget[pad].toFloat()
        }
    }

    /**
     * A played hit on [pad], before its hit clock restarts: its envelope starts from the current value, every pad takes its count from
     * [counts], and every pad whose rest step changed sets off toward it from its current level. Returns those pads, one bit each: their
     * turn clocks restart now.
     */
    fun hit(pad: Int, counts: PadHitCounts): Long {
        valueAtHit[pad] = style.envelope(valueAtHit[pad], clocks.msSinceHit(pad))
        var turned = 0L
        for (other in 0 until padCount) {
            hits[other] = counts.sinceCelebration(PadIndex(other))
            val target = style.restStep(hits[other])
            if (target == levelTarget[other]) continue
            levelStart[other] = level(other)
            levelTarget[other] = target
            turned = turned or (1L shl other)
        }
        return turned
    }

    /** [pad]'s outline level now. */
    fun level(pad: Int): Float = style.level(levelStart[pad], levelTarget[pad], clocks.msSinceTurn(pad))

    /** The level [pad]'s last turn set off from (its outline while a hold lasts). */
    fun startLevel(pad: Int): Float = levelStart[pad]

    /** The rest step [pad]'s level heads for. */
    fun target(pad: Int): Int = levelTarget[pad]

    /** How long [pad]'s level takes from its last turn to its target, in ms, its hold included. */
    fun turnMs(pad: Int): Float = style.levelMs(levelStart[pad], levelTarget[pad])

    /** How long [pad]'s level stays at its start after its last turn, in ms. */
    fun turnHoldMs(pad: Int): Float = style.levelHoldMs(levelStart[pad], levelTarget[pad])

    /** How long [pad]'s last hit moves its outline toward the form and back, in ms from the hit; 0: not at all. */
    fun popMs(pad: Int): Float = style.popMs(valueAtHit[pad])

    /** How far [pad]'s outline has moved from its level toward its form (0..1). */
    fun pop(pad: Int): Float = style.popAmount(valueAtHit[pad], clocks.msSinceHit(pad))

    /** How brightly [pad]'s form glows inside it (0..1). */
    fun emblem(pad: Int): Float = style.emblemAmount(hits[pad], valueAtHit[pad], clocks.msSinceHit(pad))
}
