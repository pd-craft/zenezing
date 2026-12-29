package com.pdcraft.zenezing.ui.instrument

import android.os.Build
import android.view.Choreographer
import androidx.annotation.RequiresApi

/** Frame start not paired with a presentation time (before API 33). */
private const val NO_PRESENT_NANOS = 0L

// Choreographer times are System.nanoTime() (CLOCK_MONOTONIC), the base of MotionEvent event times. API 33+ adds the frame's expected
// presentation time (its preferred frame timeline); before it only the frame start is known.
internal actual fun nextFrameTimes(listener: FrameTimesListener): NextFrameTimes =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) VsyncFrameTimes(listener) else FrameStartTimes(listener)

/** One callback object, posted at most once at a time; posted again from its callback while the listener wants the next frame. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class VsyncFrameTimes(private val listener: FrameTimesListener) : NextFrameTimes, Choreographer.VsyncCallback {
    private val choreographer = Choreographer.getInstance()
    private var requested = false

    override fun request() {
        if (requested) return
        requested = true
        choreographer.postVsyncCallback(this)
    }

    override fun cancel() {
        if (!requested) return
        requested = false
        choreographer.removeVsyncCallback(this)
    }

    override fun onVsync(data: Choreographer.FrameData) {
        requested = false
        if (listener.onFrame(data.frameTimeNanos, data.preferredFrameTimeline.expectedPresentationTimeNanos)) request()
    }
}

/** The fallback before API 33: the frame start only. */
private class FrameStartTimes(private val listener: FrameTimesListener) : NextFrameTimes, Choreographer.FrameCallback {
    private val choreographer = Choreographer.getInstance()
    private var requested = false

    override fun request() {
        if (requested) return
        requested = true
        choreographer.postFrameCallback(this)
    }

    override fun cancel() {
        if (!requested) return
        requested = false
        choreographer.removeFrameCallback(this)
    }

    override fun doFrame(frameTimeNanos: Long) {
        requested = false
        if (listener.onFrame(frameTimeNanos, NO_PRESENT_NANOS)) request()
    }
}
