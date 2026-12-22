package com.pdcraft.zenezing.domain.catalogue

import com.pdcraft.zenezing.domain.json.Json
import com.pdcraft.zenezing.domain.json.JsonObjectReader

// A row's value as the state file holds it (StateFileCodec): a Choice row's option by its wire key, never its index; else a number.

fun ParameterRow.toJson(value: Float): Json =
    if (unit == ParameterUnit.Choice) Json.Str(choices[clamp(value).toInt()].wireKey) else Json.Num(value.toDouble())

/** The row's value in [saved], clamped; null = its default. */
fun ParameterRow.readFrom(saved: JsonObjectReader): Float? =
    if (unit == ParameterUnit.Choice) {
        saved.choice(key, choices)?.let { choices.indexOf(it).toFloat() }
    } else {
        saved.number(key)?.let { value -> clamp(value).also { if (it != value) saved.difference(key, "out of range") } }
    }
