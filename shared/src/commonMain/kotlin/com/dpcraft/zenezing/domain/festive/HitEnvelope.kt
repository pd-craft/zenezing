package com.dpcraft.zenezing.domain.festive

/**
 * A pad's hit envelope (0..1): a hit starts from the value the envelope has at that moment, rises at 1 / [formInMs] per ms to at most
 * 1, then falls at 1 / [formOutMs] per ms to 0. So a hit at 0.9 adds only the last 0.1, at the same slope; [formInMs] 0 jumps to 1.
 */
data class HitEnvelope(val formInMs: Int, val formOutMs: Int) {
    init {
        require(formInMs in FORM_IN_MIN_MS..FORM_IN_MAX_MS) { "formInMs out of range: $formInMs" }
        require(formOutMs in FORM_OUT_MIN_MS..FORM_OUT_MAX_MS) { "formOutMs out of range: $formOutMs" }
    }

    /** The envelope [msSinceHit] after a hit that found it at [valueAtHit]. */
    fun at(valueAtHit: Float, msSinceHit: Float): Float {
        val start = valueAtHit.coerceIn(0f, 1f)
        val ms = msSinceHit.coerceAtLeast(0f)
        val riseMs = riseMs(start)
        if (ms < riseMs) return start + ms / formInMs
        return (1f - (ms - riseMs) / formOutMs).coerceAtLeast(0f)
    }

    /** How long after a hit that found it at [valueAtHit] the envelope is back at 0, in ms. */
    fun endMs(valueAtHit: Float): Float = riseMs(valueAtHit.coerceIn(0f, 1f)) + formOutMs

    private fun riseMs(start: Float): Float = (1f - start) * formInMs

    companion object {
        // The two Settings sliders' ranges and defaults (owner 2026-12-17, after the P11 phone test: form-in up to 3 s, defaults 1.2 s
        // and 3 s).
        const val FORM_IN_MIN_MS = 0
        const val FORM_IN_MAX_MS = 3_000
        const val FORM_IN_DEFAULT_MS = 1_200
        const val FORM_OUT_MIN_MS = 50
        const val FORM_OUT_MAX_MS = 3_000
        const val FORM_OUT_DEFAULT_MS = 3_000

        fun clampFormInMs(ms: Int): Int = ms.coerceIn(FORM_IN_MIN_MS, FORM_IN_MAX_MS)

        fun clampFormOutMs(ms: Int): Int = ms.coerceIn(FORM_OUT_MIN_MS, FORM_OUT_MAX_MS)
    }
}
