package com.pdcraft.zenezing.domain.touch

import kotlin.math.pow
import kotlin.math.roundToInt

/** Hit strength (1–127, MIDI note-on velocity) → sample layer and hit gain; runs per hit on the note path, so nothing here allocates. */
object HitStrength {
    const val MIN = 1
    const val MAX = 127

    // Sample layers, numbered as the engine's (starts: Settings.mediumFrom, loudFrom).
    const val LOUD = 0
    const val MEDIUM = 1
    const val SOFT = 2

    private const val DB_PER_DECADE = 20.0
    private const val ROUND_HALF = 0.5f
    private const val PACK_SHIFT = 8
    private const val PACK_MASK = 0xFF

    // Packed layer starts: the medium start in bits 16–23, the loud start in bits 24–31, above the packed velocity range's 16 bits.
    private const val MEDIUM_SHIFT = 16
    private const val LOUD_SHIFT = 24

    // A packed dB range: the min in the high half (signed), the max in the low 16 bits (sign-extended when read).
    private const val DB_PACK_SHIFT = 16
    private const val DB_PACK_MASK = 0xFFFF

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

    /**
     * Packs the medium and the loud layer's starts (valid as `Settings.clampMediumFrom` and `clampLoudFrom` keep them) into one
     * primitive Int for the note path; its bits never overlap [packVelocityRange]'s, so the two `or` into one Int that both [layer] and
     * the velocity unpackers read.
     */
    fun packLayerStarts(mediumFrom: Int, loudFrom: Int): Int =
        ((loudFrom and PACK_MASK) shl LOUD_SHIFT) or ((mediumFrom and PACK_MASK) shl MEDIUM_SHIFT)

    /** The sample layer of [strength] with the layer starts of [packedStarts] ([packLayerStarts]). */
    fun layer(strength: Int, packedStarts: Int): Int {
        val v = clamp(strength)
        val loudFrom = (packedStarts ushr LOUD_SHIFT) and PACK_MASK
        val mediumFrom = (packedStarts ushr MEDIUM_SHIFT) and PACK_MASK
        return if (v >= loudFrom) LOUD else if (v >= mediumFrom) MEDIUM else SOFT
    }

    /**
     * Packs the hit gain's dB at the softest hit [minDb] and at the hardest [maxDb], each rounded to whole dB, into one primitive Int
     * for the note path; a min above the max plays the max at every strength.
     */
    fun packDbRange(minDb: Float, maxDb: Float): Int {
        val max = maxDb.roundToInt()
        val min = minDb.roundToInt().coerceAtMost(max)
        return (min shl DB_PACK_SHIFT) or (max and DB_PACK_MASK)
    }

    /** Linear gain on top of the calibrated sample gain: dB = top − (top − bottom) · ((MAX − v) / (MAX − MIN))², ends from [packedDb]. */
    fun gain(strength: Int, packedDb: Int): Float {
        val topDb = (packedDb shl DB_PACK_SHIFT) shr DB_PACK_SHIFT
        val bottomDb = packedDb shr DB_PACK_SHIFT
        val below = (MAX - clamp(strength)).toDouble() / (MAX - MIN)
        val db = topDb - (topDb - bottomDb) * below * below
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
