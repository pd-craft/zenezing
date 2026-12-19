package com.pdcraft.zenezing.domain.statefile

import com.pdcraft.zenezing.domain.catalogue.ParameterRow
import com.pdcraft.zenezing.domain.json.Json
import com.pdcraft.zenezing.domain.json.JsonParse
import com.pdcraft.zenezing.domain.json.parseJson
import com.pdcraft.zenezing.domain.json.writeJson
import com.pdcraft.zenezing.domain.presets.PresetCodec
import com.pdcraft.zenezing.domain.presets.PresetDecodeResult
import com.pdcraft.zenezing.domain.presets.PresetLibrary
import com.pdcraft.zenezing.domain.settings.SettingsCodec
import com.pdcraft.zenezing.domain.settings.SettingsDecode
import com.pdcraft.zenezing.domain.settings.StoredSettings

/*
 * State file (`zenezing-state.json`, version 1): the persisted state, nothing live. Written by Settings' Export state and by the take
 * tool's state files; read by Settings' Import state and by the `state` start extra (the file as standard base64). This comment is
 * the format's one definition. UTF-8 JSON without BOM; key order is free at every level.
 *
 * {
 *   "format": "zenezing-state",    must equal FORMAT_NAME, else refused
 *   "version": 1,                  whole number; missing, below 1 or newer than VERSION: refused
 *   "settings": { "<key>": … },    SettingsCodec's keys and values (JSON numbers for its Int and Float keys); a missing key reads as
 *                                  its default, an unknown key is skipped; a schema_version newer than SettingsCodec's: refused.
 *                                  The writer writes every key.
 *   "presets": { … }               the preset library object exactly as `presets.v1.json` holds it (PresetCodec's format, unknown
 *                                  keys kept); invalid, or a schemaVersion newer than PresetLibrary.CURRENT_SCHEMA_VERSION: refused
 * }
 *
 * A refused file changes nothing. Unknown top-level keys are skipped.
 */

/** The content of a state file: the phone settings with their two output rows, and the preset library. */
data class StateFile(val settings: StoredSettings, val library: PresetLibrary)

/** What [StateFileCodec.decode] found: the content, or why the file is refused (one short line). */
sealed interface StateFileDecode {
    data class Valid(val file: StateFile) : StateFileDecode

    data class Refused(val reason: String) : StateFileDecode
}

/** Pure JSON codec of the state file. */
object StateFileCodec {
    const val FORMAT_NAME = "zenezing-state"
    const val VERSION = 1

    /** The export's suggested file name. */
    const val FILE_NAME = "zenezing-state.json"

    // The library's own limit plus room for the header and the settings section.
    private const val SETTINGS_ROOM_BYTES = 16 * 1024
    const val MAX_FILE_BYTES = PresetLibrary.MAX_FILE_BYTES + SETTINGS_ROOM_BYTES

    private const val KEY_FORMAT = "format"
    private const val KEY_VERSION = "version"
    private const val KEY_SETTINGS = "settings"
    private const val KEY_PRESETS = "presets"

    /** [file] as compact JSON: the header, every settings key, the library as PresetCodec writes it. */
    fun encode(file: StateFile): String {
        val settings = LinkedHashMap<String, Json>()
        for ((key, value) in SettingsCodec.encode(file.settings)) {
            settings[key] =
                when (value) {
                    is Int -> Json.Num(value.toDouble())
                    is Float -> Json.Num(value.toDouble())
                    is Boolean -> Json.Bool(value)
                    is String -> Json.Str(value)
                    else -> error("settings key $key has an unwritable value type")
                }
        }
        val root = LinkedHashMap<String, Json>()
        root[KEY_FORMAT] = Json.Str(FORMAT_NAME)
        root[KEY_VERSION] = Json.Num(VERSION.toDouble())
        root[KEY_SETTINGS] = Json.Obj(settings)
        root[KEY_PRESETS] = PresetCodec.encodeLibraryJson(file.library)
        return writeJson(Json.Obj(root))
    }

    /** Decodes [text]; the preset rows are clamped to [catalogueRows] as on a library load. */
    fun decode(text: String, catalogueRows: List<ParameterRow>): StateFileDecode {
        if (text.encodeToByteArray().size > MAX_FILE_BYTES) return StateFileDecode.Refused("file exceeds $MAX_FILE_BYTES bytes")
        return when (val parsed = parseJson(text)) {
            is JsonParse.Invalid -> StateFileDecode.Refused("not JSON: ${parsed.reason} at ${parsed.offset}")
            is JsonParse.Parsed -> {
                val root = parsed.value as? Json.Obj
                if (root == null) StateFileDecode.Refused("not a JSON object") else decodeRoot(root, catalogueRows)
            }
        }
    }

    private fun decodeRoot(root: Json.Obj, catalogueRows: List<ParameterRow>): StateFileDecode {
        val version = (root.fields[KEY_VERSION] as? Json.Num)?.value
        val settingsObj = root.fields[KEY_SETTINGS] as? Json.Obj
        val presetsObj = root.fields[KEY_PRESETS] as? Json.Obj
        return when {
            (root.fields[KEY_FORMAT] as? Json.Str)?.value != FORMAT_NAME -> StateFileDecode.Refused("format is not $FORMAT_NAME")
            version == null || version < 1 || version != version.toInt().toDouble() -> StateFileDecode.Refused("missing or bad version")
            version > VERSION -> StateFileDecode.Refused("version ${version.toInt()} is newer than $VERSION")
            settingsObj == null -> StateFileDecode.Refused("settings object missing")
            presetsObj == null -> StateFileDecode.Refused("presets object missing")
            else -> decodeSections(settingsObj, presetsObj, catalogueRows)
        }
    }

    private fun decodeSections(settingsObj: Json.Obj, presetsObj: Json.Obj, catalogueRows: List<ParameterRow>): StateFileDecode {
        val settings =
            when (val decoded = SettingsCodec.decode(settingsValues(settingsObj))) {
                is SettingsDecode.Decoded -> decoded.stored
                is SettingsDecode.NewerVersion -> {
                    val reason = "settings schema_version ${decoded.version} is newer than ${SettingsCodec.SCHEMA_VERSION}"
                    return StateFileDecode.Refused(reason)
                }
            }
        return when (val library = PresetCodec.decodeLibraryJson(presetsObj, catalogueRows)) {
            is PresetDecodeResult.Invalid -> StateFileDecode.Refused("presets: ${library.reason}")
            is PresetDecodeResult.Valid ->
                if (library.library.readOnlyNewerSchema) {
                    StateFileDecode.Refused(
                        "presets schemaVersion ${library.library.schemaVersion} is newer than ${PresetLibrary.CURRENT_SCHEMA_VERSION}",
                    )
                } else {
                    StateFileDecode.Valid(StateFile(settings, library.library))
                }
        }
    }

    // A null, array or object value is no settings value: it reads as missing.
    private fun settingsValues(obj: Json.Obj): Map<String, Any> {
        val out = HashMap<String, Any>(obj.fields.size)
        for ((key, value) in obj.fields) {
            when (value) {
                is Json.Num -> out[key] = value.value
                is Json.Bool -> out[key] = value.value
                is Json.Str -> out[key] = value.value
                is Json.Obj, is Json.Arr, Json.Null -> Unit
            }
        }
        return out
    }
}
