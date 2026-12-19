package com.pdcraft.zenezing.ui.components

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@Suppress("FunctionName")
class SliderGestureLogicTests {
    @Test
    fun DragAxis_StaysUndecidedUnderTouchSlopForJitter() {
        assertEquals(SliderDragAxis.Undecided, decideSliderDragAxis(dx = 1f, dy = 0f, touchSlopPx = 8f))
        assertEquals(SliderDragAxis.Undecided, decideSliderDragAxis(dx = 5f, dy = 5f, touchSlopPx = 8f))
    }

    @Test
    fun DragAxis_YieldsToVerticalScrollWhenVerticalDominates() {
        assertEquals(SliderDragAxis.Vertical, decideSliderDragAxis(dx = 4f, dy = 10f, touchSlopPx = 8f))
        assertEquals(SliderDragAxis.Vertical, decideSliderDragAxis(dx = -2f, dy = -9f, touchSlopPx = 8f))
    }

    @Test
    fun DragAxis_StartsHorizontalDragPastTouchSlop() {
        assertEquals(SliderDragAxis.Horizontal, decideSliderDragAxis(dx = 10f, dy = 4f, touchSlopPx = 8f))
        assertEquals(SliderDragAxis.Horizontal, decideSliderDragAxis(dx = -8f, dy = 0f, touchSlopPx = 8f))
    }

    @Test
    fun DraggedPosition_MovesRelativeAndClamps() {
        assertEquals(0.75f, draggedSliderPosition(startPosition = 0.5f, dxPx = 50f, trackWidthPx = 200f), 1e-5f)
        assertEquals(0f, draggedSliderPosition(startPosition = 0.2f, dxPx = -100f, trackWidthPx = 200f), 1e-5f)
        assertEquals(1f, draggedSliderPosition(startPosition = 0.8f, dxPx = 100f, trackWidthPx = 200f), 1e-5f)
    }

    @Test
    fun DoubleTap_TriggersOnlyWithinTimeAndDistance() {
        val first = evaluateSliderTap(previous = null, tap = TapRecord(1000L, 100f, 20f), maxIntervalMs = 350L, maxDistancePx = 72f)
        assertFalse(first.triggered)
        assertNotNull(first.nextRecord)

        // Second tap within 350 ms and 72 px -> triggers reset and clears record.
        val second = evaluateSliderTap(first.nextRecord, tap = TapRecord(1250L, 120f, 30f), maxIntervalMs = 350L, maxDistancePx = 72f)
        assertTrue(second.triggered)
        assertNull(second.nextRecord)

        // Too slow (> 350 ms) -> does not trigger.
        val tooSlow = evaluateSliderTap(first.nextRecord, tap = TapRecord(1400L, 100f, 20f), maxIntervalMs = 350L, maxDistancePx = 72f)
        assertFalse(tooSlow.triggered)

        // Too far (> 72 px) -> does not trigger.
        val tooFar = evaluateSliderTap(first.nextRecord, tap = TapRecord(1200L, 200f, 20f), maxIntervalMs = 350L, maxDistancePx = 72f)
        assertFalse(tooFar.triggered)
    }
}
