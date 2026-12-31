package com.pdcraft.zenezing.domain.catalogue

import com.pdcraft.zenezing.domain.gesture.Macro
import com.pdcraft.zenezing.domain.gesture.MacroLink
import com.pdcraft.zenezing.domain.gesture.MacroSweep
import com.pdcraft.zenezing.domain.touch.HitStrength
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

@Suppress("FunctionName")
class CatalogueTests {
    private val rows = ParameterCatalogue.rows

    private fun row(key: String): ParameterRow = rows[ParameterCatalogue.idOf(rows, key).index]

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
        assertEquals(0f, lowCut.default)
        val limiter = row("output.limiter")
        assertEquals(3f, limiter.default) // −6 dB
        val damping = row("input.damping")
        assertEquals(listOf(0.3f, 8f, 8f), listOf(damping.min, damping.max, damping.default))
        val choke = row("input.choke")
        assertEquals(listOf(20f, 1200f, 1200f), listOf(choke.min, choke.max, choke.default))
        for (input in listOf(damping, choke)) {
            assertEquals(listOf(true, true), listOf(input.offAtMax, input.isOffAtMax(input.default)), input.key)
        }
        val curve = row("input.damping_curve")
        assertEquals(1f, curve.default) // hold a third
        assertEquals(listOf(false, false), listOf(curve.modulatable, curve.main))
        // Input Volume: −48 to +3 dB, the softest hit −32 dB and the hardest +3 dB by default (owner 2026-12-21); saved, not
        // modulatable, no engine parameter.
        val volumeMin = row("input.volume_min")
        val volumeMax = row("input.volume_max")
        assertEquals(listOf(-48f, 3f, -32f), listOf(volumeMin.min, volumeMin.max, volumeMin.default))
        assertEquals(listOf(-48f, 3f, 3f), listOf(volumeMax.min, volumeMax.max, volumeMax.default))
        assertEquals(HitStrength.packDbRange(minDb = -32f, maxDb = 3f), ParameterCatalogue.defaultHitVolumeDb)
        for (volumeEnd in listOf(volumeMin, volumeMax)) {
            assertEquals(ParameterUnit.Db, volumeEnd.unit, volumeEnd.key)
            val flags = listOf(volumeEnd.modulatable, volumeEnd.main, volumeEnd.drivesEngine)
            assertEquals(listOf(false, false, false), flags, volumeEnd.key)
        }
    }

    // Every other row is saved in the Sound.
    @Test
    fun Catalogue_RowsNotSavedInTheSound() {
        assertEquals(listOf("output.lowcut", "output.limiter"), rows.filter { it.saved == RowSaved.Phone }.map { it.key })
        val never = rows.filter { it.saved == RowSaved.Never }.map { it.key }
        assertEquals(listOf("reverb.freeze", "resonator.amount", "resonator.decay"), never)
    }

    // Each option's saved key with the value the engine takes for it (EngineParameter in engine/chain/chain_definition.h): the index,
    // for Pad Buses the bus count, for the Limiter the ceiling's depth in dB. A reordered, dropped, added or renamed option fails here.
    @Test
    fun Catalogue_ChoiceOptionsFollowTheEngineIndex() {
        val expected = mapOf(
            "delay.mode" to listOf("tape" to 0f, "ping_pong" to 1f),
            "reverb.freeze" to listOf("off" to 0f, "on" to 1f),
            "filter.mode" to listOf("manual" to 0f, "swell" to 1f),
            "output.lowcut" to listOf("off" to 0f, "on" to 1f),
            "output.limiter" to listOf("off" to 0f, "minus_1_db" to 1f, "minus_3_db" to 3f, "minus_6_db" to 6f),
            "input.damping_curve" to listOf("fade" to 0f, "hold_third" to 1f, "hold_two_thirds" to 2f),
            "input.pad_buses" to listOf("bus_1" to 1f, "bus_4" to 4f, "bus_9" to 9f),
        )
        assertEquals(expected.keys.toList(), rows.filter { it.unit == ParameterUnit.Choice }.map { it.key })
        for ((key, options) in expected) {
            val row = row(key)
            val map = EngineTable.targets.getValue(key).single().map
            val actual = row.choices.mapIndexed { index, option -> option.wireKey to engineValue(row, map, index.toFloat()) }
            assertEquals(options, actual, key)
            assertEquals(row.choices.indices.toList(), row.choices.map { (it as Enum<*>).ordinal }, key)
        }
    }

    // The macros' fixed targets: Space (reverb, delay mix), Magic (shimmer, chorus depth and mix), Crunch (drive, wobble), Tone (cutoff,
    // lowered).
    @Test
    fun Macros_DriveOnlyModulatableRows_TwoEachMagicThreeToneOne() {
        val linked = rows.filter { it.macro is MacroLink }
        assertEquals(true, linked.all { it.modulatable })
        val byMacro = linked.groupBy({ (it.macro as MacroLink).macro }, { it.key })
        assertEquals(listOf("delay.mix", "reverb.mix"), byMacro[Macro.Space])
        assertEquals(listOf("shimmer.amount", "chorus.depth", "chorus.mix"), byMacro[Macro.Magic])
        assertEquals(listOf("distortion.drive", "lofi.wobble"), byMacro[Macro.Crunch])
        assertEquals(listOf("filter.cutoff"), byMacro[Macro.Tone])
        assertEquals(MacroSweep.CutoffLower, assertIs<MacroLink>(row("filter.cutoff").macro).sweep)
    }

    // The macro strength is one value per effect: an effect whose rows two macros moved would need one per row.
    @Test
    fun MacroStrength_EachEffectsMacroRowsShareOneMacro() {
        for (effect in Effect.entries) {
            val macros = rows.filter { it.effect == effect }.map { it.macro }.filterIsInstance<MacroLink>().map { it.macro }.toSet()
            assertEquals(true, macros.size <= 1, effect.name)
        }
        assertEquals(listOf(Effect.Shimmer, Effect.Chorus), macroEffects(rows, Macro.Magic))
        assertEquals(listOf(Effect.Filter), macroEffects(rows, Macro.Tone))
    }

    @Test
    fun Catalogue_EveryRowIsValid() {
        assertEquals(emptyList(), rows.flatMap { rowProblems(it) })
    }

    // Each rule of rowProblems refuses a broken copy of a real row (a NaN default, endless bounds, options that do not fit the range).
    @Test
    fun RowProblems_RefuseWhatNoRowCanBe() {
        val volume = row("master.volume")
        val mode = row("delay.mode")
        val time = row("delay.time")
        assertEquals(emptyList(), rowProblems(volume))
        assertTrue(rowProblems(volume.copy(default = Float.NaN)).isNotEmpty(), "NaN default")
        assertTrue(rowProblems(volume.copy(max = Float.POSITIVE_INFINITY)).isNotEmpty(), "infinite max")
        assertTrue(rowProblems(volume.copy(min = Float.NEGATIVE_INFINITY)).isNotEmpty(), "infinite min")
        assertTrue(rowProblems(volume.copy(min = 11f)).isNotEmpty(), "min above max")
        assertTrue(rowProblems(mode.copy(default = 2f)).isNotEmpty(), "Choice default past its options")
        assertTrue(rowProblems(mode.copy(default = 0.5f)).isNotEmpty(), "Choice default between two options")
        assertTrue(rowProblems(mode.copy(choices = mode.choices.take(1))).isNotEmpty(), "Choice options short of the range")
        assertTrue(rowProblems(time.copy(min = 0f)).isNotEmpty(), "exponential row from zero")
    }

    // The rules a catalogue row keeps. A Choice row's range is its option indices, its options are distinct, and a row without
    // options has none.
    private fun rowProblems(row: ParameterRow): List<String> {
        val problems = ArrayList<String>()
        if (!row.min.isFinite() || !row.max.isFinite()) problems.add("${row.key}: endless range")
        if (row.min > row.max) problems.add("${row.key}: min above max")
        if (!row.isValue(row.default)) problems.add("${row.key}: default ${row.default} is no value of the row")
        if (row.curve == ParameterCurve.Exponential && row.min <= 0f) problems.add("${row.key}: exponential row from ${row.min}")
        if (row.unit == ParameterUnit.Choice) {
            if (row.min != 0f || row.max != (row.choices.size - 1).toFloat()) problems.add("${row.key}: range is not its options")
            if (row.choices.map { it.wireKey }.distinct().size != row.choices.size) problems.add("${row.key}: repeated option")
        } else if (row.choices.isNotEmpty()) {
            problems.add("${row.key}: options on a non-choice row")
        }
        return problems
    }
}
