@file:Suppress("MatchingDeclarationName") // holds TestBank and manifestJson; filename kept for baseline stability

package com.pdcraft.zenezing.domain.bank

/**
 * A test bank in the manifest format: pad k sounds MIDI 60 + k; an odd pad plays the recording of the even pad before it one
 * semitone up (pads share files, as C4 plays the A3 recording). Its files decode in FakeAudioEngine as mono 16-bit at 48 kHz with
 * the frames the manifest names. Every layer is trimmed by [START_TRIM_MS] and [END_TRIM_MS] at no extra gain.
 */
class TestBank(val id: String, val twoLayers: Boolean = false, val padCount: Int = PAD_COUNT, val pitched: Boolean? = null) {
    val layerNames: List<String> = if (twoLayers) listOf("loud", "soft") else listOf("loud", "medium", "soft")

    fun recordedMidi(pad: Int): Int = BASE_MIDI + pad - pad % 2

    fun file(pad: Int, layer: String): String = "$id/n${recordedMidi(pad)}-$layer.wav"

    fun frames(pad: Int, layer: String): Int = FRAMES_BASE + recordedMidi(pad) * LAYER_SLOTS + layerNames.indexOf(layer)

    fun gain(layer: String): Float = 1f + layerNames.indexOf(layer) * GAIN_STEP

    /** The asset files: `samples/<file>` → bytes FakeAudioEngine decodes into the manifest's frames. */
    fun assets(): Map<String, ByteArray> {
        val files = HashMap<String, ByteArray>()
        for (pad in 0 until padCount) {
            for (layer in layerNames) files["samples/${file(pad, layer)}"] = ByteArray(frames(pad, layer) * BYTES_PER_FRAME)
        }
        return files
    }

    fun json(): String {
        val pads =
            (0 until padCount).joinToString(",") { pad ->
                val layers =
                    layerNames.joinToString(",") { layer ->
                        """"$layer":{"file":"${file(pad, layer)}","recordedMidi":${recordedMidi(pad)},"shift":${pad % 2},""" +
                            """"gain":${gain(layer)},"sampleRate":48000,"bits":16,"format":"pcm","channels":1,""" +
                            """"frames":${frames(pad, layer)},"startTrimMs":$START_TRIM_MS,"endTrimMs":$END_TRIM_MS,"gainDb":$GAIN_DB,""" +
                            """"leadingSilenceFrames":3,"sha256":"00"}"""
                    }
                """{"index":$pad,"midi":${BASE_MIDI + pad},"layers":{$layers}}"""
            }
        val pitchedField = if (pitched == null) "" else """"pitched":$pitched,"""
        return """{"id":"$id",$pitchedField"pads":[$pads]}"""
    }

    companion object {
        /** A full 3 × 3 bank. */
        const val PAD_COUNT = 9
        const val BASE_MIDI = 60
        const val FRAMES_BASE = 100
        const val LAYER_SLOTS = 4
        const val GAIN_STEP = 0.5f
        const val BYTES_PER_FRAME = 2

        // 48 and 24 frames at the bank's 48 kHz.
        const val START_TRIM_MS = 1.0
        const val END_TRIM_MS = 0.5
        const val START_TRIM_FRAMES = 48
        const val END_TRIM_FRAMES = 24
        const val GAIN_DB = 0f
    }
}

/** A manifest text holding [banks]. */
fun manifestJson(vararg banks: TestBank, version: Int = MANIFEST_VERSION): String =
    """{"version":$version,"padOrder":"row-major","banks":[${banks.joinToString(",") { it.json() }}]}"""
