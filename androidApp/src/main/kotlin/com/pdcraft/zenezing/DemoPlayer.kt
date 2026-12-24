package com.pdcraft.zenezing

import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.MotionEvent
import android.view.Window
import com.pdcraft.zenezing.domain.demo.DemoWindowTouch

/**
 * Plays touches on [window] by handing it `MotionEvent`s as the Activity hands it a finger's, so a sent touch takes the player's path
 * from the window down. The events are given to this window's own views and never enter the system's input, so no other window can get
 * one. No finger may be down on the window while it plays: the caller stops it at the first real touch. Main thread only.
 */
internal class DemoPlayer(private val window: Window) {
    // Async: a pending frame's sync barrier would hold back a plain message up to a frame; a finger's events are not held back either.
    private val handler =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            Handler.createAsync(Looper.getMainLooper())
        } else {
            Handler(Looper.getMainLooper())
        }
    private val sendTask = Runnable { sendDue() }

    private var steps: List<Step> = emptyList()
    private var nextStep = 0
    private var startMs = 0L

    // The fingers down now, in pointer index order, and when the first of them went down.
    private val fingers = ArrayList<Finger>()
    private var downMs = 0L
    private val windowOrigin = IntArray(2)

    // What to call after the last touch; null while nothing plays.
    private var onFinished: (() -> Unit)? = null

    private val isPlaying: Boolean get() = onFinished != null

    /** Starts [touches] now and calls [onFinished] after the last of them; not after a [stop]. */
    fun play(touches: List<DemoWindowTouch>, onFinished: () -> Unit) {
        stop("restarted")
        this.onFinished = onFinished
        steps = touches.flatMap(::stepsOf).sortedWith(compareBy({ it.atMs }, { it.kind }))
        nextStep = 0
        startMs = uptimeMs()
        Log.i(EngineHolder.TAG, "ZENEZING demo: start atMs=$startMs touches=${touches.size}")
        sendDue()
    }

    /** Ends the demo and cancels every finger it holds down, so no pad or slide stays live; nothing when it does not play. */
    fun stop(reason: String) {
        if (!isPlaying) return
        onFinished = null
        handler.removeCallbacks(sendTask)
        steps = emptyList()
        val held = fingers.size
        val endMs = uptimeMs()
        if (held > 0) send(MotionEvent.ACTION_CANCEL, endMs)
        fingers.clear()
        // Posted: the touch that stops the demo plays its note first.
        handler.post { Log.i(EngineHolder.TAG, "ZENEZING demo: end atMs=$endMs reason=$reason cancelled=$held") }
    }

    private fun sendDue() {
        while (nextStep < steps.size && startMs + steps[nextStep].atMs <= uptimeMs()) sendStep(steps[nextStep++])
        when {
            !isPlaying -> Unit
            nextStep < steps.size -> handler.postAtTime(sendTask, startMs + steps[nextStep].atMs)
            else -> {
                val finished = onFinished
                stop("finished")
                finished?.invoke()
            }
        }
    }

    @Suppress("ForbiddenMethodCall") // Platform clock boundary: the clock of the main looper and of MotionEvent times.
    private fun uptimeMs(): Long = SystemClock.uptimeMillis()

    // The event time is the planned one, never later than now: the trace's touch → block time then holds the sending's own delay too.
    private fun sendStep(step: Step) {
        val eventMs = startMs + step.atMs
        if (step.kind == StepKind.Down) {
            if (fingers.isEmpty()) downMs = eventMs
            fingers.add(Finger(step.finger))
        }
        val index = fingers.indexOfFirst { it.properties.id == step.finger }
        val finger = fingers[index]
        finger.coords.x = step.x
        finger.coords.y = step.y
        val single = fingers.size == 1
        val indexBits = index shl MotionEvent.ACTION_POINTER_INDEX_SHIFT
        when (step.kind) {
            StepKind.Down -> send(if (single) MotionEvent.ACTION_DOWN else MotionEvent.ACTION_POINTER_DOWN or indexBits, eventMs)
            StepKind.Move -> send(MotionEvent.ACTION_MOVE, eventMs)
            StepKind.Up -> {
                send(if (single) MotionEvent.ACTION_UP else MotionEvent.ACTION_POINTER_UP or indexBits, eventMs)
                fingers.remove(finger)
            }
        }
    }

    // Past Window.Callback, where only the system's events arrive: that alone tells a real touch from a sent one.
    private fun send(action: Int, eventMs: Long) {
        window.decorView.getLocationOnScreen(windowOrigin)
        val (left, top) = windowOrigin
        val coords =
            Array(fingers.size) { index ->
                MotionEvent.PointerCoords(fingers[index].coords).apply {
                    x += left
                    y += top
                }
            }
        val event =
            MotionEvent.obtain(
                downMs,
                eventMs,
                action,
                fingers.size,
                Array(fingers.size) { fingers[it].properties },
                coords,
                0, // metaState
                0, // buttonState
                1f, // xPrecision
                1f, // yPrecision
                NO_DEVICE,
                0, // edgeFlags
                InputDevice.SOURCE_TOUCHSCREEN,
                0, // flags
            )
        // Raw coordinates on the screen, local ones in the window, as in a system event: Compose places a touch by the raw ones.
        event.offsetLocation(-left.toFloat(), -top.toFloat())
        window.superDispatchTouchEvent(event)
        event.recycle()
    }

    private fun stepsOf(touch: DemoWindowTouch): List<Step> {
        val last = touch.moves.lastOrNull()
        return buildList {
            add(Step(touch.downMs, StepKind.Down, touch.finger, touch.xPx, touch.yPx))
            for (move in touch.moves) add(Step(touch.downMs + move.atMs, StepKind.Move, touch.finger, move.xPx, move.yPx))
            add(Step(touch.liftMs, StepKind.Up, touch.finger, last?.xPx ?: touch.xPx, last?.yPx ?: touch.yPx))
        }
    }

    // In sending order for one time: a lift frees its finger before the next down.
    private enum class StepKind { Move, Up, Down }

    private data class Step(val atMs: Long, val kind: StepKind, val finger: Int, val x: Float, val y: Float)

    private class Finger(id: Int) {
        val properties =
            MotionEvent.PointerProperties().also {
                it.id = id
                it.toolType = MotionEvent.TOOL_TYPE_FINGER
            }
        val coords =
            MotionEvent.PointerCoords().also {
                it.pressure = 1f
                it.size = 1f
            }
    }

    private companion object {
        // MotionEvent.getDeviceId: 0 = no physical device.
        const val NO_DEVICE = 0
    }
}
