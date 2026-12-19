package com.pdcraft.zenezing.domain.catalogue

/** Rows the debug effect-test start extra sets to their test value after the start state (never saved). Cold path. */
object EffectTestRows {
    /** Ids of [effect]'s main rows with an off value, or of all its rows with one when it has no main row (EQ); null = every effect. */
    // Shimmer also selects the Reverb's rows: it sounds only inside the Reverb, so Reverb against Shimmer measures the Shimmer's cost.
    fun select(rows: List<ParameterRow>, effect: Effect?): List<ParameterId> {
        val ids = ArrayList<ParameterId>()
        for (index in rows.indices) {
            val row = rows[index]
            val testRow = row.neutral != null && (row.main || rows.none { it.effect == row.effect && it.main })
            val selected = effect == null || row.effect == effect || (effect == Effect.Shimmer && row.effect == Effect.Reverb)
            if (testRow && selected) ids.add(ParameterId(index))
        }
        return ids
    }

    /** The row's maximum, or its minimum when the maximum is its off value (Filter Cutoff open = off). */
    fun testValue(row: ParameterRow): Float = if (row.neutral == row.max) row.min else row.max
}
