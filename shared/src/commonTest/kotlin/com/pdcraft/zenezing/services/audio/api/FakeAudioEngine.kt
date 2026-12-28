package com.pdcraft.zenezing.services.audio.api

import com.pdcraft.zenezing.domain.catalogue.EngineParameterId
import com.pdcraft.zenezing.domain.touch.BANK_LAYOUT_SIZE
import com.pdcraft.zenezing.domain.touch.PadIndex

/**
 * An [AudioEngine] that records every call in order, a command its full queue refused ([queueRoom]) left out. Decodes give tokens
 * 1, 2, …; registrations give handles 0, 1, …; nothing sounds.
 */
class FakeAudioEngine : AudioEngine {
    sealed interface Call {
        data object Start : Call

        data object Resume : Call

        data object Stop : Call

        data object RenewCores : Call

        data class NoteOn(val pad: PadIndex, val layer: Int, val gain: Float, val eventTimeNanos: Long) : Call

        data class SetParam(val id: EngineParameterId, val lane: Int, val value: Float) : Call

        data object AllNotesOff : Call

        data class SetBank(val layout: List<LayerClip>) : Call

        data class RegisterClip(val token: Long) : Call

        data class RetireClip(val handle: ClipHandle) : Call

        data object CollectRetired : Call

        data object TouchClips : Call

        data class DecodeClip(val bytes: Int, val startTrimFrames: Int, val endTrimFrames: Int) : Call

        data class FreeClip(val token: Long) : Call

        data class TraceHit(val pad: PadIndex, val strength: Int, val layer: Int, val gain: Float, val heightFraction: Float) : Call

        data class TraceScreen(val screen: String, val open: Boolean) : Call

        data class TraceBank(val bankId: String) : Call
    }

    val calls = ArrayList<Call>()

    /** What [start] and [resume] answer. */
    var startResult = true

    /** What [clipMemoryBytes] answers. */
    var heldBytes = 0L

    /** Commands the queue still takes (a [setBank] takes one per entry); the ones refused beyond it only raise [droppedCommands]. */
    var queueRoom = Int.MAX_VALUE
    private var refusedCommands = 0L

    /** The sample rate decodes report; a failure status makes every decode fail with it. */
    var decodeSampleRate = 48000
    var decodeFailure: ClipDecodeStatus? = null

    /** Registrations beyond this many get [ClipHandle.NONE], as from a full clip table. */
    var clipCapacity = Int.MAX_VALUE

    /** While true, voices still play every retired clip: [collectRetired] frees none. */
    var voicesHoldRetiredClips = false

    /** When set, [setBank] throws it after recording the call (a programmer error inside the sink's bank hand-over). */
    var setBankFailure: RuntimeException? = null

    /** When set, a registration beyond [clipCapacity] throws it after recording the call, instead of answering [ClipHandle.NONE]. */
    var registerFailure: RuntimeException? = null

    /** When set, [touchClips] throws it after recording the call. */
    var touchFailure: RuntimeException? = null

    private var nextToken = 1L
    private var nextHandle = 0
    private var retiredSinceCollect = 0

    private fun queued(commands: Int): Boolean {
        if (commands > queueRoom) {
            refusedCommands += commands
            return false
        }
        queueRoom -= commands
        return true
    }

    override fun start(): Boolean {
        calls.add(Call.Start)
        return startResult
    }

    override fun resume(): Boolean {
        calls.add(Call.Resume)
        return startResult
    }

    override fun stop() {
        calls.add(Call.Stop)
    }

    override fun renewCores() {
        calls.add(Call.RenewCores)
    }

    override fun noteOn(pad: PadIndex, layer: Int, gain: Float, eventTimeNanos: Long) {
        if (queued(1)) calls.add(Call.NoteOn(pad, layer, gain, eventTimeNanos))
    }

    override fun setParam(id: EngineParameterId, lane: Int, value: Float) {
        if (queued(1)) calls.add(Call.SetParam(id, lane, value))
    }

    override fun allNotesOff() {
        if (queued(1)) calls.add(Call.AllNotesOff)
    }

    override fun setBank(layout: List<LayerClip>): Boolean {
        if (!queued(layout.size)) return false
        calls.add(Call.SetBank(layout.toList()))
        setBankFailure?.let { throw it }
        return layout.size == BANK_LAYOUT_SIZE
    }

    override fun registerClip(clip: DecodedClip): ClipHandle {
        calls.add(Call.RegisterClip(clip.token))
        if (nextHandle < clipCapacity) return ClipHandle(nextHandle++)
        registerFailure?.let { throw it }
        return ClipHandle.NONE
    }

    override fun retireClip(handle: ClipHandle): Boolean {
        if (!queued(1)) return false
        calls.add(Call.RetireClip(handle))
        retiredSinceCollect++
        return true
    }

    /** Every clip retired since the last call, unless [voicesHoldRetiredClips]. */
    override fun collectRetired(): Int {
        calls.add(Call.CollectRetired)
        if (voicesHoldRetiredClips) return 0
        return retiredSinceCollect.also { retiredSinceCollect = 0 }
    }

    /** A mono 16-bit clip at [decodeSampleRate] with one frame per two bytes. */
    override fun touchClips() {
        calls.add(Call.TouchClips)
        touchFailure?.let { throw it }
    }

    override fun clipMemoryBytes(): Long = heldBytes

    override fun droppedCommands(): Long = refusedCommands

    override fun decodeClip(wav: ByteArray, startTrimFrames: Int, endTrimFrames: Int): ClipDecodeResult {
        calls.add(Call.DecodeClip(wav.size, startTrimFrames, endTrimFrames))
        decodeFailure?.let { return ClipDecodeResult.Failed(it) }
        return ClipDecodeResult.Decoded(
            DecodedClip(nextToken++, frames = wav.size / 2, channels = 1, sampleRate = decodeSampleRate, bits = 16),
        )
    }

    override fun freeClip(clip: DecodedClip) {
        calls.add(Call.FreeClip(clip.token))
    }

    override fun traceHit(pad: PadIndex, strength: Int, layer: Int, gain: Float, heightFraction: Float) {
        calls.add(Call.TraceHit(pad, strength, layer, gain, heightFraction))
    }

    override fun traceScreen(screen: String, open: Boolean) {
        calls.add(Call.TraceScreen(screen, open))
    }

    override fun traceBank(bankId: String) {
        calls.add(Call.TraceBank(bankId))
    }
}
