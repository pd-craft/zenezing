package com.dpcraft.zenezing.ui.instrument

import androidx.compose.runtime.mutableLongStateOf
import com.dpcraft.zenezing.domain.time.millisToNanos
import com.dpcraft.zenezing.domain.time.nanosToMillisFloat

// A clock that is not running.
private const val IDLE = Long.MIN_VALUE

// A clock that starts on the next grid step.
private const val PENDING = Long.MAX_VALUE

/**
 * The pad canvas's hit clocks: per pad, the grid step its last played hit's effect started on and how long that effect draws, and
 * the same for its sparkle burst, read against one frame time. A hit marks its pad and restarts its effect (flash ring, halo, glowing
 * form, pop); a burst starts only when none runs on the pad, so a running one plays to its end (owner 2026-12-17, P18). [frame] runs
 * on each grid step while either runs: the marked ones start, the ended ones stop. One frame clock for every pad, replacing an
 * `Animatable` per pad that stepped at the display rate (P17).
 */
// main thread only (touch handler, frame loop and draw).
internal class PadHitFrames(padCount: Int) {
    private val hits = Clocks(padCount)
    private val bursts = Clocks(padCount)
    private val frameNs = mutableLongStateOf(0L)

    /**
     * Since [pad]'s hit, in ms at the last step: 0 until its first step, [IDLE_MS] once its effect ended or before any hit. Reads the
     * frame time first, always: a draw that read it redraws on the next step, also for a hit made after the draw.
     */
    fun msSinceHit(pad: Int): Float = hits.msSince(pad, frameNs.longValue)

    /** Since [pad]'s sparkle burst started, in ms at the last step, as [msSinceHit]. */
    fun msSinceSparkle(pad: Int): Float = bursts.msSince(pad, frameNs.longValue)

    /** A played hit on [pad]: its effect starts on the next step and draws for [lengthMs]. */
    fun hit(pad: Int, lengthMs: Int) = hits.start(pad, lengthMs)

    /** A played hit's sparkle burst on [pad], [lengthMs] long: starts on the next step unless one runs there. Returns whether it starts. */
    fun sparkle(pad: Int, lengthMs: Int): Boolean {
        if (bursts.runs(pad)) return false
        bursts.start(pad, lengthMs)
        return true
    }

    /** One grid step at [nowNs]: marked clocks start, ended ones stop. Returns whether some effect still runs (a frame next step). */
    fun frame(nowNs: Long): Boolean {
        val hitsRun = hits.step(nowNs)
        val burstsRun = bursts.step(nowNs)
        frameNs.longValue = nowNs
        return hitsRun || burstsRun
    }

    // One clock per pad: when it started (IDLE, PENDING or a step's time) and how long it runs.
    private class Clocks(padCount: Int) {
        private val startNs = LongArray(padCount) { IDLE }
        private val lengthNs = LongArray(padCount)

        fun msSince(pad: Int, nowNs: Long): Float =
            when (val start = startNs[pad]) {
                IDLE -> IDLE_MS
                PENDING -> 0f
                else -> nanosToMillisFloat(nowNs - start)
            }

        fun runs(pad: Int): Boolean = startNs[pad] != IDLE

        fun start(pad: Int, lengthMs: Int) {
            startNs[pad] = PENDING
            lengthNs[pad] = millisToNanos(lengthMs.toLong())
        }

        fun step(nowNs: Long): Boolean {
            var running = false
            for (pad in startNs.indices) {
                if (startNs[pad] == PENDING) startNs[pad] = nowNs
                val start = startNs[pad]
                if (start == IDLE) continue
                if (nowNs - start >= lengthNs[pad]) startNs[pad] = IDLE else running = true
            }
            return running
        }
    }

    companion object {
        /** [msSinceHit] of a pad at rest: past every part of a hit's effect. */
        const val IDLE_MS = Float.MAX_VALUE
    }
}
