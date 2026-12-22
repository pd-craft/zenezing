package com.pdcraft.zenezing.services.state.api

import com.pdcraft.zenezing.domain.touch.PadIndex

/** Hits played this session, per pad and in total; only the store counts. Read in draw and frame code and by StateFilePersistence. */
// main thread only. Beside State, not in it: a hit publishes no state (no copy, no reduce, no flush next to the note path).
class HitCounter internal constructor(padCount: Int) {
    private val counts = IntArray(padCount)
    private val sinceCelebrationCounts = IntArray(padCount)

    /** Every hit this session; a layout change keeps it. */
    var total: Long = 0L
        private set

    /** Hits on [pad] since the session or the last layout change began. */
    fun count(pad: PadIndex): Int = counts[pad.value]

    /** Hits on [pad] since the last celebration (or since the session or the last layout change began, if later). */
    fun sinceCelebration(pad: PadIndex): Int = sinceCelebrationCounts[pad.value]

    /** Counts a played hit on [pad]; returns the new [total]. */
    internal fun countHit(pad: PadIndex): Long {
        counts[pad.value]++
        sinceCelebrationCounts[pad.value]++
        return ++total
    }

    /** A celebration: every pad's count since the last one starts again. */
    internal fun celebrated() {
        sinceCelebrationCounts.fill(0)
    }

    /** A layout change: a pad index now means another note, so its counts start again. */
    internal fun resetPads() {
        counts.fill(0)
        sinceCelebrationCounts.fill(0)
    }
}
