package com.pdcraft.zenezing.effects.audio

import com.pdcraft.zenezing.services.assets.api.AssetRead
import com.pdcraft.zenezing.services.assets.api.AssetSource
import com.pdcraft.zenezing.domain.bank.BankFailure
import com.pdcraft.zenezing.domain.bank.BankId
import com.pdcraft.zenezing.services.assets.api.FakeAssets
import com.pdcraft.zenezing.domain.bank.TestBank
import com.pdcraft.zenezing.services.assets.api.fakeAssets
import com.pdcraft.zenezing.domain.bank.manifestJson
import com.pdcraft.zenezing.domain.bank.resonatorHz
import com.pdcraft.zenezing.domain.catalogue.EngineParameter
import com.pdcraft.zenezing.services.audio.api.ClipDecodeStatus
import com.pdcraft.zenezing.services.audio.api.ClipHandle
import com.pdcraft.zenezing.services.audio.api.FakeAudioEngine.Call
import com.pdcraft.zenezing.services.audio.api.LayerClip
import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.BankLoaded
import com.pdcraft.zenezing.services.state.api.BankState
import com.pdcraft.zenezing.services.state.api.PresetsLoaded
import com.pdcraft.zenezing.services.state.api.RequestId
import com.pdcraft.zenezing.services.state.api.SelectBank
import com.pdcraft.zenezing.domain.pitch.PitchState
import com.pdcraft.zenezing.domain.presets.FactoryPresets
import com.pdcraft.zenezing.domain.touch.BANK_LAYOUT_SIZE
import com.pdcraft.zenezing.domain.touch.PadIndex
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

@Suppress("FunctionName")
class BankLoaderTests {
    private val first = TestBank("first")
    private val second = TestBank("second", twoLayers = true)

    // first: five recordings × three layers; second: five × two.
    private val firstClips = 15
    private val secondClips = 10

    private fun SinkRig.select(bank: TestBank) {
        store.dispatch(SelectBank(BankId(bank.id), ActionSource.User))
        store.flush()
    }

    private fun SinkRig.decodedTokens(): List<Long> = engine.calls.filterIsInstance<Call.DecodeClip>().indices.map { it + 1L }

    @Test
    fun FirstBank_RegisteredSetTunedTouchedThenReady() =
        runTest {
            val rig = SinkRig(this, fakeAssets(first))
            rig.select(first)
            assertEquals(BankState.Loading(BankId("first"), RequestId(1)), rig.store.state.value.bank)
            testScheduler.runCurrent()
            assertEquals(BankState.Ready(BankId("first"), RequestId(1)), rig.store.state.value.bank)

            val calls = rig.engine.calls
            assertEquals(
                List(firstClips) {
                    Call.DecodeClip((100 + (60 + 2 * (it / 3)) * 4 + it % 3) * 2, TestBank.START_TRIM_FRAMES, TestBank.END_TRIM_FRAMES)
                },
                calls.take(firstClips),
            )
            var at = firstClips
            assertEquals(Call.CollectRetired, calls[at++])
            assertEquals<List<Call>>(List(firstClips) { Call.RegisterClip(it + 1L) }, calls.subList(at, at + firstClips))
            at += firstClips
            val setBank = assertIs<Call.SetBank>(calls[at++])
            assertEquals(BANK_LAYOUT_SIZE, setBank.layout.size)
            // Pad 3 (the grid's C4) medium: the 60 recording's medium clip (handle 1), unshifted, gain 1.5.
            assertEquals(LayerClip(ClipHandle(1), gain = 1.5f, shiftSemitones = 0), setBank.layout[3 * 3 + 1])
            val tunings = listOf(48, 52, 55, 60, 64, 67, 72, 76, 79).map { resonatorHz(it, PitchState()) }
            assertEquals<List<Call>>(List(9) { Call.SetParam(EngineParameter.RESONATOR_TUNE, it, tunings[it]) }, calls.subList(at, at + 9))
            at += 9
            assertEquals(listOf(Call.TouchClips, Call.CollectRetired, Call.TraceBank("first")), calls.subList(at, calls.size))
            assertEquals(listOf("ZENEZING bank: ready id=first clips=15 bytes=0"), rig.log)
        }

    @Test
    @Suppress("InjectDispatcher") // Test fixture runs the loader eagerly before the main test scheduler advances.
    fun SlowFirstLoad_FinishingAfterASecondRequest_DoesNotWin() =
        runTest {
            // The loads run at once (as on a free loader thread); the main thread's result reader runs later.
            val rig = SinkRig(this, fakeAssets(first, second), loaderDispatcher = Dispatchers.Unconfined)
            rig.select(first)
            // The first load has finished and its result waits for the main thread when the second request comes.
            rig.select(second)
            assertEquals(firstClips + secondClips, rig.engine.calls.count { it is Call.DecodeClip })
            testScheduler.runCurrent()

            assertEquals(BankState.Ready(BankId("second"), RequestId(2)), rig.store.state.value.bank)
            val firstTokens = (1L..firstClips).toList()
            val secondTokens = (firstClips + 1L..firstClips + secondClips.toLong()).toList()
            assertEquals(firstTokens, rig.engine.calls.filterIsInstance<Call.FreeClip>().map { it.token })
            assertEquals(secondTokens, rig.engine.calls.filterIsInstance<Call.RegisterClip>().map { it.token })
            assertEquals(1, rig.engine.calls.count { it is Call.SetBank })
            assertEquals(listOf("ZENEZING bank: ready id=second clips=10 bytes=0"), rig.log)
        }

    @Test
    fun NewerRequest_CancelsALoadNotYetDone() =
        runTest {
            val rig = SinkRig(this, fakeAssets(first, second))
            rig.select(first)
            rig.select(second) // before the loader ran
            testScheduler.runCurrent()
            assertEquals(BankState.Ready(BankId("second"), RequestId(2)), rig.store.state.value.bank)
            assertEquals(secondClips, rig.engine.calls.count { it is Call.DecodeClip })
            assertEquals(emptyList(), rig.engine.calls.filterIsInstance<Call.FreeClip>())
        }

    @Test
    fun BankSwitch_OldBankRetiredAfterTheNewOneIsSet_CollectedUntilFreed() =
        runTest {
            val rig = SinkRig(this, fakeAssets(first, second))
            rig.select(first)
            testScheduler.runCurrent()
            rig.engine.calls.clear()
            rig.select(second)
            testScheduler.runCurrent()

            val calls = rig.engine.calls
            val setBank = calls.indexOfFirst { it is Call.SetBank }
            val retires = calls.filterIsInstance<Call.RetireClip>()
            assertEquals((0 until firstClips).map { ClipHandle(it) }, retires.map { it.handle })
            assertTrue(calls.indexOf(retires.first()) > setBank)
            assertEquals(BankState.Ready(BankId("second"), RequestId(2)), rig.store.state.value.bank)
            // The fake frees every retired clip at the first collect, so no collector stays behind.
            val collects = calls.count { it == Call.CollectRetired }
            delay(RETIRE_COLLECT_INTERVAL_MS * 3)
            assertEquals(collects, rig.engine.calls.count { it == Call.CollectRetired })
        }

    @Test
    fun RetireOutstanding_CollectedEverySecondUntilFreed() =
        runTest {
            val rig = SinkRig(this, fakeAssets(first, second))
            rig.select(first)
            testScheduler.runCurrent()
            rig.engine.voicesHoldRetiredClips = true
            rig.select(second)
            testScheduler.runCurrent()
            val collects = rig.engine.calls.count { it == Call.CollectRetired }
            delay(RETIRE_COLLECT_INTERVAL_MS + 1)
            assertEquals(collects + 1, rig.engine.calls.count { it == Call.CollectRetired })
            rig.engine.voicesHoldRetiredClips = false
            delay(RETIRE_COLLECT_INTERVAL_MS)
            assertEquals(collects + 2, rig.engine.calls.count { it == Call.CollectRetired })
            delay(RETIRE_COLLECT_INTERVAL_MS * 3)
            assertEquals(collects + 2, rig.engine.calls.count { it == Call.CollectRetired })
        }

    @Test
    fun RetireOutstanding_NoCollectWhileTheStreamIsStopped_ResumedOnStart() =
        runTest {
            val rig = SinkRig(this, fakeAssets(first, second))
            rig.select(first)
            testScheduler.runCurrent()
            rig.engine.voicesHoldRetiredClips = true
            rig.core.onStreamStopped()
            // A bank applied while stopped retires the old one; no render can let go of it until the next start.
            rig.select(second)
            testScheduler.runCurrent()
            assertEquals(BankState.Ready(BankId("second"), RequestId(2)), rig.store.state.value.bank)
            val collects = rig.engine.calls.count { it == Call.CollectRetired }
            delay(RETIRE_COLLECT_INTERVAL_MS * 3)
            assertEquals(collects, rig.engine.calls.count { it == Call.CollectRetired })
            rig.core.onStreamStarted()
            assertEquals(collects + 1, rig.engine.calls.count { it == Call.CollectRetired })
            delay(RETIRE_COLLECT_INTERVAL_MS + 1)
            assertEquals(collects + 2, rig.engine.calls.count { it == Call.CollectRetired })
        }

    @Test
    fun FullClipTableOnABankChange_ThePreviousBankStillPlays() =
        runTest {
            val rig = SinkRig(this, fakeAssets(first, second))
            rig.select(first)
            testScheduler.runCurrent()
            rig.engine.clipCapacity = firstClips + secondClips - 1
            rig.select(second)
            testScheduler.runCurrent()
            assertEquals(BankFailure.EngineFull, assertIs<BankState.Failed>(rig.store.state.value.bank).reason)
            assertEquals("ZENEZING bank: failed id=second reason=EngineFull clips=$secondClips", rig.log.last())
            // The engine kept the first bank's layout: its set_bank is the only one.
            assertEquals(1, rig.engine.calls.count { it is Call.SetBank })
            rig.engine.calls.clear()
            assertTrue(rig.notes.noteOn(PadIndex(4), layer = 0, gain = 1f, eventTimeNanos = 7L))
            assertEquals<List<Call>>(listOf(Call.NoteOn(PadIndex(4), 0, 1f, 7L)), rig.engine.calls)
        }

    @Test
    fun LoaderFailureOnABankChange_ThePreviousBankStillPlays() =
        runTest {
            val rig = SinkRig(this, fakeAssets(first))
            rig.select(first)
            testScheduler.runCurrent()
            rig.select(second) // not in the manifest
            testScheduler.runCurrent()
            assertEquals(BankFailure.UnknownBank, assertIs<BankState.Failed>(rig.store.state.value.bank).reason)
            // The engine kept the first bank's layout: its set_bank is the only one.
            assertEquals(1, rig.engine.calls.count { it is Call.SetBank })
            rig.engine.calls.clear()
            assertTrue(rig.notes.noteOn(PadIndex(4), layer = 0, gain = 1f, eventTimeNanos = 7L))
            assertEquals<List<Call>>(listOf(Call.NoteOn(PadIndex(4), 0, 1f, 7L)), rig.engine.calls)
        }

    // One pass: the sink sees the loaded bank at once (no load starts).
    private suspend fun SinkRig.dispatchLoaded(bank: TestBank) {
        val read = assertIs<BankRead.Read>(readBank(BankId(bank.id), fakeAssets(bank), engine))
        store.dispatch(SelectBank(BankId(bank.id), ActionSource.User))
        store.dispatch(BankLoaded(read.bank, RequestId(1)))
    }

    @Test
    fun BankApplyThatThrowsAfterRegistering_FailsRetiresAndIsNotRepeated() =
        runTest {
            val rig = SinkRig(this, fakeAssets(first))
            rig.dispatchLoaded(first)
            rig.engine.setBankFailure = IllegalStateException("ZENEZING test: set_bank failed")
            assertFailsWith<IllegalStateException> { rig.store.flush() }
            val failed = BankState.Failed(BankId("first"), BankFailure.EngineError, RequestId(1))
            assertEquals(failed, rig.store.state.value.bank)
            val retired = rig.engine.calls.filterIsInstance<Call.RetireClip>()
            assertEquals<List<Call>>(List(firstClips) { Call.RetireClip(ClipHandle(it)) }, retired)
            assertEquals(emptyList(), rig.engine.calls.filterIsInstance<Call.FreeClip>())
            assertEquals("ZENEZING bank: failed id=first reason=EngineError clips=$firstClips", rig.log.last())
            rig.engine.setBankFailure = null
            // The change to Failed is raised next; the clips the first pass handed over must not be registered twice.
            rig.store.flush()
            assertEquals(firstClips, rig.engine.calls.count { it is Call.RegisterClip })
        }

    @Test
    fun BankApplyThatThrowsWhileRegistering_RetiresTheRegisteredAndFreesTheClipsNotOffered() =
        runTest {
            val rig = SinkRig(this, fakeAssets(first))
            rig.dispatchLoaded(first)
            val registered = 5
            rig.engine.clipCapacity = registered
            rig.engine.registerFailure = IllegalStateException("ZENEZING test: register_clip failed")
            assertFailsWith<IllegalStateException> { rig.store.flush() }
            assertEquals(BankFailure.EngineError, assertIs<BankState.Failed>(rig.store.state.value.bank).reason)
            val retired = rig.engine.calls.filterIsInstance<Call.RetireClip>()
            assertEquals<List<Call>>(List(registered) { Call.RetireClip(ClipHandle(it)) }, retired)
            // Tokens from 1: the clip whose registration threw (token registered + 1) counts as the engine's.
            val freed = rig.engine.calls.filterIsInstance<Call.FreeClip>().map { it.token }
            assertEquals((registered + 2L..firstClips).toList(), freed)
            assertEquals(0, rig.engine.calls.count { it is Call.SetBank })
        }

    @Test
    fun BankApplyThatThrowsAfterTheBankIsSet_IsReady() =
        runTest {
            val rig = SinkRig(this, fakeAssets(first))
            rig.dispatchLoaded(first)
            rig.engine.touchFailure = IllegalStateException("ZENEZING test: touch_clips failed")
            assertFailsWith<IllegalStateException> { rig.store.flush() }
            // The engine plays the bank: Ready, nothing retired.
            assertEquals(BankState.Ready(BankId("first"), RequestId(1)), rig.store.state.value.bank)
            assertEquals(0, rig.engine.calls.count { it is Call.RetireClip })
        }

    @Test
    fun NoManifest_FailsWithNoSamples() =
        runTest {
            val rig = SinkRig(this, FakeAssets(emptyMap()))
            rig.select(first)
            testScheduler.runCurrent()
            assertEquals(
                BankState.Failed(BankId("first"), BankFailure.NoSamples, RequestId(1)),
                rig.store.state.value.bank,
            )
            assertEquals(emptyList(), rig.engine.calls)
        }

    @Test
    fun UnknownBank_Fails() =
        runTest {
            val rig = SinkRig(this, fakeAssets(first))
            rig.select(second)
            testScheduler.runCurrent()
            assertEquals(
                BankState.Failed(BankId("second"), BankFailure.UnknownBank, RequestId(1)),
                rig.store.state.value.bank,
            )
        }

    @Test
    fun UnknownBankOfThePlayingSound_LoadsItsFactorySoundsBank() =
        runTest {
            val rig = SinkRig(this, fakeAssets(first))
            val factory = FactoryPresets.defaultLibrary()

            fun withBank(id: String) = factory.copy(presets = factory.presets.map { it.copy(bank = BankId(id)) })
            rig.store.dispatch(PresetsLoaded(withBank("second"), withBank("first")))
            rig.store.flush()
            testScheduler.runCurrent()
            assertEquals(BankState.Ready(BankId("first"), RequestId(2)), rig.store.state.value.bank)
            assertEquals(1, rig.engine.calls.count { it is Call.SetBank })
        }

    @Test
    fun HeaderOtherThanTheManifest_FailsAndFreesEveryDecodedClip() =
        runTest {
            val rig = SinkRig(this, fakeAssets(first))
            rig.engine.decodeSampleRate = 44100
            rig.select(first)
            testScheduler.runCurrent()
            assertEquals(
                BankState.Failed(BankId("first"), BankFailure.InvalidClip, RequestId(1)),
                rig.store.state.value.bank,
            )
            assertEquals(listOf(Call.FreeClip(1)), rig.engine.calls.filterIsInstance<Call.FreeClip>())
            assertEquals(emptyList(), rig.engine.calls.filterIsInstance<Call.RegisterClip>())
        }

    @Test
    fun MissingFile_FailsAndFreesTheClipsDecodedBefore() =
        runTest {
            val files = HashMap<String, ByteArray>()
            files["samples/manifest.json"] = manifestJson(first).encodeToByteArray()
            files.putAll(first.assets())
            files.remove("samples/${first.file(8, "soft")}")
            val rig = SinkRig(this, FakeAssets(files))
            rig.select(first)
            testScheduler.runCurrent()
            assertEquals(
                BankState.Failed(BankId("first"), BankFailure.UnreadableFile, RequestId(1)),
                rig.store.state.value.bank,
            )
            assertEquals(rig.decodedTokens(), rig.engine.calls.filterIsInstance<Call.FreeClip>().map { it.token })
            assertEquals(firstClips - 1, rig.decodedTokens().size)
        }

    @Test
    fun DecodeFailure_FailsAsInvalidClip() =
        runTest {
            val rig = SinkRig(this, fakeAssets(first))
            rig.engine.decodeFailure = ClipDecodeStatus.UnsupportedFormat
            rig.select(first)
            testScheduler.runCurrent()
            assertEquals(
                BankState.Failed(BankId("first"), BankFailure.InvalidClip, RequestId(1)),
                rig.store.state.value.bank,
            )
        }

    @Test
    fun FullClipTable_FailsAndRetiresWhatItRegistered() =
        runTest {
            val rig = SinkRig(this, fakeAssets(first))
            rig.engine.clipCapacity = firstClips - 1
            rig.select(first)
            testScheduler.runCurrent()
            assertEquals(
                BankState.Failed(BankId("first"), BankFailure.EngineFull, RequestId(1)),
                rig.store.state.value.bank,
            )
            assertEquals(firstClips - 1, rig.engine.calls.count { it is Call.RetireClip })
            assertEquals(0, rig.engine.calls.count { it is Call.SetBank })
        }

    @Test
    @Suppress("InjectDispatcher") // Test fixture runs the loader eagerly before store.close().
    fun ResultWaitingAtClose_IsFreed() =
        runTest {
            val rig = SinkRig(this, fakeAssets(first, second), loaderDispatcher = Dispatchers.Unconfined)
            rig.select(first)
            rig.store.close()
            assertEquals((1L..firstClips).toList(), rig.engine.calls.filterIsInstance<Call.FreeClip>().map { it.token })
            // A result sent after close is dropped too: a bank selected now loads through the store.
            rig.select(second)
            assertEquals(firstClips + secondClips, rig.engine.calls.count { it is Call.FreeClip })
        }

    @Test
    fun UnreadableManifest_Fails() =
        runTest {
            val rig = SinkRig(this, { AssetRead.Unreadable })
            rig.select(first)
            testScheduler.runCurrent()
            assertEquals(
                BankState.Failed(BankId("first"), BankFailure.UnreadableFile, RequestId(1)),
                rig.store.state.value.bank,
            )
        }

    // The read throws once, on the bank's last sample file: the clips before it are decoded, then freed.
    private fun TestScope.assertThrowingReadFailsItsRequest(error: Throwable) {
        val failingPath = "samples/${first.file(8, "soft")}"
        val thrown = ArrayList<Throwable>()
        val rig =
            SinkRig(
                this,
                OnceOnRead(fakeAssets(first, second), { it == failingPath }) { throw error },
                loadErrors = CoroutineExceptionHandler { _, failure -> thrown.add(failure) },
            )
        rig.select(first)
        testScheduler.runCurrent()
        assertEquals(BankState.Failed(BankId("first"), BankFailure.UnreadableFile, RequestId(1)), rig.store.state.value.bank)
        assertTrue(rig.log.last().startsWith("ZENEZING bank: failed id=first reason=UnreadableFile"), rig.log.last())
        assertEquals(rig.decodedTokens(), rig.engine.calls.filterIsInstance<Call.FreeClip>().map { it.token })
        assertEquals(firstClips - 1, rig.decodedTokens().size)
        // The throw goes on, so a debug build still crashes on it; the app's handler logs it once.
        assertEquals(listOf(error), thrown)

        rig.select(second)
        testScheduler.runCurrent()
        assertEquals(BankState.Ready(BankId("second"), RequestId(2)), rig.store.state.value.bank)
        assertEquals(listOf(error), thrown)
    }

    @Test
    fun ReadThrowsException_FailsItsRequestAndTheNextBankLoads() =
        runTest { assertThrowingReadFailsItsRequest(IllegalStateException("ZENEZING test: read failed")) }

    @Test
    fun ReadThrowsOutOfMemory_FailsItsRequestAndTheNextBankLoads() =
        runTest { assertThrowingReadFailsItsRequest(OutOfMemoryError("ZENEZING test: out of memory")) }

    @Test
    fun LoadCancelledWhileReading_ReportsNothingAndTheNewerRequestLoads() =
        runTest {
            val thrown = ArrayList<Throwable>()
            lateinit var rig: SinkRig
            // The first sample read starts a newer request: the running load is cancelled at its next file.
            val assets = OnceOnRead(fakeAssets(first, second), { it.endsWith(".wav") }) { rig.select(second) }
            rig = SinkRig(this, assets, loadErrors = CoroutineExceptionHandler { _, failure -> thrown.add(failure) })
            rig.select(first)
            testScheduler.runCurrent()
            assertEquals(BankState.Ready(BankId("second"), RequestId(2)), rig.store.state.value.bank)
            assertEquals(emptyList(), rig.log.filter { it.contains("failed") })
            assertEquals(emptyList(), thrown)
        }

    // The throw is still a programmer error's, so it goes on; the request it belonged to is over.
    @Test
    fun CancelledLoadThatThrows_ReportsNoFailure_AndTheNewerRequestLoads() =
        runTest {
            val error = IllegalStateException("ZENEZING test: read failed")
            val thrown = ArrayList<Throwable>()
            lateinit var rig: SinkRig
            val assets =
                OnceOnRead(fakeAssets(first, second), { it.endsWith(".wav") }) {
                    rig.select(second)
                    throw error
                }
            rig = SinkRig(this, assets, loadErrors = CoroutineExceptionHandler { _, failure -> thrown.add(failure) })
            rig.select(first)
            testScheduler.runCurrent()
            assertEquals(BankState.Ready(BankId("second"), RequestId(2)), rig.store.state.value.bank)
            assertEquals(emptyList(), rig.log.filter { it.contains("failed") })
            assertEquals(listOf<Throwable>(error), thrown)
        }
}

/** Reads from [inner]; the first read of a path that [matches] runs [onRead] before it, once. [onRead] may throw. */
private class OnceOnRead(private val inner: AssetSource, private val matches: (String) -> Boolean, private val onRead: () -> Unit) :
    AssetSource {
    private var pending = true

    override fun read(path: String): AssetRead {
        if (pending && matches(path)) {
            pending = false
            onRead()
        }
        return inner.read(path)
    }
}
