package com.pdcraft.zenezing.domain.json

import com.pdcraft.zenezing.domain.json.SavedValue.Missing
import com.pdcraft.zenezing.domain.json.SavedValue.Present
import com.pdcraft.zenezing.domain.wire.WireKeyed
import kotlin.math.truncate

/** What a reader found wrong at [path] of a saved text; the reader goes on with the rest. */
data class JsonProblem(val path: String, val kind: Kind, val what: String) {
    enum class Kind {
        /** A value its writer always writes is not there (a shorter hand-written file, a build of another age): it reads as its default. */
        LeftOut,

        /** What a build of another age may write: it reads as the default, clamped or ignored. */
        Difference,

        /** What no build writes: the item is dropped. */
        Damage,
    }

    override fun toString(): String = "$kind at $path: $what"
}

/**
 * Reads the members of one object of a saved text, typed. Each problem goes into [problems], which the readers of one text share. A null,
 * another type, a number that is not finite and, where a whole number is due, a fraction are damage; range checks are the caller's.
 * [complete]: the writer writes every member, so a missing one is noted.
 */
@Suppress("TooManyFunctions") // One short reader per kind of member.
class JsonObjectReader(
    private val fields: Map<String, Json>,
    private val path: String,
    private val problems: MutableList<JsonProblem>,
    private val complete: Boolean = true,
) {
    fun has(key: String): Boolean = key in fields

    fun isNumber(key: String): Boolean = fields[key] is Json.Num

    fun text(key: String): SavedValue<String> = read(key, "a text") { if (it is Json.Str) Present(it.value) else Missing }

    /** The text at [key] without which the whole object is no use: a missing or blank one is damage. */
    fun requiredText(key: String): SavedValue<String> {
        val text = if (has(key)) text(key) else Present("")
        val isBlank = text is Present && text.value.isBlank()
        if (isBlank) damage(key, "missing or blank")
        return if (isBlank) Missing else text
    }

    fun switch(key: String): SavedValue<Boolean> = read(key, "true or false") { if (it is Json.Bool) Present(it.value) else Missing }

    /** A number beyond Float's range reads as the range's end, for the caller to clamp; -0 as 0, which boxed values tell apart. */
    fun number(key: String): SavedValue<Float> =
        read(key, "a finite number") { json ->
            finite(json).map { it.coerceIn(-Float.MAX_VALUE.toDouble(), Float.MAX_VALUE.toDouble()).toFloat() + 0f }
        }

    /** A number beyond Int's range reads as the range's end, for the caller to clamp. */
    fun whole(key: String): SavedValue<Int> =
        read(key, "a whole number") { json ->
            val number = finite(json)
            if (number is Present && number.value == truncate(number.value)) Present(number.value.toInt()) else Missing
        }

    fun <E : WireKeyed> choice(key: String, entries: List<E>): SavedValue<E> =
        when (val wireKey = text(key)) {
            Missing -> Missing
            is Present ->
                entries.firstOrNull { it.wireKey == wireKey.value }?.let { Present(it) }
                    ?: Missing.also { difference(key, "unknown choice") }
        }

    /** The object at [key]; one left out or damaged reads as an empty one, whose missing members are not noted. */
    fun child(key: String, complete: Boolean = true): JsonObjectReader =
        when (val members = read(key, "an object") { if (it is Json.Obj) Present(it.fields) else Missing }) {
            Missing -> JsonObjectReader(emptyMap(), at(key), problems, complete = false)
            is Present -> JsonObjectReader(members.value, at(key), problems, complete)
        }

    /** The objects of the list at [key]; an item that is no object is damage and left out. */
    fun children(key: String): List<JsonObjectReader> =
        items(key).orDefault(emptyList()).mapIndexedNotNull { i, item ->
            if (item is Json.Obj) {
                JsonObjectReader(item.fields, "${at(key)}[$i]", problems)
            } else {
                note("$key[$i]", JsonProblem.Kind.Damage, "not an object")
                null
            }
        }

    /** The texts of the list at [key]; an item that is no text is damage and left out. */
    fun texts(key: String): SavedValue<List<String>> =
        items(key).map { items ->
            items.forEachIndexed { i, item -> if (item !is Json.Str) note("$key[$i]", JsonProblem.Kind.Damage, "not a text") }
            items.filterIsInstance<Json.Str>().map { it.value }
        }

    /** Notes every member this build has no use for. */
    fun noteOthersThan(known: Collection<String>) {
        for (key in fields.keys) if (key !in known) difference(key, "unknown key")
    }

    fun difference(key: String, what: String) = note(key, JsonProblem.Kind.Difference, what)

    fun damage(key: String, what: String) = note(key, JsonProblem.Kind.Damage, what)

    private fun items(key: String): SavedValue<List<Json>> =
        read(key, "a list") { if (it is Json.Arr) Present(it.items) else Missing }

    /** The member at [key] as [convert] takes it: Missing from it = not [wanted]. */
    private fun <T> read(key: String, wanted: String, convert: (Json) -> SavedValue<T>): SavedValue<T> {
        val json = fields[key]
        val value = if (json == null) Missing else convert(json)
        when {
            json == null -> if (complete) note(key, JsonProblem.Kind.LeftOut, "left out")
            value == Missing -> note(key, JsonProblem.Kind.Damage, "not $wanted")
        }
        return value
    }

    // Explicit: a range check or coerceIn lets NaN through.
    private fun finite(json: Json): SavedValue<Double> = if (json is Json.Num && json.value.isFinite()) Present(json.value) else Missing

    private fun note(key: String, kind: JsonProblem.Kind, what: String) {
        problems.add(JsonProblem(at(key), kind, what))
    }

    private fun at(key: String): String = if (path.isEmpty()) key else "$path.$key"
}
