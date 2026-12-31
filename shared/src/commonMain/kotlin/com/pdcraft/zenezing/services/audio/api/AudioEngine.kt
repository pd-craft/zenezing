package com.pdcraft.zenezing.services.audio.api

import com.pdcraft.zenezing.domain.catalogue.EngineParameterId
import com.pdcraft.zenezing.domain.touch.PadIndex

/**
 * The audio engine seam: the C++ engine behind JNI, a fake in tests. Main thread only (the one writer), except [decodeClip] and
 * [freeClip].
 */
@Suppress("TooManyFunctions") // Single engine port interface covering output, notes, clips, and trace.
interface AudioEngine {
    /**
     * Opens and starts the output stream; false when it did not (the engine logs why). Clips and parameters survive a [stop]; notes
     * that rang at it end here, notes queued while no stream ran are dropped. Waits while a reopen is under way.
     */
    fun start(): Boolean

    /**
     * For a started output: opens the stream again when it failed on its own (a lost device whose reopen failed); false when it did not
     * open. Does nothing while the stream runs, and never waits for a reopen under way: true in both cases.
     */
    fun resume(): Boolean

    /** Stops and closes the output stream. Waits while a reopen is under way. */
    fun stop()

    /** Asks again for the audio thread's cores, which the system may have wiped; does nothing while no stream runs. */
    fun renewCores()

    /** Note path: queued for the next audio block; a full queue's refusal is counted by the engine, out-of-range input dropped. */
    fun noteOn(pad: PadIndex, layer: Int, gain: Float, eventTimeNanos: Long)

    /** Queued, so it applies before any note queued after it; [lane] is the pad of a pad parameter, else 0. */
    fun setParam(id: EngineParameterId, lane: Int, value: Float)

    /** Every sounding voice fades out; a [start] or [resume] that opens the output ends at once what still rings. */
    fun allNotesOff()

    /**
     * The clips of every pad layer for the next notes, applied as one ([BANK_LAYOUT_SIZE] entries); sounding voices keep theirs.
     * false = nothing changed.
     */
    fun setBank(layout: List<LayerClip>): Boolean

    /** Takes [clip] in every case; its handle, or [ClipHandle.NONE] when the engine's clip table is full (the clip is freed). */
    fun registerClip(clip: DecodedClip): ClipHandle

    /**
     * Later notes on the clip are dropped; the engine lets go of it after its last voice ends. false = not registered, already retiring,
     * or a full queue.
     */
    fun retireClip(handle: ClipHandle): Boolean

    /** Frees the clips the engine has let go of; returns how many. */
    fun collectRetired(): Int

    /** Reads one sample per memory page of every registered clip, so a new bank's first note finds its clips paged in. */
    fun touchClips()

    /** Clip memory the engine holds, registered or waiting to be freed. */
    fun clipMemoryBytes(): Long

    /** Commands a full queue refused since the engine was made, a refused [setBank] counted once per layout entry; never falls. */
    fun droppedCommands(): Long

    /**
     * Loader thread: a WAV file's bytes decoded into engine memory without its first [startTrimFrames] and last [endTrimFrames]
     * frames, owned by the caller until [registerClip] or [freeClip].
     */
    fun decodeClip(wav: ByteArray, startTrimFrames: Int, endTrimFrames: Int): ClipDecodeResult

    /** Loader or main thread: frees a decoded clip that will never be registered (a stale load result). */
    fun freeClip(clip: DecodedClip)

    /**
     * Latency trace, after the [noteOn] of the same hit and outside the note path: the hit's strength (1–127), layer, gain and height
     * fraction (0 = the loudest end of the pad or key, 1 = the softest). Does nothing while the trace is off.
     */
    fun traceHit(pad: PadIndex, strength: Int, layer: Int, gain: Float, heightFraction: Float)

    /** Latency trace: a screen or sheet, by its key, opened or closed. Does nothing while the trace is off. */
    fun traceScreen(screen: String, open: Boolean)

    /** Latency trace: the bank whose clips are in the engine, by its id, when it is ready. Does nothing while the trace is off. */
    fun traceBank(bankId: String)
}
