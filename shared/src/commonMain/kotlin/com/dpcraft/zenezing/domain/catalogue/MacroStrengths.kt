package com.dpcraft.zenezing.domain.catalogue

/** A Sound's macro strength per effect: the share (percent 0..100) of a row's travel its macro may add or take away; default 100. */
// Indexed by Effect.ordinal, so output() reads it without allocating; the array is never written after construction.
class MacroStrengths private constructor(private val percent: FloatArray) {
    fun percent(effect: Effect): Float = percent[effect.ordinal]

    /** [effect]'s strength as a fraction 0..1: the scale of its macro sweep. */
    fun scale(effect: Effect): Float = percent[effect.ordinal] / FULL_PERCENT

    /** A copy with [effect] at [percent], clamped to 0..100; the caller rejects NaN and infinities first. */
    fun with(effect: Effect, percent: Float): MacroStrengths {
        val next = this.percent.copyOf()
        next[effect.ordinal] = percent.coerceIn(0f, FULL_PERCENT)
        return MacroStrengths(next)
    }

    override fun equals(other: Any?): Boolean = other is MacroStrengths && percent.contentEquals(other.percent)

    override fun hashCode(): Int = percent.contentHashCode()

    override fun toString(): String = "MacroStrengths(${percent.contentToString()})"

    companion object {
        /** The default and the top: the macro may move the row through its whole travel. */
        const val FULL_PERCENT = 100f

        /** Every effect at [FULL_PERCENT]: a new Sound, or one saved without strengths. */
        val FULL = MacroStrengths(FloatArray(Effect.entries.size) { FULL_PERCENT })
    }
}
