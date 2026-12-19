package com.dpcraft.zenezing.domain.catalogue

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@Suppress("FunctionName")
class ReverbStateTests {
    private val rows = ParameterCatalogue.rows

    @Test
    fun Catalogue_LatchRowsAreNotSaved() {
        for (row in rows) if (row.latch) assertFalse(row.persist, "${row.key}: a latch is never saved")
        assertTrue(rows[ParameterCatalogue.find(rows, "reverb.freeze")!!.index].latch)
    }

    @Test
    fun Reverb_EffectTestSelectsMixAndShimmer() {
        val mix = ParameterCatalogue.find(rows, "reverb.mix")!!.index
        val shimmer = ParameterCatalogue.find(rows, "shimmer.amount")!!.index
        // Mix is the only main row of the card and the only row with an off value: it alone switches the effect.
        assertEquals(listOf(mix), EffectTestRows.select(rows, Effect.Reverb).map { it.index })
        // Shimmer sounds only inside the Reverb: its effect test also turns the Reverb on.
        assertEquals(setOf(mix, shimmer), EffectTestRows.select(rows, Effect.Shimmer).map { it.index }.toSet())
    }
}
