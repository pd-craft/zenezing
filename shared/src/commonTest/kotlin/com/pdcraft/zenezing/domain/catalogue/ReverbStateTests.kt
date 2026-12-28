package com.pdcraft.zenezing.domain.catalogue

import kotlin.test.Test
import kotlin.test.assertEquals

@Suppress("FunctionName")
class ReverbStateTests {
    private val rows = ParameterCatalogue.rows

    @Test
    fun Reverb_EffectTestSelectsMixAndShimmer() {
        val mix = ParameterCatalogue.idOf(rows, "reverb.mix").index
        val shimmer = ParameterCatalogue.idOf(rows, "shimmer.amount").index
        // Mix is the only main row of the card and the only row with an off value: it alone switches the effect.
        assertEquals(listOf(mix), EffectTestRows.select(rows, setOf(Effect.Reverb)).map { it.index })
        // Shimmer sounds only inside the Reverb: its effect test also turns the Reverb on.
        assertEquals(setOf(mix, shimmer), EffectTestRows.select(rows, setOf(Effect.Shimmer)).map { it.index }.toSet())
    }
}
