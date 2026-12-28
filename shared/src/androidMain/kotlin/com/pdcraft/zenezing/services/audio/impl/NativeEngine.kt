package com.pdcraft.zenezing.services.audio.impl

/**
 * The natives of libzenezing, registered by its JNI_OnLoad from one table (engine/jni/jni_bindings.cpp): a name or signature that differs
 * fails when the library loads. Handles are native addresses as Long; 0 = none.
 */
// The class name is bound by that table; androidApp/proguard-rules.pro keeps it and its natives.
@Suppress("TooManyFunctions") // One-to-one JNI binding table for libzenezing.
internal object NativeEngine {
    init {
        System.loadLibrary("zenezing")
    }

    @JvmStatic external fun createEngine(tableFingerprint: Long, subBlockFrames: Int, effectsBypassed: Boolean): Long

    @JvmStatic external fun destroyEngine(engine: Long)

    // Note path: static, primitive arguments only, no return value; a plain registered native whose signature stays eligible for
    // @CriticalNative.
    @JvmStatic external fun noteOn(engine: Long, pad: Int, layer: Int, gain: Float, eventTimeNanos: Long)

    @JvmStatic external fun setParam(engine: Long, id: Int, lane: Int, value: Float)

    @JvmStatic external fun allNotesOff(engine: Long)

    @JvmStatic external fun setBank(engine: Long, clips: IntArray, gains: FloatArray, shifts: IntArray): Boolean

    @JvmStatic external fun registerClip(engine: Long, clip: Long): Int

    @JvmStatic external fun retireClip(engine: Long, handle: Int): Boolean

    @JvmStatic external fun collectRetired(engine: Long): Int

    @JvmStatic external fun touchClips(engine: Long)

    @JvmStatic external fun clipMemoryBytes(engine: Long): Long

    @JvmStatic external fun droppedCommands(engine: Long): Long

    /**
     * [facts] (size [CLIP_FACT_COUNT]) gets status, file frames, channels, sample rate, bits, in the order of the bindings' decode_clip.
     */
    @JvmStatic external fun decodeClip(wav: ByteArray, startTrimFrames: Int, endTrimFrames: Int, facts: IntArray): Long

    @JvmStatic external fun freeClip(clip: Long)

    @JvmStatic external fun createOutput(
        engine: Long,
        bufferBursts: Int,
        performanceHint: Boolean,
        avoidCpu0: Boolean,
        extras: String,
    ): Long

    @JvmStatic external fun startOutput(output: Long): Boolean

    @JvmStatic external fun resumeOutput(output: Long): Boolean

    @JvmStatic external fun stopOutput(output: Long)

    @JvmStatic external fun renewOutputCores(output: Long)

    @JvmStatic external fun destroyOutput(output: Long)

    // The latency trace: none of these is on the note path. Texts longer than the trace takes arrive empty.
    @JvmStatic external fun createTrace(engine: Long, commit: String, device: String, os: String, extras: String): Long

    @JvmStatic external fun destroyTrace(trace: Long)

    @Suppress("LongParameterList") // Signature bound by JNI RegisterNatives table in engine/jni/jni_bindings.cpp.
    @JvmStatic external fun traceHit(trace: Long, pad: Int, strength: Int, layer: Int, gain: Float, heightFraction: Float)

    @JvmStatic external fun traceFlash(trace: Long, pad: Int, touchNanos: Long, frameNanos: Long, presentNanos: Long)

    @JvmStatic external fun traceScreen(trace: Long, screen: String, open: Boolean)

    @JvmStatic external fun traceJvm(trace: Long, allocatedBytes: Long, gcCount: Long)

    @JvmStatic external fun traceDisplay(trace: Long, refreshHz: Float, widthPx: Int, heightPx: Int)

    @JvmStatic external fun traceBank(trace: Long, bankId: String)

    const val CLIP_FACT_COUNT = 5
    const val FACT_STATUS = 0
    const val FACT_FRAMES = 1
    const val FACT_CHANNELS = 2
    const val FACT_SAMPLE_RATE = 3
    const val FACT_BITS = 4
}
