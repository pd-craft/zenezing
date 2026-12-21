package com.pdcraft.zenezing.domain.festive

/**
 * The garland's chase after a celebration: a trail of [TRAIL] bulbs runs over all bulbs in each of [PASSES] passes, left to right and
 * back (owner 2026-12-21), then every bulb stays lit for [ALL_LIT_MS] and goes out.
 */
object GarlandChase {
    const val PASSES = 4
    const val SWEEP_MS = 1_000
    const val TRAIL = 3
    const val ALL_LIT_MS = 2_000
    const val TOTAL_MS = PASSES * SWEEP_MS + ALL_LIT_MS

    /** The garland's bulbs stay lit this long after a snow run starts. */
    const val LIT_MS = 2_000

    /** Whether the chase still runs [elapsedMs] after the celebration. */
    fun running(elapsedMs: Int): Boolean = elapsedMs < TOTAL_MS

    /** Whether bulb [bulb] (0 = the leftmost of [bulbs]) is lit [elapsedMs] after the celebration; valid while [running]. */
    fun lit(bulb: Int, bulbs: Int, elapsedMs: Int): Boolean {
        require(bulbs > 0)
        if (elapsedMs >= PASSES * SWEEP_MS) return true
        val front = (elapsedMs % SWEEP_MS) * bulbs / SWEEP_MS
        // An odd pass is an even one mirrored: its front starts at the rightmost bulb, its trail behind it on the right.
        val place = if (elapsedMs / SWEEP_MS % 2 == 0) bulb else bulbs - 1 - bulb
        return place <= front && place > front - TRAIL
    }
}
