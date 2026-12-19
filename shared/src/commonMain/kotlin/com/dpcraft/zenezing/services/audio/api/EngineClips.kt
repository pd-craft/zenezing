package com.dpcraft.zenezing.services.audio.api

/** A clip registered in the engine; unwrapped only at the JNI seam. */
@JvmInline
value class ClipHandle(val value: Int) {
    companion object {
        /** No clip: a silent layer, or a refused registration (engine/core/engine.h kNoClip). */
        val NONE = ClipHandle(-1)
    }
}

/** What one pad layer plays: a registered clip, its calibrated gain and its shift in semitones (sounding minus recorded note). */
data class LayerClip(val clip: ClipHandle, val gain: Float, val shiftSemitones: Int) {
    companion object {
        val SILENT = LayerClip(ClipHandle.NONE, 0f, 0)
    }
}

/**
 * A decoded clip in engine memory; [token] is the engine's reference to it, [frames] its file's before the trims. Owned by whoever
 * holds it until registered or freed.
 */
class DecodedClip(val token: Long, val frames: Int, val channels: Int, val sampleRate: Int, val bits: Int)

/** The outcome of [AudioEngine.decodeClip]. */
sealed interface ClipDecodeResult {
    class Decoded(val clip: DecodedClip) : ClipDecodeResult

    data class Failed(val status: ClipDecodeStatus) : ClipDecodeResult
}

/** Why a WAV did not decode, in the order of the engine's WavStatus after Ok (engine/voice/wav_reader.h). */
enum class ClipDecodeStatus { NotWave, UnsupportedFormat, Truncated, Empty, OutOfMemory, BadTrim }
