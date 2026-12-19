package com.dpcraft.zenezing.services.state.impl

import com.dpcraft.zenezing.services.state.api.ActionSource
import com.dpcraft.zenezing.services.state.api.Back
import com.dpcraft.zenezing.services.state.api.ChangeSubscriber
import com.dpcraft.zenezing.services.state.api.Layer
import com.dpcraft.zenezing.services.state.api.OpenLayer
import com.dpcraft.zenezing.services.state.api.PadHit
import com.dpcraft.zenezing.services.state.api.SetEffect
import com.dpcraft.zenezing.services.state.api.SetParameter
import com.dpcraft.zenezing.services.state.api.State
import com.dpcraft.zenezing.services.state.api.output
import com.dpcraft.zenezing.domain.catalogue.Effect
import com.dpcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.dpcraft.zenezing.domain.catalogue.ParameterCurve
import com.dpcraft.zenezing.domain.catalogue.ParameterId
import com.dpcraft.zenezing.domain.catalogue.ParameterRow
import com.dpcraft.zenezing.domain.catalogue.ParameterScope
import com.dpcraft.zenezing.domain.catalogue.ParameterUnit
import com.dpcraft.zenezing.domain.catalogue.fromNormalised
import com.dpcraft.zenezing.domain.catalogue.toNormalised
import com.dpcraft.zenezing.domain.touch.PadIndex
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

@Suppress("FunctionName")
class StoreTests {
    private val testRows = listOf(
        ParameterRow(
            key = "test.mix", default = 50f, min = 0f, max = 100f, unit = ParameterUnit.Percent, curve = ParameterCurve.Linear,
            scope = ParameterScope.Master, effect = Effect.Delay, main = true, persist = true, modulatable = true, neutral = 0f,
            firstOn = 30f,
        ),
        ParameterRow(
            key = "test.fixed", default = 0f, min = -12f, max = 12f, unit = ParameterUnit.Db, curve = ParameterCurve.Linear,
            scope = ParameterScope.Master, effect = Effect.Output, main = false, persist = true, modulatable = false,
        ),
        ParameterRow(
            key = "test.cutoff", default = 22000f, min = 400f, max = 22000f, unit = ParameterUnit.Hz, curve = ParameterCurve.Exponential,
            scope = ParameterScope.Pads, effect = Effect.Filter, main = false, persist = false, modulatable = true,
        ),
    )
    private val scheduler = CountingScheduler()
    private val store = testStore(testRows, scheduler)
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
    fun Flush_SubscriberThrows_RestRaisedNextPass() {
        val thrower =
            object : ChangeSubscriber {
                val ids = ArrayList<Int>()

                override fun onParameterChanged(id: ParameterId, state: State) {
                    ids.add(id.index)
                    if (ids.size == 1) error("subscriber")
                }

                override fun onBankChanged(state: State) = Unit
            }
        store.subscribe(thrower)
        val after = Recorder().also { store.subscribe(it) }
        store.set(CUTOFF, 1000f)
        store.set(MIX, 10f)
        store.set(FIXED, 6f)
        assertFailsWith<IllegalStateException> { store.flush() }
        // The others got every row; the row the thrower failed on is pending again.
        assertEquals(listOf(CUTOFF, MIX, FIXED), events.ids)
        assertEquals(listOf(CUTOFF, MIX, FIXED), after.ids)
        assertTrue(store.isDirty)
        store.flush()
        assertEquals(listOf(CUTOFF, MIX, FIXED, CUTOFF), thrower.ids)
        assertEquals(listOf(CUTOFF, MIX, FIXED, CUTOFF), events.ids)
        assertFalse(store.isDirty)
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
        val release = testStore(testRows, clock = { error("clock read") }, logCapacity = 0)
        release.set(MIX, 10f)
        release.set(MIX, Float.NaN)
        assertEquals(0, release.actionLog.count)
        assertEquals(10f, release.base(MIX))
    }

    @Test
    fun Log_DumpLinesOldestFirst() {
        var nowNs = 0L
        val dumped = testStore(testRows, clock = { nowNs }, logCapacity = 2)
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
        assertEquals(CUTOFF, ParameterCatalogue.find(testRows, "test.cutoff")?.index)
        assertNull(ParameterCatalogue.find(ParameterCatalogue.rows, "test.cutoff")) // test rows never reach production
    }

    @Test
    fun Catalogue_CheckFindsBadRows() {
        fun row(key: String, default: Float, min: Float, max: Float) =
            ParameterRow(
                key = key, default = default, min = min, max = max, unit = ParameterUnit.Percent, curve = ParameterCurve.Linear,
                scope = ParameterScope.Master, effect = Effect.Delay, main = false, persist = false, modulatable = false,
            )
        val bad = listOf(
            row("dup", 5f, 0f, -1f).copy(curve = ParameterCurve.Exponential), // min ≥ max, exponential min ≤ 0
            row("dup", 50f, 0f, 10f), // duplicate key, default out of range
            row("main", 0f, 0f, 10f).copy(main = true, neutral = 0f, firstOn = 20f), // first-on out of range
            row("off", 0f, 0f, 10f).copy(neutral = -1f), // off value out of range
            row("choice", 0f, 0f, 2f).copy(unit = ParameterUnit.Choice, choices = listOf("a", "b")), // choice keys ≠ range
            row("header", 0f, 0f, 10f).copy(main = true), // main row without an off value on a card with a switch
            row("gate", 0f, 0f, 10f).copy(gate = true), // gate without an off value and a first-on value
        )
        val problems = catalogueProblems(bad)
        assertEquals(9, problems.size, problems.toString())
        for (key in listOf("dup", "main", "off", "choice", "header", "gate")) assertTrue(problems.any { it.startsWith("$key:") }, key)
    }

    // Unique keys; min < max; default in range; exponential min > 0; an off value and a first-on value lie in range; a main row (unless
    // it is the header value of a card with no switch: no row of its effect has an off value) and a gate row have both; a Choice row has
    // one option key per index from 0.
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
        if (!(row.min < row.max)) {
            problems.add("$key: min not below max")
        } else if (row.default < row.min || row.default > row.max) {
            problems.add("$key: default out of range")
        }
        if (row.curve == ParameterCurve.Exponential && !(row.min > 0f)) {
            problems.add("$key: exponential needs min > 0")
        }
    }

    private fun checkSwitchAndChoices(row: ParameterRow, rows: List<ParameterRow>, problems: MutableList<String>) {
        val key = row.key
        val neutral = row.neutral
        val firstOn = row.firstOn
        if (neutral != null && (neutral < row.min || neutral > row.max)) problems.add("$key: off value out of range")
        if (firstOn != null && (firstOn < row.min || firstOn > row.max)) problems.add("$key: first-on value out of range")
        val switchable = rows.any { it.effect == row.effect && it.neutral != null }
        if (requiresNeutralAndFirstOn(row, switchable) && (neutral == null || firstOn == null)) {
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
