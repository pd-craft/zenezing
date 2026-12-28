package com.pdcraft.zenezing.services.state.impl

import com.pdcraft.zenezing.domain.catalogue.DelayMode
import com.pdcraft.zenezing.domain.catalogue.FoundRow
import com.pdcraft.zenezing.domain.catalogue.RowSaved
import com.pdcraft.zenezing.domain.catalogue.RowSwitch
import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.Back
import com.pdcraft.zenezing.services.state.api.ChangeSubscriber
import com.pdcraft.zenezing.services.state.api.Layer
import com.pdcraft.zenezing.services.state.api.OpenLayer
import com.pdcraft.zenezing.services.state.api.PadHit
import com.pdcraft.zenezing.services.state.api.PresetsLoaded
import com.pdcraft.zenezing.services.state.api.SetEffect
import com.pdcraft.zenezing.services.state.api.SetParameter
import com.pdcraft.zenezing.services.state.api.SetTheme
import com.pdcraft.zenezing.services.state.api.SetTranspose
import com.pdcraft.zenezing.services.state.api.State
import com.pdcraft.zenezing.services.state.api.output
import com.pdcraft.zenezing.domain.catalogue.Effect
import com.pdcraft.zenezing.domain.catalogue.EffectChip
import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.catalogue.ParameterCurve
import com.pdcraft.zenezing.domain.catalogue.ParameterId
import com.pdcraft.zenezing.domain.catalogue.ParameterRow
import com.pdcraft.zenezing.domain.catalogue.ParameterScope
import com.pdcraft.zenezing.domain.catalogue.ParameterUnit
import com.pdcraft.zenezing.domain.catalogue.fromNormalised
import com.pdcraft.zenezing.domain.catalogue.isValue
import com.pdcraft.zenezing.domain.catalogue.toNormalised
import com.pdcraft.zenezing.domain.gesture.Macro
import com.pdcraft.zenezing.domain.gesture.MacroLink
import com.pdcraft.zenezing.domain.gesture.MacroSweep
import com.pdcraft.zenezing.domain.presets.FactoryPresets
import com.pdcraft.zenezing.domain.settings.ThemeMode
import com.pdcraft.zenezing.domain.touch.PadIndex
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

@Suppress("FunctionName")
class StoreTests {
    private val testRows = listOf(
        ParameterRow(
            key = "test.mix", default = 50f, min = 0f, max = 100f, unit = ParameterUnit.Percent, curve = ParameterCurve.Linear,
            scope = ParameterScope.Master, effect = Effect.Delay, main = true, saved = RowSaved.Sound, modulatable = true,
            switch = RowSwitch.OffAt(0f, firstOn = 30f),
        ),
        ParameterRow(
            key = "test.fixed", default = 0f, min = -12f, max = 12f, unit = ParameterUnit.Db, curve = ParameterCurve.Linear,
            scope = ParameterScope.Master, effect = Effect.Output, main = false, saved = RowSaved.Sound, modulatable = false,
        ),
        ParameterRow(
            key = "test.cutoff", default = 22000f, min = 400f, max = 22000f, unit = ParameterUnit.Hz, curve = ParameterCurve.Exponential,
            scope = ParameterScope.Pads, effect = Effect.Filter, main = false, saved = RowSaved.Phone, modulatable = true,
        ),
    )
    private val scheduler = CountingScheduler()

    // Reacts as a release build: a refused action leaves the state and is no throw (StoreRefusalTests has both reactions).
    private val store = testStore(testRows, scheduler, failures = {}, checksState = false)
    private val events = Recorder().also { store.subscribe(it) }

    @Test
    fun Reduce_ClampsToRange() {
        store.set(MIX, 150f)
        assertEquals(100f, store.base(MIX))
        store.set(MIX, -3f)
        assertEquals(0f, store.base(MIX))
    }

    @Test
    fun Reduce_RejectsNonFinite() {
        val start = store.state.value
        store.set(MIX, Float.NaN)
        store.set(MIX, Float.POSITIVE_INFINITY)
        store.set(MIX, Float.NEGATIVE_INFINITY)
        assertEquals(50f, store.base(MIX))
        assertSame(start, store.state.value)
        assertEquals(3, store.actionLog.count)
        for (i in 0 until 3) assertFalse(store.actionLog.isApplied(i))
        assertEquals(50f, store.actionLog.old(0))
        assertTrue(store.actionLog.new(0).isNaN())
        assertFalse(store.isDirty)
        assertSame(Result.Rejected, reduce(start, SetParameter(ParameterId(MIX), Float.NaN, ActionSource.User)))
    }

    @Test
    fun Reduce_RejectsBadId() {
        store.set(testRows.size, 1f)
        store.set(-1, 1f)
        assertEquals(2, store.actionLog.count)
        for (i in 0 until 2) assertFalse(store.actionLog.isApplied(i))
        assertTrue(store.actionLog.old(0).isNaN())
        assertFalse(store.isDirty)
    }

    @Test
    fun Reduce_SameValueIsNoChange() {
        val start = store.state.value
        assertSame(Result.NoChange, reduce(start, SetParameter(ParameterId(MIX), 50f, ActionSource.Loader)))
        store.set(MIX, 50f, ActionSource.Loader)
        store.set(MIX, 150f)
        store.set(MIX, 100f)
        store.set(MIX, 100.5f)
        assertEquals(100f, store.base(MIX))
        assertEquals(1, store.actionLog.count)
        assertEquals(1, scheduler.requests)
        store.flush()
        assertEquals(listOf(MIX), events.ids)
    }

    @Test
    fun Reduce_AppliedReturnsNewStateAndLeavesInput() {
        val start = store.state.value
        val result = assertIs<Result.Applied>(reduce(start, SetParameter(ParameterId(MIX), 60f, ActionSource.User)))
        assertNotSame(start, result.state)
        assertEquals(50f, start.base(ParameterId(MIX)))
        assertEquals(60f, result.state.base(ParameterId(MIX)))
        assertEquals(0f, result.state.base(ParameterId(FIXED)))
        assertSame(start, store.state.value)
    }

    @Test
    fun Reduce_OpenLayerThenBackClosesIt() {
        val start = store.state.value
        val open = assertIs<Result.Applied>(reduce(start, OpenLayer(Layer.Settings, ActionSource.User))).state
        assertEquals(listOf(Layer.Settings), open.layers)
        assertEquals(emptyList(), start.layers)
        assertEquals(50f, open.base(ParameterId(MIX)))
        val closed = assertIs<Result.Applied>(reduce(open, Back(ActionSource.User))).state
        assertEquals(emptyList(), closed.layers)
    }

    @Test
    fun Reduce_OpenLayerAgainAndBackWithNoneAreNoChange() {
        val start = store.state.value
        assertSame(Result.NoChange, reduce(start, Back(ActionSource.User)))
        val open = assertIs<Result.Applied>(reduce(start, OpenLayer(Layer.Settings, ActionSource.User))).state
        assertSame(Result.NoChange, reduce(open, OpenLayer(Layer.Settings, ActionSource.User)))
    }

    @Test
    fun Reduce_BankPickerOpensOnTopAndBackClosesItFirst() {
        val settings = assertIs<Result.Applied>(reduce(store.state.value, OpenLayer(Layer.Settings, ActionSource.User))).state
        val picker = assertIs<Result.Applied>(reduce(settings, OpenLayer(Layer.BankPicker, ActionSource.User))).state
        assertEquals(listOf(Layer.Settings, Layer.BankPicker), picker.layers)
        assertSame(Result.NoChange, reduce(picker, OpenLayer(Layer.BankPicker, ActionSource.User)))
        val back = assertIs<Result.Applied>(reduce(picker, Back(ActionSource.User))).state
        assertEquals(listOf(Layer.Settings), back.layers)
    }

    @Test
    fun Reduce_PadHitChangesNothing() {
        assertSame(Result.NoChange, reduce(store.state.value, PadHit(PadIndex(4), ActionSource.User)))
    }

    @Test
    fun Dispatch_LayerChangeRaisesNoParameterEvent() {
        store.dispatch(OpenLayer(Layer.Settings, ActionSource.User))
        store.flush()
        assertEquals(listOf(Layer.Settings), store.state.value.layers)
        assertEquals(0, scheduler.requests)
        assertEquals(emptyList(), events.ids)
    }

    @Test
    fun Dispatch_PublishesAppliedStatesOnly() {
        val start = store.state.value
        store.set(MIX, 50f)
        store.set(MIX, Float.NaN)
        assertSame(start, store.state.value)
        store.set(MIX, 70f)
        assertNotSame(start, store.state.value)
        assertEquals(70f, store.state.value.base(ParameterId(MIX)))
    }

    @Test
    fun Dispatch_OffMainThreadFailsNamingTheAction() {
        val offMain = testStore(testRows, mainThreadCheck = { false })
        val action = SetParameter(ParameterId(MIX), 10f, ActionSource.User)
        val failure = assertFailsWith<IllegalStateException> { offMain.dispatch(action) }
        assertTrue(failure.message!!.contains(action.toString()), failure.message)
        val onMain = testStore(testRows, mainThreadCheck = { true })
        onMain.dispatch(action)
        assertEquals(10f, onMain.base(MIX))
    }

    @Test
    fun Output_WithoutModulationIsTheExactBase() {
        store.set(CUTOFF, 1234.5f)
        assertEquals(1234.5f, output(store.state.value, ParameterId(CUTOFF)))
        assertEquals(50f, output(store.state.value, ParameterId(MIX)))
    }

    @Test
    fun Curves_RoundTrip() {
        for (row in testRows) {
            for (i in 0..10) {
                val n = i / 10f
                val value = row.fromNormalised(n)
                assertTrue(value >= row.min && value <= row.max, row.key)
                assertEquals(n, row.toNormalised(value), 1e-4f, row.key)
            }
        }
        assertEquals(2966.5f, testRows[CUTOFF].fromNormalised(0.5f), 0.5f) // sqrt(400 × 22000)
    }

    @Test
    fun Flush_OneEventPerDirtyIdPerPass() {
        store.set(CUTOFF, 1000f)
        store.set(MIX, 10f)
        store.set(CUTOFF, 2000f)
        store.set(MIX, 20f)
        assertEquals(1, scheduler.requests)
        store.flush()
        assertEquals(listOf(CUTOFF, MIX), events.ids)
        assertFalse(store.isDirty)
        store.flush()
        assertEquals(2, events.ids.size)
    }

    @Test
    fun Flush_DispatchDuringFlushLandsNextPass() {
        store.subscribe(
            object : ChangeSubscriber {
                override fun onParameterChanged(id: ParameterId, state: State) {
                    if (id.index == MIX) store.set(FIXED, 6f)
                }

                override fun onBankChanged(state: State) = Unit
            },
        )
        store.set(MIX, 10f)
        store.flush()
        assertEquals(listOf(MIX), events.ids)
        assertEquals(6f, store.base(FIXED)) // applied at once, raised in the next pass
        assertTrue(store.isDirty)
        assertEquals(2, scheduler.requests)
        store.flush()
        assertEquals(listOf(MIX, FIXED), events.ids)
        assertFalse(store.isDirty)
    }

    @Test
    fun Flush_SubscriberThrows_OthersAreTold_AndNothingIsRaisedAgain() {
        val failures = ArrayList<Exception>()
        val store = testStore(ParameterCatalogue.rows, failures = failures::add)
        val thrower = ThrowingSubscriber().also { store.subscribe(it) }
        val after = Recorder().also { store.subscribe(it) }
        store.dispatch(PresetsLoaded(FactoryPresets.defaultLibrary(), FactoryPresets.defaultLibrary()))
        store.dispatch(SetTheme(ThemeMode.Dark, ActionSource.User))
        store.dispatch(SetTranspose(1, ActionSource.User))
        val volume = ParameterCatalogue.idOf(ParameterCatalogue.rows, "master.volume")
        store.dispatch(SetParameter(volume, -10f, ActionSource.User))
        store.flush()
        assertTrue(volume.index in after.ids)
        assertEquals(1, after.bankChanges)
        // Every kind of change threw: one report, the later ones suppressed in it.
        assertEquals("parameter", failures.single().message)
        val later = failures.single().suppressedExceptions.map { it.message }.toSet()
        assertEquals(setOf("bank", "settings", "pitch", "presets"), later - "parameter")
        assertFalse(store.isDirty)
        val calls = thrower.calls
        store.flush()
        assertEquals(calls, thrower.calls)
        assertEquals(1, failures.size)
    }

    @Test
    fun FlushAudio_SubscriberThrows_IsReportedAndNotRaisedAgain() {
        val failures = ArrayList<Exception>()
        val store = testStore(ParameterCatalogue.rows, failures = failures::add)
        store.subscribe(ThrowingSubscriber())
        store.dispatch(SetTranspose(1, ActionSource.User))
        store.flushAudio()
        assertEquals(listOf("pitch"), failures.map { it.message })
        assertFalse(store.isAudioDirty)
    }

    @Test
    fun FlushAudio_LeavesAPhoneRowsSettingsCall_ForTheScheduledFlush() {
        var settingsCalls = 0
        store.subscribe(
            object : ChangeSubscriber {
                override fun onParameterChanged(id: ParameterId, state: State) = Unit

                override fun onBankChanged(state: State) = Unit

                override fun onSettingsChanged(state: State) {
                    settingsCalls++
                }
            },
        )
        store.set(CUTOFF, 900f)
        assertEquals(1, scheduler.requests)
        store.flushAudio()
        assertEquals(listOf(CUTOFF), events.ids)
        assertEquals(0, settingsCalls)
        assertFalse(store.isAudioDirty)
        assertTrue(store.isDirty)
        // The flush asked for is still to come, so a change until then asks for no other.
        store.set(MIX, 60f)
        assertEquals(1, scheduler.requests)
        store.flush()
        assertEquals(listOf(CUTOFF, MIX), events.ids)
        assertEquals(1, settingsCalls)
        assertFalse(store.isDirty)
        // A Sound's row alone is no settings change.
        store.set(MIX, 70f)
        store.flush()
        assertEquals(2, scheduler.requests)
        assertEquals(1, settingsCalls)
    }

    /** Throws on every call, naming its kind. */
    private class ThrowingSubscriber : ChangeSubscriber {
        var calls = 0

        private fun fail(kind: String) {
            calls++
            error(kind)
        }

        override fun onParameterChanged(id: ParameterId, state: State) = fail("parameter")

        override fun onBankChanged(state: State) = fail("bank")

        override fun onSettingsChanged(state: State) = fail("settings")

        override fun onPitchChanged(state: State) = fail("pitch")

        override fun onPresetsChanged(state: State) = fail("presets")
    }

    @Test
    fun Log_WrapsAndKeepsNewest() {
        val log = ActionLog(4)
        for (i in 0 until 6) {
            log.record(i.toLong(), SetParameter(ParameterId(i), i.toFloat(), ActionSource.User), 0f, i.toFloat(), applied = true)
        }
        assertEquals(4, log.count)
        for (i in 0 until 4) {
            assertEquals(i + 2, assertIs<SetParameter>(log.action(i)).id.index)
            assertEquals((i + 2).toLong(), log.timeNs(i))
        }
        assertEquals(ACTION_LOG_CAPACITY, store.actionLog.capacity)
        assertEquals(512, ACTION_LOG_CAPACITY)
    }

    @Test
    fun Log_SkipsNoOps() {
        store.set(MIX, 50f, ActionSource.Loader)
        store.set(MIX, 60f, ActionSource.Loader)
        store.set(MIX, 60f, ActionSource.Loader)
        store.set(testRows.size, 0.5f)
        assertEquals(2, store.actionLog.count)
        val applied = assertIs<SetParameter>(store.actionLog.action(0))
        assertEquals(ActionSource.Loader, applied.source)
        assertEquals(MIX, applied.id.index)
        assertEquals(50f, store.actionLog.old(0))
        assertEquals(60f, store.actionLog.new(0))
        assertTrue(store.actionLog.isApplied(0))
        assertFalse(store.actionLog.isApplied(1))
        assertTrue(store.actionLog.timeNs(0) <= store.actionLog.timeNs(1))
    }

    @Test
    fun Log_ReleaseRecordsNothingAndReadsNoClock() {
        val release = testStore(testRows, clock = { error("clock read") }, logCapacity = 0, failures = {}, checksState = false)
        release.set(MIX, 10f)
        release.set(MIX, Float.NaN)
        assertEquals(0, release.actionLog.count)
        assertEquals(10f, release.base(MIX))
    }

    @Test
    fun Log_DumpLinesOldestFirst() {
        var nowNs = 0L
        val dumped = testStore(testRows, clock = { nowNs }, logCapacity = 2, failures = {}, checksState = false)
        nowNs = 1_000_000L
        dumped.set(MIX, 10f)
        nowNs = 2_000_000L
        dumped.dispatch(SetEffect(Effect.Delay, on = false, source = ActionSource.User))
        nowNs = 2_500_000_000L
        dumped.set(FIXED, Float.NaN, ActionSource.Loader)
        val lines = actionLogLines(dumped.actionLog, testRows, nowNs = 3_750_000_000L)
        assertEquals(
            listOf(
                "ZENEZING store: action log, 2 of 2 entries, oldest first",
                "ZENEZING store: -3.748 s User SetEffect Delay 1.0 -> 0.0 Applied",
                "ZENEZING store: -1.250 s Loader SetParameter test.fixed 0.0 -> NaN Rejected",
            ),
            lines,
        )
    }

    @Test
    fun Catalogue_ProductionRowsAreValid() {
        assertEquals(emptyList(), catalogueProblems(ParameterCatalogue.rows))
        assertEquals(emptyList(), catalogueProblems(testRows))
        assertEquals(FoundRow.At(ParameterId(CUTOFF)), ParameterCatalogue.find(testRows, "test.cutoff"))
        assertEquals(FoundRow.None, ParameterCatalogue.find(ParameterCatalogue.rows, "test.cutoff")) // test rows never reach production
    }

    @Test
    fun Catalogue_CheckFindsBadRows() {
        fun row(key: String, default: Float, min: Float, max: Float) =
            ParameterRow(
                key = key, default = default, min = min, max = max, unit = ParameterUnit.Percent, curve = ParameterCurve.Linear,
                scope = ParameterScope.Master, effect = Effect.Delay, main = false, saved = RowSaved.Phone, modulatable = false,
            )
        val bad = listOf(
            row("dup", 5f, 0f, -1f).copy(curve = ParameterCurve.Exponential), // min ≥ max, exponential min ≤ 0
            row("dup", 50f, 0f, 10f), // duplicate key, default out of range
            row("main", 0f, 0f, 10f).copy(main = true, switch = RowSwitch.OffAt(0f, firstOn = 20f)), // first-on out of range
            row("off", 0f, 0f, 10f).copy(switch = RowSwitch.OffAt(-1f)), // off value out of range
            row("choice", 0f, 0f, 2f).copy(unit = ParameterUnit.Choice, choices = DelayMode.entries), // choice keys ≠ range
            row("header", 0f, 0f, 10f).copy(main = true), // main row without an off value on a card with a switch
            row("gate", 0f, 0f, 10f).copy(gate = true), // gate without an off value and a first-on value
            row("nan", Float.NaN, 0f, 10f),
            row("endless", 0f, 0f, Float.POSITIVE_INFINITY),
            row("nanSwitch", 0f, 0f, 10f).copy(switch = RowSwitch.OffAt(Float.NaN, firstOn = Float.NaN)),
            row("nanMacro", 0f, 0f, 10f).copy(macro = MacroLink(Macro.Space, MacroSweep.Raise, amount = Float.NaN)),
            row("between", 0.5f, 0f, 1f).copy(unit = ParameterUnit.Choice, choices = DelayMode.entries.take(2)), // no option's index
        )
        val problems = catalogueProblems(bad)
        assertEquals(15, problems.size, problems.toString())
        for (row in bad) assertTrue(problems.any { it.startsWith("${row.key}:") }, row.key)
    }

    @Test
    fun Catalogue_ChipValuesAreValuesOfTheirRows() {
        assertEquals(emptyList(), chipProblems(ParameterCatalogue.chips, ParameterCatalogue.rows))
        val bad = listOf("reverb.size" to Float.NaN, "reverb.decay" to 1e9f, "reverb.gone" to 1f, "delay.mix" to 1f)
        for (value in bad) {
            assertEquals(1, chipProblems(listOf(EffectChip(Effect.Reverb, "bad", listOf(value))), ParameterCatalogue.rows).size, "$value")
        }
    }

    // Every value a chip sets is one of its own effect's rows, and what the row's clamp gives back.
    private fun chipProblems(chips: List<EffectChip>, rows: List<ParameterRow>): List<String> =
        chips.flatMap { chip ->
            chip.values.mapNotNull { (key, value) ->
                val row = rows.firstOrNull { it.key == key && it.effect == chip.effect }
                if (row == null || !row.isValue(value)) "${chip.key}: $key = $value" else null
            }
        }

    // Unique keys; finite min < max; the default, an off value and a first-on value are values of the row; exponential min > 0; a main
    // row (unless it is the header value of a card with no switch: no row of its effect has an off value) and a gate row have an off and
    // a first-on value; a Choice row has one option key per index from 0; a macro's amount is 0..1.
    private fun catalogueProblems(rows: List<ParameterRow>): List<String> {
        val problems = ArrayList<String>()
        val keys = HashSet<String>()
        for (row in rows) {
            if (row.key.isEmpty() || !keys.add(row.key)) problems.add("${row.key}: key empty or duplicate")
            checkRangeAndCurve(row, problems)
            checkSwitchAndChoices(row, rows, problems)
        }
        return problems
    }

    private fun checkRangeAndCurve(row: ParameterRow, problems: MutableList<String>) {
        val key = row.key
        if (!(row.min < row.max && row.min.isFinite() && row.max.isFinite())) {
            problems.add("$key: min not below max, or not finite")
        } else if (!row.isValue(row.default)) {
            problems.add("$key: default is no value of the row")
        }
        if (row.curve == ParameterCurve.Exponential && !(row.min > 0f)) {
            problems.add("$key: exponential needs min > 0")
        }
        val link = row.macro
        if (link is MacroLink && link.amount !in 0f..1f) problems.add("$key: macro amount out of 0..1")
    }

    private fun checkSwitchAndChoices(row: ParameterRow, rows: List<ParameterRow>, problems: MutableList<String>) {
        val key = row.key
        val switch = row.switch
        val hasFirstOn = switch is RowSwitch.OffAt && switch.firstOn != switch.neutral
        if (switch is RowSwitch.OffAt) {
            if (!row.isValue(switch.neutral)) problems.add("$key: off value is no value of the row")
            if (hasFirstOn && !row.isValue(switch.firstOn)) problems.add("$key: first-on value is no value of the row")
        }
        val switchable = rows.any { it.effect == row.effect && it.switch is RowSwitch.OffAt }
        if (requiresNeutralAndFirstOn(row, switchable) && !hasFirstOn) {
            problems.add("$key: needs an off value and a first-on value")
        }
        if (row.unit == ParameterUnit.Choice && !(row.min == 0f && row.choices.size.toFloat() == row.max - row.min + 1f)) {
            problems.add("$key: Choice row needs one option key per index from 0")
        }
    }

    private fun requiresNeutralAndFirstOn(row: ParameterRow, switchable: Boolean): Boolean = (row.main && switchable) || row.gate

    private companion object {
        const val MIX = 0
        const val FIXED = 1
        const val CUTOFF = 2
    }
}
