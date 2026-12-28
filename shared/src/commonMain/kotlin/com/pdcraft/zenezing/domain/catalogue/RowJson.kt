package com.pdcraft.zenezing.domain.catalogue

import com.pdcraft.zenezing.domain.json.Json
import com.pdcraft.zenezing.domain.json.JsonObjectReader
import com.pdcraft.zenezing.domain.json.SavedValue
import com.pdcraft.zenezing.domain.json.map

// A row's value as the state file holds it (StateFileCodec): a Choice row's option by its wire key, never its index; else a number.

fun ParameterRow.toJson(value: Float): Json =
    if (unit == ParameterUnit.Choice) Json.Str(choices[clamp(value).toInt()].wireKey) else Json.Num(value.toDouble())

/** The row's value in [saved], clamped. */
fun ParameterRow.readFrom(saved: JsonObjectReader): SavedValue<Float> =
    if (unit == ParameterUnit.Choice) {
        saved.choice(key, choices).map { choices.indexOf(it).toFloat() }
    } else {
        saved.number(key).map { value -> clamp(value).also { if (it != value) saved.difference(key, "out of range") } }
    }
