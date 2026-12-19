package com.dpcraft.zenezing.domain.settings

import com.dpcraft.zenezing.domain.time.AnimationGrid

/**
 * The rate every decorative motion steps at (a phone setting): lower costs less CPU, higher is smoother. Entries run slowest first (the
 * Settings slider's step order). [hz] is the persisted value (DataStore `animation_hz`) and the `animHz` start extra's.
 */
@Suppress("MagicNumber") // Each step's rate is its own definition, named by its entry (owner 2026-12-17, wave 8 P17).
enum class AnimationRate(val hz: Int) {
    Hz15(15),
    Hz30(30),
    Hz45(45),
    Hz60(60),
    Hz90(90),
    ;

    /** One step of the animation grid, in ns. */
    val periodNs: Long = AnimationGrid.periodNs(hz)

    companion object {
        /** The rate a fresh install and a missing or unknown stored value get (owner 2026-12-17, wave 8 P18). */
        val DEFAULT = Hz45

        /** The step at [hz]; null when no step has it. */
        fun ofHz(hz: Int): AnimationRate? = entries.firstOrNull { it.hz == hz }

        /** The rate persisted as [hz]; [DEFAULT] for a missing or unknown value. */
        fun fromHz(hz: Int?): AnimationRate = hz?.let(::ofHz) ?: DEFAULT
    }
}
