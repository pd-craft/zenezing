package com.pdcraft.zenezing.domain.bank

import com.pdcraft.zenezing.domain.json.Json
import com.pdcraft.zenezing.domain.json.JsonParse
import com.pdcraft.zenezing.domain.json.SavedValue
import com.pdcraft.zenezing.domain.json.SavedValue.Missing
import com.pdcraft.zenezing.domain.json.SavedValue.Present
import com.pdcraft.zenezing.domain.json.map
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
fun parseManifest(text: String): ManifestParse =
    when (val json = parseJson(text)) {
        is JsonParse.Invalid -> ManifestParse.Invalid("not JSON: ${json.reason} at ${json.offset}")
        is JsonParse.Parsed -> parseRoot(json.value)
    }

/** A reader's outcome: [Good] its value, or [Bad] the first rule it breaks, named for the log. */
private sealed interface Checked<out T> {
    data class Good<out T>(val value: T) : Checked<T>

    data class Bad(val reason: String) : Checked<Nothing>
}

/** The next check on a good value; a refusal passes on as it is. */
private inline fun <T, R> Checked<T>.then(next: (T) -> Checked<R>): Checked<R> =
    when (this) {
        is Checked.Good -> next(value)
        is Checked.Bad -> this
    }

private fun parseRoot(value: Json): ManifestParse {
    val root = value as? Json.Obj ?: return ManifestParse.Invalid("not an object")
    val version = root.int("version")
    val banks = root.array("banks")
    return when {
        version !is Present -> ManifestParse.Invalid("no version")
        version.value != MANIFEST_VERSION -> ManifestParse.Invalid("version ${version.value}, expected $MANIFEST_VERSION")
        banks !is Present || banks.value.isEmpty() -> ManifestParse.Invalid("no banks")
        else -> parseBankList(banks.value)
    }
}

private fun parseBankList(banks: List<Json>): ManifestParse {
    val parsed = ArrayList<BankDefinition>(banks.size)
    for (item in banks) {
        when (val result = checkBank(item, parsed)) {
            is Checked.Bad -> return ManifestParse.Invalid(result.reason)
            is Checked.Good -> parsed.add(result.value)
        }
    }
    return ManifestParse.Parsed(parsed)
}

/** A bank whose id none of the [earlier] banks has. */
private fun checkBank(item: Json, earlier: List<BankDefinition>): Checked<BankDefinition> =
    parseBank(item).then { bank ->
        if (earlier.any { it.id == bank.id }) Checked.Bad("bank ${bank.id.value} twice") else Checked.Good(bank)
    }

private fun parseBank(item: Json): Checked<BankDefinition> {
    val bank = item as? Json.Obj ?: return Checked.Bad("a bank is not an object")
    val id = bank.string("id").valid { it.isNotBlank() }
    val pads = bank.array("pads")
    val pitched = if ("pitched" in bank.fields) bank.bool("pitched") else Present(true)
    return when {
        id !is Present -> Checked.Bad("a bank without an id")
        pads !is Present -> Checked.Bad("bank ${id.value}: no pads")
        pitched !is Present -> Checked.Bad("bank ${id.value}: pitched is not true or false")
        else -> parseBankPads(id.value, pads.value, pitched.value).then { checkBankFiles(id.value, it) }
    }
}

/** The pads of bank [id] in slot order, read in list order; the first fault refuses the bank. */
private fun parseBankPads(id: String, pads: List<Json>, pitched: Boolean): Checked<BankDefinition> {
    if (pads.size !in 1..PadConfig.MAX_PAD_COUNT) {
        return Checked.Bad("bank $id: ${pads.size} pads, expected 1 to ${PadConfig.MAX_PAD_COUNT}")
    }
    // Each slot of 0 until the count is taken once (a repeat and an index out of range are refused): every one is present.
    return readPads(id, pads).then { slots ->
        Checked.Good(BankDefinition(BankId(id), List(pads.size) { slots.getValue(it) }, pitched))
    }
}

/** The slots of [pads], each pad read in list order; a slot is taken once. */
private fun readPads(id: String, pads: List<Json>): Checked<Map<Int, PadDefinition>> {
    val slots = mutableMapOf<Int, PadDefinition>()
    for (item in pads) {
        when (val pad = readPad(id, item, pads.size, slots)) {
            is Checked.Bad -> return pad
            is Checked.Good -> {
                slots[pad.value.slot] = pad.value.pad
            }
        }
    }
    return Checked.Good(slots)
}

/** A pad read from its list item: the slot it sounds in and what it sounds. */
private data class PlacedPad(val slot: Int, val pad: PadDefinition)

/** One pad of bank [id]: its slot (in range, not taken yet), its midi note and its layers, each fault named in that order. */
@Suppress("ReturnCount") // One guard per fault, in the order the reader names them.
private fun readPad(id: String, item: Json, count: Int, slots: Map<Int, PadDefinition>): Checked<PlacedPad> {
    val pad = item as? Json.Obj ?: return Checked.Bad("bank $id: a pad is not an object")
    val index = pad.int("index").valid { it in 0 until count }
    if (index !is Present) return Checked.Bad("bank $id: a pad index")
    if (index.value in slots) return Checked.Bad("bank $id: pad ${index.value} twice")
    val midi = pad.int("midi").valid { it in 0..MIDI_MAX }
    if (midi !is Present) return Checked.Bad("bank $id pad ${index.value}: midi")
    val layers = pad.fields["layers"] as? Json.Obj ?: return Checked.Bad("bank $id pad ${index.value}: no layers")
    val loud = layers.layer("loud", midi.value)
    if (loud !is Present) return Checked.Bad("bank $id pad ${index.value}: layer loud")
    val soft = layers.layer("soft", midi.value)
    if (soft !is Present) return Checked.Bad("bank $id pad ${index.value}: layer soft")
    // "medium" is optional: left out, medium hits play soft; present, it is a layer like the others.
    val medium = if ("medium" in layers.fields) layers.layer("medium", midi.value) else soft
    if (medium !is Present) return Checked.Bad("bank $id pad ${index.value}: layer medium")
    return Checked.Good(PlacedPad(index.value, PadDefinition(midi.value, loud.value, medium.value, soft.value)))
}

/** The first file of the bank whose trims or facts break a rule; the bank passes when none does. */
private fun checkBankFiles(id: String, definition: BankDefinition): Checked<BankDefinition> {
    for (file in bankFiles(definition)) {
        val check = checkFile(id, definition, file)
        if (check is Checked.Bad) return check
    }
    return Checked.Good(definition)
}

/** A file's trims must leave a frame, and every use of the file must give the same facts. */
private fun checkFile(id: String, definition: BankDefinition, file: SampleClip): Checked<BankDefinition> =
    when {
        trimFrames(file) is TrimFrames.OutOfRange ->
            Checked.Bad("bank $id: ${file.file} trims ${file.startTrimMs} + ${file.endTrimMs} ms out of range")
        hasConflictingFacts(definition, file) -> Checked.Bad("bank $id: ${file.file} with two sets of facts")
        else -> Checked.Good(definition)
    }

private fun hasConflictingFacts(definition: BankDefinition, reference: SampleClip): Boolean {
    for (pad in definition.pads) {
        for (b in listOf(pad.loud, pad.medium, pad.soft)) {
            if (b.file == reference.file && !sameFacts(reference, b)) return true
        }
    }
    return false
}

private class ClipFormat(val sampleRate: Int, val bits: Int, val channels: Int, val frames: Int)

/** The layer at [name] of a pad sounding [padMidi]; Missing when it is left out or breaks a rule. */
private fun Json.Obj.layer(name: String, padMidi: Int): SavedValue<SampleClip> =
    (fields[name] as? Json.Obj)?.let { sample(it, padMidi) } ?: Missing

/** A layer of a pad sounding [padMidi]: its clip when its note, format and gain hold, else Missing. */
private fun sample(layer: Json.Obj, padMidi: Int): SavedValue<SampleClip> {
    val recordedMidi = layer.int("recordedMidi").valid { it in 0..MIDI_MAX }
    val clip =
        when {
            recordedMidi !is Present -> Missing
            layer.int("shift") != Present(shiftSemitones(soundingMidi = padMidi, recordedMidi = recordedMidi.value)) -> Missing
            layer.string("format") != Present(FORMAT_PCM) -> Missing
            else -> buildSampleClip(layer, recordedMidi.value)
        }
    return clip.valid { isGain(layerGain(it)) }
}

/** A gain, the calibrated one or a layer's with its gainDb: finite and above zero. */
private fun isGain(gain: Float): Boolean = gain.isFinite() && gain > 0f

private fun buildSampleClip(layer: Json.Obj, recordedMidi: Int): SavedValue<SampleClip> {
    val file = layer.string("file").valid { it.isNotEmpty() }
    val gain = layer.number("gain").map { it.toFloat() }.valid { isGain(it) }
    val format = readClipFormat(layer)
    val startTrimMs = layer.number("startTrimMs")
    val endTrimMs = layer.number("endTrimMs")
    val gainDb = layer.number("gainDb").map { it.toFloat() }.valid { it.isFinite() }
    return when {
        file !is Present -> Missing
        gain !is Present -> Missing
        format !is Present -> Missing
        startTrimMs !is Present -> Missing
        endTrimMs !is Present -> Missing
        gainDb !is Present -> Missing
        else ->
            Present(
                SampleClip(
                    file = file.value,
                    recordedMidi = recordedMidi,
                    gain = gain.value,
                    sampleRate = format.value.sampleRate,
                    bits = format.value.bits,
                    channels = format.value.channels,
                    frames = format.value.frames,
                    startTrimMs = startTrimMs.value,
                    endTrimMs = endTrimMs.value,
                    gainDb = gainDb.value,
                ),
            )
    }
}

private fun readClipFormat(layer: Json.Obj): SavedValue<ClipFormat> {
    val sampleRate = positiveInt(layer, "sampleRate")
    val bits = layer.int("bits").valid { it in BITS_CHOICES }
    val channels = layer.int("channels").valid { it in CHANNEL_CHOICES }
    val frames = positiveInt(layer, "frames")
    return when {
        sampleRate !is Present -> Missing
        bits !is Present -> Missing
        channels !is Present -> Missing
        frames !is Present -> Missing
        else -> Present(ClipFormat(sampleRate.value, bits.value, channels.value, frames.value))
    }
}

private fun positiveInt(layer: Json.Obj, key: String): SavedValue<Int> = layer.int(key).valid { it > 0 }

private fun sameFacts(a: SampleClip, b: SampleClip): Boolean =
    a.recordedMidi == b.recordedMidi &&
        a.sampleRate == b.sampleRate &&
        a.bits == b.bits &&
        a.channels == b.channels &&
        a.frames == b.frames &&
        a.startTrimMs == b.startTrimMs &&
        a.endTrimMs == b.endTrimMs

/** The value when [holds] takes it; Missing when it does not. */
private inline fun <T> SavedValue<T>.valid(holds: (T) -> Boolean): SavedValue<T> =
    if (this is Present && holds(this.value)) this else Missing

private fun Json.Obj.string(key: String): SavedValue<String> = (fields[key] as? Json.Str)?.let { Present(it.value) } ?: Missing

private fun Json.Obj.bool(key: String): SavedValue<Boolean> = (fields[key] as? Json.Bool)?.let { Present(it.value) } ?: Missing

private fun Json.Obj.array(key: String): SavedValue<List<Json>> = (fields[key] as? Json.Arr)?.let { Present(it.items) } ?: Missing

/** A finite number. */
private fun Json.Obj.number(key: String): SavedValue<Double> =
    ((fields[key] as? Json.Num)?.let { Present(it.value) } ?: Missing).valid { it.isFinite() }

/** A whole number that fits an Int: no fraction and no value past its range. */
private fun Json.Obj.int(key: String): SavedValue<Int> =
    number(key).valid { it >= Int.MIN_VALUE && it <= Int.MAX_VALUE && it.toInt().toDouble() == it }.map { it.toInt() }
