package com.pdcraft.zenezing.domain.demo

import com.pdcraft.zenezing.domain.touch.GridHitTest

/**
 * The least length of the time slots a slide is thinned to, in ms: a frame of a 120 Hz screen, so the replayed slide has a new place
 * for each frame.
 */
const val MOVE_SLOT_MS = 8L

/** From the first down to the last lift, in ms. */
val DemoTake.lengthMs: Long get() = touches.maxOfOrNull { it.downMs + it.holdMs } ?: 0L

/**
 * The take of [touches] seen on [grid], the way back of [demoTouches]: only those that went down on the pad canvas, with time 0 at the
 * first of them; [DemoTakeResult.Refused] when they break the format's limits. The touches' times may count from any moment, in any
 * order. A down between the pads or beside them moves to the edge of the pad it played.
 */
fun recordedTake(touches: List<DemoWindowTouch>, grid: DemoGrid): DemoTakeResult {
    val played = touches.filter { grid.padAt(it.xPx, it.yPx) != GridHitTest.NO_HIT }.sortedBy { it.downMs }
    val startMs = played.firstOrNull()?.downMs ?: 0L
    val takeTouches = played.map { takeTouch(it, grid, startMs) }
    return if (isPlayable(takeTouches)) DemoTakeResult.Playable(DemoTake(takeTouches)) else DemoTakeResult.Refused
}

private fun takeTouch(touch: DemoWindowTouch, grid: DemoGrid, startMs: Long): DemoTakeTouch {
    val layout = grid.layout
    val pad = grid.padAt(touch.xPx, touch.yPx).value
    val holdMs = maxOf(touch.liftMs - touch.downMs, MIN_MS_AFTER_DOWN)
    // Android foretells a place between two samples, so a move may carry a later time than the next one or the lift. It never makes the
    // hold longer: the finger's id may be down again right after the lift.
    val moves = touch.moves.map { it.copy(atMs = it.atMs.coerceIn(MIN_MS_AFTER_DOWN, holdMs)) }.sortedBy { it.atMs }
    return DemoTakeTouch(
        downMs = touch.downMs - startMs,
        finger = touch.finger,
        pad = pad,
        xFraction = ((touch.xPx - layout.padLeftPx[pad]) / layout.padWidthPx).coerceIn(0f, 1f),
        yFraction = ((touch.yPx - layout.padTopPx[pad]) / layout.padHeightPx).coerceIn(0f, 1f),
        holdMs = holdMs,
        moves =
            thinned(withoutRests(touch, moves), holdMs).map { move ->
                DemoTakeMove(
                    atMs = move.atMs,
                    xDp = (move.xPx - touch.xPx) / layout.pxPerDp,
                    yDp = (move.yPx - touch.yPx) / layout.pxPerDp,
                )
            },
    )
}

// A resting finger is reported again whenever another one moves.
private fun withoutRests(touch: DemoWindowTouch, moves: List<DemoWindowMove>): List<DemoWindowMove> =
    moves.filterIndexed { index, move ->
        val before = moves.getOrNull(index - 1)
        move.xPx != (before?.xPx ?: touch.xPx) || move.yPx != (before?.yPx ?: touch.yPx)
    }

// The last move of each time slot stays, so the replay is never further behind the finger than one slot and stops where it stopped.
// A long slide gets longer slots: at most MAX_MOVES_PER_TOUCH of them cover the hold.
private fun thinned(moves: List<DemoWindowMove>, holdMs: Long): List<DemoWindowMove> {
    val slotMs = maxOf(MOVE_SLOT_MS, holdMs / MAX_MOVES_PER_TOUCH + 1)
    return moves.filterIndexed { index, move -> index == moves.lastIndex || move.atMs / slotMs != moves[index + 1].atMs / slotMs }
}
