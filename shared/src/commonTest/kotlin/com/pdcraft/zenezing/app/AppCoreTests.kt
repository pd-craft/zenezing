package com.pdcraft.zenezing.app

import com.pdcraft.zenezing.domain.bank.FIRST_BANK
import com.pdcraft.zenezing.domain.bank.ManifestParse
import com.pdcraft.zenezing.domain.bank.TestBank
import com.pdcraft.zenezing.domain.bank.bankFiles
import com.pdcraft.zenezing.domain.bank.manifestJson
import com.pdcraft.zenezing.domain.bank.parseManifest
import com.pdcraft.zenezing.domain.catalogue.EngineTable
import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.presets.FactoryPresets
import com.pdcraft.zenezing.domain.settings.ThemeMode
import com.pdcraft.zenezing.domain.touch.PadIndex
import com.pdcraft.zenezing.services.assets.api.fakeAssets
import com.pdcraft.zenezing.services.audio.api.DecodedClip
import com.pdcraft.zenezing.services.audio.api.FakeAudioEngine
import com.pdcraft.zenezing.services.audio.api.FakeAudioEngine.Call
import com.pdcraft.zenezing.services.audio.api.LoadedBank
import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.BankLoaded
import com.pdcraft.zenezing.services.state.api.BankState
import com.pdcraft.zenezing.services.state.api.PresetsLoaded
import com.pdcraft.zenezing.services.state.api.RequestId
import com.pdcraft.zenezing.services.state.api.SetParameter
import com.pdcraft.zenezing.services.state.api.SetTheme
import com.pdcraft.zenezing.services.state.api.SettingsLoaded
import com.pdcraft.zenezing.services.state.impl.ACTION_LOG_CAPACITY
import com.pdcraft.zenezing.services.state.impl.CountingScheduler
import com.pdcraft.zenezing.services.state.impl.TickingClock
import com.pdcraft.zenezing.services.state.impl.loadedSounds
import com.pdcraft.zenezing.services.statefile.api.FakeStateFileStore
import com.pdcraft.zenezing.services.statefile.api.StateFileLoad
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.job
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** What only the whole wiring shows: the order of the start-up, of a change and its note, and the end. */
@OptIn(ExperimentalCoroutinesApi::class)
@Suppress("FunctionName")
class AppCoreTests {
    private val rows = ParameterCatalogue.rows
    private val factory = FactoryPresets.defaultLibrary()
    private val engine = FakeAudioEngine()
    private val events = ArrayList<String>()
    private val file = FakeStateFileStore()

    // The bank of the factory library's active Sound.
    private val bank = TestBank(FIRST_BANK.value)
    private val bankDefinition = (parseManifest(manifestJson(bank)) as ManifestParse.Parsed).banks[0]

    private fun TestScope.appCore(
        loaderDispatcher: CoroutineDispatcher = StandardTestDispatcher(testScheduler),
    ): AppCore =
        AppCore(
            AppPorts(
                engine = engine,
                assets = fakeAssets(bank),
                stateFile = file,
                scope =
                    CoroutineScope(
                        backgroundScope.coroutineContext + SupervisorJob(backgroundScope.coroutineContext.job) +
                            StandardTestDispatcher(testScheduler),
                    ),
                loaderDispatcher = loaderDispatcher,
                stateFileDispatcher = StandardTestDispatcher(testScheduler),
                // Counts only: a posted flush is the test's.
                flushScheduler = CountingScheduler(),
                clock = TickingClock(),
                actionLogCapacity = ACTION_LOG_CAPACITY,
                mainThreadCheck = null,
                failures = { throw it },
                checksState = true,
                bankLog = {},
                stateFileLog = {},
            ),
        )

    private fun set(key: String, value: Float) = SetParameter(ParameterCatalogue.idOf(rows, key), value, ActionSource.User)

    private fun targets(key: String) = EngineTable.targets.getValue(key).map { it.parameter }.toSet()

    @Test
    fun StartUp_BothHandlersHearWhatItLoadedAndWhatThePrepareCallReturned() =
        runTest {
            file.stored = file.stored.copy(phoneRows = file.stored.phoneRows + (PHONE_ROW to 1f))
            val core = appCore()
            core.loadInitialState { { core.store.dispatch(SetTheme(ThemeMode.Dark, ActionSource.Settings)) } }
            // The sink: the loaded row went to the engine, the active Sound's bank loads.
            assertTrue(engine.calls.any { it is Call.SetParam && it.id in targets(PHONE_ROW) && it.value == 1f })
            // The save handler: what was loaded is no change, the theme set after it is.
            assertTrue(core.hasPendingWork())
            runCurrent()
            assertEquals(BankState.Ready(FIRST_BANK, RequestId(1)), core.store.state.value.bank)
            core.flushPending()
            assertFalse(core.hasPendingWork())
            assertEquals(ThemeMode.Dark, file.writes.single().settings.theme)
        }

    @Test
    fun StartUp_LoadsPreparesAppliesTheSettingsTheSoundsAndTheOwnActions_ThenFlushesOnce() =
        runTest {
            file.stored = file.stored.copy(settings = file.stored.settings.copy(theme = ThemeMode.Dark))
            val core = appCore()
            val initial = core.store.state.value
            core.loadInitialState { load ->
                events.add("prepare")
                assertEquals(StateFileLoad(file.stored, factory), load)
                assertEquals(initial, core.store.state.value);
                {
                    events.add("own")
                    assertEquals(ThemeMode.Dark, core.store.state.value.settings.theme)
                    assertEquals(factory, core.store.state.value.loadedSounds().library)
                    // Nothing was flushed before it, so the engine gets one pass with the final values.
                    assertEquals(emptyList(), engine.calls)
                    core.store.dispatch(set(PHONE_ROW, 1f))
                }
            }
            assertEquals(1, file.loads)
            assertEquals(listOf("prepare", "own"), events)
            val log = core.store.actionLog
            assertEquals(3, log.count)
            assertIs<SettingsLoaded>(log.action(0))
            assertIs<PresetsLoaded>(log.action(1))
            assertIs<SetParameter>(log.action(2))
            assertFalse(core.store.isDirty)
            assertTrue(engine.calls.any { it is Call.SetParam && it.id in targets(PHONE_ROW) && it.value == 1f })
        }

    @Test
    fun ParameterThenNoteInOnePass_TheEngineGetsTheParameterFirst_SavingWaitsForThePostedFlush() =
        runTest {
            val core = appCore()
            core.loadInitialState { {} }
            runCurrent()
            val callsBefore = engine.calls.size
            core.store.dispatch(set(PHONE_ROW, 1f))
            assertTrue(core.notes.noteOn(PadIndex(4), layer = 0, gain = 1f, eventTimeNanos = 7L))
            val calls = engine.calls.drop(callsBefore)
            assertEquals(Call.NoteOn(PadIndex(4), layer = 0, gain = 1f, eventTimeNanos = 7L), calls.last())
            assertEquals(targets(PHONE_ROW), calls.dropLast(1).map { assertIs<Call.SetParam>(it).id }.toSet())
            assertFalse(core.store.isAudioDirty)
            assertTrue(core.store.isDirty)
            assertFalse(core.hasPendingWork())
            core.store.flush()
            assertTrue(core.hasPendingWork())
        }

    @Test
    @Suppress("InjectDispatcher") // The load ends at once, before the result reader's turn.
    fun BankResultNeverDispatched_FreesItsClips() =
        runTest {
            val core = appCore(loaderDispatcher = Dispatchers.Unconfined)
            core.loadInitialState { {} }
            val decoded = engine.calls.count { it is Call.DecodeClip }
            assertEquals(bankFiles(bankDefinition).size, decoded)
            assertEquals(emptyList(), freedTokens())
            core.close()
            runCurrent()
            assertEquals((1L..decoded).toList(), freedTokens())
            assertEquals(0, engine.calls.count { it is Call.RegisterClip })

            // A result that comes after the end.
            val late = bankFiles(bankDefinition).mapIndexed { i, clip ->
                DecodedClip(LATE_TOKEN + i, clip.frames, clip.channels, clip.sampleRate, clip.bits)
            }
            core.store.send(BankLoaded(LoadedBank(bankDefinition, bankFiles(bankDefinition), late), RequestId(1)))
            assertEquals(late.map { it.token }, freedTokens().drop(decoded))
        }

    @Test
    fun Close_EndsTheWaitingSaveAndTheResultReader() =
        runTest {
            val core = appCore()
            core.loadInitialState { {} }
            runCurrent()
            core.store.dispatch(SetTheme(ThemeMode.Dark, ActionSource.User))
            core.store.flush()
            assertTrue(core.hasPendingWork())
            val jobs = backgroundScope.coroutineContext.job.children.single()
            assertTrue(jobs.children.any())
            core.close()
            advanceTimeBy(60_000L)
            assertEquals(0, jobs.children.count())
            assertEquals(emptyList(), file.writes)
        }

    private fun freedTokens(): List<Long> = engine.calls.filterIsInstance<Call.FreeClip>().map { it.token }

    private companion object {
        // Off by default, and saved with the phone: its change is one for the engine and one to save.
        const val PHONE_ROW = "output.lowcut"
        const val LATE_TOKEN = 1000L
    }
}
