package com.pdcraft.zenezing.domain.touch

import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.settings.Settings
import kotlin.math.abs
import kotlin.math.log10
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HitStrengthTests {
    private fun db(gain: Float): Double = 20.0 * log10(gain.toDouble())

    // The Input Volume rows' defaults: −32 dB at the softest hit, +3 dB at the hardest (owner 2026-12-21, as before the rows).
    private val defaultDb = ParameterCatalogue.defaultHitVolumeDb

    private fun gain(strength: Int): Float = HitStrength.gain(strength, defaultDb)

    private val defaultStarts = HitStrength.packLayerStarts(Settings.DEFAULT_MEDIUM_FROM, Settings.DEFAULT_LOUD_FROM)

    private fun layer(strength: Int): Int = HitStrength.layer(strength, defaultStarts)

    // The owner's values (design 2026-12-12): top 5 % plays 127; a 3 × 3 grid; the default layer starts (owner 2026-12-23).
    @Test
    fun configurationHoldsTheOwnerValues() {
        assertEquals(0.05f, PadConfig.TOUCH_TOP)
        assertEquals(3, PadConfig.ROWS)
        assertEquals(3, PadConfig.COLUMNS)
        assertEquals(9, PadConfig.PAD_BUS_COUNT)
        assertEquals(36, PadConfig.MAX_PAD_COUNT)
        assertEquals(43, Settings.DEFAULT_MEDIUM_FROM)
        assertEquals(105, Settings.DEFAULT_LOUD_FROM)
    }

    @Test
    fun layerByDefaultStarts() {
        val cases = arrayOf(
            1 to HitStrength.SOFT, 42 to HitStrength.SOFT,
            43 to HitStrength.MEDIUM, 104 to HitStrength.MEDIUM,
            105 to HitStrength.LOUD, 127 to HitStrength.LOUD,
        )
        for ((strength, expected) in cases) assertEquals(expected, layer(strength), "strength $strength")
        assertEquals(HitStrength.MEDIUM, layer(Settings.DEFAULT_MEDIUM_FROM))
        assertEquals(HitStrength.SOFT, layer(Settings.DEFAULT_MEDIUM_FROM - 1))
        assertEquals(HitStrength.LOUD, layer(Settings.DEFAULT_LOUD_FROM))
        assertEquals(HitStrength.MEDIUM, layer(Settings.DEFAULT_LOUD_FROM - 1))
    }

    // The layers start where the two starts say: medium from 20, loud from 100.
    @Test
    fun layerFollowsTheStarts() {
        val starts = HitStrength.packLayerStarts(mediumFrom = 20, loudFrom = 100)
        val cases = arrayOf(
            1 to HitStrength.SOFT, 19 to HitStrength.SOFT,
            20 to HitStrength.MEDIUM, 99 to HitStrength.MEDIUM,
            100 to HitStrength.LOUD, 127 to HitStrength.LOUD,
        )
        for ((strength, expected) in cases) assertEquals(expected, HitStrength.layer(strength, starts), "strength $strength")
    }

    // Soft and medium each keep at least one strength: medium starts in 2..126, loud above medium and at most 127.
    @Test
    fun layerStartsClampSoThatSoftAndMediumKeepAStrength() {
        assertEquals(2, Settings.clampMediumFrom(1))
        assertEquals(2, Settings.clampMediumFrom(-5))
        assertEquals(126, Settings.clampMediumFrom(127))
        assertEquals(60, Settings.clampMediumFrom(60))
        assertEquals(61, Settings.clampLoudFrom(40, mediumFrom = 60))
        assertEquals(61, Settings.clampLoudFrom(60, mediumFrom = 60))
        assertEquals(127, Settings.clampLoudFrom(200, mediumFrom = 60))
        assertEquals(90, Settings.clampLoudFrom(90, mediumFrom = 60))

        // The extreme starts: 1 still plays soft and 127 loud, and the medium layer keeps one strength.
        val lowest = HitStrength.packLayerStarts(mediumFrom = 2, loudFrom = 3)
        assertEquals(HitStrength.SOFT, HitStrength.layer(1, lowest))
        assertEquals(HitStrength.MEDIUM, HitStrength.layer(2, lowest))
        assertEquals(HitStrength.LOUD, HitStrength.layer(3, lowest))
        val highest = HitStrength.packLayerStarts(mediumFrom = 126, loudFrom = 127)
        assertEquals(HitStrength.SOFT, HitStrength.layer(125, highest))
        assertEquals(HitStrength.MEDIUM, HitStrength.layer(126, highest))
        assertEquals(HitStrength.LOUD, HitStrength.layer(127, highest))
    }

    // One Int holds the velocity range and the layer starts: each reader sees only its own bits.
    @Test
    fun layerStartsAndVelocityRangeShareOneInt() {
        val packed = HitStrength.packVelocityRange(35, 115) or HitStrength.packLayerStarts(mediumFrom = 50, loudFrom = 127)
        assertEquals(35, HitStrength.unpackMinVelocity(packed))
        assertEquals(115, HitStrength.unpackMaxVelocity(packed))
        assertEquals(HitStrength.SOFT, HitStrength.layer(49, packed))
        assertEquals(HitStrength.MEDIUM, HitStrength.layer(126, packed))
        assertEquals(HitStrength.LOUD, HitStrength.layer(127, packed))
    }

    // At the defaults: +3 dB at 127 (engine/core/engine.cpp kMaxHitGain holds the same linear gain), −32 dB at 1, −5.75 dB at 64.
    @Test
    fun gainEndsAndMiddle() {
        assertEquals(1.4125375f, gain(127), 1e-6f)
        assertEquals(3.0, db(gain(127)), 1e-4)
        assertEquals(-32.0, db(gain(1)), 1e-4)
        // dB(64) = 3 − 35 · (63/126)² = −5.75
        assertEquals(-5.75, db(gain(64)), 1e-4)
    }

    // The two ends follow the Volume rows: the softest hit plays the min, the hardest the max, the squared curve between them.
    @Test
    fun gainFollowsTheVolumeEnds() {
        val wide = HitStrength.packDbRange(minDb = -48f, maxDb = 0f)
        assertEquals(-48.0, db(HitStrength.gain(1, wide)), 1e-4)
        assertEquals(0.0, db(HitStrength.gain(127, wide)), 1e-4)
        // dB(64) = 0 − 48 · (63/126)² = −12
        assertEquals(-12.0, db(HitStrength.gain(64, wide)), 1e-4)
        val narrow = HitStrength.packDbRange(minDb = -10f, maxDb = -4f)
        assertEquals(-10.0, db(HitStrength.gain(1, narrow)), 1e-4)
        assertEquals(-4.0, db(HitStrength.gain(127, narrow)), 1e-4)
        // dB(64) = −4 − 6 · (63/126)² = −5.5
        assertEquals(-5.5, db(HitStrength.gain(64, narrow)), 1e-4)
        // Equal ends: one gain at every strength.
        val flat = HitStrength.packDbRange(minDb = -6f, maxDb = -6f)
        for (strength in intArrayOf(1, 64, 127)) assertEquals(-6.0, db(HitStrength.gain(strength, flat)), 1e-4, "flat $strength")
    }

    // A min above the max plays the max at every strength.
    @Test
    fun gainMinAboveMaxPlaysTheMax() {
        val crossed = HitStrength.packDbRange(minDb = 2f, maxDb = -20f)
        for (strength in intArrayOf(1, 64, 127)) assertEquals(-20.0, db(HitStrength.gain(strength, crossed)), 1e-4, "crossed $strength")
    }

    // Whole dB: each end rounds to the nearest; negative ends survive the packing.
    @Test
    fun packDbRangeRoundsAndKeepsSigns() {
        val rounded = HitStrength.packDbRange(minDb = -47.6f, maxDb = 2.4f)
        assertEquals(-48.0, db(HitStrength.gain(1, rounded)), 1e-4)
        assertEquals(2.0, db(HitStrength.gain(127, rounded)), 1e-4)
        val bothNegative = HitStrength.packDbRange(minDb = -40f, maxDb = -1f)
        assertEquals(-40.0, db(HitStrength.gain(1, bothNegative)), 1e-4)
        assertEquals(-1.0, db(HitStrength.gain(127, bothNegative)), 1e-4)
    }

    // One continuous curve: rising, its dB steps shrink toward 127, and no step at the layer boundaries (42/43, 85/86) is larger than
    // the step just below it, so changing layer adds no jump in gain.
    @Test
    fun gainCurveIsContinuousAcrossLayers() {
        var previousStep = Double.MAX_VALUE
        for (v in 1 until 127) {
            val step = db(gain(v + 1)) - db(gain(v))
            assertTrue(step > 0.0, "rising at $v")
            assertTrue(step < previousStep, "step shrinks at $v")
            previousStep = step
        }
        for (boundary in intArrayOf(Settings.DEFAULT_MEDIUM_FROM, Settings.DEFAULT_LOUD_FROM)) {
            val across = db(gain(boundary)) - db(gain(boundary - 1))
            val below = db(gain(boundary - 1)) - db(gain(boundary - 2))
            assertTrue(across < below, "step at $boundary")
        }
        // The step 42 → 43 on the curve: 35 · ((85² − 84²) / 126²) = 0.3726 dB.
        assertEquals(0.3726, db(gain(43)) - db(gain(42)), 1e-3)
    }

    // Strength 0 plays as 1; above 127 plays as 127.
    @Test
    fun clampsOutOfRange() {
        val cases = arrayOf(0 to 1, -5 to 1, 128 to 127, 1000 to 127)
        for ((strength, expected) in cases) {
            assertEquals(expected, HitStrength.clamp(strength), "clamp $strength")
            assertEquals(layer(expected), layer(strength), "layer $strength")
            assertEquals(gain(expected), gain(strength), "gain $strength")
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
