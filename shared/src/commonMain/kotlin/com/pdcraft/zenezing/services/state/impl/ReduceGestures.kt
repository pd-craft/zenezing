package com.pdcraft.zenezing.services.state.impl

import com.pdcraft.zenezing.domain.gesture.GestureDirection
import com.pdcraft.zenezing.domain.gesture.GestureMath
import com.pdcraft.zenezing.domain.gesture.GestureRelease
import com.pdcraft.zenezing.domain.gesture.GestureSlot
import com.pdcraft.zenezing.domain.gesture.MacroPositions
import com.pdcraft.zenezing.services.state.api.GestureEnded
import com.pdcraft.zenezing.services.state.api.GestureMoved
import com.pdcraft.zenezing.services.state.api.GestureStarted
import com.pdcraft.zenezing.services.state.api.GestureState
import com.pdcraft.zenezing.services.state.api.GestureTick
import com.pdcraft.zenezing.services.state.api.Lane
import com.pdcraft.zenezing.services.state.api.LiveGesture
import com.pdcraft.zenezing.services.state.api.SetGestureSlot
import com.pdcraft.zenezing.services.state.api.SetMacro
import com.pdcraft.zenezing.services.state.api.SetMacroStrength
import com.pdcraft.zenezing.services.state.api.State
import com.pdcraft.zenezing.services.state.api.xSlot
import com.pdcraft.zenezing.services.state.api.ySlot

internal fun reduceGestureSlot(state: State, action: SetGestureSlot): Result {
    val old = state.gestureSlots.of(action.direction)
    val slot = action.slot
    if (slot == old) return Result.NoChange
    val gesture = if (slot.target == old.target) state.gesture else clearAxis(state.gesture, action.direction)
    return Result.Applied(
        state.withGestureSlots(
            state.gestureSlots.with(action.direction, slot),
            gesture,
            dirtyPresetOnUserEdit(state, action.source),
        ),
    )
}

internal fun reduceMacro(state: State, action: SetMacro): Result {
    val position = MacroPositions.clamp(action.position)
    return when {
        !action.position.isFinite() -> Result.Rejected
        position == state.macros.of(action.macro) -> Result.NoChange
        else ->
            Result.Applied(
                state.withMacros(state.macros.with(action.macro, position), dirtyPresetOnUserEdit(state, action.source)),
            )
    }
}

internal fun reduceMacroStrength(state: State, action: SetMacroStrength): Result {
    if (!action.percent.isFinite()) return Result.Rejected
    val strengths = state.macroStrengths.with(action.effect, action.percent)
    return if (strengths == state.macroStrengths) {
        Result.NoChange
    } else {
        Result.Applied(state.withMacroStrengths(strengths, dirtyPresetOnUserEdit(state, action.source)))
    }
}

internal fun reduceGestureStarted(state: State, action: GestureStarted): Result {
    val finite = action.xDp.isFinite() && action.yDp.isFinite()
    if (!finite || state.gesture is GestureState.Touching) return if (finite) Result.NoChange else Result.Rejected
    // The new gesture finger clears held and gliding values: its axes start from 0.
    val finger = LiveGesture(action.pointerId, action.xDp, action.yDp)
    return Result.Applied(state.withGesture(GestureState.Touching(finger, x = 0f, y = 0f)))
}

internal fun reduceGestureMoved(state: State, action: GestureMoved): Result {
    val live = (state.gesture as? GestureState.Touching)?.finger?.takeIf { it.pointerId == action.pointerId }
    val finite = action.xDp.isFinite() && action.yDp.isFinite()
    if (live == null || !finite) return if (finite) Result.NoChange else Result.Rejected
    val dx = action.xDp - live.hitXDp
    // Screen y grows downwards; the Y axis is + up.
    val dy = live.hitYDp - action.yDp
    val spanDp = state.settings.gestureSpan.spanDp
    val x = GestureMath.travel(along = dx, across = dy, spanDp = spanDp)
    val y = GestureMath.travel(along = dy, across = dx, spanDp = spanDp)
    val moved = x != state.gesture.x || y != state.gesture.y
    return if (moved) Result.Applied(state.withGesture(GestureState.Touching(live, x = x, y = y))) else Result.NoChange
}

internal fun reduceGestureEnded(state: State, action: GestureEnded): Result {
    val gesture = state.gesture
    val isLive = gesture is GestureState.Touching && gesture.finger.pointerId == action.pointerId
    return if (isLive) reduceGestureStopped(state) else Result.NoChange
}

internal fun reduceGestureStopped(state: State): Result {
    if (state.gesture !is GestureState.Touching) return Result.NoChange
    val x = state.gesture.x
    val y = state.gesture.y
    return Result.Applied(
        state.withGesture(GestureState.Released(released(x, xSlot(state.gestureSlots, x)), released(y, ySlot(state.gestureSlots, y)))),
    )
}

internal fun reduceGestureTick(state: State, action: GestureTick): Result {
    val gesture = state.gesture as? GestureState.Released
    if (gesture == null || !gesture.isGliding) return Result.NoChange
    return Result.Applied(
        state.withGesture(gesture.copy(laneX = advance(gesture.laneX, action.frameNs), laneY = advance(gesture.laneY, action.frameNs))),
    )
}

private fun released(value: Float, slot: GestureSlot): Lane =
    if (value == 0f) {
        Lane.Idle
    } else {
        when (val release = slot.release) {
            GestureRelease.Off -> Lane.Idle
            GestureRelease.Hold -> Lane.Held(value)
            is GestureRelease.Glide -> Lane.Gliding(value, from = value, durationMs = release.ms, startNs = Lane.NOT_STARTED)
        }
    }

private fun advance(lane: Lane, frameNs: Long): Lane {
    if (lane !is Lane.Gliding) return lane
    val value = if (lane.startNs == Lane.NOT_STARTED) lane.from else GestureMath.glide(lane.from, frameNs - lane.startNs, lane.durationMs)
    return when {
        lane.startNs == Lane.NOT_STARTED -> lane.copy(startNs = frameNs)
        value == 0f -> Lane.Idle
        else -> lane.copy(value = value)
    }
}

private fun clearAxis(gesture: GestureState, direction: GestureDirection): GestureState =
    when (gesture) {
        is GestureState.Touching -> when (direction) {
            GestureDirection.Left, GestureDirection.Right -> if (gesture.x == 0f) gesture else gesture.copy(x = 0f)
            GestureDirection.Up, GestureDirection.Down -> if (gesture.y == 0f) gesture else gesture.copy(y = 0f)
        }
        is GestureState.Released -> when (direction) {
            GestureDirection.Left, GestureDirection.Right -> if (gesture.laneX == Lane.Idle) gesture else gesture.copy(laneX = Lane.Idle)
            GestureDirection.Up, GestureDirection.Down -> if (gesture.laneY == Lane.Idle) gesture else gesture.copy(laneY = Lane.Idle)
        }
    }
