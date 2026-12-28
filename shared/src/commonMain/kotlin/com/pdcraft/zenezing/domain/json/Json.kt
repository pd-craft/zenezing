package com.pdcraft.zenezing.domain.json

// A pure-Kotlin RFC 8259 JSON reader and writer shared by the bank manifest and preset storage. No JSON library is pinned,
// and Android org.json is neither in commonMain nor usable in host tests; numbers are represented as Double. Cold paths only.

/** A parsed or constructed JSON value. */
sealed interface Json {
    data class Obj(val fields: Map<String, Json>) : Json

    data class Arr(val items: List<Json>) : Json

    data class Str(val value: String) : Json

    /** [value] may be infinite in a parsed tree (1e999): the consumer checks it. */
    data class Num(val value: Double) : Json

    data class Bool(val value: Boolean) : Json

    data object Null : Json
}

/** What [parseJson] found. */
sealed interface JsonParse {
    data class Parsed(val value: Json) : JsonParse

    data class Invalid(val reason: String, val offset: Int) : JsonParse
}

/** The one JSON value [text] holds, or where it breaks the grammar. */
fun parseJson(text: String): JsonParse {
    val reader = JsonReader(text)
    val parsed = reader.value()
    reader.skipSpace()
    return if (parsed is JsonParse.Parsed && reader.at < text.length) reader.fail("text after the value") else parsed
}

private class JsonReader(private val text: String) {
    var at = 0
    private var depth = 0

    /** The text breaks the grammar here; whoever gets this reads no further. */
    fun fail(reason: String): JsonParse = JsonParse.Invalid(reason, at)

    fun skipSpace() {
        while (at < text.length && text[at] in " \t\r\n") at++
    }

    fun value(): JsonParse {
        skipSpace()
        if (at >= text.length) return fail("end of text")
        return when (text[at]) {
            '{' -> obj()
            '[' -> arr()
            '"' -> str()
            't' -> word("true", Json.Bool(true))
            'f' -> word("false", Json.Bool(false))
            'n' -> word("null", Json.Null)
            else -> num()
        }
    }

    private fun word(word: String, value: Json): JsonParse {
        if (!text.startsWith(word, at)) return fail("bad literal")
        at += word.length
        return JsonParse.Parsed(value)
    }

    private fun consumeIf(expected: Char): Boolean {
        skipSpace()
        if (at >= text.length || text[at] != expected) return false
        at++
        return true
    }

    private fun obj(): JsonParse {
        val fields = LinkedHashMap<String, Json>()
        return container('}', "object", readMember = { field(fields) }, whole = { Json.Obj(fields) })
    }

    private fun arr(): JsonParse {
        val items = ArrayList<Json>()
        val item = { value().also { if (it is JsonParse.Parsed) items.add(it.value) } }
        return container(']', "array", readMember = item, whole = { Json.Arr(items) })
    }

    /** Reads members up to [closing]: [readMember] keeps each one, [whole] makes the container of them. */
    private fun container(closing: Char, name: String, readMember: () -> JsonParse, whole: () -> Json): JsonParse {
        if (depth >= MAX_DEPTH) return fail("nesting too deep")
        depth++
        at++
        val result = if (consumeIf(closing)) JsonParse.Parsed(whole()) else members(closing, name, readMember, whole)
        depth--
        return result
    }

    private tailrec fun members(closing: Char, name: String, readMember: () -> JsonParse, whole: () -> Json): JsonParse {
        val member = readMember()
        return when {
            member is JsonParse.Invalid -> member
            consumeIf(closing) -> JsonParse.Parsed(whole())
            consumeIf(',') -> members(closing, name, readMember, whole)
            at >= text.length -> fail("end of text in an $name")
            else -> {
                at++
                fail("expected ',' or '$closing'")
            }
        }
    }

    private fun field(fields: MutableMap<String, Json>): JsonParse {
        skipSpace()
        val key = StringBuilder()
        return when {
            at >= text.length || text[at] != '"' -> fail("expected a key")
            !appendText(key) -> fail("bad string")
            !consumeIf(':') -> fail("expected ':'")
            key.toString() in fields -> fail("duplicate key $key")
            else -> value().also { if (it is JsonParse.Parsed) fields[key.toString()] = it.value }
        }
    }

    private fun str(): JsonParse {
        val out = StringBuilder()
        return if (appendText(out)) JsonParse.Parsed(Json.Str(out.toString())) else fail("bad string")
    }

    /** Appends the text between the quotes that start here to [out]; false when it breaks the grammar. */
    private fun appendText(out: StringBuilder): Boolean {
        at++
        while (at < text.length) {
            val c = text[at++]
            if (c == '"') return true
            val ok =
                when {
                    c == '\\' -> appendEscape(out)
                    c < ' ' -> false
                    else -> {
                        out.append(c)
                        true
                    }
                }
            if (!ok) break
        }
        return false
    }

    private fun appendEscape(out: StringBuilder): Boolean {
        if (at >= text.length) return false
        var ok = true
        when (val e = text[at++]) {
            '"', '\\', '/' -> out.append(e)
            'b' -> out.append('\b')
            'f' -> out.append('\u000C')
            'n' -> out.append('\n')
            'r' -> out.append('\r')
            't' -> out.append('\t')
            'u' -> ok = appendUnicodeEscape(out)
            else -> ok = false
        }
        return ok
    }

    private fun appendUnicodeEscape(out: StringBuilder): Boolean {
        val hex = text.substring(at, minOf(at + HEX_DIGITS, text.length))
        // Checked by character: toInt also takes a sign and other scripts' digits.
        if (hex.length < HEX_DIGITS || !hex.all { it in HEX_CHARS }) return false
        out.append(hex.toInt(HEX_RADIX).toChar())
        at += HEX_DIGITS
        return true
    }

    private fun num(): JsonParse {
        val start = at
        if (at < text.length && text[at] == '-') at++
        while (at < text.length && (text[at].isDigit() || text[at] in ".eE+-")) at++
        // The grammar's own number rule is stricter (no leading zeros, a digit on both sides of '.'); Double's parse
        // accepts a superset of it, which is harmless for a file our own tool writes. A number beyond Double's range (1e999) stays
        // in the tree as an infinity: the reader of the value refuses it, and the rest of the file is kept.
        val value = text.substring(start, at).toDoubleOrNull()
        return if (value == null || text[start] == '+') fail("bad number") else JsonParse.Parsed(Json.Num(value))
    }

    private companion object {
        const val MAX_DEPTH = 64
        const val HEX_DIGITS = 4
        const val HEX_RADIX = 16
        const val HEX_CHARS = "0123456789abcdefABCDEF"
    }
}

/** Serialises [value] to compact RFC 8259 JSON; rejects non-finite numbers. */
fun writeJson(value: Json): String {
    val out = StringBuilder()
    appendJson(out, value)
    return out.toString()
}

private const val MAX_EXACT_INT_DOUBLE = 9_007_199_254_740_992.0
private const val HEX_PAD_WIDTH = 4
private const val HEX_RADIX_OUT = 16

private fun appendJson(out: StringBuilder, value: Json) {
    when (value) {
        is Json.Obj -> appendJsonObject(out, value)
        is Json.Arr -> appendJsonArray(out, value)
        is Json.Str -> appendJsonString(out, value.value)
        is Json.Num -> appendJsonNumber(out, value.value)
        is Json.Bool -> out.append(if (value.value) "true" else "false")
        Json.Null -> out.append("null")
    }
}

private fun appendJsonObject(out: StringBuilder, obj: Json.Obj) {
    out.append('{')
    var first = true
    for ((k, v) in obj.fields) {
        if (!first) out.append(',')
        first = false
        appendJsonString(out, k)
        out.append(':')
        appendJson(out, v)
    }
    out.append('}')
}

private fun appendJsonArray(out: StringBuilder, arr: Json.Arr) {
    out.append('[')
    for (i in arr.items.indices) {
        if (i > 0) out.append(',')
        appendJson(out, arr.items[i])
    }
    out.append(']')
}

private fun appendJsonNumber(out: StringBuilder, d: Double) {
    require(d.isFinite()) { "Cannot serialise non-finite JSON number: $d" }
    if (d >= -MAX_EXACT_INT_DOUBLE && d <= MAX_EXACT_INT_DOUBLE && d == d.toLong().toDouble()) {
        out.append(d.toLong())
    } else {
        out.append(d)
    }
}

private fun isLoneSurrogate(text: String, i: Int): Boolean =
    when {
        text[i].isHighSurrogate() -> i + 1 >= text.length || !text[i + 1].isLowSurrogate()
        text[i].isLowSurrogate() -> i == 0 || !text[i - 1].isHighSurrogate()
        else -> false
    }

private fun appendJsonString(out: StringBuilder, text: String) {
    out.append('"')
    for (i in text.indices) {
        val c = text[i]
        when (c) {
            '"' -> out.append("\\\"")
            '\\' -> out.append("\\\\")
            '\b' -> out.append("\\b")
            '\u000C' -> out.append("\\f")
            '\n' -> out.append("\\n")
            '\r' -> out.append("\\r")
            '\t' -> out.append("\\t")
            else ->
                // A lone surrogate has no UTF-8 form: escaped, it survives the file.
                if (c < ' ' || isLoneSurrogate(text, i)) {
                    out.append("\\u")
                    val hex = c.code.toString(HEX_RADIX_OUT)
                    repeat(HEX_PAD_WIDTH - hex.length) { out.append('0') }
                    out.append(hex)
                } else {
                    out.append(c)
                }
        }
    }
    out.append('"')
}
