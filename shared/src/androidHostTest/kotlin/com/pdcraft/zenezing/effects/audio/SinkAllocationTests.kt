package com.pdcraft.zenezing.effects.audio

import com.pdcraft.zenezing.app.AppCore
import com.pdcraft.zenezing.app.AppPorts
import com.pdcraft.zenezing.services.audio.api.NoteSender
import com.pdcraft.zenezing.domain.bank.BankId
import com.pdcraft.zenezing.services.audio.api.LoadedBank
import com.pdcraft.zenezing.domain.bank.ManifestParse
import com.pdcraft.zenezing.domain.bank.TestBank
import com.pdcraft.zenezing.domain.bank.bankFiles
import com.pdcraft.zenezing.domain.bank.manifestJson
import com.pdcraft.zenezing.domain.bank.parseManifest
import com.pdcraft.zenezing.domain.catalogue.EngineParameterId
import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.services.audio.api.AudioEngine
import com.pdcraft.zenezing.services.audio.api.ClipDecodeResult
import com.pdcraft.zenezing.services.audio.api.ClipHandle
import com.pdcraft.zenezing.services.audio.api.DecodedClip
import com.pdcraft.zenezing.services.audio.api.LayerClip
import com.pdcraft.zenezing.services.state.api.Action
import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.BankLoaded
import com.pdcraft.zenezing.services.state.api.BankState
import com.pdcraft.zenezing.services.state.api.RequestId
import com.pdcraft.zenezing.services.state.api.SelectBank
import com.pdcraft.zenezing.services.state.api.SetParameter
import com.pdcraft.zenezing.services.state.impl.ACTION_LOG_CAPACITY
import com.pdcraft.zenezing.services.state.impl.CountingScheduler
import com.pdcraft.zenezing.services.state.impl.TickingClock
import com.pdcraft.zenezing.services.statefile.api.FakeStateFileStore
import com.pdcraft.zenezing.domain.touch.PadIndex
import java.lang.management.ManagementFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * The note path with a pending change: NoteSender's flush through the audio sink, then the note, allocates nothing; JVM proxy for the
 * phone.
 */
@Suppress("FunctionName")
class SinkAllocationTests {
    private val threads = ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean
    private val rows = ParameterCatalogue.rows

    /** Counts what it is sent; allocates nothing per call. */
    private class CountingEngine : AudioEngine {
        var params = 0
        var notes = 0

        override fun start(): Boolean = true

        override fun resume(): Boolean = true

        override fun stop() = Unit

        override fun renewCores() = Unit

        override fun noteOn(pad: PadIndex, layer: Int, gain: Float, eventTimeNanos: Long) {
            notes++
        }

        override fun setParam(id: EngineParameterId, lane: Int, value: Float) {
            params++
        }

        override fun allNotesOff() = Unit

        override fun setBank(layout: List<LayerClip>): Boolean = true

        override fun registerClip(clip: DecodedClip): ClipHandle = ClipHandle(0)

        override fun retireClip(handle: ClipHandle): Boolean = true

        override fun collectRetired(): Int = 0

        override fun touchClips() = Unit

        override fun clipMemoryBytes(): Long = 0L

        override fun droppedCommands(): Long = 0L

        override fun decodeClip(wav: ByteArray, startTrimFrames: Int, endTrimFrames: Int): ClipDecodeResult = error("not used")

        override fun freeClip(clip: DecodedClip) = Unit

        override fun traceHit(pad: PadIndex, strength: Int, layer: Int, gain: Float, heightFraction: Float) = Unit

        override fun traceScreen(screen: String, open: Boolean) = Unit

        override fun traceBank(bankId: String) = Unit
    }

    // Built before measuring: a Pads row (nine lanes) and the four-target Compressor Amount, alternating values.
    private val changes: Array<Action> =
        arrayOf(
            SetParameter(ParameterCatalogue.idOf(rows, "filter.cutoff"), 1000f, ActionSource.User),
            SetParameter(ParameterCatalogue.idOf(rows, "compressor.amount"), 40f, ActionSource.User),
            SetParameter(ParameterCatalogue.idOf(rows, "filter.cutoff"), 2000f, ActionSource.User),
            SetParameter(ParameterCatalogue.idOf(rows, "compressor.amount"), 60f, ActionSource.User),
        )

    @Test
    @Suppress("InjectDispatcher") // Test fixture runs loader and collector synchronously in the allocation harness.
    fun ChangeThenNote_AllocatesNothing() {
        val engine = CountingEngine()
        val core =
            AppCore(
                AppPorts(
                    engine = engine,
                    assets = { error("no load") },
                    stateFile = FakeStateFileStore(),
                    scope = CoroutineScope(Dispatchers.Unconfined),
                    loaderDispatcher = Dispatchers.Unconfined,
                    stateFileDispatcher = Dispatchers.Unconfined,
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
        val store = core.store
        val notes = core.notes
        // To Ready without a load: the pick and its result in one pass, so the sink sees only the loaded bank.
        val definition = (parseManifest(manifestJson(TestBank("bank"))) as ManifestParse.Parsed).banks[0]
        val files = bankFiles(definition)
        store.dispatch(SelectBank(BankId("bank"), ActionSource.User))
        val clips = files.map { DecodedClip(0, it.frames, it.channels, it.sampleRate, it.bits) }
        store.dispatch(BankLoaded(LoadedBank(definition, files, clips), RequestId(1)))
        store.flush()
        assertIs<BankState.Ready>(store.state.value.bank)

        threads.currentThreadAllocatedBytes
        repeat(WARM_UP_ROUNDS) { round(store, notes) }
        var bytes = Long.MAX_VALUE
        repeat(TAKES) { bytes = minOf(bytes, round(store, notes)) }
        assertEquals(0L, bytes)
        assertTrue(engine.params > 0 && engine.notes > 0)
    }

    /** Bytes allocated by the notes alone (each after a dispatched change, which allocates its new state outside the count). */
    private fun round(store: com.pdcraft.zenezing.services.state.impl.Store, notes: NoteSender): Long {
        var bytes = 0L
        repeat(ROUNDS) {
            for (change in changes) {
                store.dispatch(change)
                val before = threads.currentThreadAllocatedBytes
                notes.noteOn(PadIndex(4), layer = 0, gain = 1f, eventTimeNanos = 0L)
                bytes += threads.currentThreadAllocatedBytes - before
            }
        }
        return bytes
    }

    private companion object {
        // As the store and touch allocation tests: short, so the measured rounds run without escape analysis.
        const val WARM_UP_ROUNDS = 3
        const val ROUNDS = 20
        const val TAKES = 5
    }
}
