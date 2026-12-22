package com.pdcraft.zenezing.services.state.impl

import com.pdcraft.zenezing.services.state.api.Action
import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.ChangeSubscriber
import com.pdcraft.zenezing.services.state.api.GestureMoved
import com.pdcraft.zenezing.services.state.api.GestureStarted
import com.pdcraft.zenezing.services.state.api.PadHit
import com.pdcraft.zenezing.services.state.api.ResultReleaser
import com.pdcraft.zenezing.services.state.api.SetEffect
import com.pdcraft.zenezing.services.state.api.SetParameter
import com.pdcraft.zenezing.services.state.api.State
import com.pdcraft.zenezing.domain.catalogue.Effect
import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.catalogue.ParameterId
import com.pdcraft.zenezing.domain.festive.FestiveRules
import com.pdcraft.zenezing.domain.presets.FactoryPresets
import com.pdcraft.zenezing.domain.touch.PadIndex
import com.pdcraft.zenezing.services.state.api.PresetsLoaded
import java.lang.management.ManagementFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The store's bookkeeping (action log, coalescing, flush, StateFlow) allocates nothing beyond reduce's new state; JVM proxy for the
 * phone.
 */
@Suppress("FunctionName")
class StoreAllocationTests {
    private val threads = ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean
    private val rows = ParameterCatalogue.rows
    private val volume = ParameterCatalogue.find(rows, "master.volume")!!

    // Built before measuring. Each round is applied from any state the previous round left: Volume alternates, the Reverb goes on and
    // off, and a NaN is rejected.
    private val round: Array<Action> = arrayOf(
        SetParameter(volume, -10f, ActionSource.User),
        SetParameter(volume, -20f, ActionSource.User),
        SetParameter(volume, Float.NaN, ActionSource.User),
        SetEffect(Effect.Reverb, on = true, source = ActionSource.User),
        SetEffect(Effect.Reverb, on = false, source = ActionSource.User),
    )
    private val noChange = SetParameter(volume, -20f, ActionSource.User)

    private val counter =
        object : ChangeSubscriber {
            var seen = 0

            override fun onParameterChanged(id: ParameterId, state: State) {
                seen++
            }

            override fun onBankChanged(state: State) = Unit
        }

    private fun reduceRounds(start: State): State {
        var state = start
        repeat(ROUNDS) {
            for (action in round) {
                val result = reduce(state, action)
                if (result is Result.Applied) state = result.state
            }
        }
        return state
    }

    private fun dispatchRounds(store: Store) {
        repeat(ROUNDS) {
            for (action in round) store.dispatch(action)
            store.flush()
        }
    }

    @Test
    fun Dispatch_AllocatesNoMoreThanReduce() {
        val store =
            Store(
                State.initial(rows),
                flushScheduler = {},
                clock = { 0L },
                actionLogCapacity = ACTION_LOG_CAPACITY,
                mainThreadCheck = { true },
                resultReleaser = ResultReleaser {},
                failures = {}, // each round's NaN is refused
                checksState = false,
            )
        store.subscribe(counter)
        threads.currentThreadAllocatedBytes
        repeat(WARM_UP_ROUNDS) {
            reduceRounds(store.state.value)
            dispatchRounds(store)
        }

        // The minimum of several takes: on JDK 21 one take of either path now and then shows a few hundred bytes more
        // (seen 184–888 B, 2026-12-12), likely the one-off TouchAllocationTests explains.
        var reduceBytes = Long.MAX_VALUE
        var dispatchBytes = Long.MAX_VALUE
        var noChangeBytes = Long.MAX_VALUE
        repeat(TAKES) {
            val start = store.state.value
            var before = threads.currentThreadAllocatedBytes
            val reduced = reduceRounds(start)
            reduceBytes = minOf(reduceBytes, threads.currentThreadAllocatedBytes - before)
            before = threads.currentThreadAllocatedBytes
            dispatchRounds(store)
            dispatchBytes = minOf(dispatchBytes, threads.currentThreadAllocatedBytes - before)
            assertEquals(reduced.base(volume), store.state.value.base(volume))
            before = threads.currentThreadAllocatedBytes
            repeat(ROUNDS) { store.dispatch(noChange) }
            store.flush()
            noChangeBytes = minOf(noChangeBytes, threads.currentThreadAllocatedBytes - before)
        }
        assertTrue(reduceBytes > 0L)
        assertTrue(dispatchBytes <= reduceBytes, "dispatch $dispatchBytes B, reduce $reduceBytes B")
        assertEquals(0L, noChangeBytes)
        assertTrue(counter.seen > 0)
    }

    // A slide: one move per frame raises its macro's rows; the outputs, the bend and the flush add nothing to reduce's new state.
    @Test
    fun GestureMoves_DispatchAllocatesNoMoreThanReduce() {
        val store =
            Store(
                State.initial(rows),
                flushScheduler = {},
                clock = { 0L },
                actionLogCapacity = ACTION_LOG_CAPACITY,
                mainThreadCheck = { true },
                resultReleaser = ResultReleaser {},
                failures = { throw it },
                checksState = false,
            )
        store.subscribe(counter)
        store.dispatch(PresetsLoaded(FactoryPresets.defaultLibrary(), FactoryPresets.defaultLibrary()))
        store.dispatch(GestureStarted(1L, 100f, 100f, ActionSource.User))
        store.flush()
        // Up then up-right: Space, then Space and Tone; each move changes both lanes' values.
        val moves = arrayOf<Action>(GestureMoved(1L, 100f, 40f, ActionSource.User), GestureMoved(1L, 150f, 30f, ActionSource.User))
        fun reduceMoves(start: State): State {
            var state = start
            repeat(ROUNDS) {
                for (move in moves) {
                    val result = reduce(state, move)
                    if (result is Result.Applied) state = result.state
                }
            }
            return state
        }
        fun dispatchMoves() {
            repeat(ROUNDS) {
                for (move in moves) store.dispatch(move)
                store.flushAudio()
            }
        }
        repeat(WARM_UP_ROUNDS) {
            reduceMoves(store.state.value)
            dispatchMoves()
        }
        val seenBefore = counter.seen
        var reduceBytes = Long.MAX_VALUE
        var dispatchBytes = Long.MAX_VALUE
        repeat(TAKES) {
            var before = threads.currentThreadAllocatedBytes
            reduceMoves(store.state.value)
            reduceBytes = minOf(reduceBytes, threads.currentThreadAllocatedBytes - before)
            before = threads.currentThreadAllocatedBytes
            dispatchMoves()
            dispatchBytes = minOf(dispatchBytes, threads.currentThreadAllocatedBytes - before)
        }
        assertTrue(reduceBytes > 0L)
        assertTrue(dispatchBytes <= reduceBytes, "dispatch $dispatchBytes B, reduce $reduceBytes B")
        assertTrue(counter.seen > seenBefore)
    }

    @Test
    fun Dispatch_WithLoadedPresets_FlushAudioAllocatesNoMoreThanReduce() {
        var presetFlushes = 0
        val store =
            Store(
                State.initial(rows),
                flushScheduler = {},
                clock = { 0L },
                actionLogCapacity = ACTION_LOG_CAPACITY,
                mainThreadCheck = { true },
                resultReleaser = ResultReleaser {},
                failures = {}, // each round's NaN is refused
                checksState = false,
            )
        store.subscribe(counter)
        store.subscribe(
            object : ChangeSubscriber {
                override fun onParameterChanged(id: ParameterId, state: State) = Unit

                override fun onBankChanged(state: State) = Unit

                override fun onPresetsChanged(state: State) {
                    presetFlushes++
                }
            },
        )
        store.dispatch(PresetsLoaded(FactoryPresets.defaultLibrary(), FactoryPresets.defaultLibrary()))
        store.flush()
        presetFlushes = 0
        threads.currentThreadAllocatedBytes

        fun dispatchAudioRounds() {
            repeat(ROUNDS) {
                for (action in round) store.dispatch(action)
                store.flushAudio()
            }
        }

        repeat(WARM_UP_ROUNDS) {
            reduceRounds(store.state.value)
            dispatchAudioRounds()
        }
        var reduceBytes = Long.MAX_VALUE
        var dispatchBytes = Long.MAX_VALUE
        repeat(TAKES) {
            val start = store.state.value
            var before = threads.currentThreadAllocatedBytes
            val reduced = reduceRounds(start)
            reduceBytes = minOf(reduceBytes, threads.currentThreadAllocatedBytes - before)
            before = threads.currentThreadAllocatedBytes
            dispatchAudioRounds()
            dispatchBytes = minOf(dispatchBytes, threads.currentThreadAllocatedBytes - before)
            assertEquals(reduced.base(volume), store.state.value.base(volume))
        }
        assertEquals(0, presetFlushes)
        assertTrue(dispatchBytes <= reduceBytes, "dispatch+flushAudio $dispatchBytes B, reduce $reduceBytes B")
    }

    // The hits between two celebrations only count; the celebration hit itself builds one action and one state.
    @Test
    fun PadHits_BetweenCelebrations_AllocateNothing() {
        val store =
            Store(
                State.initial(rows),
                flushScheduler = {},
                clock = { 0L },
                actionLogCapacity = ACTION_LOG_CAPACITY,
                mainThreadCheck = { true },
                resultReleaser = ResultReleaser {},
                failures = { throw it },
                checksState = false,
            )
        val hit = PadHit(PadIndex(0), ActionSource.User)
        threads.currentThreadAllocatedBytes
        repeat(WARM_UP_ROUNDS * FestiveRules.HITS_PER_CELEBRATION) { store.dispatch(hit) }
        var hitBytes = Long.MAX_VALUE
        repeat(TAKES) {
            // Every hit after a celebration up to the next one, which comes after the take.
            val before = threads.currentThreadAllocatedBytes
            repeat(FestiveRules.HITS_PER_CELEBRATION - 1) { store.dispatch(hit) }
            hitBytes = minOf(hitBytes, threads.currentThreadAllocatedBytes - before)
            store.dispatch(hit)
        }
        assertEquals(WARM_UP_ROUNDS + TAKES, store.state.value.celebration)
        assertEquals(0L, hitBytes)
    }

    private companion object {
        // Short, as in the touch allocation test: the measured rounds run interpreted or C1-compiled, without escape analysis that could
        // hide an allocation the phone's runtime would make.
        const val WARM_UP_ROUNDS = 3
        const val ROUNDS = 50
        const val TAKES = 5
    }
}
