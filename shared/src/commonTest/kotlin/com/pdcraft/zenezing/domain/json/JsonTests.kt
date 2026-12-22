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
}
