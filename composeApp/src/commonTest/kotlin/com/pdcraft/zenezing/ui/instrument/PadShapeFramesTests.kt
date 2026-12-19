package com.pdcraft.zenezing.ui.instrument

import kotlin.test.Test
import kotlin.test.assertEquals

/** The pad shapes' frame clock, stepped by hand as the canvas's frame loop does on the grid's steps. */
@Suppress("FunctionName")
class PadShapeFramesTests {
    private val frames = PadShapeFrames(PADS)

    @Test
    fun NothingTurned_NoFrames_EveryClockIdle() {
        assertEquals(PadShapeFrames.NO_FRAMES, frames.frame(T0))
        assertEquals(0L, frames.movingPads())
        assertEquals(0L, frames.heldPads)
        for (pad in 0 until PADS) assertEquals(IDLE_MS, frames.msSinceTurn(pad))
    }

    // A turn without a hold moves from the next step, held (at the outline it turns from) until then; a step every step until its
    // length is up; then the clock is idle. The pads' layer redraws on the step it starts, not at the touch.
    @Test
    fun ATurn_StartsOnTheNextStep_AndRunsStepsUntilItsLengthIsUp() {
        frames.turn(PAD, holdMs = 0f, lengthMs = 100f)
        assertEquals(0L, frames.movingPads())
        assertEquals(1L shl PAD, frames.heldPads)
        assertEquals(0, frames.turnSteps())
        assertEquals(0f, frames.msSinceTurn(PAD))
        assertEquals(0L, frames.frame(T0))
        assertEquals(1L shl PAD, frames.movingPads())
        assertEquals(0L, frames.heldPads)
        assertEquals(1, frames.turnSteps())
        assertEquals(0f, frames.msSinceTurn(PAD))
        assertEquals(0L, frames.frame(T0 + 16 * MS))
        assertEquals(16f, frames.msSinceTurn(PAD), TOLERANCE)
        assertEquals(PadShapeFrames.NO_FRAMES, frames.frame(T0 + 100 * MS))
        assertEquals(0L, frames.movingPads())
        assertEquals(IDLE_MS, frames.msSinceTurn(PAD))
        assertEquals(1, frames.turnSteps())
    }

    // A celebration's return: held (drawn in the pads' layer, no frames) while the sleigh rides, then moving frame by frame.
    @Test
    fun AHeldTurn_SleepsThroughItsHold_ThenMovesFrameByFrame() {
        frames.turn(PAD, holdMs = 3_500f, lengthMs = 6_500f)
        assertEquals(0L, frames.movingPads())
        assertEquals(1L shl PAD, frames.heldPads)
        assertEquals(3_500 * MS, frames.frame(T0))
        assertEquals(1L shl PAD, frames.heldPads)
        assertEquals(0f, frames.msSinceTurn(PAD))
        assertEquals(0L, frames.frame(T0 + 3_500 * MS))
        assertEquals(1L shl PAD, frames.movingPads())
        assertEquals(0L, frames.heldPads)
        assertEquals(3_500f, frames.msSinceTurn(PAD), TOLERANCE)
        assertEquals(PadShapeFrames.NO_FRAMES, frames.frame(T0 + 6_500 * MS))
        assertEquals(0L, frames.movingPads())
        assertEquals(0L, frames.heldPads)
    }

    // A pop moves the pad from the next step; its hit clock draws it, so the frames only wake to end it.
    @Test
    fun APop_MovesFromTheNextStep_AndWakesOnlyToEndIt() {
        frames.pop(PAD, lengthMs = 300f)
        assertEquals(0L, frames.movingPads())
        assertEquals(300 * MS, frames.frame(T0))
        assertEquals(1L shl PAD, frames.movingPads())
        assertEquals(PadShapeFrames.NO_FRAMES, frames.frame(T0 + 300 * MS))
        assertEquals(0L, frames.movingPads())
    }

    // Several pads: the earliest wake wins; a pad moving frame by frame asks for the next frame.
    @Test
    fun SeveralPads_TheEarliestWakeWins() {
        frames.pop(PAD, lengthMs = 300f)
        frames.turn(OTHER, holdMs = 200f, lengthMs = 400f)
        assertEquals(200 * MS, frames.frame(T0))
        assertEquals(0L, frames.frame(T0 + 200 * MS))
        assertEquals((1L shl PAD) or (1L shl OTHER), frames.movingPads())
        assertEquals(0L, frames.frame(T0 + 350 * MS))
        assertEquals(1L shl OTHER, frames.movingPads())
        assertEquals(PadShapeFrames.NO_FRAMES, frames.frame(T0 + 400 * MS))
    }

    // A new turn replaces a held one: it moves from the next step, no longer held.
    @Test
    fun ANewTurn_ReplacesAHeldOne() {
        frames.turn(PAD, holdMs = 3_500f, lengthMs = 6_500f)
        frames.frame(T0)
        frames.turn(PAD, holdMs = 0f, lengthMs = 100f)
        assertEquals(0L, frames.movingPads())
        assertEquals(0L, frames.frame(T0 + 33 * MS))
        assertEquals(0L, frames.heldPads)
        assertEquals(1L shl PAD, frames.movingPads())
        assertEquals(0f, frames.msSinceTurn(PAD))
        assertEquals(2, frames.turnSteps())
    }

    private companion object {
        const val PADS = 9
        const val PAD = 4
        const val OTHER = 0
        const val MS = 1_000_000L
        const val T0 = 5_000 * MS
        const val IDLE_MS = Float.MAX_VALUE
        const val TOLERANCE = 1e-3f
    }
}
