package com.pdcraft.zenezing.ui.instrument

import com.pdcraft.zenezing.domain.settings.Settings
import com.pdcraft.zenezing.domain.touch.GridHitTest
import com.pdcraft.zenezing.domain.touch.HitStrength
import com.pdcraft.zenezing.domain.touch.PadIndex
import com.pdcraft.zenezing.domain.touch.PianoKeys
import com.pdcraft.zenezing.domain.touch.PianoShown
import kotlin.test.Test
import kotlin.test.assertEquals

@Suppress("FunctionName")
class PadTouchTests {
    // Two rows of 11 white keys, 100 × 200 px each, black keys 100 px long: here a key's number is not its pad's.
    private val field = PianoKeys(PianoShown.TwoRows, width = 1100f, height = 400f, blackShare = 0.5f)
    private val pointers = PointerTable(POINTER_SLOTS)
    private var plays = true
    private val calls = mutableListOf<String>()

    private val downs =
        PadDowns(
            field,
            pointers,
            onPadDown = { pad, strength, layer, gain, heightFraction, eventTimeNanos ->
                calls += "down ${pad.value} $strength $layer $gain $heightFraction $eventTimeNanos"
                plays
            },
            velocityRange = {
                HitStrength.packVelocityRange(20, 100) or
                    HitStrength.packLayerStarts(Settings.DEFAULT_MEDIUM_FROM, Settings.DEFAULT_LOUD_FROM)
            },
            volumeRange = { HitStrength.packDbRange(minDb = 0f, maxDb = 0f) },
            onPlayed = { key, pad, strength, eventTimeNanos -> calls += "played $key ${pad.value} $strength $eventTimeNanos" },
        )

    @Test
    fun Down_PlaysTheKeysPadThenReportsTheKey() {
        // The upper row's first key at its bottom edge, its loudest end: pad 12 at the range's top.
        downs.down(pointerId = 7L, x = 50f, y = 199.99f, eventTimeNanos = 5L)
        assertEquals("down 12 100 ${HitStrength.MEDIUM} 1.0", calls.first().split(' ').take(5).joinToString(" "))
        assertEquals("played 0 12 100 5", calls.last())
        assertEquals(2, calls.size)
        assertEquals(PadIndex(12), pointers.padOf(7L))
    }

    @Test
    fun Down_ThatPlaysNoNoteIsHeldButNotReported() {
        plays = false
        // The lower row's first key where its strength range starts, its softest end: pad 0 at the range's bottom.
        downs.down(pointerId = 7L, x = 50f, y = 300f, eventTimeNanos = 5L)
        assertEquals(listOf("down 0 20 ${HitStrength.SOFT} 1.0 1.0 5"), calls)
        assertEquals(PadIndex(0), pointers.padOf(7L))
    }

    @Test
    fun Down_OutsideTheCanvasDoesNothing() {
        downs.down(pointerId = 7L, x = -1f, y = 300f, eventTimeNanos = 5L)
        assertEquals(emptyList(), calls)
        assertEquals(GridHitTest.NO_HIT, pointers.padOf(7L))
    }
}
