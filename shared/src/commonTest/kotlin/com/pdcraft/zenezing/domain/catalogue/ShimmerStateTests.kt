package com.pdcraft.zenezing.domain.catalogue

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@Suppress("FunctionName")
class ShimmerStateTests {
    @Test
    fun Shimmer_RowDefinition() {
        val rows = ParameterCatalogue.rows
        val id = ParameterCatalogue.find(rows, "shimmer.amount")!!.index
        val row = rows[id]
        assertEquals(ParameterUnit.Percent, row.unit)
        assertEquals(listOf(0f, 0f, 100f), listOf(row.default, row.min, row.max))
        assertEquals(ParameterScope.Master, row.scope)
        assertEquals(listOf(true, true, false), listOf(row.persist, row.modulatable, row.latch))
        assertEquals(Effect.Shimmer, row.effect)
        assertTrue(row.main)
        assertEquals(0f, row.neutral) // the off value
        assertEquals(30f, row.firstOn)
    }
}
