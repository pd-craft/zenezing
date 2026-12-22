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
    val value = reader.value() ?: return reader.invalid()
    reader.skipSpace()
    return if (reader.at < text.length) {
        JsonParse.Invalid("text after the value", reader.at)
    } else {
        JsonParse.Parsed(value)
    }
}

private class JsonReader(private val text: String) {
    var at = 0
    private var depth = 0
    private var error = "bad value"

    fun invalid(): JsonParse = JsonParse.Invalid(error, at)

    fun skipSpace() {
        while (at < text.length && text[at] in " \t\r\n") at++
    }

    private fun fail(reason: String): Json? {
        error = reason
        return null
    }

    fun value(): Json? {
        skipSpace()
        if (at >= text.length) return fail("end of text")
        return when (text[at]) {
            '{' -> obj()
            '[' -> arr()
            '"' -> str()?.let { Json.Str(it) }
            't' -> word("true", Json.Bool(true))
            'f' -> word("false", Json.Bool(false))
            'n' -> word("null", Json.Null)
            else -> num()
        }
    }

    private fun word(word: String, value: Json): Json? {
        if (!text.startsWith(word, at)) return fail("bad literal")
        at += word.length
        return value
    }

    private fun consumeIf(expected: Char): Boolean {
        skipSpace()
        if (at >= text.length || text[at] != expected) return false
        at++
        return true
    }

    /** Null = error; false = comma (more items); true = closing delimiter. */
    private fun readDelimiter(closing: Char, container: String): Boolean? {
        skipSpace()
        var result: Boolean? = null
        if (at >= text.length) {
            error = "end of text in an $container"
        } else {
            when (text[at++]) {
                ',' -> result = false
                closing -> result = true
                else -> error = "expected ',' or '$closing'"
            }
        }
        return result
    }

    private fun obj(): Json? {
        if (depth >= MAX_DEPTH) return fail("nesting too deep")
        depth++
        at++
        val fields = LinkedHashMap<String, Json>()
        var valid = true
        var closed = consumeIf('}')
        while (!closed) {
            valid = readField(fields)
            val delimiter = if (valid) readDelimiter('}', "object") else null
            if (delimiter == null) {
                valid = false
                closed = true
            } else {
                closed = delimiter
            }
        }
        depth--
        return if (valid) Json.Obj(fields) else null
    }

    private fun readField(fields: MutableMap<String, Json>): Boolean {
        skipSpace()
        val key =
            if (at < text.length && text[at] == '"') {
                str()
            } else {
                error = "expected a key"
                null
            }
        val fieldValue =
            when {
                key == null -> null
                !consumeIf(':') -> fail("expected ':'")
                key in fields -> fail("duplicate key $key")
                else -> value()
            }
        return if (key != null && fieldValue != null) {
            fields[key] = fieldValue
            true
        } else {
            false
        }
    }

    private fun arr(): Json? {
        if (depth >= MAX_DEPTH) return fail("nesting too deep")
        depth++
        at++
        val items = ArrayList<Json>()
        var valid = true
        var closed = consumeIf(']')
        while (!closed) {
            val item = value()
            val delimiter = if (item != null) readDelimiter(']', "array") else null
            if (item == null || delimiter == null) {
                valid = false
                closed = true
            } else {
                items.add(item)
                closed = delimiter
            }
        }
        depth--
        return if (valid) Json.Arr(items) else null
    }

    private fun str(): String? {
        at++
        val out = StringBuilder()
        while (at < text.length) {
            val c = text[at++]
            if (c == '"') return out.toString()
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
        error = "bad string"
        return null
    }

    private fun appendEscape(out: StringBuilder): Boolean {
        if (at >= text.length) return false
        val e = text[at++]
        return if (e == 'u') {
            appendUnicodeEscape(out)
        } else {
            val decoded =
                when (e) {
                    '"', '\\', '/' -> e
                    'b' -> '\b'
                    'f' -> '\u000C'
                    'n' -> '\n'
                    'r' -> '\r'
                    't' -> '\t'
                    else -> null
                }
            if (decoded != null) out.append(decoded)
            decoded != null
        }
    }

    private fun appendUnicodeEscape(out: StringBuilder): Boolean {
        val hex = text.substring(at, minOf(at + HEX_DIGITS, text.length))
        // Checked by character: toInt also takes a sign and other scripts' digits.
        if (hex.length < HEX_DIGITS || !hex.all { it in HEX_CHARS }) return false
        out.append(hex.toInt(HEX_RADIX).toChar())
        at += HEX_DIGITS
        return true
    }

    private fun num(): Json? {
        val start = at
        if (at < text.length && text[at] == '-') at++
        while (at < text.length && (text[at].isDigit() || text[at] in ".eE+-")) at++
        // The grammar's own number rule is stricter (no leading zeros, a digit on both sides of '.'); Double's parse
        // accepts a superset of it, which is harmless for a file our own tool writes. A number beyond Double's range (1e999) stays
        // in the tree as an infinity: the reader of the value refuses it, and the rest of the file is kept.
        val value = text.substring(start, at).toDoubleOrNull()?.takeIf { text[start] != '+' }
        return if (value == null) fail("bad number") else Json.Num(value)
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
