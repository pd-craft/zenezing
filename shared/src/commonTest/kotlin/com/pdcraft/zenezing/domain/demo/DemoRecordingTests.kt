package com.pdcraft.zenezing.domain.demo

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class DemoRecordingTests {
    // Pads of 100 px, 20 px apart, 10 px inside a canvas that starts at (30, 500); 2 px per dp.
    private val grid =
        DemoGrid(
            layout =
                DemoLayout(
                    padLeftPx = List(9) { 40f + it % 3 * 120f },
                    padTopPx = List(9) { 510f + it / 3 * 120f },
                    padWidthPx = 100f,
                    padHeightPx = 100f,
                    pxPerDp = 2f,
                ),
            leftPx = 30f,
            topPx = 500f,
            widthPx = 360f,
            heightPx = 360f,
        )

    @Suppress("LongParameterList") // The fields of the touch, with the usual ones left out.
    private fun touch(
        downMs: Long,
        xPx: Float,
        yPx: Float,
        liftMs: Long,
        finger: Int = 0,
        moves: List<DemoWindowMove> = emptyList(),
    ): DemoWindowTouch = DemoWindowTouch(downMs, finger, xPx, yPx, moves, liftMs)

    private fun take(vararg touches: DemoWindowTouch): DemoTake = playable(recordedTake(touches.toList(), grid))

    private fun playable(result: DemoTakeResult): DemoTake = assertIs<DemoTakeResult.Playable>(result).take

    private fun moveTimesMs(take: DemoTake): List<Long> = take.touches.single().moves.map { it.atMs }

    @Test
    fun TwoFingersAndASlide_BecomePadsFractionsAndDp() {
        // The second finger lifts first, so it comes first; the clock is the phone's.
        val chordFinger = touch(downMs = 70_120, xPx = 305f, yPx = 535f, liftMs = 70_300, finger = 1)
        val slide =
            touch(
                downMs = 70_000,
                xPx = 210f,
                yPx = 800f,
                liftMs = 70_900,
                moves = listOf(DemoWindowMove(200, 230f, 760f), DemoWindowMove(400, 230f, 640f)),
            )
        val expected =
            DemoTake(
                listOf(
                    DemoTakeTouch(
                        downMs = 0,
                        finger = 0,
                        pad = 7,
                        xFraction = 0.5f,
                        yFraction = 0.5f,
                        holdMs = 900,
                        moves = listOf(DemoTakeMove(200, 10f, -20f), DemoTakeMove(400, 10f, -80f)),
                    ),
                    DemoTakeTouch(
                        downMs = 120,
                        finger = 1,
                        pad = 2,
                        xFraction = 0.25f,
                        yFraction = 0.25f,
                        holdMs = 180,
                        moves = emptyList(),
                    ),
                ),
            )
        assertEquals(expected, take(chordFinger, slide))
        assertEquals(900, expected.lengthMs)
    }

    @Test
    fun ATouchOffTheCanvas_IsLeftOutAndDoesNotStartTheTime() {
        val header = touch(downMs = 1_000, xPx = 90f, yPx = 499f, liftMs = 1_100)
        val onPad = touch(downMs = 3_000, xPx = 90f, yPx = 560f, liftMs = 3_100)
        val recorded = take(header, onPad).touches.single()
        assertEquals(0, recorded.downMs)
        assertEquals(0, recorded.pad)
        assertEquals(DemoTake(emptyList()), take(header))
        assertEquals(0, take(header).lengthMs)
    }

    @Test
    fun ATouchBetweenPads_IsTheEdgeOfThePadItPlayed() {
        // 8 px right of pad 0's right edge and 12 px left of pad 1's left edge; then above pad 1, at the canvas's top edge.
        val gap = take(touch(downMs = 0, xPx = 148f, yPx = 560f, liftMs = 100)).touches.single()
        assertEquals(0, gap.pad)
        assertEquals(1f, gap.xFraction)
        val margin = take(touch(downMs = 0, xPx = 210f, yPx = 500f, liftMs = 100)).touches.single()
        assertEquals(1, margin.pad)
        assertEquals(0f, margin.yFraction)
    }

    @Test
    fun Moves_AreThinnedToTheLastOfEachSlot() {
        // One move per ms: 1 to 24 fall in the slots 1-7, 8-15, 16-23 and 24.
        val moves = (1L..24L).map { DemoWindowMove(it, 90f + it, 560f) }
        val slot = MOVE_SLOT_MS
        assertEquals(
            listOf(slot - 1, 2 * slot - 1, 3 * slot - 1, 3 * slot),
            moveTimesMs(take(touch(downMs = 0, xPx = 90f, yPx = 560f, liftMs = 100, moves = moves))),
        )
    }

    @Test
    fun AFingerAtRest_AddsNoMove() {
        val moves = listOf(DemoWindowMove(50, 90f, 560f), DemoWindowMove(100, 94f, 560f), DemoWindowMove(200, 94f, 560f))
        assertEquals(listOf(100L), moveTimesMs(take(touch(downMs = 0, xPx = 90f, yPx = 560f, liftMs = 300, moves = moves))))
    }

    @Test
    fun MovesOutOfTimeOrder_AreSorted_AndThoseOutsideTheHoldMoveToItsEnds() {
        val moves = listOf(DemoWindowMove(0, 91f, 560f), DemoWindowMove(40, 93f, 560f), DemoWindowMove(30, 92f, 560f))
        val recorded = take(touch(downMs = 0, xPx = 90f, yPx = 560f, liftMs = 35, moves = moves)).touches.single()
        assertEquals(listOf(MIN_MS_AFTER_DOWN, 30L, 35L), recorded.moves.map { it.atMs })
        assertEquals(listOf(0.5f, 1f, 1.5f), recorded.moves.map { it.xDp })
        assertEquals(35, recorded.holdMs)
    }

    // Android gives a lifted finger's id to the next one down, here 1 ms after a slide whose last move was foretold past its lift.
    @Test
    fun AFingerIdUsedAgainRightAfterASlide_KeepsTheTake() {
        val slide = touch(downMs = 0, xPx = 90f, yPx = 560f, liftMs = 100, moves = listOf(DemoWindowMove(104, 98f, 560f)))
        val next = touch(downMs = 101, xPx = 210f, yPx = 560f, liftMs = 200)
        assertEquals(listOf(0L to 100L, 101L to 99L), take(slide, next).touches.map { it.downMs to it.holdMs })
    }

    @Test
    fun ALongSlide_KeepsToTheMostMovesATouchMayHave() {
        val holdMs = 20_000L
        val moves = (1L..holdMs).map { DemoWindowMove(it, 90f + it % 100, 560f) }
        val kept = moveTimesMs(take(touch(downMs = 0, xPx = 90f, yPx = 560f, liftMs = holdMs, moves = moves)))
        assertTrue(kept.size in MAX_MOVES_PER_TOUCH * 9 / 10..MAX_MOVES_PER_TOUCH, "moves ${kept.size}")
        assertEquals(holdMs, kept.last())
    }

    @Test
    fun ATakeOverTheLimits_IsRefused() {
        fun takeOfMs(lengthMs: Long) = recordedTake(listOf(touch(downMs = 500, xPx = 90f, yPx = 560f, liftMs = 500 + lengthMs)), grid)
        assertIs<DemoTakeResult.Playable>(takeOfMs(MAX_TAKE_MS))
        assertEquals(DemoTakeResult.Refused, takeOfMs(MAX_TAKE_MS + 1))
    }

    @Test
    fun ARecordedTakeWrittenReadAndPlaced_IsWhereAndWhenItWasPlayed() {
        val startMs = 123_456_789L
        // Places with fractions of a px, two fingers at once, moves further apart than a slot.
        val played =
            List(12) { index ->
                val pad = index * 5 % 9
                val xPx = grid.layout.padLeftPx[pad] + 7.3f * index
                val yPx = grid.layout.padTopPx[pad] + 97.1f - 6.7f * index
                val moves = List(index % 4 * 9) { DemoWindowMove(11L * (it + 1), xPx + 1.37f * (it + 1), yPx - 3.91f * (it + 1)) }
                touch(startMs + 211L * index, xPx, yPx, liftMs = startMs + 211L * index + 400, finger = index % 2, moves = moves)
            }
        val text = writeDemoTake(playable(recordedTake(played, grid)))
        val replayed = demoTouches(playable(parseDemoTake(text)), grid.layout)
        assertEquals(played.size, replayed.size)
        played.zip(replayed).forEach { (before, after) ->
            assertEquals(before.finger, after.finger)
            assertNear(before.xPx, before.yPx, before.downMs - startMs, after.xPx, after.yPx, after.downMs)
            assertTrue(abs(before.liftMs - startMs - after.liftMs) <= 1)
            assertEquals(before.moves.size, after.moves.size)
            before.moves.zip(after.moves).forEach { (from, to) -> assertNear(from.xPx, from.yPx, from.atMs, to.xPx, to.yPx, to.atMs) }
        }
    }

    // Within 1 px and 1 ms.
    @Suppress("LongParameterList") // Two places and their times, side by side.
    private fun assertNear(xPx: Float, yPx: Float, atMs: Long, otherXPx: Float, otherYPx: Float, otherMs: Long) {
        assertTrue(abs(xPx - otherXPx) <= 1f && abs(yPx - otherYPx) <= 1f, "($xPx, $yPx) became ($otherXPx, $otherYPx)")
        assertTrue(abs(atMs - otherMs) <= 1, "$atMs ms became $otherMs ms")
    }
}
