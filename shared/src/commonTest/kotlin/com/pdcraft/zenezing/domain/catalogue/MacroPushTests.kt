package com.pdcraft.zenezing.domain.catalogue

import com.pdcraft.zenezing.domain.gesture.MacroSweep
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals

@Suppress("FunctionName")
class MacroPushTests {
    private fun row(key: String): ParameterRow = ParameterCatalogue.rows.first { it.key == key }

    @Test
    fun MacroPush_RaiseAddsTheTravelToTheBase_HeldAtTheMaximum() {
        val mix = row("reverb.mix")
        fun out(base: Float, level: Float) = mix.fromNormalised(mix.toNormalised(base) + mix.macroPush(base, level, MacroSweep.Raise, 1f))
        assertEquals(0f, mix.macroPush(30f, 0f, MacroSweep.Raise, 1f))
        assertEquals(50f, out(0f, 0.5f), 1e-3f)
        assertEquals(70f, out(20f, 0.5f), 1e-3f)
        assertEquals(100f, out(20f, 0.8f), 1e-3f)
        // The clamp: past the maximum it stays there.
        assertEquals(100f, out(20f, 1f), 1e-3f)
    }

    @Test
    fun MacroPush_RaiseAtStrength_ZeroHalfFull() {
        val mix = row("reverb.mix")
        fun out(level: Float, strength: Float) =
            mix.fromNormalised(mix.toNormalised(20f) + mix.macroPush(20f, level, MacroSweep.Raise, strength))
        assertEquals(0f, mix.macroPush(20f, 1f, MacroSweep.Raise, 0f))
        assertEquals(45f, out(0.5f, 0.5f), 1e-3f)
        assertEquals(70f, out(1f, 0.5f), 1e-3f)
        assertEquals(100f, out(1f, 1f), 1e-3f)
    }

    @Test
    fun MacroPush_CutoffLowersLogarithmicallyFromAtMostTwelveKilohertz() {
        val cutoff = row("filter.cutoff")
        val open = ParameterCatalogue.FILTER_CUTOFF_OPEN_HZ
        fun out(base: Float, level: Float) =
            cutoff.fromNormalised(cutoff.toNormalised(base) + cutoff.macroPush(base, level, MacroSweep.CutoffLower, 1f))
        assertEquals(0f, cutoff.macroPush(open, 0f, MacroSweep.CutoffLower, 1f))
        assertEquals(cutoff.min, out(open, 1f), 1f)
        assertEquals(cutoff.min * (CUTOFF_SWEEP_TOP_HZ / cutoff.min).pow(0.5f), out(open, 0.5f), 1f)
        // A base below the top starts the sweep from the base itself.
        assertEquals(2000f, out(2000f, 1e-6f), 1f)
    }

    @Test
    fun MacroPush_CutoffAtStrength_ZeroHalfFull() {
        val cutoff = row("filter.cutoff")
        val open = ParameterCatalogue.FILTER_CUTOFF_OPEN_HZ
        fun out(level: Float, strength: Float) =
            cutoff.fromNormalised(cutoff.toNormalised(open) + cutoff.macroPush(open, level, MacroSweep.CutoffLower, strength))
        // Strength 0: no push at all, not even the jump to the sweep top.
        assertEquals(0f, cutoff.macroPush(open, 1f, MacroSweep.CutoffLower, 0f))
        assertEquals(cutoff.min * (CUTOFF_SWEEP_TOP_HZ / cutoff.min).pow(0.5f), out(1f, 0.5f), 1f)
        assertEquals(cutoff.min * (CUTOFF_SWEEP_TOP_HZ / cutoff.min).pow(0.75f), out(0.5f, 0.5f), 1f)
        assertEquals(cutoff.min, out(1f, 1f), 1f)
    }
}
