package com.pdcraft.zenezing.domain.json

import com.pdcraft.zenezing.domain.wire.WireKeyed
import com.pdcraft.zenezing.domain.wire.byWireKey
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
 * Reads the members of one object of a saved text, typed; null = use the default. Each problem goes into [problems], which the readers of
 * one text share. A null, another type, a number that is not finite and, where a whole number is due, a fraction are damage; range
 * checks are the caller's. [complete]: the writer writes every member, so a missing one is noted.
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

    fun text(key: String): String? = read(key, "a text") { (it as? Json.Str)?.value }

    /** The text at [key] without which the whole object is no use: a missing or blank one is damage. */
    fun requiredText(key: String): String? {
        val value = if (has(key)) text(key) else ""
        if (value?.isBlank() == true) damage(key, "missing or blank")
        return value?.takeIf { it.isNotBlank() }
    }

    fun switch(key: String): Boolean? = read(key, "true or false") { (it as? Json.Bool)?.value }

    /** A number beyond Float's range reads as the range's end, for the caller to clamp; -0 as 0, which boxed values tell apart. */
    fun number(key: String): Float? =
        read(key, "a finite number") { json ->
            finite(json)?.coerceIn(-Float.MAX_VALUE.toDouble(), Float.MAX_VALUE.toDouble())?.toFloat()?.plus(0f)
        }

    /** A number beyond Int's range reads as the range's end, for the caller to clamp. */
    fun whole(key: String): Int? = read(key, "a whole number") { json -> finite(json)?.takeIf { it == truncate(it) }?.toInt() }

    fun <E : WireKeyed> choice(key: String, entries: List<E>): E? {
        val wireKey = text(key) ?: return null
        val entry = entries.byWireKey(wireKey)
        if (entry == null) difference(key, "unknown choice")
        return entry
    }

    fun child(key: String, complete: Boolean = true): JsonObjectReader? =
        read(key, "an object") { it as? Json.Obj }?.let { JsonObjectReader(it.fields, at(key), problems, complete) }

    /** The objects of the list at [key]; an item that is no object is damage and left out. */
    fun children(key: String): List<JsonObjectReader> =
        items(key).orEmpty().mapIndexedNotNull { i, item ->
            if (item is Json.Obj) {
                JsonObjectReader(item.fields, "${at(key)}[$i]", problems)
            } else {
                note("$key[$i]", JsonProblem.Kind.Damage, "not an object")
                null
            }
        }

    /** The texts of the list at [key]; an item that is no text is damage and left out. */
    fun texts(key: String): List<String>? =
        items(key)?.mapIndexedNotNull { i, item ->
            if (item !is Json.Str) note("$key[$i]", JsonProblem.Kind.Damage, "not a text")
            (item as? Json.Str)?.value
        }

    /** Notes every member this build has no use for. */
    fun noteOthersThan(known: Collection<String>) {
        for (key in fields.keys) if (key !in known) difference(key, "unknown key")
    }

    fun difference(key: String, what: String) = note(key, JsonProblem.Kind.Difference, what)

    fun damage(key: String, what: String) = note(key, JsonProblem.Kind.Damage, what)

    private fun items(key: String): List<Json>? = read(key, "a list") { (it as? Json.Arr)?.items }

    private fun <T : Any> read(key: String, wanted: String, convert: (Json) -> T?): T? {
        val json = fields[key]
        val value = json?.let(convert)
        when {
            json == null -> if (complete) note(key, JsonProblem.Kind.LeftOut, "left out")
            value == null -> note(key, JsonProblem.Kind.Damage, "not $wanted")
        }
        return value
    }

    // Explicit: a range check or coerceIn lets NaN through.
    private fun finite(json: Json): Double? = (json as? Json.Num)?.value?.takeIf { it.isFinite() }

    private fun note(key: String, kind: JsonProblem.Kind, what: String) {
        problems.add(JsonProblem(at(key), kind, what))
    }

    private fun at(key: String): String = if (path.isEmpty()) key else "$path.$key"
}
