package com.pdcraft.zenezing.domain.wire

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@Suppress("FunctionName")
class WireKeyedTests {
    private enum class Choice(override val wireKey: String) : WireKeyed {
        First("first"),
        Second("second_one"),
    }

    @Test
    fun ByWireKey_FindsTheEntryElseNull() {
        for (choice in Choice.entries) assertEquals(choice, Choice.entries.byWireKey(choice.wireKey))
        for (key in listOf(null, "", "First", "neon")) assertNull(Choice.entries.byWireKey(key), key)
    }
}
