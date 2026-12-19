package com.dpcraft.zenezing.ui.instrument

import androidx.compose.runtime.State
import com.dpcraft.zenezing.domain.time.nanosToMillis
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The pad canvas's one frame loop: on the animation grid's steps at [pace] it steps the [hits] clocks and the current [shapes] clock
 * while a hit effect runs or an outline moves, sleeps through a celebration's hold and ends when every pad rests. [wake] after each
 * played hit: a running loop takes the hit on its next step; a sleeping or ended one starts again. A running loop is never restarted:
 * a restart's first frame only sets its cell, so restarts on fast hits would starve the steps.
 */
// main thread only (touch handler and the loop).
internal class PadFrameLoop(
    private val scope: CoroutineScope,
    private val hits: PadHitFrames,
    private val shapes: State<PadShapeFrames>,
    private val pace: State<GridPace>,
) {
    private var job: Job? = null
    private var asleep = false

    /** After a played hit: frames from the next step on. */
    fun wake() {
        val running = job
        if (running != null && running.isActive && !asleep) return
        running?.cancel()
        asleep = false
        job = scope.launch { run() }
    }

    private suspend fun run() {
        var seenNs = NO_FRAME
        while (true) {
            val nowNs = nextGridStep(seenNs, pace.value)
            seenNs = nowNs
            val hitsRun = hits.frame(nowNs)
            val shapeWaitNs = shapes.value.frame(nowNs)
            val waitNs = if (hitsRun) 0L else shapeWaitNs
            if (waitNs == PadShapeFrames.NO_FRAMES) return
            if (waitNs > 0L) {
                // A cancel in the sleep (wake) ends this loop here; wake has cleared the flag for the new one.
                asleep = true
                delay(nanosToMillis(waitNs) + 1)
                asleep = false
                seenNs = NO_FRAME
            }
        }
    }
}
