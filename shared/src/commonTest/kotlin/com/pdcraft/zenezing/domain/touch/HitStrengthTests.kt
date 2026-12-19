package com.pdcraft.zenezing.domain.touch

import kotlin.math.abs
import kotlin.math.log10
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HitStrengthTests {
    private fun db(gain: Float): Double = 20.0 * log10(gain.toDouble())

    // The owner's values (design 2026-12-12): top 5 % plays 127; +3 dB at 127, −32 dB at 1; a 3 × 3 grid; layers by thirds.
    @Test
    fun configurationHoldsTheOwnerValues() {
        assertEquals(0.05f, PadConfig.TOUCH_TOP)
        assertEquals(3.0, PadConfig.TOP_DB)
        assertEquals(-32.0, PadConfig.BOTTOM_DB)
        assertEquals(3, PadConfig.ROWS)
        assertEquals(3, PadConfig.COLUMNS)
        assertEquals(9, PadConfig.PAD_BUS_COUNT)
        assertEquals(36, PadConfig.MAX_PAD_COUNT)
        assertEquals(43, PadConfig.MEDIUM_FROM)
        assertEquals(86, PadConfig.LOUD_FROM)
    }

    @Test
    fun layerByThirds() {
        val cases = arrayOf(
            1 to HitStrength.SOFT, 42 to HitStrength.SOFT,
            43 to HitStrength.MEDIUM, 85 to HitStrength.MEDIUM,
            86 to HitStrength.LOUD, 127 to HitStrength.LOUD,
        )
        for ((strength, layer) in cases) assertEquals(layer, HitStrength.layer(strength), "strength $strength")
        assertEquals(HitStrength.MEDIUM, HitStrength.layer(PadConfig.MEDIUM_FROM))
        assertEquals(HitStrength.SOFT, HitStrength.layer(PadConfig.MEDIUM_FROM - 1))
        assertEquals(HitStrength.LOUD, HitStrength.layer(PadConfig.LOUD_FROM))
        assertEquals(HitStrength.MEDIUM, HitStrength.layer(PadConfig.LOUD_FROM - 1))
    }

    // +3 dB at 127 (engine/core/engine.cpp kMaxHitGain holds the same linear gain), −32 dB at 1, −5.6 dB at 64.
    @Test
    fun gainEndsAndMiddle() {
        assertEquals(1.4125375f, HitStrength.gain(127), 1e-6f)
        assertEquals(3.0, db(HitStrength.gain(127)), 1e-4)
        assertEquals(-32.0, db(HitStrength.gain(1)), 1e-4)
        // dB(64) = 3 − 35 · (63/126)² = −5.75
        assertEquals(-5.75, db(HitStrength.gain(64)), 1e-4)
    }

    // One continuous curve: rising, its dB steps shrink toward 127, and no step at the layer boundaries (42/43, 85/86) is larger than
    // the step just below it, so changing layer adds no jump in gain.
    @Test
    fun gainCurveIsContinuousAcrossLayers() {
        var previousStep = Double.MAX_VALUE
        for (v in 1 until 127) {
            val step = db(HitStrength.gain(v + 1)) - db(HitStrength.gain(v))
            assertTrue(step > 0.0, "rising at $v")
            assertTrue(step < previousStep, "step shrinks at $v")
            previousStep = step
        }
        for (boundary in intArrayOf(PadConfig.MEDIUM_FROM, PadConfig.LOUD_FROM)) {
            val across = db(HitStrength.gain(boundary)) - db(HitStrength.gain(boundary - 1))
            val below = db(HitStrength.gain(boundary - 1)) - db(HitStrength.gain(boundary - 2))
            assertTrue(across < below, "step at $boundary")
        }
        // The step 42 → 43 on the curve: 35 · ((85² − 84²) / 126²) = 0.3726 dB.
        assertEquals(0.3726, db(HitStrength.gain(43)) - db(HitStrength.gain(42)), 1e-3)
    }

    // Strength 0 plays as 1; above 127 plays as 127.
    @Test
    fun clampsOutOfRange() {
        val cases = arrayOf(0 to 1, -5 to 1, 128 to 127, 1000 to 127)
        for ((strength, expected) in cases) {
            assertEquals(expected, HitStrength.clamp(strength), "clamp $strength")
            assertEquals(HitStrength.layer(expected), HitStrength.layer(strength), "layer $strength")
            assertEquals(HitStrength.gain(expected), HitStrength.gain(strength), "gain $strength")
        }
    }

    // The top 5 % of the pad plays 127, then a straight line down to 1 at the bottom edge.
    @Test
    fun strengthFromHeightLine() {
        val cases = arrayOf(
            0f to 127, 0.05f to 127, 0.06f to 126,
            // middle of the line: 127 − (0.525 − 0.05) / 0.95 · 126 = 64
            0.525f to 64,
            0.99f to 2, 1f to 1,
        )
        for ((fraction, expected) in cases) assertEquals(expected, HitStrength.strengthFromHeight(fraction), "fraction $fraction")
        var previous = HitStrength.MAX
        for (k in 0..1000) {
            val strength = HitStrength.strengthFromHeight(k / 1000f)
            assertTrue(strength <= previous && strength >= HitStrength.MIN, "falls at $k")
            previous = strength
        }
    }

    // Outside 0..1 the line holds its ends; NaN plays the quietest strength.
    @Test
    fun strengthFromHeightClamps() {
        val cases = arrayOf(-0.5f to 127, -100f to 127, 1.5f to 1, 100f to 1, Float.NaN to 1)
        for ((fraction, expected) in cases) assertEquals(expected, HitStrength.strengthFromHeight(fraction), "fraction $fraction")
    }

    // Height within a pad of side 200 with its top at 100: above the pad counts as its top, below as its bottom.
    @Test
    fun padHeightFractionClampsToThePad() {
        val cases = arrayOf(100f to 0f, 110f to 0.05f, 200f to 0.5f, 300f to 1f, 50f to 0f, 360f to 1f)
        for ((y, expected) in cases) assertEquals(expected, HitStrength.padHeightFraction(y = y, padTop = 100f, padSide = 200f), "y $y")
        // The left-right position does not enter: the function takes no x.
        assertTrue(abs(HitStrength.padHeightFraction(y = 199f, padTop = 100f, padSide = 200f) - 0.495f) < 1e-6f)
    }

    // Velocity range: bottom plays minVelocity, top band plays maxVelocity, linear in between; equal bounds give fixed velocity.
    @Test
    fun velocityRangeAndFixedVelocity() {
        // Full range 1..127 matches strengthFromHeight.
        assertEquals(127, HitStrength.forTouch(0f, HitStrength.MIN, HitStrength.MAX))
        assertEquals(64, HitStrength.forTouch(0.525f, HitStrength.MIN, HitStrength.MAX))
        assertEquals(1, HitStrength.forTouch(1f, HitStrength.MIN, HitStrength.MAX))

        // Narrow range 40..100: top band = 100, middle (0.525) = 70, bottom = 40, NaN = 40.
        assertEquals(100, HitStrength.forTouch(0f, 40, 100))
        assertEquals(100, HitStrength.forTouch(PadConfig.TOUCH_TOP, 40, 100))
        assertEquals(70, HitStrength.forTouch(0.525f, 40, 100))
        assertEquals(40, HitStrength.forTouch(1f, 40, 100))
        assertEquals(40, HitStrength.forTouch(Float.NaN, 40, 100))

        // Equal bounds give fixed velocity regardless of height (including NaN).
        assertEquals(80, HitStrength.forTouch(0f, 80, 80))
        assertEquals(80, HitStrength.forTouch(0.5f, 80, 80))
        assertEquals(80, HitStrength.forTouch(1f, 80, 80))
        assertEquals(80, HitStrength.forTouch(Float.NaN, 80, 80))

        // Pack / unpack round-trip.
        val packed = HitStrength.packVelocityRange(35, 115)
        assertEquals(35, HitStrength.unpackMinVelocity(packed))
        assertEquals(115, HitStrength.unpackMaxVelocity(packed))
    }
}
