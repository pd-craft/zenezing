package com.pdcraft.zenezing.domain.presets

import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.json.Json
import com.pdcraft.zenezing.domain.json.JsonObjectReader
import com.pdcraft.zenezing.domain.json.JsonParse
import com.pdcraft.zenezing.domain.json.JsonProblem
import com.pdcraft.zenezing.domain.json.SavedValue
import com.pdcraft.zenezing.domain.json.parseJson
import com.pdcraft.zenezing.domain.json.writeJson
import kotlin.test.assertIs

/** What the codec reads from [json], a state file's `presets` object; what it finds wrong goes into [problems]. */
internal fun savedSounds(json: String, problems: MutableList<JsonProblem> = ArrayList()): SavedPresets {
    val root = assertIs<Json.Obj>(assertIs<JsonParse.Parsed>(parseJson(json)).value)
    return PresetCodec.decode(JsonObjectReader(root.fields, "", problems), ParameterCatalogue.rows)
}

/** The Sound "p" on bank "b" with [fields] (JSON members, each after a comma). */
internal fun soundWith(fields: String, problems: MutableList<JsonProblem> = ArrayList()): PresetDocument =
    savedSounds("""{"presets":[{"id":"p","bank":"b"$fields}]}""", problems).presets.single()

/** The text the codec writes for [sounds]. */
internal fun soundsText(vararg sounds: PresetDocument): String =
    writeJson(PresetCodec.encode(SavedPresets(SavedValue.Missing, sounds.asList()), ParameterCatalogue.rows))

/** A library of [sound] alone, playing. */
internal fun libraryOf(sound: PresetDocument): PresetLibrary = PresetLibrary(sound.id, listOf(sound))
