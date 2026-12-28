package com.pdcraft.zenezing.domain.catalogue

/** Rows the debug effect-test start extra sets to their test value after the start state (never saved). Cold path. */
object EffectTestRows {
    /** Ids of [effects]' main rows with an off value, or of all their rows with one when they have no main row (EQ). */
    // Shimmer also selects the Reverb's rows: it sounds only inside the Reverb, so Reverb against Shimmer measures the Shimmer's cost.
    fun select(rows: List<ParameterRow>, effects: Set<Effect>): List<ParameterId> {
        val ids = ArrayList<ParameterId>()
        for (index in rows.indices) {
            val row = rows[index]
            val testRow = row.switch is RowSwitch.OffAt && (row.main || rows.none { it.effect == row.effect && it.main })
            val selected = row.effect in effects || (Effect.Shimmer in effects && row.effect == Effect.Reverb)
            if (testRow && selected) ids.add(ParameterId(index))
        }
        return ids
    }

    /** The row's maximum, or its minimum when the maximum is its off value (Filter Cutoff open = off). */
    fun testValue(row: ParameterRow): Float {
        val switch = row.switch
        return if (switch is RowSwitch.OffAt && switch.neutral == row.max) row.min else row.max
    }
}
