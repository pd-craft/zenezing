package com.pdcraft.zenezing.ui.instrument

import com.pdcraft.zenezing.domain.touch.PadConfig
import com.pdcraft.zenezing.domain.touch.PadIndex

/** A touch or frame time not known yet (the trace's "not reached"). */
private const val NO_TIME = 0L

/** Writes the trace's `F1` for one played hit whose flash was drawn; times in ns of the monotonic clock, 0 = not known. */
fun interface FlashFrameWriter {
    fun write(pad: PadIndex, touchNanos: Long, frameNanos: Long, presentNanos: Long)
}

/**
 * The times of one display frame in ns of the monotonic clock: its start (vsync) and when it is expected on the display
 * (0 = not known). Returns whether the next frame's times are wanted too.
 */
internal fun interface FrameTimesListener {
    fun onFrame(frameNanos: Long, presentNanos: Long): Boolean
}

/**
 * The platform's times of the next display frame, for [FrameTimesListener]: one callback per [request], and one more each frame
 * while the listener wants it; [cancel] drops an open one. Main thread only.
 */
internal interface NextFrameTimes {
    fun request()

    fun cancel()
}

/** Asks for the next frame's times on the calling (main) thread's display clock. */
internal expect fun nextFrameTimes(listener: FrameTimesListener): NextFrameTimes

/**
 * Joins each played hit to the first frame that draws its flash (the trace's `F1`), per pad: [hit] keeps the touch time,
 * each frame's times arrive through [onFrame] until the canvas's draw calls [drawn]; the flash starts on the animation grid's next
 * step, so that frame may come a few frames after the touch. A pad hit again before a draw keeps only its latest hit. Main thread
 * only; allocates nothing.
 */
internal class FlashFrameTrace(private val writer: FlashFrameWriter) : FrameTimesListener {
    private val touchNanos = LongArray(PadConfig.MAX_PAD_COUNT)
    private val frameNanos = LongArray(PadConfig.MAX_PAD_COUNT)
    private val presentNanos = LongArray(PadConfig.MAX_PAD_COUNT)

    /** A played hit on [pad] at [touchNanos] will flash; the caller then requests the next frame's times. */
    fun hit(pad: PadIndex, touchNanos: Long) {
        this.touchNanos[pad.value] = touchNanos
        frameNanos[pad.value] = NO_TIME
        presentNanos[pad.value] = NO_TIME
    }

    /** A frame after the hits, before its draw: each pad not drawn yet takes its times. Returns whether one waited. */
    override fun onFrame(frameNanos: Long, presentNanos: Long): Boolean {
        var waiting = false
        for (pad in 0 until PadConfig.MAX_PAD_COUNT) {
            if (touchNanos[pad] == NO_TIME) continue
            this.frameNanos[pad] = frameNanos
            this.presentNanos[pad] = presentNanos
            waiting = true
        }
        return waiting
    }

    /** The canvas drew [pad]'s flash in this frame: writes its hit once (frame times 0 when the draw came before them). */
    fun drawn(pad: PadIndex) {
        val touch = touchNanos[pad.value]
        if (touch == NO_TIME) return
        touchNanos[pad.value] = NO_TIME
        writer.write(pad, touchNanos = touch, frameNanos = frameNanos[pad.value], presentNanos = presentNanos[pad.value])
    }
}
