package com.pdcraft.zenezing.domain.touch

/** No key: the touch is outside the canvas; a sentinel instead of null, because a nullable result is boxed. */
const val NO_KEY = -1

/**
 * What a touch canvas plays: the keys it draws and the pad each one plays, in canvas pixels. Runs on the note path: an implementation
 * allocates nothing in these functions.
 */
interface TouchField {
    /** The key a touch at ([x], [y]) plays (the canvas's edge counts as inside); [NO_KEY] outside the canvas and for NaN. */
    fun keyAt(x: Float, y: Float): Int

    /** The pad [key] plays; two keys may play one pad. */
    fun padOf(key: Int): PadIndex

    /** Where a touch at [y] lies in [key]'s strength range, as [HitStrength.forTouch] reads it: 0 = the loudest end, 1 = the softest. */
    fun heightAt(key: Int, y: Float): Float
}
