package com.pdcraft.zenezing.ui.instrument

import com.pdcraft.zenezing.app.AppCore
import com.pdcraft.zenezing.app.AppPorts
import com.pdcraft.zenezing.domain.bank.BankDefinition
import com.pdcraft.zenezing.domain.bank.BankId
import com.pdcraft.zenezing.domain.statefile.StateFile
import com.pdcraft.zenezing.services.audio.api.LoadedBank
import com.pdcraft.zenezing.domain.catalogue.EngineParameterId
import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.services.audio.api.AudioEngine
import com.pdcraft.zenezing.services.audio.api.ClipDecodeResult
import com.pdcraft.zenezing.services.audio.api.ClipHandle
import com.pdcraft.zenezing.services.audio.api.DecodedClip
import com.pdcraft.zenezing.services.audio.api.LayerClip
import com.pdcraft.zenezing.services.state.impl.ACTION_LOG_CAPACITY
import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.BankApplied
import com.pdcraft.zenezing.services.state.api.BankLoaded
import com.pdcraft.zenezing.services.state.api.Clock
import com.pdcraft.zenezing.services.state.api.FlushScheduler
import com.pdcraft.zenezing.services.state.api.MainThreadCheck
import com.pdcraft.zenezing.services.state.api.SelectBank
import com.pdcraft.zenezing.services.state.api.hitsPlay
import com.pdcraft.zenezing.services.statefile.api.StateFileLoad
import com.pdcraft.zenezing.services.statefile.api.StateFileStore
import com.pdcraft.zenezing.domain.settings.Settings
import com.pdcraft.zenezing.domain.touch.GridHitTest
import com.pdcraft.zenezing.domain.touch.HitStrength
import com.pdcraft.zenezing.domain.touch.PadIndex
import com.pdcraft.zenezing.domain.touch.PadLayoutMode
import com.pdcraft.zenezing.domain.time.millisToNanos
import java.lang.management.ManagementFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The pad canvas's per-down work up to the engine's noteOn, through the screen's listener, is the note path, where nothing may allocate;
 * JVM proxy for the phone's runtime.
 */
@Suppress("FunctionName")
class HitPathAllocationTests {
    private val threads = ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean
    private var layout = padLayout(width = 1080f, height = 1500f, gap = 24f)
    private val pointers = PointerTable(POINTER_SLOTS)
    private var played = 0
    private var strengthSum = 0L

    // Made once, as the instrument screen root does; counts instead of calling an engine.
    private val listener =
        PadDownListener { pad, strength, layer, gain, heightFraction, eventTimeNanos ->
            played += pad.value + layer
            strengthSum += strength + eventTimeNanos + (gain + heightFraction).toLong()
            true
        }

    // The canvas's steps per new down (PadCanvas pointer loop), then the finger's up.
    private fun downs(): Int {
        var hits = 0
        for (v in -2 until 160) {
            val x = v * 7.1f
            val y = v * 9.7f
            val pad = layout.padAt(x, y)
            if (pad == GridHitTest.NO_HIT) continue
            val heightFraction = layout.heightAt(pad, y)
            val packed = VelocityRangeProvider { HitStrength.packVelocityRange(HitStrength.MIN, HitStrength.MAX) or DEFAULT_LAYER_STARTS }
            val volume = VolumeRangeProvider { ParameterCatalogue.defaultHitVolumeDb }
            val strength =
                HitStrength.forTouch(
                    heightFraction,
                    minVelocity = HitStrength.unpackMinVelocity(packed.packedRange()),
                    maxVelocity = HitStrength.unpackMaxVelocity(packed.packedRange()),
                )
            val id = v.toLong()
            val playedDown =
                listener.onPadDown(
                    pad,
                    strength,
                    HitStrength.layer(strength, packed.packedRange()),
                    HitStrength.gain(strength, volume.packedDb()),
                    heightFraction,
                    millisToNanos(id),
                )
            if (playedDown) hits++
            pointers.add(id, pad)
            pointers.remove(id)
        }
        return hits
    }

    @Test
    fun HitPath_AllocatesNothingAfterWarmUp() = assertDownsAllocateNothing()

    // The largest layout: the hit test runs over 33 centres.
    @Test
    fun HitPath_ChromaticHoneycombAllocatesNothingAfterWarmUp() {
        layout = padLayout(width = 1080f, height = 1500f, gap = 24f, mode = PadLayoutMode.WickiFull)
        assertDownsAllocateNothing()
    }

    private fun assertDownsAllocateNothing() {
        var hits = 0
        threads.currentThreadAllocatedBytes
        repeat(WARM_UP_ROUNDS) { hits += downs() }
        // The least over a few rounds, as in shared TouchAllocationTests: a one-off of the JVM can land in one round.
        var allocatedBytes = Long.MAX_VALUE
        repeat(MEASURED_ROUNDS) {
            val before = threads.currentThreadAllocatedBytes
            hits += downs()
            allocatedBytes = minOf(allocatedBytes, threads.currentThreadAllocatedBytes - before)
        }
        assertEquals(0L, allocatedBytes)
        assertTrue(hits > 0 && played > 0 && strengthSum != 0L)
    }

    // The note path through the instrument screen's listener, the note sender and the store to the engine's noteOn, which takes the
    // bytes allocated since the down began (the listener's trace record and PadHit dispatch come after it, outside the note path).
    private var downStartBytes = 0L
    private var noteOnBytes = 0L
    private var notes = 0

    private val engine =
        object : AudioEngine {
            override fun noteOn(pad: PadIndex, layer: Int, gain: Float, eventTimeNanos: Long) {
                noteOnBytes += threads.currentThreadAllocatedBytes - downStartBytes
                notes++
            }

            override fun start(): Boolean = true

            override fun resume(): Boolean = true

            override fun stop() = Unit

            override fun renewCores() = Unit

            override fun setParam(id: EngineParameterId, lane: Int, value: Float) = Unit

            override fun allNotesOff() = Unit

            override fun setBank(layout: List<LayerClip>): Boolean = true

            override fun registerClip(clip: DecodedClip): ClipHandle = error("not used")

            override fun retireClip(handle: ClipHandle): Boolean = error("not used")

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

    // The canvas's steps per new down up to the screen listener, as in downs().
    private fun screenDowns(listener: PadDownListener) {
        for (v in -2 until 160) {
            downStartBytes = threads.currentThreadAllocatedBytes
            val x = v * 7.1f
            val y = v * 9.7f
            val pad = layout.padAt(x, y)
            if (pad == GridHitTest.NO_HIT) continue
            val heightFraction = layout.heightAt(pad, y)
            val packed = VelocityRangeProvider { HitStrength.packVelocityRange(HitStrength.MIN, HitStrength.MAX) or DEFAULT_LAYER_STARTS }
            val volume = VolumeRangeProvider { ParameterCatalogue.defaultHitVolumeDb }
            val strength =
                HitStrength.forTouch(
                    heightFraction,
                    minVelocity = HitStrength.unpackMinVelocity(packed.packedRange()),
                    maxVelocity = HitStrength.unpackMaxVelocity(packed.packedRange()),
                )
            listener.onPadDown(
                pad,
                strength,
                HitStrength.layer(strength, packed.packedRange()),
                HitStrength.gain(strength, volume.packedDb()),
                heightFraction,
                millisToNanos(v.toLong()),
            )
        }
    }

    @Test
    @Suppress("InjectDispatcher") // Test fixture runs loader and collector synchronously in the allocation harness.
    fun ScreenListenerToEngineNoteOn_AllocatesNothingAfterWarmUp() {
        // The debug build's app wiring: action log, main-thread check and state check on; a bank ready, so every hit plays.
        val core =
            AppCore(
                AppPorts(
                    engine = engine,
                    assets = { error("no load") },
                    stateFile = UnusedStateFile,
                    scope = CoroutineScope(Dispatchers.Unconfined),
                    loaderDispatcher = Dispatchers.Unconfined,
                    stateFileDispatcher = Dispatchers.Unconfined,
                    flushScheduler = FlushScheduler {},
                    clock = Clock { 0L },
                    actionLogCapacity = ACTION_LOG_CAPACITY,
                    mainThreadCheck = MainThreadCheck { true },
                    failures = { throw it },
                    checksState = true,
                    bankLog = {},
                    stateFileLog = {},
                ),
            )
        val store = core.store
        val bank = BankId("bank")
        store.dispatch(SelectBank(bank, ActionSource.User))
        val request = store.state.value.bank.request
        store.dispatch(BankLoaded(LoadedBank(BankDefinition(bank, emptyList()), emptyList(), emptyList()), request))
        store.dispatch(BankApplied(request, ActionSource.Engine))
        store.flush()
        assertTrue(hitsPlay(store.state.value))
        val listener = padDownListener(core.notes, store::dispatch)
        threads.currentThreadAllocatedBytes
        repeat(WARM_UP_ROUNDS) { screenDowns(listener) }
        notes = 0
        // The least over a few rounds, as above.
        var allocatedBytes = Long.MAX_VALUE
        repeat(MEASURED_ROUNDS) {
            noteOnBytes = 0L
            screenDowns(listener)
            allocatedBytes = minOf(allocatedBytes, noteOnBytes)
        }
        assertEquals(0L, allocatedBytes)
        assertTrue(notes > 0)
    }

    private companion object {
        // Short, as in shared TouchAllocationTests: interpreted or C1 code has no escape analysis that could hide a box.
        const val WARM_UP_ROUNDS = 3
        const val MEASURED_ROUNDS = 3
        val DEFAULT_LAYER_STARTS = HitStrength.packLayerStarts(Settings.DEFAULT_MEDIUM_FROM, Settings.DEFAULT_LOUD_FROM)
    }
}

/** The rig never starts up or saves: a load or a save here is a test error. The fake of `shared` is not visible to this module. */
private object UnusedStateFile : StateFileStore {
    override suspend fun load(): StateFileLoad = error("not used")

    override suspend fun save(file: StateFile): Boolean = error("not used")
}
