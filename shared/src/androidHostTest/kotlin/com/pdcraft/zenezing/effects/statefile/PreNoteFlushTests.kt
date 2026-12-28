package com.pdcraft.zenezing.effects.statefile

import com.pdcraft.zenezing.domain.catalogue.EngineTable
import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.touch.PadIndex
import com.pdcraft.zenezing.services.audio.api.FakeAudioEngine.Call
import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.PadHit
import com.pdcraft.zenezing.services.state.api.PresetsLoaded
import com.pdcraft.zenezing.services.state.api.SetParameter
import com.pdcraft.zenezing.services.state.impl.testStore
import com.pdcraft.zenezing.services.statefile.api.FakeStateFileStore
import com.pdcraft.zenezing.services.statefile.impl.JvmStateFileSystem
import com.pdcraft.zenezing.services.statefile.impl.PrivateStateFileStore.Companion.FILE_NAME
import java.io.File
import java.lang.management.ManagementFactory
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest

/** A row saved with the phone, changed just before a note: the note gets its `setParam` first, saving waits for the posted flush. */
@Suppress("FunctionName")
class PreNoteFlushTests {
    private val rows = ParameterCatalogue.rows
    private val dir: File = createTempDirectory("pre-note-flush").toFile()
    private val main = File(dir, FILE_NAME)

    // No default value among them, so each is a change that is saved.
    private val changes = mapOf("output.lowcut" to 1f, "output.limiter" to 1f)

    @AfterTest
    fun deleteDir() {
        dir.deleteRecursively()
    }

    private fun set(key: String, value: Float) = SetParameter(ParameterCatalogue.idOf(rows, key), value, ActionSource.User)

    private fun AppRun.note() = assertTrue(notes.noteOn(PadIndex(4), layer = 0, gain = 1f, eventTimeNanos = 1L))

    @Test
    fun PhoneRowThenNote_SendsTheRowFirst_StartsNoSaving_AndThePostedFlushSaves() =
        runTest {
            for ((key, value) in changes) {
                val run = AppRun(this, JvmStateFileSystem(dir))
                run.store.dispatch(set(key, value))
                val jobs = run.runningJobs
                val callsBefore = run.engine.calls.size
                run.note()
                assertEquals(jobs, run.runningJobs, "$key: a job started before the note")
                assertFalse(run.hasPendingWork, "$key: saving began before the note")
                val calls = run.engine.calls.drop(callsBefore)
                val targets = EngineTable.targets.getValue(key).map { it.parameter }.toSet()
                assertEquals(targets, calls.dropLast(1).map { assertIs<Call.SetParam>(it).id }.toSet(), key)
                assertIs<Call.NoteOn>(calls.last())

                run.act(PadHit(PadIndex(4), ActionSource.User))
                assertTrue(run.hasPendingWork, "$key: the posted flush told the save handler")
                // The settings call of a phone row asks nothing of the engine.
                assertEquals(callsBefore + calls.size, run.engine.calls.size, key)
                run.advance(SAVE_DELAY_MS - 1)
                assertFalse(main.exists(), key)
                run.advance(1L)
                assertFalse(run.hasPendingWork, key)
                assertEquals(run.export(), main.readText())
                run.kill()
                assertEquals(value, AppRun(this, JvmStateFileSystem(dir)).value(key))
                assertTrue(main.delete())
            }
        }

    @Test
    fun PhoneRowChangedJustBeforeLeaving_IsWritten_WithAndWithoutANoteBetween() =
        runTest {
            for ((key, value) in changes) {
                for (played in listOf(false, true)) {
                    val run = AppRun(this, JvmStateFileSystem(dir))
                    run.store.dispatch(set(key, value))
                    if (played) run.note()
                    run.pause()
                    assertFalse(run.hasPendingWork, "$key, played $played")
                    run.kill()
                    assertEquals(value, AppRun(this, JvmStateFileSystem(dir)).value(key), "$key, played $played")
                    assertTrue(main.delete())
                }
            }
        }

    // The save handler alone, as the fake engine of the other tests allocates its records.
    @Test
    fun FlushAudio_AfterAPhoneRowChange_TheSaveHandlerAllocatesNothing() =
        runTest {
            val threads = ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean
            val store = testStore(rows)
            val background = StandardTestDispatcher(testScheduler)
            val persistence = StateFilePersistence(FakeStateFileStore(), backgroundScope, background, {}, store.state, store.hits)
            store.subscribe(persistence)
            val load = persistence.loadInitial()
            store.dispatch(PresetsLoaded(load.file.library, load.factory))
            store.flush()
            val actions = listOf(1f, 0f).flatMap { value -> changes.keys.map { set(it, value) } }

            fun round(): Long {
                var bytes = 0L
                for (action in actions) {
                    store.dispatch(action)
                    assertTrue(store.isAudioDirty)
                    val before = threads.currentThreadAllocatedBytes
                    store.flushAudio()
                    bytes += threads.currentThreadAllocatedBytes - before
                }
                return bytes
            }
            repeat(WARM_UP_ROUNDS) { round() }
            assertEquals(0L, (0 until TAKES).minOf { round() })
            assertFalse(persistence.hasPendingWork())
            store.flush()
        }

    private companion object {
        const val WARM_UP_ROUNDS = 60
        const val TAKES = 5
    }
}
