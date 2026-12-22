package com.pdcraft.zenezing.domain.statefile

import com.pdcraft.zenezing.domain.catalogue.ParameterRow
import com.pdcraft.zenezing.domain.catalogue.RowSaved
import com.pdcraft.zenezing.domain.catalogue.readFrom
import com.pdcraft.zenezing.domain.catalogue.toJson
import com.pdcraft.zenezing.domain.json.Json
import com.pdcraft.zenezing.domain.json.JsonObjectReader
import com.pdcraft.zenezing.domain.json.JsonParse
import com.pdcraft.zenezing.domain.json.JsonProblem
import com.pdcraft.zenezing.domain.json.parseJson
import com.pdcraft.zenezing.domain.json.writeJson
import com.pdcraft.zenezing.domain.presets.PresetCodec
import com.pdcraft.zenezing.domain.presets.PresetLibrary
import com.pdcraft.zenezing.domain.presets.mergeSaved
import com.pdcraft.zenezing.domain.presets.savedPresets
import com.pdcraft.zenezing.domain.settings.Settings
import com.pdcraft.zenezing.domain.settings.SettingsCodec

/*
 * State file (`zenezing-state.json`, version 2): everything the app saves, nothing live. The app's private file, Settings' Export state
 * and Import state, and the `state` start extra (the file as standard base64) all hold this one text. This comment is the format's one
 * definition. UTF-8 JSON, written without a BOM and read with or without one; key order is free at every level.
 *
 * {
 *   "format": "zenezing-state",       must equal FORMAT_NAME
 *   "version": 2,                     one number for the whole file; 1 was an older export that nothing reads any more
 *   "settings": { "<key>": … },       the settings that differ from their default (keys and values: SettingsCodec)
 *   "phoneRows": { "<row key>": … },  the RowSaved.Phone rows that differ from their default, by catalogue key
 *   "presets": { … }                  the playing Sound's id and the Sounds that differ from their factory Sound (PresetCodec)
 * }
 *
 * Reading (JsonProblem names what is found):
 * - a difference, what a build of another age may write (a missing or unknown key, an unknown choice, a number out of range, a row saved
 *   elsewhere), reads as the default, clamped or ignored, in every file;
 * - damage, what no build writes (a null, another type, a number that is not finite, a Sound without its own id or bank): the private
 *   file loses that item only, so the app always starts; an import is refused whole, as the current state is good;
 * - refused whole in both: more than MAX_FILE_BYTES, no valid UTF-8 or JSON object, another format or version;
 * - refused as an import only: a state that takes more than MAX_FILE_BYTES once its left-out values are written.
 *
 * Rules for later changes:
 * - a saved key (a setting's, a row's, a choice's wire key) is never renamed or reused;
 * - a changed meaning or unit takes a new key;
 * - a new sound row's default leaves the sound unchanged, for saved Sounds lack the row;
 * - anything else raises VERSION and adds a migration from the version before.
 */

/** Everything the app saves: the phone settings, every RowSaved.Phone row's value by row key, and the whole preset library. */
data class StateFile(val settings: Settings, val phoneRows: Map<String, Float>, val library: PresetLibrary)

/** What [StateFileCodec] found: a valid state and what was wrong on the way, a newer app's file, or why the text is refused. */
sealed interface StateFileDecode {
    data class Valid(val file: StateFile, val problems: List<JsonProblem>) : StateFileDecode

    data class Newer(val version: Int) : StateFileDecode

    data class Refused(val reason: String) : StateFileDecode
}

/** Pure JSON codec of the state file; the bundled factory library fills in the Sounds the text leaves out. */
object StateFileCodec {
    const val FORMAT_NAME = "zenezing-state"
    const val VERSION = 2

    /** The private file's name and the export's suggested one. */
    const val FILE_NAME = "zenezing-state.json"

    const val MAX_FILE_BYTES = 512 * 1024

    private const val BOM = "\uFEFF"
    private const val KEY_FORMAT = "format"
    private const val KEY_VERSION = "version"
    private const val KEY_SETTINGS = "settings"
    private const val KEY_PHONE_ROWS = "phoneRows"
    private const val KEY_PRESETS = "presets"

    /** What a start without a file gets. */
    fun defaults(catalogueRows: List<ParameterRow>, factory: PresetLibrary): StateFile =
        StateFile(Settings(), catalogueRows.filter { it.saved == RowSaved.Phone }.associate { it.key to it.default }, factory)

    /** [file] as compact JSON; a file larger than [MAX_FILE_BYTES] would not be read back, so the caller refuses to write it. */
    fun encode(file: StateFile, catalogueRows: List<ParameterRow>, factory: PresetLibrary): ByteArray {
        val root = LinkedHashMap<String, Json>()
        root[KEY_FORMAT] = Json.Str(FORMAT_NAME)
        root[KEY_VERSION] = Json.Num(VERSION.toDouble())
        root[KEY_SETTINGS] = SettingsCodec.encode(file.settings)
        root[KEY_PHONE_ROWS] = encodePhoneRows(file.phoneRows, catalogueRows)
        root[KEY_PRESETS] = PresetCodec.encode(savedPresets(file.library, factory, catalogueRows), catalogueRows)
        return writeJson(Json.Obj(root)).encodeToByteArray()
    }

    /** [decode] for a file from outside the app: any damage refuses it, and so does a state too large to be saved. */
    fun decodeImport(bytes: ByteArray, catalogueRows: List<ParameterRow>, factory: PresetLibrary): StateFileDecode {
        val decoded = decode(bytes, catalogueRows, factory)
        if (decoded !is StateFileDecode.Valid) return decoded
        val damage = decoded.problems.firstOrNull { it.kind == JsonProblem.Kind.Damage }
        return when {
            damage != null -> StateFileDecode.Refused(damage.toString())
            // The writer fills in what the text leaves out: a short file of many Sounds would be applied and then never saved.
            encode(decoded.file, catalogueRows, factory).size > MAX_FILE_BYTES ->
                StateFileDecode.Refused("saved whole it exceeds $MAX_FILE_BYTES bytes")
            else -> decoded
        }
    }

    /** The private file's reading: what is damaged is dropped, the rest is kept. */
    fun decode(bytes: ByteArray, catalogueRows: List<ParameterRow>, factory: PresetLibrary): StateFileDecode {
        val text = if (bytes.size > MAX_FILE_BYTES) null else strictUtf8(bytes)
        return when {
            bytes.size > MAX_FILE_BYTES -> StateFileDecode.Refused("file exceeds $MAX_FILE_BYTES bytes")
            text == null -> StateFileDecode.Refused("not UTF-8")
            else ->
                when (val parsed = parseJson(text.removePrefix(BOM))) {
                    is JsonParse.Invalid -> StateFileDecode.Refused("not JSON: ${parsed.reason} at ${parsed.offset}")
                    is JsonParse.Parsed -> {
                        val root = parsed.value as? Json.Obj
                        if (root == null) StateFileDecode.Refused("not a JSON object") else decodeRoot(root, catalogueRows, factory)
                    }
                }
        }
    }

    // A lenient decode would turn a damaged name into another valid one.
    private fun strictUtf8(bytes: ByteArray): String? =
        try {
            bytes.decodeToString(throwOnInvalidSequence = true)
        } catch (_: CharacterCodingException) {
            null
        }

    private fun decodeRoot(root: Json.Obj, catalogueRows: List<ParameterRow>, factory: PresetLibrary): StateFileDecode {
        val number = (root.fields[KEY_VERSION] as? Json.Num)?.value
        val version = number?.toInt()?.takeIf { it >= 1 && it.toDouble() == number }
        return when {
            root.fields[KEY_FORMAT] != Json.Str(FORMAT_NAME) -> StateFileDecode.Refused("format is not $FORMAT_NAME")
            version == null -> StateFileDecode.Refused("missing or bad version")
            version > VERSION -> StateFileDecode.Newer(version)
            version < VERSION -> StateFileDecode.Refused("version $version is older than $VERSION")
            else -> decodeSections(root, catalogueRows, factory)
        }
    }

    private fun decodeSections(root: Json.Obj, catalogueRows: List<ParameterRow>, factory: PresetLibrary): StateFileDecode {
        val problems = ArrayList<JsonProblem>()
        val reader = JsonObjectReader(root.fields, "", problems)
        reader.noteOthersThan(listOf(KEY_FORMAT, KEY_VERSION, KEY_SETTINGS, KEY_PHONE_ROWS, KEY_PRESETS))
        val defaults = defaults(catalogueRows, factory)
        val settings = reader.child(KEY_SETTINGS, complete = false)?.let(SettingsCodec::decode)
        val phoneRows = reader.child(KEY_PHONE_ROWS, complete = false)?.let { decodePhoneRows(it, catalogueRows) }
        val saved = reader.child(KEY_PRESETS)?.let { PresetCodec.decode(it, catalogueRows) }
        val library = saved?.let { mergeSaved(it, factory) }
        if (saved?.activeId != null && saved.activeId != library?.activeId) reader.difference(KEY_PRESETS, "unknown active Sound")
        return StateFileDecode.Valid(
            StateFile(settings ?: defaults.settings, phoneRows ?: defaults.phoneRows, library ?: defaults.library),
            problems,
        )
    }

    private fun encodePhoneRows(values: Map<String, Float>, catalogueRows: List<ParameterRow>): Json.Obj {
        val out = LinkedHashMap<String, Json>()
        for (row in catalogueRows) {
            if (row.saved != RowSaved.Phone) continue
            values[row.key]?.takeIf { it != row.default }?.let { out[row.key] = row.toJson(it) }
        }
        return Json.Obj(out)
    }

    private fun decodePhoneRows(saved: JsonObjectReader, catalogueRows: List<ParameterRow>): Map<String, Float> {
        val phoneRows = catalogueRows.filter { it.saved == RowSaved.Phone }
        saved.noteOthersThan(phoneRows.map { it.key })
        return phoneRows.associate { it.key to (it.readFrom(saved) ?: it.default) }
    }
}

private const val MAX_LOGGED_PROBLEMS = 20

/** The log lines of [problems] found in [file]: the first [MAX_LOGGED_PROBLEMS], then how many more. */
fun problemLines(file: String, problems: List<JsonProblem>): List<String> {
    val lines = problems.take(MAX_LOGGED_PROBLEMS).map { "ZENEZING statefile: file=$file $it" }
    val more = problems.size - lines.size
    return if (more == 0) lines else lines + "ZENEZING statefile: file=$file $more more problems"
}
