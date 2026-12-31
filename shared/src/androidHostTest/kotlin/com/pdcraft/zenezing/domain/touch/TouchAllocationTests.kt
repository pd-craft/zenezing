package com.pdcraft.zenezing.domain.touch

import com.pdcraft.zenezing.domain.settings.Settings
import java.lang.management.ManagementFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The per-hit functions run on pointer-down (the note path), where nothing may allocate; JVM proxy for the phone's runtime. */
class TouchAllocationTests {
    private val threads = ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean

    private fun hitBurst(): Float {
        var sum = 0f
        for (v in -1 until 130) {
            val x = v * 2.5f
            val pad =
                GridHitTest.padAt(x = x, y = x, canvasWidth = CANVAS, canvasHeight = CANVAS, centreX = CENTRE_X, centreY = CENTRE_Y)
            if (pad == GridHitTest.NO_HIT) continue
            val i = pad.value
            val fraction = HitStrength.padHeightFraction(y = x, padTop = CENTRE_Y[i] - PAD_SIDE / 2f, padSide = PAD_SIDE)
            val strength = HitStrength.forTouch(fraction, minVelocity = HitStrength.MIN, maxVelocity = HitStrength.MAX)
            val fixed = HitStrength.forTouch(fraction, minVelocity = v, maxVelocity = v)
            sum += i + HitStrength.gain(strength, VOLUME_DB) + HitStrength.layer(strength, LAYER_STARTS) + fixed
        }
        return sum
    }

    private fun pianoBurst(field: TouchField): Float {
        var sum = 0f
        for (v in -1 until 130) {
            val y = v * 1.6f
            val key = field.keyAt(x = v * 12f, y = y)
            if (key == NO_KEY) continue
            sum += field.padOf(key).value + field.heightAt(key, y)
        }
        return sum
    }

    @Test
    fun perHitFunctionsDoNotAllocate() = assertNoAllocation { hitBurst() }

    @Test
    fun pianoKeysDoNotAllocate() {
        for (shown in PianoShown.entries) {
            val keys = PianoKeys(shown, width = 1500f, height = 200f, blackShare = pianoBlackShare(shown, viewOpen = false))
            assertNoAllocation { pianoBurst(keys) }
        }
    }

    // Not a (() -> Float): its result would be boxed.
    private fun interface Burst {
        fun play(): Float
    }

    private fun assertNoAllocation(burst: Burst) {
        var sum = 0f
        threads.currentThreadAllocatedBytes
        repeat(WARM_UP_ROUNDS) { sum += burst.play() }
        // The least over a few rounds. The JVM allocates on this thread too: when a method is hot enough for the optimising compiler, its
        // caller first makes the String constants of the method's class, once per class (PadIndex: 64 bytes; JDK 21, 2026-12-22). When
        // that comes depends on the tests before and the load. An allocation per hit shows in every round.
        var allocatedBytes = Long.MAX_VALUE
        repeat(MEASURED_ROUNDS) {
            val before = threads.currentThreadAllocatedBytes
            sum += burst.play()
            allocatedBytes = minOf(allocatedBytes, threads.currentThreadAllocatedBytes - before)
        }
        assertEquals(0L, allocatedBytes)
        assertTrue(sum > 0f)
    }

    private companion object {
        // Enough to load and initialise the classes; kept short so the measured burst runs interpreted or C1-compiled, which have no
        // escape analysis that could hide a box the phone's runtime would allocate.
        const val WARM_UP_ROUNDS = 3
        const val MEASURED_ROUNDS = 3
        const val CANVAS = 300f
        const val PAD_SIDE = 80f
        val VOLUME_DB = HitStrength.packDbRange(minDb = -48f, maxDb = 3f)
        val LAYER_STARTS = HitStrength.packLayerStarts(Settings.DEFAULT_MEDIUM_FROM, Settings.DEFAULT_LOUD_FROM)
        val CENTRE = floatArrayOf(50f, 150f, 250f)
        val CENTRE_X = FloatArray(PadConfig.ROWS * PadConfig.COLUMNS) { CENTRE[it % PadConfig.COLUMNS] }
        val CENTRE_Y = FloatArray(PadConfig.ROWS * PadConfig.COLUMNS) { CENTRE[it / PadConfig.COLUMNS] }
    }
}
