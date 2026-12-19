package com.dpcraft.zenezing.services.state.api

import com.dpcraft.zenezing.domain.gesture.GestureDirection
import com.dpcraft.zenezing.domain.gesture.GestureSlot
import com.dpcraft.zenezing.domain.gesture.GestureSlots

/** One axis's lane after the lift: at rest, held (Release Hold), or gliding back. Never saved. */
sealed interface Lane {
    val value: Float

    data object Idle : Lane {
        override val value = 0f
    }

    /** Kept after the lift (Release Hold) until the next gesture starts. */
    data class Held(override val value: Float) : Lane

    /** Gliding back from [from] over [durationMs]; [startNs] is the first frame's time, [NOT_STARTED] before it. */
    data class Gliding(override val value: Float, val from: Float, val durationMs: Int, val startNs: Long) : Lane

    companion object {
        const val NOT_STARTED = -1L
    }
}

/** The finger that drives the gesture: its pointer id and hit point (dp, in the pad canvas). */
data class LiveGesture(val pointerId: Long, val hitXDp: Float, val hitYDp: Float)

/** The live slide, never saved: [Touching] while a finger is down, [Released] after the lift. Impossible mixes have no case. */
sealed interface GestureState {
    /** Signed travel −1..1 on X (+ right) and Y (+ up); 0 = at rest. */
    val x: Float
    val y: Float
    val isGliding: Boolean

    /** The gesture finger is down: each axis is its travel (no lane kind). */
    data class Touching(val finger: LiveGesture, override val x: Float, override val y: Float) : GestureState {
        override val isGliding: Boolean get() = false
    }

    /** No finger: each axis is a lane (at rest, held, or gliding back). */
    data class Released(val laneX: Lane, val laneY: Lane) : GestureState {
        override val x: Float get() = laneX.value
        override val y: Float get() = laneY.value
        override val isGliding: Boolean get() = laneX is Lane.Gliding || laneY is Lane.Gliding
    }

    companion object {
        /** No finger, both lanes at rest: the start state. */
        val NONE: GestureState = Released(Lane.Idle, Lane.Idle)
    }
}

/** The direction slot the X lane's sign picks (right for + and 0). */
fun xSlot(slots: GestureSlots, value: Float): GestureSlot = slots.of(xDirection(value))

/** The direction slot the Y lane's sign picks (up for + and 0). */
fun ySlot(slots: GestureSlots, value: Float): GestureSlot = slots.of(yDirection(value))

private fun xDirection(value: Float): GestureDirection = if (value < 0f) GestureDirection.Left else GestureDirection.Right

private fun yDirection(value: Float): GestureDirection = if (value < 0f) GestureDirection.Down else GestureDirection.Up
