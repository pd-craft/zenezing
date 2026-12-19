package com.pdcraft.zenezing.services.audio.api

import com.pdcraft.zenezing.domain.catalogue.EngineParameter
import com.pdcraft.zenezing.services.audio.api.FakeAudioEngine.Call
import com.pdcraft.zenezing.domain.touch.BANK_LAYOUT_SIZE
import com.pdcraft.zenezing.domain.touch.HitStrength
import com.pdcraft.zenezing.domain.touch.PadIndex
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

@Suppress("FunctionName")
class FakeAudioEngineTests {
    @Test
    fun FakeAudioEngine_RecordsTheCallsInOrder() {
        val engine = FakeAudioEngine()
        val cutoff = EngineParameter.FILTER_CUTOFF
        engine.start()
        engine.setParam(cutoff, lane = 4, value = 1200f)
        engine.noteOn(PadIndex(4), HitStrength.LOUD, gain = 0.5f, eventTimeNanos = 77L)
        engine.allNotesOff()
        engine.stop()
        assertEquals(
            listOf(
                Call.Start,
                Call.SetParam(cutoff, 4, 1200f),
                Call.NoteOn(PadIndex(4), HitStrength.LOUD, 0.5f, 77L),
                Call.AllNotesOff,
                Call.Stop,
            ),
            engine.calls,
        )
    }

    @Test
    fun FakeAudioEngine_RecordsABankChange() {
        val engine = FakeAudioEngine()
        val decoded = assertIs<ClipDecodeResult.Decoded>(engine.decodeClip(ByteArray(8), startTrimFrames = 0, endTrimFrames = 0)).clip
        val stale = assertIs<ClipDecodeResult.Decoded>(engine.decodeClip(ByteArray(4), startTrimFrames = 0, endTrimFrames = 0)).clip
        val handle = engine.registerClip(decoded)
        engine.freeClip(stale)
        val layout = List(BANK_LAYOUT_SIZE) { LayerClip(handle, gain = 1f, shiftSemitones = 0) }
        assertEquals(true, engine.setBank(layout))
        assertEquals(true, engine.retireClip(handle))
        assertEquals(1, engine.collectRetired())
        assertEquals(ClipHandle(0), handle)
        assertEquals(4, decoded.frames)
        assertEquals(
            listOf(
                Call.DecodeClip(8, 0, 0),
                Call.DecodeClip(4, 0, 0),
                Call.RegisterClip(decoded.token),
                Call.FreeClip(stale.token),
                Call.SetBank(layout),
                Call.RetireClip(handle),
                Call.CollectRetired,
            ),
            engine.calls,
        )
    }
}
