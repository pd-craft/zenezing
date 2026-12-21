package com.pdcraft.zenezing.domain.catalogue

import com.pdcraft.zenezing.domain.gesture.Macro
import com.pdcraft.zenezing.domain.gesture.MacroSweep
import kotlin.test.Test
import kotlin.test.assertEquals

@Suppress("FunctionName")
class CatalogueTests {
    private val rows = ParameterCatalogue.rows

    private fun row(key: String): ParameterRow = rows[ParameterCatalogue.find(rows, key)!!.index]

    // Keys are a file format (presets, wave 6): a rename or a dropped row fails here.
    @Test
    fun Catalogue_KeysInOrder() {
        val keys = listOf(
            "delay.time", "delay.feedback", "delay.mix", "delay.tone", "delay.mode",
            "reverb.size", "reverb.decay", "reverb.predelay", "reverb.tone", "reverb.mix", "reverb.freeze",
            "shimmer.amount",
            "filter.cutoff", "filter.resonance", "filter.mode",
            "distortion.drive", "distortion.tone", "distortion.mix",
            "master.volume",
            "resonator.amount", "resonator.decay",
            "chorus.rate", "chorus.depth", "chorus.mix",
            "lofi.wobble", "lofi.noise", "lofi.tone",
            "eq.in.bass", "eq.in.mid", "eq.in.treble", "eq.out.bass", "eq.out.mid", "eq.out.treble",
            "compressor.amount", "compressor.attack", "compressor.release",
            "output.lowcut", "output.limiter",
            "input.volume_min", "input.volume_max", "input.damping", "input.damping_curve", "input.choke", "input.pad_buses",
        )
        assertEquals(keys, rows.map { it.key })
    }

    @Test
    fun Catalogue_StepValues() {
        val time = row("delay.time")
        assertEquals(listOf(10f, 2000f, 500f), listOf(time.min, time.max, time.default))
        assertEquals(ParameterCurve.Exponential, time.curve)
        val volume = row("master.volume")
        assertEquals(listOf(-70f, 10f, 2f), listOf(volume.min, volume.max, volume.default))
        assertEquals(ParameterUnit.Db, volume.unit)
        val lowCut = row("output.lowcut")
        assertEquals(listOf("off", "on"), lowCut.choices)
        assertEquals(0f, lowCut.default)
        val limiter = row("output.limiter")
        assertEquals(listOf("off", "minus_3_db", "minus_6_db"), limiter.choices)
        assertEquals(2f, limiter.default) // −6 dB
        val damping = row("input.damping")
        assertEquals(listOf(0.3f, 8f, 8f), listOf(damping.min, damping.max, damping.default))
        val choke = row("input.choke")
        assertEquals(listOf(20f, 1200f, 1200f), listOf(choke.min, choke.max, choke.default))
        for (input in listOf(damping, choke)) {
            assertEquals(listOf(true, true), listOf(input.offAtMax, input.isOffAtMax(input.default)), input.key)
        }
        val curve = row("input.damping_curve")
        assertEquals(listOf("fade", "hold_third", "hold_two_thirds"), curve.choices)
        assertEquals(1f, curve.default) // hold a third
        assertEquals(listOf(true, false, false), listOf(curve.persist, curve.modulatable, curve.main))
        // Input Volume: −48 to +3 dB, the softest hit −32 dB and the hardest +3 dB by default (owner 2026-12-21); saved, not
        // modulatable, no engine parameter.
        val volumeMin = row("input.volume_min")
        val volumeMax = row("input.volume_max")
        assertEquals(listOf(-48f, 3f, -32f), listOf(volumeMin.min, volumeMin.max, volumeMin.default))
        assertEquals(listOf(-48f, 3f, 3f), listOf(volumeMax.min, volumeMax.max, volumeMax.default))
        for (volumeEnd in listOf(volumeMin, volumeMax)) {
            assertEquals(ParameterUnit.Db, volumeEnd.unit, volumeEnd.key)
            val flags = listOf(volumeEnd.persist, volumeEnd.modulatable, volumeEnd.main, volumeEnd.drivesEngine)
            assertEquals(listOf(true, false, false, false), flags, volumeEnd.key)
        }
        // Phone settings and the latch are never saved.
        assertEquals(listOf(false, false, false), listOf(lowCut.persist, limiter.persist, row("reverb.freeze").persist))
    }

    // The macros' fixed targets: Space (reverb, delay mix), Magic (shimmer, chorus depth and mix), Crunch (drive, wobble), Tone (cutoff,
    // lowered).
    @Test
    fun Macros_DriveOnlyModulatableRows_TwoEachMagicThreeToneOne() {
        val linked = rows.filter { it.macro != null }
        assertEquals(true, linked.all { it.modulatable })
        val byMacro = linked.groupBy({ it.macro!!.macro }, { it.key })
        assertEquals(listOf("delay.mix", "reverb.mix"), byMacro[Macro.Space])
        assertEquals(listOf("shimmer.amount", "chorus.depth", "chorus.mix"), byMacro[Macro.Magic])
        assertEquals(listOf("distortion.drive", "lofi.wobble"), byMacro[Macro.Crunch])
        assertEquals(listOf("filter.cutoff"), byMacro[Macro.Tone])
        assertEquals(MacroSweep.CutoffLower, row("filter.cutoff").macro?.sweep)
    }

    // The macro strength is one value per effect: an effect whose rows two macros moved would need one per row.
    @Test
    fun MacroStrength_EachEffectsMacroRowsShareOneMacro() {
        for (effect in Effect.entries) {
            val macros = rows.filter { it.effect == effect }.mapNotNull { it.macro?.macro }.toSet()
            assertEquals(true, macros.size <= 1, effect.name)
        }
        assertEquals(listOf(Effect.Shimmer, Effect.Chorus), macroEffects(rows, Macro.Magic))
        assertEquals(listOf(Effect.Filter), macroEffects(rows, Macro.Tone))
    }
}
