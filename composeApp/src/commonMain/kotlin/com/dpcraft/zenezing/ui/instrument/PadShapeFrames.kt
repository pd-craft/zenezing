package com.dpcraft.zenezing.ui.instrument

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import com.dpcraft.zenezing.domain.time.millisFloatToNanos
import com.dpcraft.zenezing.domain.time.nanosToMillisFloat

// A turn or pop clock that is not running.
private const val IDLE = Long.MIN_VALUE

// A turn or pop that starts on the next frame.
private const val PENDING = Long.MAX_VALUE

// msSinceTurn of a pad whose level rests: past every turn.
private const val IDLE_MS = Float.MAX_VALUE

/**
 * The festive pad shapes' frame clock: per pad, the frame time its outline level last set off toward a new target and when its pop ends,
 * as plain arrays read against one frame time. A hit turns or pops a pad, which starts on the next grid step; [frame] then runs on each
 * grid step while some level moves, sleeps through a celebration's hold (the pad drawn at its held outline in the pads' layer,
 * [heldPads]) and wakes once to end a pop (the hit's own clock draws it). Which pads move or hold, and the pads' layer's redraw, change
 * only in [frame], so on a step (P17). One frame clock for every pad: an `Animatable` per turned pad allocated about 15 KB per tap (P11
 * take, 2026-12-17).
 */
// main thread only (touch handler, frame loop and draw).
internal class PadShapeFrames(padCount: Int) {
    private val turnStartNs = LongArray(padCount) { IDLE }
    private val turnHoldNs = LongArray(padCount)
    private val turnEndNs = LongArray(padCount)
    private val popEndNs = LongArray(padCount) { IDLE }
    private val popNs = LongArray(padCount)
    private val frameNs = mutableLongStateOf(0L)
    private val moving = mutableLongStateOf(0L)
    private val turnSteps = mutableIntStateOf(0)

    /**
     * The pads at their held outline (a celebration's return waiting out the ride, or a turn waiting for its first step), one bit each:
     * drawn in the pads' layer.
     */
    var heldPads: Long = 0L
        private set

    /** The pads whose outline moves, one bit each: drawn over the pads' layer. A snapshot read: a change redraws the reader. */
    fun movingPads(): Long = moving.longValue

    /** Counts the steps on which a turn started (a rest outline changed): a snapshot read, so the pads' layer redraws on that step. */
    fun turnSteps(): Int = turnSteps.intValue

    /** Since [pad]'s outline level last set off, in ms at the last frame: 0 before its first frame, [IDLE_MS] once it rests. */
    fun msSinceTurn(pad: Int): Float =
        when (val start = turnStartNs[pad]) {
            IDLE -> IDLE_MS
            PENDING -> 0f
            else -> nanosToMillisFloat(frameNs.longValue - start)
        }

    /**
     * [pad]'s level sets off on the next step: it stays put for [holdMs], then moves until [lengthMs] (the hold included) is up. Held
     * until that step: a draw before it shows the outline it turns from.
     */
    fun turn(pad: Int, holdMs: Float, lengthMs: Float) {
        turnStartNs[pad] = PENDING
        turnHoldNs[pad] = millisFloatToNanos(holdMs)
        turnEndNs[pad] = millisFloatToNanos(lengthMs)
        heldPads = heldPads or (1L shl pad)
    }

    /** [pad]'s outline springs toward its form for [lengthMs] (above 0) from the next step. */
    fun pop(pad: Int, lengthMs: Float) {
        popEndNs[pad] = PENDING
        popNs[pad] = millisFloatToNanos(lengthMs)
    }

    /**
     * One grid step at [nowNs]: pending clocks start, held pads whose hold is up move, finished ones rest. Returns the ns until the next
     * step is needed (0: the next one) or [NO_FRAMES] when every outline rests.
     */
    fun frame(nowNs: Long): Long {
        var wakeNs = NO_FRAMES
        var movingNow = 0L
        var heldNow = 0L
        var turned = false
        for (pad in turnStartNs.indices) {
            val bit = 1L shl pad
            if (turnStartNs[pad] == PENDING) {
                turnStartNs[pad] = nowNs
                turned = true
            }
            val start = turnStartNs[pad]
            if (start != IDLE) {
                val sinceNs = nowNs - start
                if (sinceNs >= turnEndNs[pad]) {
                    turnStartNs[pad] = IDLE
                } else if (sinceNs >= turnHoldNs[pad]) {
                    movingNow = movingNow or bit
                    wakeNs = 0L
                } else {
                    heldNow = heldNow or bit
                    wakeNs = earliest(wakeNs, turnHoldNs[pad] - sinceNs)
                }
            }
            if (popEndNs[pad] == PENDING) popEndNs[pad] = nowNs + popNs[pad]
            val popEnd = popEndNs[pad]
            if (popEnd != IDLE) {
                if (nowNs >= popEnd) {
                    popEndNs[pad] = IDLE
                } else {
                    movingNow = movingNow or bit
                    wakeNs = earliest(wakeNs, popEnd - nowNs)
                }
            }
        }
        heldPads = heldNow
        frameNs.longValue = nowNs
        if (moving.longValue != movingNow) moving.longValue = movingNow
        if (turned) turnSteps.intValue++
        return wakeNs
    }

    private fun earliest(wakeNs: Long, inNs: Long): Long = if (wakeNs == NO_FRAMES) inNs else minOf(wakeNs, inNs)

    companion object {
        /** [frame]'s answer when every outline rests. */
        const val NO_FRAMES = -1L
    }
}
