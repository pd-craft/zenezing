package com.pdcraft.zenezing.domain.festive

/** The garland's chase after a celebration: a trail of [TRAIL] bulbs runs left to right over all bulbs in each sweep, then all blink. */
object GarlandChase {
    const val SWEEPS = 2
    const val SWEEP_MS = 2_000
    const val TRAIL = 3
    const val BLINKS = 2
    const val BLINK_MS = 200
    const val TOTAL_MS = SWEEPS * SWEEP_MS + 2 * BLINKS * BLINK_MS

    /** The garland's bulbs stay lit this long after a snow run starts. */
    const val LIT_MS = 2_000

    /** Whether the chase still runs [elapsedMs] after the celebration. */
    fun running(elapsedMs: Int): Boolean = elapsedMs < TOTAL_MS

    /** Whether bulb [bulb] (0 = the leftmost of [bulbs]) is lit [elapsedMs] after the celebration; valid while [running]. */
    fun lit(bulb: Int, bulbs: Int, elapsedMs: Int): Boolean {
        require(bulbs > 0)
        val sweepsMs = SWEEPS * SWEEP_MS
        if (elapsedMs >= sweepsMs) return (elapsedMs - sweepsMs) / BLINK_MS % 2 == 0
        val front = (elapsedMs % SWEEP_MS) * bulbs / SWEEP_MS
        return bulb <= front && bulb > front - TRAIL
    }
}
