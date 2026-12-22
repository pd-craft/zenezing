package com.pdcraft.zenezing.domain.bank

import com.pdcraft.zenezing.domain.json.Json
import com.pdcraft.zenezing.domain.json.JsonParse
import com.pdcraft.zenezing.domain.json.parseJson
import com.pdcraft.zenezing.domain.touch.PadConfig

/*
 * The bank manifest `samples/manifest.json` (assets): this comment is the format's one definition; [parseManifest] reads it.
 * UTF-8 JSON; keys not named here are skipped.
 *
 * {
 *   "version": 2,                      the format version; the reader refuses any other ([MANIFEST_VERSION]); 2 adds the
 *                                      layer's startTrimMs, endTrimMs and gainDb to version 1
 *   "padOrder": "<text>",              a note for people (row-major from the top-left; index 4 is the centre); not read
 *   "banks": [                         at least one bank
 *     {
 *       "id": "<bank id>",             unique, non-empty; a key the UI maps to its name, never display text
 *       "pitched": true | false,       optional (absent: true); false = a kit: each pad keeps its own sound and slot on
 *                                      every pad layout, with no note name and no Resonator string
 *       "pads": [                      1 to 36 pads (PadConfig.MAX_PAD_COUNT), each index 0..count − 1 once
 *         {
 *           "index": 0..count − 1,     the pad's slot; on the 3 × 3 grid of a 9-pad bank, row-major from the top-left
 *           "midi": <0..127>,          the note the pad sounds
 *           "layers": {                "loud" and "soft" required; "medium" optional (absent: medium hits play soft)
 *             "loud": {
 *               "file": "<path>",      relative to `samples/`, '/'-separated
 *               "recordedMidi": <0..127>,  the note the recording was made at
 *               "shift": <int>,        midi − recordedMidi: a repeat the reader computes and compares
 *               "gain": <number>,      the calibrated linear gain, finite and > 0
 *               "sampleRate": <Hz>, "bits": 16 | 24, "channels": 1 | 2, "frames": <n > 0>,
 *                                      what the WAV header must say; the loader compares them before any clip reaches the engine
 *               "format": "pcm",       integer PCM, the only format the engine decodes
 *               "startTrimMs": <ms>,   time cut from the clip's start, a finite number ≥ 0
 *               "endTrimMs": <ms>,     time cut from the clip's end, a finite number ≥ 0; the two trims, in frames at the
 *                                      file's own rate ([trimFrames]), leave at least one frame of `frames`
 *               "gainDb": <dB>,        a finite number added on top of the calibrated gain; the layer's gain
 *                                      ([layerGain]: gain × its linear value) stays finite and > 0
 *               "leadingSilenceFrames": <n>, "sha256": "<hex>"   for the export's own check; not read
 *             }, "medium": {…}, "soft": {…}
 *           }
 *         }
 *       ]
 *     }
 *   ]
 * }
 * A file used by several layers or pads carries the same facts at each use, its trims included (the clip is decoded once).
 */

/** The manifest format version this reader takes. */
const val MANIFEST_VERSION = 2

private const val MIDI_MAX = 127
private val BITS_CHOICES = setOf(16, 24)
private val CHANNEL_CHOICES = setOf(1, 2)
private const val FORMAT_PCM = "pcm"

/** What [parseManifest] found: the banks, or the first rule the text breaks (for the log). */
sealed interface ManifestParse {
    data class Parsed(val banks: List<BankDefinition>) : ManifestParse

    data class Invalid(val reason: String) : ManifestParse
}

/** The banks of a manifest's [text]; any broken rule rejects the whole manifest. Loader thread. */
fun parseManifest(text: String): ManifestParse {
    val root =
        when (val json = parseJson(text)) {
            is JsonParse.Invalid -> return ManifestParse.Invalid("not JSON: ${json.reason} at ${json.offset}")
            is JsonParse.Parsed -> json.value as? Json.Obj
        }
    val version = root?.int("version")
    val banks = (root?.fields?.get("banks") as? Json.Arr)?.items
    return when {
        root == null -> ManifestParse.Invalid("not an object")
        version == null -> ManifestParse.Invalid("no version")
        version != MANIFEST_VERSION -> ManifestParse.Invalid("version $version, expected $MANIFEST_VERSION")
        banks.isNullOrEmpty() -> ManifestParse.Invalid("no banks")
        else -> parseBankList(banks)
    }
}

private fun parseBankList(banks: List<Json>): ManifestParse {
    val parsed = ArrayList<BankDefinition>(banks.size)
    var failure: String? = null
    for (item in banks) {
        val bankObj = item as? Json.Obj
        val result = bankObj?.let { bank(it) }
        failure =
            when {
                bankObj == null -> "a bank is not an object"
                result is BankParse.Bad -> result.reason
                result is BankParse.Good && parsed.any { it.id == result.bank.id } -> "bank ${result.bank.id.value} twice"
                else -> null
            }
        if (failure != null) break
        if (result is BankParse.Good) parsed.add(result.bank)
    }
    return if (failure != null) ManifestParse.Invalid(failure) else ManifestParse.Parsed(parsed)
}

private sealed interface BankParse {
    data class Good(val bank: BankDefinition) : BankParse

    data class Bad(val reason: String) : BankParse
}

private fun bank(bank: Json.Obj): BankParse {
    val id = bank.string("id")?.takeIf { it.isNotBlank() } ?: return BankParse.Bad("a bank without an id")
    val pads = (bank.fields["pads"] as? Json.Arr)?.items
    val pitchedField = bank.fields["pitched"]
    val pitched = (pitchedField as? Json.Bool)?.value
    val result =
        when {
            pads == null -> BankParse.Bad("bank $id: no pads")
            pitchedField != null && pitched == null -> BankParse.Bad("bank $id: pitched is not true or false")
            else -> parseBankPads(id, pads, pitched ?: true)
        }
    return if (result is BankParse.Good) {
        val error = validateBankFiles(id, result.bank)
        if (error != null) BankParse.Bad(error) else result
    } else {
        result
    }
}

private fun parseBankPads(id: String, pads: List<Json>, pitched: Boolean): BankParse {
    if (pads.size !in 1..PadConfig.MAX_PAD_COUNT) {
        return BankParse.Bad("bank $id: ${pads.size} pads, expected 1 to ${PadConfig.MAX_PAD_COUNT}")
    }
    val byIndex = arrayOfNulls<PadDefinition>(pads.size)
    var error: String? = null
    for (item in pads) {
        error = parsePadInto(id, item, byIndex)
        if (error != null) break
    }
    return if (error != null) {
        BankParse.Bad(error)
    } else {
        BankParse.Good(BankDefinition(BankId(id), byIndex.map { checkNotNull(it) }, pitched))
    }
}

private fun parsePadInto(id: String, item: Json, byIndex: Array<PadDefinition?>): String? {
    val pad = item as? Json.Obj ?: return "bank $id: a pad is not an object"
    val index = pad.int("index")?.takeIf { it in byIndex.indices }
    val midi = pad.int("midi")?.takeIf { it in 0..MIDI_MAX }
    val layers = pad.fields["layers"] as? Json.Obj
    return when {
        index == null -> "bank $id: a pad index"
        byIndex[index] != null -> "bank $id: pad $index twice"
        midi == null -> "bank $id pad $index: midi"
        layers == null -> "bank $id pad $index: no layers"
        else -> assignPad(id, index, midi, layers, byIndex)
    }
}

private fun assignPad(
    id: String,
    index: Int,
    midi: Int,
    layers: Json.Obj,
    byIndex: Array<PadDefinition?>,
): String? {
    fun layer(name: String): SampleClip? = (layers.fields[name] as? Json.Obj)?.let { sample(it, midi) }

    val loud = layer("loud")
    val soft = layer("soft")
    val hasMedium = "medium" in layers.fields
    val medium = if (hasMedium) layer("medium") else null
    val error =
        when {
            loud == null -> "bank $id pad $index: layer loud"
            soft == null -> "bank $id pad $index: layer soft"
            hasMedium && medium == null -> "bank $id pad $index: layer medium"
            else -> null
        }
    if (error == null && loud != null && soft != null) {
        byIndex[index] = PadDefinition(midi, loud, medium, soft)
    }
    return error
}

private fun validateBankFiles(id: String, definition: BankDefinition): String? {
    for (a in bankFiles(definition)) {
        val error =
            when {
                trimFrames(a) == null -> "bank $id: ${a.file} trims ${a.startTrimMs} + ${a.endTrimMs} ms out of range"
                hasConflictingFacts(definition, a) -> "bank $id: ${a.file} with two sets of facts"
                else -> null
            }
        if (error != null) return error
    }
    return null
}

private fun hasConflictingFacts(definition: BankDefinition, reference: SampleClip): Boolean {
    for (pad in definition.pads) {
        for (b in listOfNotNull(pad.loud, pad.medium, pad.soft)) {
            if (b.file == reference.file && !sameFacts(reference, b)) return true
        }
    }
    return false
}

private class ClipFormat(val sampleRate: Int, val bits: Int, val channels: Int, val frames: Int)

/** A layer of a pad sounding [padMidi], or null when it breaks a rule. */
private fun sample(layer: Json.Obj, padMidi: Int): SampleClip? {
    val recordedMidi = layer.int("recordedMidi")?.takeIf { it in 0..MIDI_MAX }
    val clip =
        if (
            recordedMidi != null &&
            layer.int("shift") == shiftSemitones(soundingMidi = padMidi, recordedMidi = recordedMidi) &&
            layer.string("format") == FORMAT_PCM
        ) {
            buildSampleClip(layer, recordedMidi)
        } else {
            null
        }
    val linear = clip?.let(::layerGain)
    return if (linear != null && linear.isFinite() && linear > 0f) clip else null
}

private fun readClipFormat(layer: Json.Obj): ClipFormat? {
    val sampleRate = positiveInt(layer, "sampleRate")
    val bits = layer.int("bits")?.takeIf { it in BITS_CHOICES }
    val channels = layer.int("channels")?.takeIf { it in CHANNEL_CHOICES }
    val frames = positiveInt(layer, "frames")
    if (sampleRate == null || bits == null) return null
    return if (channels != null && frames != null) ClipFormat(sampleRate, bits, channels, frames) else null
}

private fun buildSampleClip(layer: Json.Obj, recordedMidi: Int): SampleClip? {
    val file = layer.string("file")?.takeIf { it.isNotEmpty() }
    val gain = layer.number("gain")?.toFloat()?.takeIf { it.isFinite() && it > 0f }
    val format = readClipFormat(layer)
    if (file == null || gain == null || format == null) return null
    val startTrimMs = layer.number("startTrimMs")
    val endTrimMs = layer.number("endTrimMs")
    val gainDb = layer.number("gainDb")?.toFloat()?.takeIf { it.isFinite() }
    return if (startTrimMs != null && endTrimMs != null && gainDb != null) {
        SampleClip(
            file = file,
            recordedMidi = recordedMidi,
            gain = gain,
            sampleRate = format.sampleRate,
            bits = format.bits,
            channels = format.channels,
            frames = format.frames,
            startTrimMs = startTrimMs,
            endTrimMs = endTrimMs,
            gainDb = gainDb,
        )
    } else {
        null
    }
}

private fun positiveInt(layer: Json.Obj, key: String): Int? = layer.int(key)?.takeIf { it > 0 }

private fun sameFacts(a: SampleClip, b: SampleClip): Boolean =
    a.recordedMidi == b.recordedMidi &&
        a.sampleRate == b.sampleRate &&
        a.bits == b.bits &&
        a.channels == b.channels &&
        a.frames == b.frames &&
        a.startTrimMs == b.startTrimMs &&
        a.endTrimMs == b.endTrimMs

private fun Json.Obj.string(key: String): String? = (fields[key] as? Json.Str)?.value

private fun Json.Obj.number(key: String): Double? = (fields[key] as? Json.Num)?.value?.takeIf { it.isFinite() }

/** A whole number that fits an Int; null for a fraction or anything else. */
private fun Json.Obj.int(key: String): Int? {
    val value = number(key) ?: return null
    val whole = value.toInt()
    return if (value >= Int.MIN_VALUE && value <= Int.MAX_VALUE && whole.toDouble() == value) whole else null
}
