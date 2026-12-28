package com.pdcraft.zenezing.domain.json

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

@Suppress("FunctionName")
class JsonTests {
    // A sign or another script's digit would read a damaged text as a different valid one.
    @Test
    fun UnicodeEscape_TakesFourHexDigitsOnly() {
        assertEquals(JsonParse.Parsed(Json.Str("\u00e9\u00E9")), parseJson(""""\u00e9\u00E9""""))
        for (bad in listOf("+123", "-001", "00g0", "\u0661\u0661\u0661\u0661", "12")) {
            assertIs<JsonParse.Invalid>(parseJson(""""\u$bad""""), bad)
        }
    }

    // The state file's and the manifest's refusals show the reason and the place.
    @Test
    fun BrokenText_NamesTheFirstFaultAndItsPlace() {
        val deep = "[".repeat(65)
        val cases =
            mapOf(
                "" to JsonParse.Invalid("end of text", 0),
                "[1, " to JsonParse.Invalid("end of text", 4),
                "[1" to JsonParse.Invalid("end of text in an array", 2),
                """{"a":1 """ to JsonParse.Invalid("end of text in an object", 7),
                "[1 2]" to JsonParse.Invalid("expected ',' or ']'", 4),
                """{"a":1]""" to JsonParse.Invalid("expected ',' or '}'", 7),
                "{" to JsonParse.Invalid("expected a key", 1),
                """{"a":1,}""" to JsonParse.Invalid("expected a key", 7),
                """{"a" 1}""" to JsonParse.Invalid("expected ':'", 5),
                """{"a":1,"a":2}""" to JsonParse.Invalid("duplicate key a", 11),
                """{"a""" to JsonParse.Invalid("bad string", 3),
                """["\q"]""" to JsonParse.Invalid("bad string", 4),
                """["${'\n'}"]""" to JsonParse.Invalid("bad string", 3),
                "[nul]" to JsonParse.Invalid("bad literal", 1),
                "[+1]" to JsonParse.Invalid("bad number", 3),
                "[x]" to JsonParse.Invalid("bad number", 1),
                """[{"a":[1.2.3]}]""" to JsonParse.Invalid("bad number", 12),
                "1 2" to JsonParse.Invalid("text after the value", 2),
                deep to JsonParse.Invalid("nesting too deep", 64),
            )
        for ((text, invalid) in cases) assertEquals(invalid, parseJson(text), text)
    }

    @Test
    fun EveryKindOfValue_IsRead_WithSpaceBetween() {
        val expected =
            Json.Obj(
                mapOf(
                    "a" to Json.Arr(listOf(Json.Num(-1.5), Json.Num(Double.POSITIVE_INFINITY))),
                    "w" to Json.Arr(listOf(Json.Bool(true), Json.Bool(false), Json.Null)),
                    "" to Json.Str(listOf('"', '\\', '/', '\b', '\u000C', '\n', '\r', '\t').joinToString("")),
                    "o" to Json.Obj(emptyMap()),
                    "l" to Json.Arr(emptyList()),
                ),
            )
        val text = """ { "a" : [ -1.5 , 1e999 ] ,"w":[true,false , null], "":"\"\\\/\b\f\n\r\t","o":{ },"l":[ ]} """
        assertEquals(JsonParse.Parsed(expected), parseJson(text))
        assertIs<JsonParse.Parsed>(parseJson("[".repeat(64) + "]".repeat(64)))
    }
}
