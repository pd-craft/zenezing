package com.pdcraft.zenezing.effects.audio

import com.pdcraft.zenezing.domain.bank.BankId
import com.pdcraft.zenezing.domain.bank.TestBank
import com.pdcraft.zenezing.domain.bank.resonatorHz
import com.pdcraft.zenezing.services.assets.api.fakeAssets
import com.pdcraft.zenezing.domain.catalogue.Effect
import com.pdcraft.zenezing.domain.catalogue.EngineParameter
import com.pdcraft.zenezing.domain.catalogue.EngineParameterId
import com.pdcraft.zenezing.domain.catalogue.EngineTable
import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.catalogue.ParameterId
import com.pdcraft.zenezing.domain.gesture.GestureDirection
import com.pdcraft.zenezing.domain.gesture.GestureMath.ZONE_DP
import com.pdcraft.zenezing.domain.gesture.GestureRelease
import com.pdcraft.zenezing.domain.gesture.GestureSlot
import com.pdcraft.zenezing.domain.gesture.GestureSlots
import com.pdcraft.zenezing.domain.gesture.GestureSpan
import com.pdcraft.zenezing.domain.gesture.GestureTarget
import com.pdcraft.zenezing.domain.gesture.Macro
import com.pdcraft.zenezing.domain.pitch.PitchMath
import com.pdcraft.zenezing.domain.pitch.PitchState
import com.pdcraft.zenezing.services.audio.api.ClipHandle
import com.pdcraft.zenezing.services.audio.api.FakeAudioEngine.Call
import com.pdcraft.zenezing.services.audio.api.LayerClip
import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.BankState
import com.pdcraft.zenezing.services.state.api.GestureEnded
import com.pdcraft.zenezing.services.state.api.GestureMoved
import com.pdcraft.zenezing.services.state.api.GestureStarted
import com.pdcraft.zenezing.services.state.api.SelectBank
import com.pdcraft.zenezing.services.state.api.SetEffect
import com.pdcraft.zenezing.services.state.api.SetFineTuneCents
import com.pdcraft.zenezing.services.state.api.SetGestureSlot
import com.pdcraft.zenezing.services.state.api.SetMacroStrength
import com.pdcraft.zenezing.services.state.api.SetOctave
import com.pdcraft.zenezing.services.state.api.SetPadLayout
import com.pdcraft.zenezing.services.state.api.SetParameter
import com.pdcraft.zenezing.services.state.api.SetTranspose
import com.pdcraft.zenezing.services.state.api.isEffectOn
import com.pdcraft.zenezing.domain.touch.BANK_LAYOUT_SIZE
import com.pdcraft.zenezing.domain.touch.LAYERS_PER_PAD
import com.pdcraft.zenezing.domain.touch.PadIndex
import com.pdcraft.zenezing.domain.touch.PadLayoutMode
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

// engine/core/engine.h: kCommandCapacity and kClipCapacity.
private const val ENGINE_COMMAND_CAPACITY = 512
private const val ENGINE_CLIP_CAPACITY = 128

@Suppress("FunctionName")
class AudioSinkTests {
    private val bank = TestBank("bank")
    private val nextBank = TestBank("next")

    // The Resonator's strings for a pitched bank: the C major triad over three octaves (C3 to G5).
    private val triadStrings = intArrayOf(48, 52, 55, 60, 64, 67, 72, 76, 79)

    private fun id(key: String): ParameterId = ParameterCatalogue.idOf(ParameterCatalogue.rows, key)

    private fun TestScope.rig(): SinkRig = SinkRig(this, fakeAssets(bank, nextBank))

    /** The rig with its bank ready and the engine's call list cleared. */
    private fun TestScope.readyRig(): SinkRig {
        val rig = rig()
        rig.store.dispatch(SelectBank(BankId(bank.id), ActionSource.Settings))
        rig.store.flush()
        testScheduler.runCurrent()
        assertIs<BankState.Ready>(rig.store.state.value.bank)
        rig.engine.calls.clear()
        return rig
    }

    /** The output is back with an empty queue: the calls of the start alone. */
    private fun SinkRig.startWithAnEmptyQueue(): List<Call> {
        engine.queueRoom = ENGINE_COMMAND_CAPACITY
        engine.calls.clear()
        core.onStreamStarted()
        return engine.calls.toList()
    }

    /** The next bank is set, but the queue is full before the old bank's clips are retired. */
    private fun TestScope.switchBankWithRetiresRefused(rig: SinkRig) {
        rig.engine.queueRoom = BANK_LAYOUT_SIZE
        rig.store.dispatch(SelectBank(BankId(nextBank.id), ActionSource.User))
        rig.store.flush()
        testScheduler.runCurrent()
        assertEquals(BankId(nextBank.id), assertIs<BankState.Ready>(rig.store.state.value.bank).bankId)
        assertTrue(rig.engine.calls.none { it is Call.RetireClip })
    }

    @Test
    fun Change_OneCommandWithTheMappedValue() =
        runTest {
            val rig = rig()
            rig.store.dispatch(SetParameter(id("delay.mix"), 40f, ActionSource.User))
            assertEquals(emptyList(), rig.engine.calls) // nothing before the pass's flush
            rig.store.flush()
            assertEquals<List<Call>>(listOf(Call.SetParam(EngineParameter.DELAY_MIX, 0, 0.4f)), rig.engine.calls)
        }

    // The Input Volume rows drive no engine parameter: the note path reads them for the hit gain.
    @Test
    fun VolumeRows_SendNoCommand() =
        runTest {
            val rig = rig()
            rig.store.dispatch(SetParameter(id("input.volume_min"), -40f, ActionSource.User))
            rig.store.dispatch(SetParameter(id("input.volume_max"), -2f, ActionSource.User))
            rig.store.flush()
            assertEquals(emptyList(), rig.engine.calls)
            assertEquals(-40f, rig.store.state.value.base(id("input.volume_min")))
        }

    @Test
    fun CompressorAmount_OneCommandPerTarget() =
        runTest {
            val rig = rig()
            rig.store.dispatch(SetParameter(id("compressor.amount"), 50f, ActionSource.User))
            rig.store.flush()
            val calls = rig.engine.calls.map { it as Call.SetParam }
            assertEquals(
                listOf(
                    EngineParameter.COMPRESSOR_THRESHOLD,
                    EngineParameter.COMPRESSOR_RATIO,
                    EngineParameter.COMPRESSOR_MAKEUP,
                    EngineParameter.COMPRESSOR_SIDECHAIN,
                ),
                calls.map { it.id },
            )
            assertEquals(listOf(0, 0, 0, 0), calls.map { it.lane })
            // Amount 0.5: threshold −15 dB, ratio 3.5, make-up half of 15 × (1 − 1/3.5) dB, sidechain 0.
            val expected = listOf(-15f, 3.5f, 5.357143f, 0f)
            for (i in expected.indices) assertEquals(expected[i], calls[i].value, 1e-5f)
        }

    @Test
    fun PadsRow_OneCommandPerPadLane() =
        runTest {
            val rig = rig()
            rig.store.dispatch(SetParameter(id("filter.cutoff"), 1000f, ActionSource.User))
            rig.store.flush()
            assertEquals<List<Call>>(List(9) { Call.SetParam(EngineParameter.FILTER_CUTOFF, it, 1000f) }, rig.engine.calls)
        }

    @Test
    fun EffectSwitch_FollowsTheStoresEffectActivity() =
        runTest {
            val rig = rig()
            rig.store.dispatch(SetEffect(Effect.Delay, on = true, source = ActionSource.User))
            rig.store.flush()
            // Delay on: Mix gets its first-on value, 30 %.
            assertEquals<List<Call>>(listOf(Call.SetParam(EngineParameter.DELAY_MIX, 0, 0.3f)), rig.engine.calls)
            rig.engine.calls.clear()
            rig.store.dispatch(SetEffect(Effect.Delay, on = false, source = ActionSource.User))
            rig.store.flush()
            assertEquals<List<Call>>(listOf(Call.SetParam(EngineParameter.DELAY_MIX, 0, 0f)), rig.engine.calls)
        }

    @Test
    fun Coalesced_TwoChangesOfOneRowInAPassSendTheLast() =
        runTest {
            val rig = rig()
            rig.store.dispatch(SetParameter(id("delay.mix"), 40f, ActionSource.User))
            rig.store.dispatch(SetParameter(id("delay.mix"), 60f, ActionSource.User))
            rig.store.flush()
            assertEquals<List<Call>>(listOf(Call.SetParam(EngineParameter.DELAY_MIX, 0, 0.6f)), rig.engine.calls)
        }

    @Test
    fun ChangeThenNote_InOnePass_ArriveInThatOrder() =
        runTest {
            val rig = readyRig()
            rig.store.dispatch(SetParameter(id("delay.mix"), 40f, ActionSource.User))
            // No flush yet: the posted flush would run after this note; the note path flushes first.
            assertTrue(rig.notes.noteOn(PadIndex(4), layer = 0, gain = 1f, eventTimeNanos = 7L))
            assertEquals(listOf(Call.SetParam(EngineParameter.DELAY_MIX, 0, 0.4f), Call.NoteOn(PadIndex(4), 0, 1f, 7L)), rig.engine.calls)
            assertFalse(rig.store.isAudioDirty)
        }

    @Test
    fun Note_IgnoredWhileTheBankLoads() =
        runTest {
            val rig = readyRig()
            rig.store.dispatch(SelectBank(BankId("other"), ActionSource.User))
            assertFalse(rig.notes.noteOn(PadIndex(4), layer = 0, gain = 1f, eventTimeNanos = 7L))
            assertEquals(emptyList(), rig.engine.calls)
        }

    // A layout switch is one setBank over the clips already registered (no decode, register or retire) and no Resonator retune (its
    // strings are the same on every layout); the same layout again sends nothing; the next bank loads on the chosen layout.
    @Test
    fun LayoutSwitch_RemapsTheRegisteredClips() =
        runTest {
            val rig = rig()
            rig.store.dispatch(SelectBank(BankId(bank.id), ActionSource.Settings))
            rig.store.flush()
            testScheduler.runCurrent()
            val grid = rig.engine.calls.filterIsInstance<Call.SetBank>().single().layout
            rig.engine.calls.clear()

            rig.store.dispatch(SetPadLayout(PadLayoutMode.Major15, ActionSource.User))
            rig.store.flush()
            testScheduler.runCurrent()
            val major = rig.engine.calls.filterIsInstance<Call.SetBank>().single().layout
            assertTrue(rig.engine.calls.none { it is Call.RegisterClip || it is Call.RetireClip || it is Call.DecodeClip })
            // Major15 pad 10 is E3: the grid's C4 (pad 3) recording of 60, loud, eight semitones down.
            assertEquals(grid[3 * LAYERS_PER_PAD].copy(shiftSemitones = -8), major[10 * LAYERS_PER_PAD])
            assertEquals(LayerClip.SILENT, major[15 * LAYERS_PER_PAD])
            assertTrue(rig.engine.calls.none { it is Call.SetParam && it.id == EngineParameter.RESONATOR_TUNE })
            assertEquals("ZENEZING bank: layout id=${bank.id} layout=major_15 set=true", rig.log.last())

            rig.engine.calls.clear()
            rig.store.dispatch(SetPadLayout(PadLayoutMode.Major15, ActionSource.User))
            rig.store.flush()
            assertEquals(emptyList(), rig.engine.calls)
        }

    @Test
    fun PitchChange_SendsPitchRatiosAndRetunesResonator() =
        runTest {
            val rig = readyRig()
            rig.store.dispatch(SetTranspose(2, ActionSource.User))
            rig.store.dispatch(SetOctave(1, ActionSource.User))
            rig.store.dispatch(SetFineTuneCents(-25, ActionSource.User))
            rig.store.flush()

            val expectedPitch = PitchState(transpose = 2, octave = 1, fineTuneCents = -25)
            val writes = rig.engine.calls.filterIsInstance<Call.SetParam>()
            val shiftWrite = writes.last { it.id == EngineParameter.MASTER_PITCH_SHIFT }
            assertEquals(PitchMath.globalShiftRatio(expectedPitch), shiftWrite.value, 1e-6f)
            val fineWrite = writes.last { it.id == EngineParameter.MASTER_FINE_TUNE }
            assertEquals(PitchMath.fineTuneRatio(-25), fineWrite.value, 1e-6f)

            val expectedTunes = triadStrings.map { resonatorHz(it, expectedPitch) }
            for (pad in expectedTunes.indices) {
                val write = writes.last { it.id == EngineParameter.RESONATOR_TUNE && it.lane == pad }
                assertEquals(expectedTunes[pad], write.value, 1e-3f)
            }
        }

    @Test
    fun PitchBend_BendsTheFineTuneAndTheResonatorStrings() =
        runTest {
            val rig = readyRig()
            val user = ActionSource.User
            rig.store.dispatch(SetGestureSlot(GestureDirection.Up, GestureSlot(GestureTarget.PitchBend(reverse = false), 2f), user))
            rig.store.dispatch(GestureStarted(1L, 100f, 100f, user))
            rig.store.dispatch(GestureMoved(1L, 100f, 100f - ZONE_DP - GestureSpan.DEFAULT.spanDp, user))
            rig.store.flush()

            val bend = PitchMath.semitonesToRatio(2.0)
            val writes = rig.engine.calls.filterIsInstance<Call.SetParam>()
            assertEquals(bend, writes.last { it.id == EngineParameter.MASTER_FINE_TUNE }.value, 1e-6f)
            val unbent = triadStrings.map { resonatorHz(it, PitchState()) }
            for (pad in unbent.indices) {
                val write = writes.last { it.id == EngineParameter.RESONATOR_TUNE && it.lane == pad }
                assertEquals(unbent[pad] * bend, write.value, 1e-3f)
            }
        }

    @Test
    fun MagicSlide_SoundsAnOffReverb_AndAnOffReleaseSilencesIt() =
        runTest {
            val rig = rig()
            val user = ActionSource.User
            val magic = GestureSlot(GestureTarget.MacroTarget(Macro.Magic), 100f, GestureRelease.Off)
            rig.store.dispatch(SetGestureSlot(GestureDirection.Up, magic, user))
            rig.store.dispatch(GestureStarted(1L, 100f, 100f, user))
            rig.store.dispatch(GestureMoved(1L, 100f, 100f - ZONE_DP - GestureSpan.DEFAULT.spanDp, user))
            rig.store.flush()

            fun reverbMix() = rig.engine.calls.filterIsInstance<Call.SetParam>().last { it.id == EngineParameter.REVERB_MIX }.value
            // The Shimmer opens the Off Reverb: its Mix sounds at its first-on value, 30 %.
            assertFalse(isEffectOn(rig.store.state.value, Effect.Reverb))
            assertEquals(0.3f, reverbMix())
            rig.engine.calls.clear()
            rig.store.dispatch(GestureEnded(1L, user))
            rig.store.flush()
            assertEquals(0f, reverbMix())
        }

    @Test
    fun SpaceSlide_AtHalfDelayStrength_PushesHalfTheDelayMix_AndTheWholeReverbMix() =
        runTest {
            val rig = rig()
            val user = ActionSource.User
            rig.store.dispatch(SetGestureSlot(GestureDirection.Up, GestureSlots.FACTORY.up, user))
            rig.store.dispatch(SetMacroStrength(Effect.Delay, 50f, user))
            rig.store.dispatch(GestureStarted(1L, 100f, 100f, user))
            rig.store.dispatch(GestureMoved(1L, 100f, 100f - ZONE_DP - GestureSpan.DEFAULT.spanDp, user))
            rig.store.flush()

            fun last(id: EngineParameterId) = rig.engine.calls.filterIsInstance<Call.SetParam>().last { it.id == id }.value
            assertEquals(0.5f, last(EngineParameter.DELAY_MIX), 1e-4f)
            assertEquals(1f, last(EngineParameter.REVERB_MIX), 1e-4f)
        }

    @Test
    fun MagicSlide_OverAReverbSwitchedOff_FollowsTheTravel_OpensTheReverb_RaisesChorusMixAndDepth() =
        runTest {
            val rig = readyRig()
            val user = ActionSource.User
            rig.store.dispatch(SetGestureSlot(GestureDirection.Down, GestureSlots.FACTORY.down, user))
            rig.store.dispatch(SetEffect(Effect.Reverb, on = true, source = user))
            rig.store.dispatch(SetEffect(Effect.Reverb, on = false, source = user))
            rig.store.flush()
            rig.engine.calls.clear()
            assertTrue(rig.notes.noteOn(PadIndex(4), layer = 0, gain = 1f, eventTimeNanos = 7L))
            rig.store.dispatch(GestureStarted(1L, 100f, 100f, user))
            rig.store.dispatch(GestureMoved(1L, 100f, 100f + ZONE_DP + GestureSpan.DEFAULT.spanDp / 2f, user))
            rig.store.flush()

            fun last(id: EngineParameterId) = rig.engine.calls.filterIsInstance<Call.SetParam>().last { it.id == id }.value
            // Half travel adds half of each row's travel to its base (Chorus Depth from 50 % reaches the top); the Reverb opened at its
            // first-on Mix, 30 %.
            assertEquals(0.3f, last(EngineParameter.REVERB_MIX))
            assertEquals(0.5f, last(EngineParameter.SHIMMER_AMOUNT), 1e-4f)
            assertEquals(0.5f, last(EngineParameter.CHORUS_MIX), 1e-4f)
            assertEquals(1f, last(EngineParameter.CHORUS_DEPTH), 1e-4f)
            rig.store.dispatch(GestureMoved(1L, 100f, 100f + ZONE_DP + GestureSpan.DEFAULT.spanDp, user))
            rig.store.flush()
            assertEquals(0.3f, last(EngineParameter.REVERB_MIX))
            assertEquals(1f, last(EngineParameter.SHIMMER_AMOUNT))
            assertEquals(1f, last(EngineParameter.CHORUS_MIX))
            assertEquals(1f, last(EngineParameter.CHORUS_DEPTH))
        }

    @Test
    fun ShimmerSwitchedOn_OverAnOffReverb_SoundsTheReverbAtItsFirstOnMix_UntilTheShimmerIsOff() =
        runTest {
            val rig = rig()
            val user = ActionSource.User
            rig.store.dispatch(SetEffect(Effect.Shimmer, on = true, source = user))
            rig.store.flush()

            fun reverbMix() = rig.engine.calls.filterIsInstance<Call.SetParam>().last { it.id == EngineParameter.REVERB_MIX }.value
            assertFalse(isEffectOn(rig.store.state.value, Effect.Reverb))
            assertEquals(0.3f, reverbMix())
            rig.engine.calls.clear()
            rig.store.dispatch(SetEffect(Effect.Shimmer, on = false, source = user))
            rig.store.flush()
            assertEquals(0f, reverbMix())
        }

    @Test
    fun ValuesChangedWhileTheQueueRefuses_ReachTheEngineAtTheNextStart() =
        runTest {
            val rig = readyRig()
            rig.engine.queueRoom = 0
            rig.store.dispatch(SetParameter(id("delay.mix"), 40f, ActionSource.User))
            rig.store.dispatch(SetTranspose(2, ActionSource.User))
            rig.store.flush()
            assertEquals(emptyList(), rig.engine.calls)

            val writes = rig.startWithAnEmptyQueue().filterIsInstance<Call.SetParam>()
            assertEquals(0.4f, writes.last { it.id == EngineParameter.DELAY_MIX }.value)
            val pitch = PitchState(transpose = 2)
            assertEquals(PitchMath.globalShiftRatio(pitch), writes.last { it.id == EngineParameter.MASTER_PITCH_SHIFT }.value, 1e-6f)
            val tunes = triadStrings.map { resonatorHz(it, pitch) }
            for (string in tunes.indices) {
                assertEquals(tunes[string], writes.last { it.id == EngineParameter.RESONATOR_TUNE && it.lane == string }.value, 1e-3f)
            }
            // Which commands were refused is not known: every row is sent, on each of its lanes.
            val sent = writes.map { it.id to it.lane }.toSet()
            for (target in EngineTable.targets.values.flatten()) {
                for (lane in 0 until EngineTable.lanes[target.parameter.value]) assertTrue(target.parameter to lane in sent)
            }
        }

    @Test
    fun RefusedRetire_IsRepeatedAtTheNextStart_AndTheClipsAreFreed() =
        runTest {
            val rig = readyRig()
            switchBankWithRetiresRefused(rig)

            val calls = rig.startWithAnEmptyQueue()
            val retires = calls.filterIsInstance<Call.RetireClip>().map { it.handle }
            assertEquals(List(retires.size) { ClipHandle(it) }, retires)
            // The new bank's clips follow the old one's: its layout names none of the retired.
            val layout = calls.filterIsInstance<Call.SetBank>().single().layout
            assertEquals(retires.size, layout.filter { it != LayerClip.SILENT }.minOf { it.clip.value })
            assertTrue(calls.lastIndexOf(Call.CollectRetired) > calls.indexOfLast { it is Call.RetireClip })
        }

    @Test
    fun RefusedLayoutSwitch_IsRepeatedAtTheNextStart() =
        runTest {
            val rig = readyRig()
            rig.engine.queueRoom = 0
            rig.store.dispatch(SetPadLayout(PadLayoutMode.Major15, ActionSource.User))
            rig.store.flush()
            assertEquals("ZENEZING bank: layout id=${bank.id} layout=major_15 set=false", rig.log.last())

            assertEquals(1, rig.startWithAnEmptyQueue().count { it is Call.SetBank })
            assertEquals("ZENEZING bank: layout id=${bank.id} layout=major_15 set=true", rig.log.last())
        }

    @Test
    fun UnchangedRefusedCount_SendsNothing() =
        runTest {
            val rig = readyRig()
            assertEquals(emptyList(), rig.startWithAnEmptyQueue())
            switchBankWithRetiresRefused(rig)
            assertTrue(rig.startWithAnEmptyQueue().isNotEmpty())
            assertEquals(emptyList(), rig.startWithAnEmptyQueue())
        }

    @Test
    fun RefusedResend_IsRepeatedAtTheNextStart() =
        runTest {
            val rig = readyRig()
            switchBankWithRetiresRefused(rig)
            rig.engine.queueRoom = 0
            rig.core.onStreamStarted()

            val calls = rig.startWithAnEmptyQueue()
            assertTrue(calls.any { it is Call.SetParam })
            assertTrue(calls.any { it is Call.SetBank })
            assertTrue(calls.any { it is Call.RetireClip })
        }

    @Test
    fun WholeResend_FitsAnEmptyQueue() =
        runTest {
            val rig = readyRig()
            switchBankWithRetiresRefused(rig)
            val refused = rig.engine.droppedCommands()
            val retires = rig.startWithAnEmptyQueue().count { it is Call.RetireClip }
            assertTrue(retires > 0)
            assertEquals(refused, rig.engine.droppedCommands())
            // Even with every clip the engine can hold waiting for its retire.
            assertTrue(rig.engine.queueRoom >= ENGINE_CLIP_CAPACITY - retires)
        }
}
