package com.pdcraft.zenezing.domain.touch

import kotlin.math.pow

/** Hit strength (1–127, MIDI note-on velocity) → sample layer and hit gain; runs per hit on the note path, so nothing here allocates. */
object HitStrength {
    const val MIN = 1
    const val MAX = 127

    // Sample layers, numbered as the engine's (thresholds: PadConfig).
    const val LOUD = 0
    const val MEDIUM = 1
    const val SOFT = 2

    private const val DB_PER_DECADE = 20.0
    private const val ROUND_HALF = 0.5f
    private const val PACK_SHIFT = 8
    private const val PACK_MASK = 0xFF

    /** 0 and below play as [MIN], above [MAX] as [MAX]. */
    fun clamp(strength: Int): Int = if (strength < MIN) MIN else if (strength > MAX) MAX else strength

    /** Packs [minVelocity] and [maxVelocity] into one primitive Int for zero-allocation hot-path reads. */
    fun packVelocityRange(minVelocity: Int, maxVelocity: Int): Int {
        val max = clamp(maxVelocity)
        val min = clamp(minVelocity).coerceAtMost(max)
        return (min shl PACK_SHIFT) or max
    }

    /** Extracts the minimum velocity (1–127) packed by [packVelocityRange]. */
    fun unpackMinVelocity(packed: Int): Int = clamp((packed ushr PACK_SHIFT) and PACK_MASK)

    /** Extracts the maximum velocity (1–127) packed by [packVelocityRange]. */
    fun unpackMaxVelocity(packed: Int): Int = clamp(packed and PACK_MASK)

    fun layer(strength: Int): Int {
        val v = clamp(strength)
        return if (v >= PadConfig.LOUD_FROM) LOUD else if (v >= PadConfig.MEDIUM_FROM) MEDIUM else SOFT
    }

    /** Linear gain on top of the calibrated sample gain: dB = TOP_DB − (TOP_DB − BOTTOM_DB) · ((MAX − v) / (MAX − MIN))². */
    fun gain(strength: Int): Float {
        val below = (MAX - clamp(strength)).toDouble() / (MAX - MIN)
        val db = PadConfig.TOP_DB - (PadConfig.TOP_DB - PadConfig.BOTTOM_DB) * below * below
        return 10.0.pow(db / DB_PER_DECADE).toFloat()
    }

    /**
     * Height of a touch at [y] within the pad whose top edge is at [padTop]: 0 = top, 1 = bottom; above or below the pad counts as its
     * edge.
     */
    fun padHeightFraction(y: Float, padTop: Float, padSide: Float): Float {
        val fraction = (y - padTop) / padSide
        return if (fraction < 0f) 0f else if (fraction > 1f) 1f else fraction
    }

    /** Strength from a pad height [fraction]: the top TOUCH_TOP plays [MAX], then a straight line down to [MIN] at 1; NaN plays [MIN]. */
    fun strengthFromHeight(fraction: Float): Int = forTouch(fraction, MIN, MAX)

    /**
     * Touch strength for pad height [fraction] (0 = top, 1 = bottom) mapped onto [minVelocity]..[maxVelocity]:
     * top [PadConfig.TOUCH_TOP] plays [maxVelocity], bottom plays [minVelocity], linear in between; equal bounds give fixed velocity.
     */
    fun forTouch(fraction: Float, minVelocity: Int, maxVelocity: Int): Int {
        val max = clamp(maxVelocity)
        val min = clamp(minVelocity).coerceAtMost(max)
        if (min == max) return max
        return when {
            !(fraction < 1f) -> min
            fraction <= PadConfig.TOUCH_TOP -> max
            else -> {
                val v = max - (fraction - PadConfig.TOUCH_TOP) / (1f - PadConfig.TOUCH_TOP) * (max - min)
                (v + ROUND_HALF).toInt()
            }
        }
    }
}
