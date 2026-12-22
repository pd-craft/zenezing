package com.pdcraft.zenezing.effects.statefile

import com.pdcraft.zenezing.domain.bank.BankId
import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.presets.FactoryPresets
import com.pdcraft.zenezing.domain.settings.ThemeMode
import com.pdcraft.zenezing.domain.statefile.StateFile
import com.pdcraft.zenezing.domain.statefile.StateFileCodec
import com.pdcraft.zenezing.domain.touch.PadConfig
import com.pdcraft.zenezing.domain.touch.PadIndex
import com.pdcraft.zenezing.services.state.api.Action
import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.GestureEnded
import com.pdcraft.zenezing.services.state.api.GestureStarted
import com.pdcraft.zenezing.services.state.api.HitCounter
import com.pdcraft.zenezing.services.state.api.PresetsLoaded
import com.pdcraft.zenezing.services.state.api.SelectBank
import com.pdcraft.zenezing.services.state.api.SelectPreset
import com.pdcraft.zenezing.services.state.api.SetParameter
import com.pdcraft.zenezing.services.state.api.SetTheme
import com.pdcraft.zenezing.services.state.api.SettingsLoaded
import com.pdcraft.zenezing.services.state.api.State
import com.pdcraft.zenezing.services.state.api.StateImported
import com.pdcraft.zenezing.services.state.impl.Result
import com.pdcraft.zenezing.services.state.impl.reduce
import com.pdcraft.zenezing.services.statefile.api.StateFileLoad
import com.pdcraft.zenezing.services.statefile.api.StateFileStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
@Suppress("FunctionName")
class StateFilePersistenceTests {
    private val rows = ParameterCatalogue.rows
    private val factory = FactoryPresets.defaultLibrary()
    private val file = FakeStateFileStore()
    private val logs = ArrayList<String>()

    private fun id(key: String) = ParameterCatalogue.find(rows, key)!!

    /** The handler after a start, and the state it was told of last. */
    private inner class Started(scope: TestScope) {
        private val states = MutableStateFlow(State.initial(rows))
        private val hits = HitCounter(PadConfig.MAX_PAD_COUNT)
        val persistence = StateFilePersistence(file, scope, StandardTestDispatcher(scope.testScheduler), logs::add, states, hits)
        val state: State get() = states.value

        /** Applies [actions] and tells the handler as a store flush does: each kind of change once, with the last state. */
        fun apply(vararg actions: Action) {
            val before = state
            for (action in actions) states.value = (reduce(state, action) as? Result.Applied)?.state ?: state
            for (i in rows.indices) {
                val row = ParameterCatalogue.find(rows, rows[i].key)!!
                if (before.base(row) != state.base(row)) persistence.onParameterChanged(row, state)
            }
            if (before.settings != state.settings) persistence.onSettingsChanged(state)
            if (before.presets !== state.presets) persistence.onPresetsChanged(state)
        }

        fun hit() {
            val _ = hits.countHit(PadIndex(0))
        }

        fun touch() = apply(GestureStarted(pointerId = 1L, xDp = 0f, yDp = 0f, ActionSource.User))

        fun lift() = apply(GestureEnded(pointerId = 1L, ActionSource.User))
    }

    private suspend fun started(scope: TestScope): Started {
        val started = Started(scope)
        val load = started.persistence.loadInitial()
        started.apply(SettingsLoaded(load.file.settings, load.file.phoneRows), PresetsLoaded(load.file.library, load.factory))
        return started
    }

    /** Lets [ms] pass, what is due at their end included. */
    private fun TestScope.pass(ms: Long) {
        advanceTimeBy(ms)
        runCurrent()
    }

    /** No timer is left: nothing runs while no change waits. */
    private fun TestScope.assertNothingRuns() = assertEquals(0, coroutineContext.job.children.count())

    private fun user(key: String, value: Float) = SetParameter(id(key), value, ActionSource.User)

    @Test
    fun ApplyingTheLoad_WritesNothing() = runTest {
        val phoneRows = mapOf("output.lowcut" to 1f, "output.limiter" to 0f)
        file.stored = StateFile(file.stored.settings.copy(theme = ThemeMode.Dark), phoneRows, file.stored.library)
        val started = started(this)
        advanceTimeBy(10_000L)
        assertFalse(started.persistence.hasPendingWork())
        started.persistence.flushPending()
        assertEquals(0, file.writes.size)
    }

    @Test
    fun SettingPhoneRowAndSoundEdits_AreOneWrite_ASecondAfterTheLast() = runTest {
        val started = started(this)
        started.apply(SetTheme(ThemeMode.Light, ActionSource.User))
        pass(900L)
        started.apply(user("output.limiter", 0f))
        pass(900L)
        started.apply(user("delay.mix", 50f))
        pass(999L)
        assertEquals(0, file.writes.size)
        pass(1L)
        val written = file.writes.single()
        assertEquals(ThemeMode.Light, written.settings.theme)
        assertEquals(0f, written.phoneRows["output.limiter"])
        assertEquals(50f, written.library.activePreset().rows["delay.mix"])
        assertFalse(started.persistence.hasPendingWork())
        assertNothingRuns()
    }

    @Test
    fun SoundSwitch_WaitsAsAnyChange_AndIsOneWriteWithTheEditsBeforeIt() = runTest {
        val started = started(this)
        started.apply(SetTheme(ThemeMode.Light, ActionSource.User))
        started.apply(SelectBank(BankId("hand-chimes"), ActionSource.User))
        pass(500L)
        started.apply(SelectPreset(FactoryPresets.ID_CELLO, ActionSource.User))
        pass(999L)
        assertEquals(0, file.writes.size)
        assertTrue(started.persistence.hasPendingWork())
        pass(1L)
        val written = file.writes.single()
        assertEquals(FactoryPresets.ID_CELLO, written.library.activeId)
        assertEquals(BankId("hand-chimes"), written.library.presets.first { it.id == FactoryPresets.ID_RECORDER }.bank)
        assertEquals(ThemeMode.Light, written.settings.theme)
        assertNothingRuns()
    }

    // An import changes settings and Sounds in one flush.
    @Test
    fun Import_IsOneWrite() = runTest {
        val started = started(this)
        started.apply(StateImported(started.state.settings.copy(theme = ThemeMode.Dark), emptyMap(), factory))
        pass(999L)
        assertEquals(0, file.writes.size)
        pass(1L)
        assertEquals(ThemeMode.Dark, file.writes.single().settings.theme)
        assertNothingRuns()
    }

    // The hit may come in the same pass as the change: a note's own flush raises a waiting one just before its hit counts.
    @Test
    fun AHitAfterTheChange_PutsTheWriteOff_UntilFiveSecondsWithoutOne() = runTest {
        for (hitAfterMs in listOf(0L, 999L)) {
            val started = started(this)
            started.apply(SetTheme(ThemeMode.Light, ActionSource.User))
            if (hitAfterMs > 0L) pass(hitAfterMs)
            started.hit()
            pass(1_000L - hitAfterMs)
            pass(3_000L)
            started.hit()
            // The first five seconds had a hit, the next ones have none.
            pass(6_999L)
            assertEquals(0, file.writes.size, "hit after $hitAfterMs ms")
            pass(1L)
            assertEquals(ThemeMode.Light, file.writes.single().settings.theme)
            assertNothingRuns()
            file.writes.clear()
        }
    }

    @Test
    fun AHitBeforeTheChange_DoesNotPutTheWriteOff() = runTest {
        val started = started(this)
        started.hit()
        started.apply(SetTheme(ThemeMode.Light, ActionSource.User))
        pass(1_000L)
        assertEquals(1, file.writes.size)
    }

    // No hit in all that time: the pad went down before the change.
    @Test
    fun AHeldPad_PutsTheWriteOff_UntilFiveSecondsAfterItsLift() = runTest {
        for (heldMs in listOf(500L, 3_000L, 3_600_500L)) {
            val started = started(this)
            started.touch()
            started.apply(SetTheme(ThemeMode.Light, ActionSource.User))
            pass(heldMs)
            assertEquals(0, file.writes.size, "held $heldMs ms")
            started.lift()
            pass(4_999L)
            assertEquals(0, file.writes.size, "held $heldMs ms, then lifted")
            pass(5_001L)
            assertEquals(1, file.writes.size, "held $heldMs ms, then lifted")
            assertNothingRuns()
            file.writes.clear()
        }
    }

    // A finger whose note did not play counts no hit.
    @Test
    fun APadHeldAtTheEndOfTheWait_PutsTheWriteOff() = runTest {
        val started = started(this)
        started.apply(SetTheme(ThemeMode.Light, ActionSource.User))
        pass(500L)
        started.touch()
        pass(500L)
        assertEquals(0, file.writes.size)
        started.lift()
        pass(10_000L)
        assertEquals(1, file.writes.size)
    }

    @Test
    fun ANewChange_StartsTheWaitAgain() = runTest {
        val started = started(this)
        started.apply(SetTheme(ThemeMode.Light, ActionSource.User))
        started.hit()
        pass(5_500L)
        started.apply(user("delay.mix", 50f))
        pass(999L)
        assertEquals(0, file.writes.size)
        pass(1L)
        assertEquals(50f, file.writes.single().library.activePreset().rows["delay.mix"])
        assertNothingRuns()
    }

    @Test
    fun LongPlayWithoutAPause_WritesOnlyAtLeaving() = runTest {
        val started = started(this)
        repeat(1_000) {
            started.apply(user("delay.mix", it % 100f))
            started.hit()
            pass(4_000L)
        }
        assertEquals(0, file.attempts)
        started.persistence.flushPending()
        assertEquals(99f, file.writes.single().library.activePreset().rows["delay.mix"])
        assertNothingRuns()
    }

    @Test
    fun FlushPending_WritesAtOnceInEveryPhase_NoOpWhenClean() = runTest {
        val phases =
            mapOf<String, Started.() -> Unit>(
                "just changed" to {},
                "first second" to { pass(500L) },
                "first second, played" to { hit().also { pass(500L) } },
                "waiting for quiet" to { hit().also { pass(3_000L) } },
                "pad held" to { touch().also { pass(20_000L) } },
            )
        for ((phase, reach) in phases) {
            file.writes.clear()
            val started = started(this)
            started.apply(user("reverb.mix", 42f))
            started.reach()
            assertEquals(0, file.writes.size, phase)
            val now = currentTime
            started.persistence.flushPending()
            assertEquals(now, currentTime, phase)
            assertEquals(42f, file.writes.single().library.activePreset().rows["reverb.mix"], phase)
            assertFalse(started.persistence.hasPendingWork(), phase)
            started.persistence.flushPending()
            assertNothingRuns()
            assertEquals(1, file.writes.size, phase)
        }
    }

    @Test
    fun FlushDuringARunningWrite_WaitsForIt_AndWritesOnlyAChangeMadeSince() = runTest {
        val started = started(this)
        file.saveMs = 100L
        started.apply(user("delay.mix", 40f))
        pass(1_050L)
        started.persistence.flushPending()
        assertEquals(1, file.writes.size)

        started.apply(user("delay.mix", 50f))
        pass(1_050L)
        started.apply(user("delay.mix", 60f))
        started.persistence.flushPending()
        assertEquals(listOf(40f, 50f, 60f), file.writes.map { it.library.activePreset().rows["delay.mix"] })
        assertFalse(started.persistence.hasPendingWork())
        assertNothingRuns()
    }

    @Test
    fun TheWait_EndsWithItsScope() = runTest {
        val started = started(this)
        started.apply(SetTheme(ThemeMode.Light, ActionSource.User))
        coroutineContext.job.cancelChildren()
        pass(20_000L)
        assertEquals(0, file.attempts)
    }

    @Test
    fun FailedWrite_StaysPending_AndTheNextFlushWritesIt() = runTest {
        val started = started(this)
        file.fails = true
        started.apply(SetTheme(ThemeMode.Light, ActionSource.User))
        pass(1_000L)
        assertEquals(1, file.attempts)
        assertTrue(started.persistence.hasPendingWork())
        // Not tried again by itself.
        assertNothingRuns()
        started.persistence.flushPending()
        assertEquals(2, file.attempts)
        assertTrue(started.persistence.hasPendingWork())

        file.fails = false
        started.persistence.flushPending()
        assertEquals(ThemeMode.Light, file.writes.single().settings.theme)
        assertFalse(started.persistence.hasPendingWork())
    }

    @Test
    fun FailedWrite_NextChangeWritesBoth() = runTest {
        val started = started(this)
        file.fails = true
        started.apply(SetTheme(ThemeMode.Light, ActionSource.User))
        started.persistence.flushPending()
        file.fails = false
        started.apply(user("delay.mix", 50f))
        pass(1_000L)
        val written = file.writes.single()
        assertEquals(ThemeMode.Light, written.settings.theme)
        assertEquals(50f, written.library.activePreset().rows["delay.mix"])
    }

    @Test
    fun LoadThatThrows_GivesTheDefaultsAndTheFirstFrame_AndTheUnreadFileIsNotOverwritten() = runTest {
        file.loadFailure = IllegalArgumentException("ZENEZING test: load failed")
        val gate = StartGate()
        var frames = 0
        val _ = gate.whenOpen { frames++ }
        lateinit var started: Started
        gate.openAfter { started = started(this) }
        assertEquals(1, frames)
        assertEquals(factory, started.state.presets.library)
        assertEquals(StateFileCodec.defaults(rows, factory).settings, started.state.settings)
        assertEquals(1, logs.size)
        started.apply(SetTheme(ThemeMode.Light, ActionSource.User))
        started.persistence.flushPending()
        advanceTimeBy(10_000L)
        assertEquals(0, file.attempts)
    }

    private inner class FakeStateFileStore : StateFileStore {
        var stored = StateFileCodec.defaults(rows, factory)
        val writes = ArrayList<StateFile>()
        var attempts = 0
        var fails = false
        var saveMs = 0L

        var loadFailure: Exception? = null

        override suspend fun load(): StateFileLoad {
            loadFailure?.let { throw it }
            return StateFileLoad(stored, factory)
        }

        override suspend fun save(file: StateFile): Boolean {
            attempts++
            delay(saveMs)
            if (!fails) writes.add(file)
            return !fails
        }
    }
}
