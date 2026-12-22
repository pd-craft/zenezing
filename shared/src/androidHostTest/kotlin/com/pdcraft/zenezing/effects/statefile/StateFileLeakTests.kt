package com.pdcraft.zenezing.effects.statefile

import com.pdcraft.zenezing.domain.festive.FestiveRules
import com.pdcraft.zenezing.domain.presets.FactoryPresets
import com.pdcraft.zenezing.domain.settings.ThemeMode
import com.pdcraft.zenezing.domain.touch.PadIndex
import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.ChangeSubscriber
import com.pdcraft.zenezing.services.state.api.PadHit
import com.pdcraft.zenezing.services.state.api.SetTheme
import com.pdcraft.zenezing.services.state.api.State
import com.pdcraft.zenezing.services.state.impl.ACTION_LOG_CAPACITY
import com.pdcraft.zenezing.services.state.impl.Store
import java.io.File
import java.lang.management.ManagementFactory
import java.lang.ref.WeakReference
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/** A long session leaves nothing behind: old states are freed, and no save, job or subscriber stays. */
@Suppress("FunctionName")
class StateFileLeakTests {
    private val dir: File = createTempDirectory("statefile-leak").toFile()
    private val runtime = Runtime.getRuntime()

    @AfterTest
    fun deleteDir() {
        dir.deleteRecursively()
    }

    /** Changes, saves, Sound switches and imports, as [round] numbers them; the state each round left, weakly. */
    private suspend fun AppRun.playRound(round: Int, exports: List<String>): WeakReference<State> {
        set("delay.mix", round % 100 + 0.5f)
        set("reverb.size", round % 90 + 0.25f)
        act(SetTheme(ThemeMode.entries[round % 3], ActionSource.User))
        if (round % 3 == 0) hit()
        if (round % 2 == 0) advance(SAVE_DELAY_MS + QUIET_MS) else pause()
        play(SOUNDS[round % SOUNDS.size])
        if (round % 4 == 0) assertTrue(import(exports[round / 4 % exports.size]))
        // What the fakes record is not the app's.
        engine.calls.clear()
        logs.clear()
        return WeakReference(state)
    }

    // Collected until it no longer shrinks: a single call may leave what only the next one finds free.
    @Suppress("ForbiddenMethodCall", "ExplicitGarbageCollectionCall") // The test measures what a collection leaves; nothing plays here.
    private fun retainedBytes(): Long {
        var least = Long.MAX_VALUE
        var unchanged = 0
        while (unchanged < 3) {
            System.gc()
            val used = runtime.totalMemory() - runtime.freeMemory()
            if (used < least - SETTLED_BYTES) unchanged = 0 else unchanged++
            least = minOf(least, used)
        }
        return least
    }

    @Test
    fun ThousandsOfRounds_LeaveNoStateSaveJobOrSubscriberBehind() =
        runTest {
            val fs = FaultyFileSystem(dir)
            val run = AppRun(this, fs)
            val subscribers = subscribersOf(run.store).toList()
            val jobs = run.runningJobs
            run.play(FactoryPresets.ID_CELLO)
            val exports = List(5) { run.set("filter.cutoff", 1_000f + it).let { run.export() } }

            // Fills what has a limit (the action log) and what the JVM loads once.
            for (round in 0 until WARM_UP_ROUNDS) run.playRound(round, exports)
            fs.points.clear()
            val before = retainedBytes()
            val states = ArrayList<WeakReference<State>>(ROUNDS)
            for (round in 0 until ROUNDS) {
                states.add(run.playRound(round, exports))
                assertTrue(fs.points.isNotEmpty(), "round $round saved")
                fs.points.clear()
            }
            run.pause()
            fs.points.clear()
            val after = retainedBytes()

            // The last one is the state in force. A save, a job or a subscriber that stayed would hold its round's.
            val held = states.count { it.get() != null }
            assertTrue(held <= 1, "$held of $ROUNDS states are still held")
            val growth = after - before
            assertTrue(growth < MARGIN_BYTES, "$growth bytes more after $ROUNDS rounds")

            assertEquals(subscribers, subscribersOf(run.store))
            assertEquals(jobs, run.runningJobs)
            assertFalse(run.hasPendingWork)
            run.advance(ONE_HOUR_MS)
            assertEquals(emptyList(), fs.points, "a save came after the last one")
            run.kill()
            assertEquals(0, run.runningJobs)
        }

    // While a change waits a hit costs what it costs without the handler: nothing is told of it, it only counts.
    @Test
    fun HitsWhileAChangeWaits_AllocateNothing_AndStartNothing() =
        runTest {
            val threads = ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean
            val fs = FaultyFileSystem(dir)
            val run = AppRun(this, fs)
            run.set("delay.mix", 5f)
            val jobs = run.runningJobs
            val hit = PadHit(PadIndex(0), ActionSource.User)
            var least = Long.MAX_VALUE
            repeat(HIT_TAKES) {
                // Up to the celebration hit, which builds a state.
                val before = threads.currentThreadAllocatedBytes
                repeat(FestiveRules.HITS_PER_CELEBRATION - 1) { run.store.dispatch(hit) }
                least = minOf(least, threads.currentThreadAllocatedBytes - before)
                assertEquals(jobs, run.runningJobs)
                run.act(hit)
            }
            assertEquals(0L, least)
            assertTrue(run.hasPendingWork)
            assertEquals(emptyList(), fs.points)
        }

    private fun subscribersOf(store: Store): List<ChangeSubscriber> {
        val field = Store::class.java.getDeclaredField("subscribers").apply { isAccessible = true }
        return (field.get(store) as List<*>).filterIsInstance<ChangeSubscriber>()
    }

    private companion object {
        /** A round has more than four actions, so these fill the log. */
        const val WARM_UP_ROUNDS = ACTION_LOG_CAPACITY / 4
        const val ROUNDS = 2_000

        /** The first ones warm up. */
        const val HIT_TAKES = 8

        /** 200 bytes a round. A good run moves by 70 to 115 KB, 64 KB of it the test's [ROUNDS] weak references (host JVM, 2026-12-22). */
        const val MARGIN_BYTES = 400_000L
        const val SETTLED_BYTES = 10_000L
        const val ONE_HOUR_MS = 3_600_000L
        val SOUNDS = FactoryPresets.defaultLibrary().presets.map { it.id }
    }
}
