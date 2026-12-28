package com.pdcraft.zenezing.services.state.impl

import com.pdcraft.zenezing.domain.catalogue.DelayMode
import com.pdcraft.zenezing.domain.catalogue.RowSaved
import com.pdcraft.zenezing.domain.catalogue.RowSwitch
import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.SetEffect
import com.pdcraft.zenezing.services.state.api.SetParameter
import com.pdcraft.zenezing.services.state.api.anyAwayFromOff
import com.pdcraft.zenezing.services.state.api.isEffectOn
import com.pdcraft.zenezing.domain.catalogue.Effect
import com.pdcraft.zenezing.domain.catalogue.EffectTestRows
import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.catalogue.ParameterCurve
import com.pdcraft.zenezing.domain.catalogue.ParameterId
import com.pdcraft.zenezing.domain.catalogue.ParameterRow
import com.pdcraft.zenezing.domain.catalogue.ParameterScope
import com.pdcraft.zenezing.domain.catalogue.ParameterUnit
import com.pdcraft.zenezing.domain.catalogue.fromNormalised
import com.pdcraft.zenezing.domain.catalogue.isOffAtMax
import com.pdcraft.zenezing.domain.catalogue.isOffAtMaxCard
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.test.assertTrue

@Suppress("FunctionName")
class EffectTests {
    // A main row with an off value and a first-on value, a card row with an off value but no first-on value, a row without an off value,
    // a Choice row, a second effect, a Pads row.
    private val rows = listOf(
        ParameterRow(
            key = "delay.mix", default = 0f, min = 0f, max = 100f, unit = ParameterUnit.Percent, curve = ParameterCurve.Linear,
            scope = ParameterScope.Master, effect = Effect.Delay, main = true, saved = RowSaved.Sound, modulatable = true,
            switch = RowSwitch.OffAt(0f, firstOn = 30f),
        ),
        ParameterRow(
            key = "delay.feedback", default = 0f, min = 0f, max = 100f, unit = ParameterUnit.Percent, curve = ParameterCurve.Linear,
            scope = ParameterScope.Master, effect = Effect.Delay, main = false, saved = RowSaved.Sound, modulatable = false,
            switch = RowSwitch.OffAt(0f),
        ),
        ParameterRow(
            key = "delay.time", default = 300f, min = 10f, max = 2000f, unit = ParameterUnit.Ms, curve = ParameterCurve.Linear,
            scope = ParameterScope.Master, effect = Effect.Delay, main = false, saved = RowSaved.Sound, modulatable = false,
        ),
        ParameterRow(
            key = "delay.mode", default = 0f, min = 0f, max = 1f, unit = ParameterUnit.Choice, curve = ParameterCurve.Linear,
            scope = ParameterScope.Master, effect = Effect.Delay, main = false, saved = RowSaved.Sound, modulatable = false,
            choices = DelayMode.entries,
        ),
        ParameterRow(
            key = "reverb.mix", default = 0f, min = 0f, max = 100f, unit = ParameterUnit.Percent, curve = ParameterCurve.Linear,
            scope = ParameterScope.Master, effect = Effect.Reverb, main = true, saved = RowSaved.Sound, modulatable = true,
            switch = RowSwitch.OffAt(0f, firstOn = 25f),
        ),
        ParameterRow(
            key = "filter.cutoff", default = 22000f, min = 400f, max = 22000f, unit = ParameterUnit.Hz, curve = ParameterCurve.Exponential,
            scope = ParameterScope.Pads, effect = Effect.Filter, main = true, saved = RowSaved.Sound, modulatable = true,
            switch = RowSwitch.OffAt(22000f, firstOn = 2000f),
        ),
    )
    private val store = testStore(rows)
    private val events = Recorder().also { store.subscribe(it) }

    private fun Store.on(effect: Effect) = isEffectOn(state.value, effect)

    private fun Store.switch(effect: Effect, on: Boolean) = dispatch(SetEffect(effect, on, ActionSource.User))

    @Test
    fun Activity_NeutralIsOff() {
        assertFalse(store.on(Effect.Delay)) // delay.time has no off value, so it never counts
        assertFalse(store.on(Effect.Reverb))
        assertFalse(store.on(Effect.Filter))
        assertFalse(store.on(Effect.InputEq)) // no test rows (production: Eq_OnOffBringsTheOutputLiftBack)
        assertFalse(store.on(Effect.OutputEq))
    }

    @Test
    fun Activity_AnyRowAwayIsOn() {
        store.set(DELAY_FEEDBACK, 10f)
        assertTrue(store.on(Effect.Delay)) // a card row is enough
        assertFalse(store.on(Effect.Reverb))
        store.set(FILTER_CUTOFF, 1000f)
        assertTrue(store.on(Effect.Filter))
    }

    @Test
    fun SetEffect_RestoresLastOrFirstOn() {
        store.set(DELAY_MIX, 50f)
        store.set(DELAY_FEEDBACK, 40f)
        store.set(DELAY_TIME, 500f)
        store.flush()
        events.ids.clear()

        store.switch(Effect.Delay, on = false)
        assertEquals(listOf(0f, 0f, 500f), listOf(store.base(DELAY_MIX), store.base(DELAY_FEEDBACK), store.base(DELAY_TIME)))
        assertFalse(store.on(Effect.Delay))
        val last = store.actionLog.count - 1
        assertEquals(SetEffect(Effect.Delay, on = false, source = ActionSource.User), store.actionLog.action(last))
        assertEquals(listOf(1f, 0f), listOf(store.actionLog.old(last), store.actionLog.new(last)))
        assertTrue(store.actionLog.isApplied(last))
        store.flush()
        assertEquals(listOf(DELAY_MIX, DELAY_FEEDBACK), events.ids)

        store.switch(Effect.Delay, on = true)
        assertEquals(listOf(50f, 40f, 500f), listOf(store.base(DELAY_MIX), store.base(DELAY_FEEDBACK), store.base(DELAY_TIME)))

        val fresh = testStore(rows)
        fresh.switch(Effect.Delay, on = true)
        assertEquals(listOf(30f, 0f), listOf(fresh.base(DELAY_MIX), fresh.base(DELAY_FEEDBACK))) // nothing parked → first-on; none → stays
        assertTrue(fresh.on(Effect.Delay))
        val logged = fresh.actionLog.count
        val state = fresh.state.value
        fresh.switch(Effect.Delay, on = true)
        fresh.switch(Effect.Reverb, on = false)
        assertEquals(logged, fresh.actionLog.count) // already on / already off = no change
        assertSame(state, fresh.state.value)
    }

    @Test
    fun SetEffect_IsPureAndParksOnlyOnOff() {
        val start = testStore(rows).also { it.set(DELAY_MIX, 50f) }.state.value
        val off = assertIs<Result.Applied>(reduce(start, SetEffect(Effect.Delay, on = false, source = ActionSource.User))).state
        assertEquals(50f, start.base(ParameterId(DELAY_MIX)))
        assertTrue(start.lastOn(ParameterId(DELAY_MIX)).isNaN())
        assertEquals(0f, off.base(ParameterId(DELAY_MIX)))
        assertEquals(50f, off.lastOn(ParameterId(DELAY_MIX)))
        assertEquals(0f, off.lastOn(ParameterId(DELAY_FEEDBACK))) // at its off value already: remembered there too
    }

    // Off remembers every row of the effect with an off value (a gate row excepted), so On gives the effect back as it was.
    @Test
    fun SetEffect_OffOnGivesLoFiBackAsItWas() {
        val production = testStore(ParameterCatalogue.rows)
        val wobble = id("lofi.wobble")
        val noise = id("lofi.noise")
        val tone = id("lofi.tone")
        production.set(wobble, 40f)
        production.switch(Effect.LoFi, on = false)
        assertEquals(listOf(0f, 0f, 100f), listOf(production.base(wobble), production.base(noise), production.base(tone)))
        production.switch(Effect.LoFi, on = true)
        assertEquals(listOf(40f, 0f, 100f), listOf(production.base(wobble), production.base(noise), production.base(tone)))
    }

    @Test
    fun SetEffect_OnKeepsARowRememberedAtItsOffValue() {
        val production = testStore(ParameterCatalogue.rows)
        val bass = id("eq.out.bass")
        val treble = id("eq.out.treble")
        production.set(bass, 3f)
        production.set(treble, 0f)
        production.switch(Effect.OutputEq, on = false)
        production.switch(Effect.OutputEq, on = true)
        assertEquals(listOf(3f, 0f), listOf(production.base(bass), production.base(treble))) // Treble stays 0, not the first-on +6 dB
    }

    @Test
    fun SetEffect_SecondOffRemembersAgain() {
        store.set(DELAY_MIX, 50f)
        store.set(DELAY_FEEDBACK, 40f)
        store.switch(Effect.Delay, on = false)
        store.switch(Effect.Delay, on = true)
        store.set(DELAY_FEEDBACK, 0f)
        store.switch(Effect.Delay, on = false)
        store.switch(Effect.Delay, on = true)
        assertEquals(listOf(50f, 0f), listOf(store.base(DELAY_MIX), store.base(DELAY_FEEDBACK))) // not the 40 of the first Off
    }

    @Test
    fun SetEffect_OnFromFlatGivesEveryRowItsFirstOn() {
        val production = testStore(ParameterCatalogue.rows)
        val wobble = id("lofi.wobble")
        val noise = id("lofi.noise")
        val tone = id("lofi.tone")
        production.switch(Effect.LoFi, on = true)
        assertEquals(listOf(30f, 20f, 60f), listOf(production.base(wobble), production.base(noise), production.base(tone)))
    }

    // A Preset edit forgets one row alone: On still gives a sounding effect, that row at its first-on value.
    @Test
    fun SetEffect_OnAfterARowWasForgottenIsNeverSilent() {
        val production = testStore(ParameterCatalogue.rows)
        val wobble = id("lofi.wobble")
        val noise = id("lofi.noise")
        val tone = id("lofi.tone")
        production.set(wobble, 40f)
        production.switch(Effect.LoFi, on = false)
        production.dispatch(SetParameter(ParameterId(wobble), 0f, ActionSource.Preset))
        production.switch(Effect.LoFi, on = true)
        assertEquals(listOf(30f, 0f, 100f), listOf(production.base(wobble), production.base(noise), production.base(tone)))
        assertTrue(production.on(Effect.LoFi))
    }

    @Test
    fun SetEffect_OffWithNothingToMoveChangesNothing() {
        store.set(DELAY_MIX, 50f)
        store.switch(Effect.Delay, on = false)
        val off = store.state.value
        store.switch(Effect.Delay, on = false)
        assertSame(off, store.state.value)
        assertEquals(50f, store.state.value.lastOn(ParameterId(DELAY_MIX)))
    }

    @Test
    fun Distortion_OffNeverRemembersTheGate() {
        val production = testStore(ParameterCatalogue.rows)
        val drive = id("distortion.drive")
        val mix = id("distortion.mix")
        production.set(drive, 30f)
        production.set(mix, 60f)
        production.switch(Effect.Distortion, on = false)
        assertEquals(30f, production.state.value.lastOn(ParameterId(drive)))
        assertTrue(production.state.value.lastOn(ParameterId(mix)).isNaN())
    }

    @Test
    fun Choice_ClampsToIndex() {
        val cases = listOf(0.6f to 1f, 0.4f to 0f, 0.5f to 1f, 7f to 1f, -3f to 0f)
        for ((asked, stored) in cases) {
            store.set(DELAY_MODE, asked)
            assertEquals(stored, store.base(DELAY_MODE), "asked $asked")
        }
        assertEquals(2, rows[DELAY_MODE].choices.size)
        assertEquals(0, rows[DELAY_MIX].choices.size)
    }

    @Test
    fun EffectTest_SelectsMainRows() {
        fun ids(effects: Set<Effect>) = EffectTestRows.select(rows, effects).map { it.index }
        assertEquals(listOf(DELAY_MIX), ids(setOf(Effect.Delay)))
        assertEquals(listOf(REVERB_MIX), ids(setOf(Effect.Reverb)))
        assertEquals(listOf(DELAY_MIX, REVERB_MIX, FILTER_CUTOFF), ids(Effect.entries.toSet()))
        assertEquals(emptyList(), ids(setOf(Effect.InputEq)))
        assertEquals(emptyList(), ids(setOf(Effect.OutputEq)))
        assertEquals(100f, EffectTestRows.testValue(rows[DELAY_MIX]))
        assertEquals(400f, EffectTestRows.testValue(rows[FILTER_CUTOFF])) // open = off, so the test value is the other end
    }

    @Test
    fun Eq_OnOffBringsTheOutputLiftBack() {
        val production = testStore(ParameterCatalogue.rows)
        val inputEq = ParameterCatalogue.rows.indices.filter { ParameterCatalogue.rows[it].effect == Effect.InputEq }
        val outputEq = ParameterCatalogue.rows.indices.filter { ParameterCatalogue.rows[it].effect == Effect.OutputEq }
        val treble = id("eq.out.treble")
        assertEquals(6f, production.base(treble)) // on at first start
        assertFalse(production.on(Effect.InputEq))
        assertTrue(production.on(Effect.OutputEq))
        production.switch(Effect.OutputEq, on = false)
        for (id in outputEq) assertEquals(0f, production.base(id), ParameterCatalogue.rows[id].key)
        // Flat with nothing parked: a switch-on brings only the Output Treble lift back.
        val flat = testStore(ParameterCatalogue.rows)
        flat.set(treble, 0f)
        assertFalse(flat.on(Effect.OutputEq))
        flat.switch(Effect.OutputEq, on = true)
        for (id in outputEq) assertEquals(if (id == treble) 6f else 0f, flat.base(id), ParameterCatalogue.rows[id].key)
        // Each EQ stage has no main row, so its rows with an off value are its test rows; Output has neither.
        assertEquals(inputEq, EffectTestRows.select(ParameterCatalogue.rows, setOf(Effect.InputEq)).map { it.index })
        assertEquals(outputEq, EffectTestRows.select(ParameterCatalogue.rows, setOf(Effect.OutputEq)).map { it.index })
        assertEquals(emptyList(), EffectTestRows.select(ParameterCatalogue.rows, setOf(Effect.Output)))
        assertTrue(EffectTestRows.select(ParameterCatalogue.rows, Effect.entries.toSet()).map { it.index }.containsAll(inputEq + outputEq))
    }

    // Distortion Mix is a gate row: Mix 0 = off whatever Drive; on brings Mix back, off parks Drive only.
    @Test
    fun Distortion_MixZeroIsOff() {
        val production = testStore(ParameterCatalogue.rows)
        val drive = id("distortion.drive")
        val mix = id("distortion.mix")
        production.set(drive, 30f)
        assertEquals(100f, production.base(mix))
        assertTrue(production.on(Effect.Distortion))
        production.set(mix, 0f)
        assertFalse(production.on(Effect.Distortion))
        production.set(mix, 1f)
        assertTrue(production.on(Effect.Distortion))
        production.set(drive, 0f)
        production.set(mix, 100f)
        assertFalse(production.on(Effect.Distortion)) // a gate alone never turns an effect on
    }

    @Test
    fun Distortion_OnFromMixZeroBringsMixBack() {
        val production = testStore(ParameterCatalogue.rows)
        val drive = id("distortion.drive")
        val mix = id("distortion.mix")
        production.set(drive, 30f)
        production.set(mix, 0f)
        production.switch(Effect.Distortion, on = true)
        assertEquals(listOf(30f, 100f), listOf(production.base(drive), production.base(mix)))
        assertTrue(production.on(Effect.Distortion))
    }

    @Test
    fun Distortion_OffParksDriveKeepsMix() {
        val production = testStore(ParameterCatalogue.rows)
        val drive = id("distortion.drive")
        val mix = id("distortion.mix")
        production.set(drive, 30f)
        production.set(mix, 60f)
        production.switch(Effect.Distortion, on = false)
        assertEquals(listOf(0f, 60f), listOf(production.base(drive), production.base(mix)))
        production.switch(Effect.Distortion, on = true)
        assertEquals(listOf(30f, 60f), listOf(production.base(drive), production.base(mix)))
    }

    @Test
    fun Distortion_OnFromBothOffRestoresBoth() {
        val production = testStore(ParameterCatalogue.rows)
        val drive = id("distortion.drive")
        val mix = id("distortion.mix")
        production.set(mix, 0f)
        production.switch(Effect.Distortion, on = true)
        assertEquals(listOf(30f, 100f), listOf(production.base(drive), production.base(mix))) // first-on of both
        assertTrue(production.on(Effect.Distortion))
    }

    @Test
    fun Output_CardHoldsVolumeLowCutLimiterWithoutOnOff() {
        val volume = id("master.volume")
        val cardRows = ParameterCatalogue.rows.indices.filter { ParameterCatalogue.rows[it].effect == Effect.Output }
        assertEquals(listOf(volume, id("output.lowcut"), id("output.limiter")), cardRows)
        val row = ParameterCatalogue.rows[volume]
        assertTrue(row.main && row.switch is RowSwitch.None && row.saved == RowSaved.Sound)
        val production = testStore(ParameterCatalogue.rows)
        production.set(volume, -20f)
        assertFalse(production.on(Effect.Output)) // no off value: never "on", no switch
        assertEquals(emptyList(), EffectTestRows.select(ParameterCatalogue.rows, setOf(Effect.Output)))
        assertFalse(EffectTestRows.select(ParameterCatalogue.rows, Effect.entries.toSet()).any { it.index == volume })
    }

    @Test
    fun Input_DampingAndChokeOffAtTopEndWithoutOnOff() {
        val damping = id("input.damping")
        val choke = id("input.choke")
        val cardRows = ParameterCatalogue.rows.indices.filter { ParameterCatalogue.rows[it].effect == Effect.Input }
        val volume = listOf(id("input.volume_min"), id("input.volume_max"))
        assertEquals(volume + listOf(damping, id("input.damping_curve"), choke, id("input.pad_buses")), cardRows)
        val dampingRow = ParameterCatalogue.rows[damping]
        val chokeRow = ParameterCatalogue.rows[choke]
        assertEquals(listOf(true, false), listOf(dampingRow.main, chokeRow.main))
        assertEquals(listOf(0.3f, 8f, 20f, 1200f), listOf(dampingRow.min, dampingRow.max, chokeRow.min, chokeRow.max))
        // Default = Off: the sound at rest is unchanged.
        assertTrue(dampingRow.isOffAtMax(dampingRow.default) && chokeRow.isOffAtMax(chokeRow.default))
        // Off is the top display step (tenths of a second, whole ms).
        assertTrue(dampingRow.isOffAtMax(7.96f))
        assertFalse(dampingRow.isOffAtMax(7.9f))
        assertTrue(chokeRow.isOffAtMax(chokeRow.fromNormalised(1f)))
        assertFalse(chokeRow.isOffAtMax(1199f))
        val production = testStore(ParameterCatalogue.rows)
        production.set(damping, 1f)
        production.set(choke, 80f)
        assertEquals(listOf(1f, 80f), listOf(production.base(damping), production.base(choke)))
        assertFalse(production.on(Effect.Input)) // no off value: never "on", no switch
        assertEquals(emptyList(), EffectTestRows.select(ParameterCatalogue.rows, setOf(Effect.Input)))
    }

    @Test
    fun Input_HeaderOnWhileEitherRowIsOn() {
        val production = testStore(ParameterCatalogue.rows)
        val damping = id("input.damping")
        val choke = id("input.choke")
        assertTrue(isOffAtMaxCard(ParameterCatalogue.rows, Effect.Input))
        for (effect in listOf(Effect.Output, Effect.Reverb)) assertFalse(isOffAtMaxCard(ParameterCatalogue.rows, effect), effect.name)
        assertFalse(anyAwayFromOff(production.state.value, Effect.Input), "both Off")
        production.set(choke, 80f)
        assertTrue(anyAwayFromOff(production.state.value, Effect.Input), "Choke on, Damping Off")
        production.set(choke, 1200f)
        production.set(damping, 1f)
        assertTrue(anyAwayFromOff(production.state.value, Effect.Input), "Damping on, Choke Off")
        production.set(damping, 7.96f)
        assertFalse(anyAwayFromOff(production.state.value, Effect.Input), "both at their top step")
    }

    @Test
    fun Compressor_OffIsNeutral() {
        val amount = id("compressor.amount")
        val row = ParameterCatalogue.rows[amount]
        assertEquals(0f, row.default)
        assertEquals(RowSwitch.OffAt(0f, firstOn = 50f), row.switch)
        val production = testStore(ParameterCatalogue.rows)
        assertFalse(production.on(Effect.Compressor))
        production.switch(Effect.Compressor, on = true)
        assertEquals(50f, production.base(amount))
        assertEquals(listOf(amount), EffectTestRows.select(ParameterCatalogue.rows, setOf(Effect.Compressor)).map { it.index })
    }

    private fun id(key: String): Int = ParameterCatalogue.idOf(ParameterCatalogue.rows, key).index

    private companion object {
        const val DELAY_MIX = 0
        const val DELAY_FEEDBACK = 1
        const val DELAY_TIME = 2
        const val DELAY_MODE = 3
        const val REVERB_MIX = 4
        const val FILTER_CUTOFF = 5
    }
}
