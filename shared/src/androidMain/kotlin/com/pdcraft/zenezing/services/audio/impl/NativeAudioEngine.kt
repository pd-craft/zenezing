package com.pdcraft.zenezing.services.audio.impl

import com.pdcraft.zenezing.services.audio.api.AudioEngine
import com.pdcraft.zenezing.services.audio.api.ClipDecodeResult
import com.pdcraft.zenezing.services.audio.api.ClipDecodeStatus
import com.pdcraft.zenezing.services.audio.api.ClipHandle
import com.pdcraft.zenezing.services.audio.api.DecodedClip
import com.pdcraft.zenezing.services.audio.api.LayerClip
import com.pdcraft.zenezing.services.audio.api.StartExtras
import android.os.Build
import com.pdcraft.zenezing.domain.catalogue.EngineParameterId
import com.pdcraft.zenezing.domain.catalogue.EngineTable
import com.pdcraft.zenezing.domain.touch.BANK_LAYOUT_SIZE
import com.pdcraft.zenezing.domain.touch.PadIndex

/**
 * The C++ engine and its Oboe output behind JNI, and its latency trace when the start extras turn it on; made and closed by the engine
 * holder. After [close] the handles are 0 and the natives gone, so a call does nothing and one that returns a value answers as a
 * refusal; only [decodeClip] and [freeClip], which use no handle, work on: a clip decoded then is still the caller's to free.
 */
// main thread only: the handles, set to 0 by close.
@Suppress("TooManyFunctions") // Implements AudioEngine and exposes non-note trace hooks.
class NativeAudioEngine private constructor(private var engine: Long, private var output: Long, private var trace: Long) : AudioEngine {
    override fun start(): Boolean = output != 0L && NativeEngine.startOutput(output)

    override fun resume(): Boolean = output != 0L && NativeEngine.resumeOutput(output)

    override fun stop() {
        if (output != 0L) NativeEngine.stopOutput(output)
    }

    override fun renewCores() {
        if (output != 0L) NativeEngine.renewOutputCores(output)
    }

    override fun noteOn(pad: PadIndex, layer: Int, gain: Float, eventTimeNanos: Long) {
        if (engine != 0L) NativeEngine.noteOn(engine, pad = pad.value, layer = layer, gain = gain, eventTimeNanos = eventTimeNanos)
    }

    override fun setParam(id: EngineParameterId, lane: Int, value: Float) {
        if (engine != 0L) NativeEngine.setParam(engine, id = id.value, lane = lane, value = value)
    }

    override fun allNotesOff() {
        if (engine != 0L) NativeEngine.allNotesOff(engine)
    }

    override fun setBank(layout: List<LayerClip>): Boolean {
        require(layout.size == BANK_LAYOUT_SIZE) { "ZENEZING audio: bank layout of ${layout.size} entries" }
        val clips = IntArray(BANK_LAYOUT_SIZE) { layout[it].clip.value }
        val gains = FloatArray(BANK_LAYOUT_SIZE) { layout[it].gain }
        val shifts = IntArray(BANK_LAYOUT_SIZE) { layout[it].shiftSemitones }
        return engine != 0L && NativeEngine.setBank(engine, clips = clips, gains = gains, shifts = shifts)
    }

    override fun registerClip(clip: DecodedClip): ClipHandle {
        // Takes the clip in every case: after close it is freed here.
        if (engine == 0L) {
            NativeEngine.freeClip(clip.token)
            return ClipHandle.NONE
        }
        return ClipHandle(NativeEngine.registerClip(engine, clip.token))
    }

    override fun retireClip(handle: ClipHandle): Boolean = engine != 0L && NativeEngine.retireClip(engine, handle.value)

    override fun collectRetired(): Int = if (engine != 0L) NativeEngine.collectRetired(engine) else 0

    override fun touchClips() {
        if (engine != 0L) NativeEngine.touchClips(engine)
    }

    override fun clipMemoryBytes(): Long = if (engine != 0L) NativeEngine.clipMemoryBytes(engine) else 0L

    override fun droppedCommands(): Long = if (engine != 0L) NativeEngine.droppedCommands(engine) else 0L

    override fun decodeClip(wav: ByteArray, startTrimFrames: Int, endTrimFrames: Int): ClipDecodeResult {
        val facts = IntArray(NativeEngine.CLIP_FACT_COUNT)
        val token = NativeEngine.decodeClip(wav, startTrimFrames = startTrimFrames, endTrimFrames = endTrimFrames, facts = facts)
        if (token == 0L) {
            val status = ClipDecodeStatus.entries.getOrNull(facts[NativeEngine.FACT_STATUS] - 1)
            return ClipDecodeResult.Failed(checkNotNull(status) { "ZENEZING audio: decode status ${facts[NativeEngine.FACT_STATUS]}" })
        }
        return ClipDecodeResult.Decoded(
            DecodedClip(
                token = token,
                frames = facts[NativeEngine.FACT_FRAMES],
                channels = facts[NativeEngine.FACT_CHANNELS],
                sampleRate = facts[NativeEngine.FACT_SAMPLE_RATE],
                bits = facts[NativeEngine.FACT_BITS],
            ),
        )
    }

    override fun freeClip(clip: DecodedClip) = NativeEngine.freeClip(clip.token)

    override fun traceHit(pad: PadIndex, strength: Int, layer: Int, gain: Float, heightFraction: Float) {
        if (trace != 0L) {
            NativeEngine.traceHit(trace, pad = pad.value, strength = strength, layer = layer, gain = gain, heightFraction = heightFraction)
        }
    }

    override fun traceScreen(screen: String, open: Boolean) {
        if (trace != 0L) NativeEngine.traceScreen(trace, screen, open)
    }

    /**
     * Latency trace: the pad canvas drew a played hit's flash first in the frame starting at [frameNanos], expected on the display at
     * [presentNanos] (0 = not known).
     */
    fun traceFlash(pad: PadIndex, touchNanos: Long, frameNanos: Long, presentNanos: Long) {
        if (trace != 0L) {
            NativeEngine.traceFlash(trace, pad = pad.value, touchNanos = touchNanos, frameNanos = frameNanos, presentNanos = presentNanos)
        }
    }

    /** Latency trace: the JVM's cumulative allocated bytes and GC count, from the holder once per second. */
    fun traceJvm(allocatedBytes: Long, gcCount: Long) {
        if (trace != 0L) NativeEngine.traceJvm(trace, allocatedBytes = allocatedBytes, gcCount = gcCount)
    }

    /** Latency trace: the display's refresh rate and size in pixels. */
    fun traceDisplay(refreshHz: Float, widthPx: Int, heightPx: Int) {
        if (trace != 0L) NativeEngine.traceDisplay(trace, refreshHz = refreshHz, widthPx = widthPx, heightPx = heightPx)
    }

    override fun traceBank(bankId: String) {
        if (trace != 0L) NativeEngine.traceBank(trace, bankId)
    }

    /** Stops the output, then the trace, and frees the engine with every clip it holds; later calls do nothing. Main thread. */
    fun close() {
        if (engine == 0L) return
        NativeEngine.destroyOutput(output)
        if (trace != 0L) NativeEngine.destroyTrace(trace)
        NativeEngine.destroyEngine(engine)
        engine = 0L
        output = 0L
        trace = 0L
    }

    companion object {
        /**
         * Not real-time. Fails when the engine's parameter table is not [EngineTable]'s (the fingerprints differ) or its chain
         * is invalid: a build error. With [StartExtras.trace] the trace starts before the first stream; [commit] is the app commit its
         * set-up record names.
         */
        fun create(extras: StartExtras, commit: String): NativeAudioEngine {
            val engine = NativeEngine.createEngine(EngineTable.FINGERPRINT.toLong(), extras.subBlockFrames, extras.effectsBypassed)
            check(engine != 0L) { "ZENEZING audio: the engine refused the parameter table ${EngineTable.FINGERPRINT} or its own chain" }
            val output =
                NativeEngine.createOutput(
                    engine,
                    extras.bufferBursts,
                    performanceHint = extras.performanceHint,
                    avoidCpu0 = extras.avoidCpu0,
                    extras.describe(),
                )
            if (output == 0L) NativeEngine.destroyEngine(engine)
            check(output != 0L) { "ZENEZING audio: the output refused its settings ${extras.describe()}" }
            val trace =
                if (extras.trace) {
                    NativeEngine.createTrace(
                        engine,
                        commit = commit,
                        device = Build.MODEL,
                        os = "Android ${Build.VERSION.RELEASE}",
                        extras = extras.describe(),
                    )
                } else {
                    0L
                }
            return NativeAudioEngine(engine, output, trace)
        }
    }
}
