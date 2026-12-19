package com.dpcraft.zenezing.domain.festive

/**
 * What a [PadShapeMode] does to a pad, read by the pad canvas in draw and after a played hit. A hit "from" a value starts the pad's
 * envelope from it (the envelope's value when the hit came, [envelope]). Every method takes and returns primitives: a Kotlin function
 * type would box them on every call. Equal Settings give equal styles ([padShapeStyle]); the screen root keeps one instance per
 * Settings value, so the canvas skips recomposition.
 *
 * A pad's outline is its outline level (0 = [STEP_SQUARE], 1 = [STEP_FORM]; in between a blend of the two) moved toward its form by
 * [popAmount]. The level heads for its [restStep] by [level]: like the envelope, from where it is now, never past its target. The form
 * glowing inside the pad ([emblemAmount]) rises over [GLOW_IN_MS] and falls over [GLOW_OUT_MS] whatever the Settings' times, which move
 * outlines only.
 */
interface PadShapeStyle {
    /** The rest step a pad with [hitsSinceCelebration] heads for: [STEP_SQUARE] or [STEP_FORM]. */
    fun restStep(hitsSinceCelebration: Int): Int

    /** The outline level [msSinceTurn] after it set off from [startLevel] toward [target]: never past it. */
    fun level(startLevel: Float, target: Int, msSinceTurn: Float): Float

    /** How long the outline level takes from [startLevel] to [target], in ms, its hold ([levelHoldMs]) included. */
    fun levelMs(startLevel: Float, target: Int): Float

    /** How long the outline level stays at [startLevel] before it moves toward [target], in ms. */
    fun levelHoldMs(startLevel: Float, target: Int): Float

    /** How far the outline has moved from its level toward its form, [msSinceHit] after a hit from [valueAtHit]. */
    fun popAmount(valueAtHit: Float, msSinceHit: Float): Float

    /** The glow of the form inside a pad with [hitsSinceCelebration] (0..1), [msSinceHit] after a hit from [valueAtHit]. */
    fun emblemAmount(hitsSinceCelebration: Int, valueAtHit: Float, msSinceHit: Float): Float

    /** The envelope [msSinceHit] after a hit that found it at [valueAtHit]: a new hit starts from it. 0 when the mode has none. */
    fun envelope(valueAtHit: Float, msSinceHit: Float): Float

    /** How long a hit from [valueAtHit] moves the outline toward the form and back ([popAmount] above 0), in ms; 0: not at all. */
    fun popMs(valueAtHit: Float): Float

    /** The longest the hit's envelope lasts, in ms: the canvas animates a hit at least this long. */
    val longestMs: Float

    companion object {
        const val STEP_SQUARE = 0
        const val STEP_FORM = 1

        /** The inner form's glow: in and out times, fixed (owner 2026-12-17, P13). */
        const val GLOW_IN_MS = 1_000
        const val GLOW_OUT_MS = 700

        /** Glow + grow: hits since the last celebration that only glow; from the next one a steady light rises to full at the form hit. */
        const val GLOW_HITS = 4

        /** The default hit since the last celebration that turns the outline into the form (owner 2026-12-17, P13; Settings.formHits). */
        const val FORM_HITS = 10

        /** The form hit's range: above [GLOW_HITS] for Glow by hits' light; at most about twice a 3 × 3 pad's share of a celebration. */
        const val FORM_HITS_MIN = GLOW_HITS + 1
        const val FORM_HITS_MAX = 30

        /** [hits] clamped to the form hit's range. */
        fun clampFormHits(hits: Int): Int = hits.coerceIn(FORM_HITS_MIN, FORM_HITS_MAX)
    }
}

// The inner form's glow, the same in every mode that has one.
private val GLOW = HitEnvelope(PadShapeStyle.GLOW_IN_MS, PadShapeStyle.GLOW_OUT_MS)

/** The style of [mode] with the Settings' form-in and form-out times (the outline's; the glow has its own) and form hit. */
fun padShapeStyle(mode: PadShapeMode, formInMs: Int, formOutMs: Int, formHits: Int = PadShapeStyle.FORM_HITS): PadShapeStyle =
    when (mode) {
        PadShapeMode.Off -> NoPadShape
        PadShapeMode.Glow -> GlowPadShape
        PadShapeMode.Pop -> PopPadShape(HitEnvelope(formInMs, formOutMs))
        PadShapeMode.ByHits -> ByHitsPadShape(HitEnvelope(formInMs, formOutMs), formHits)
        PadShapeMode.GlowByHits -> GlowByHitsPadShape(HitEnvelope(formInMs, formOutMs), formHits)
    }

/** [PadShapeMode.Off]: the pads keep their outline and show no form. */
data object NoPadShape : PadShapeStyle {
    override fun restStep(hitsSinceCelebration: Int): Int = PadShapeStyle.STEP_SQUARE

    override fun level(startLevel: Float, target: Int, msSinceTurn: Float): Float = target.toFloat()

    override fun levelMs(startLevel: Float, target: Int): Float = 0f

    override fun levelHoldMs(startLevel: Float, target: Int): Float = 0f

    override fun popAmount(valueAtHit: Float, msSinceHit: Float): Float = 0f

    override fun emblemAmount(hitsSinceCelebration: Int, valueAtHit: Float, msSinceHit: Float): Float = 0f

    override fun envelope(valueAtHit: Float, msSinceHit: Float): Float = 0f

    override fun popMs(valueAtHit: Float): Float = 0f

    override val longestMs: Float = 0f
}

/** [PadShapeMode.Glow]: the form glows inside the pad on every hit. */
data object GlowPadShape : PadShapeStyle {
    override fun restStep(hitsSinceCelebration: Int): Int = PadShapeStyle.STEP_SQUARE

    override fun level(startLevel: Float, target: Int, msSinceTurn: Float): Float = target.toFloat()

    override fun levelMs(startLevel: Float, target: Int): Float = 0f

    override fun levelHoldMs(startLevel: Float, target: Int): Float = 0f

    override fun popAmount(valueAtHit: Float, msSinceHit: Float): Float = 0f

    override fun emblemAmount(hitsSinceCelebration: Int, valueAtHit: Float, msSinceHit: Float): Float = GLOW.at(valueAtHit, msSinceHit)

    override fun envelope(valueAtHit: Float, msSinceHit: Float): Float = GLOW.at(valueAtHit, msSinceHit)

    override fun popMs(valueAtHit: Float): Float = 0f

    override val longestMs: Float = GLOW.endMs(0f)
}

/** [PadShapeMode.Pop]: the outline springs into the form as the [envelope] says. */
data class PopPadShape(private val hitEnvelope: HitEnvelope) : PadShapeStyle {
    override fun restStep(hitsSinceCelebration: Int): Int = PadShapeStyle.STEP_SQUARE

    override fun level(startLevel: Float, target: Int, msSinceTurn: Float): Float = target.toFloat()

    override fun levelMs(startLevel: Float, target: Int): Float = 0f

    override fun levelHoldMs(startLevel: Float, target: Int): Float = 0f

    override fun popAmount(valueAtHit: Float, msSinceHit: Float): Float = hitEnvelope.at(valueAtHit, msSinceHit)

    override fun emblemAmount(hitsSinceCelebration: Int, valueAtHit: Float, msSinceHit: Float): Float = 0f

    override fun envelope(valueAtHit: Float, msSinceHit: Float): Float = hitEnvelope.at(valueAtHit, msSinceHit)

    override fun popMs(valueAtHit: Float): Float = hitEnvelope.endMs(valueAtHit)

    override val longestMs: Float = hitEnvelope.endMs(0f)
}

/** [PadShapeMode.ByHits]: the outline turns into the form at [formHits] ([outlineLevel]); no glow. */
data class ByHitsPadShape(private val hitEnvelope: HitEnvelope, private val formHits: Int) : PadShapeStyle {
    init {
        require(formHits == PadShapeStyle.clampFormHits(formHits)) { "formHits out of range: $formHits" }
    }

    override fun restStep(hitsSinceCelebration: Int): Int = stepByHits(hitsSinceCelebration, formHits)

    override fun level(startLevel: Float, target: Int, msSinceTurn: Float): Float =
        outlineLevel(startLevel, target, msSinceTurn, hitEnvelope)

    override fun levelMs(startLevel: Float, target: Int): Float = outlineLevelMs(startLevel, target, hitEnvelope)

    override fun levelHoldMs(startLevel: Float, target: Int): Float = outlineHoldMs(startLevel, target)

    override fun popAmount(valueAtHit: Float, msSinceHit: Float): Float = 0f

    override fun emblemAmount(hitsSinceCelebration: Int, valueAtHit: Float, msSinceHit: Float): Float = 0f

    override fun envelope(valueAtHit: Float, msSinceHit: Float): Float = 0f

    override fun popMs(valueAtHit: Float): Float = 0f

    override val longestMs: Float = 0f
}

/**
 * [PadShapeMode.GlowByHits], by the hits since the last celebration: up to [PadShapeStyle.GLOW_HITS] the form glows per hit; then a
 * steady light rises a step per hit to full at [formHits], each hit's glow on top; that hit fades the inner form out over
 * [PadShapeStyle.GLOW_OUT_MS] while [ByHitsPadShape]'s outline turns into the form (owner 2026-12-17, P13).
 */
data class GlowByHitsPadShape(private val hitEnvelope: HitEnvelope, private val formHits: Int) : PadShapeStyle {
    init {
        require(formHits == PadShapeStyle.clampFormHits(formHits)) { "formHits out of range: $formHits" }
    }

    override fun restStep(hitsSinceCelebration: Int): Int = stepByHits(hitsSinceCelebration, formHits)

    override fun level(startLevel: Float, target: Int, msSinceTurn: Float): Float =
        outlineLevel(startLevel, target, msSinceTurn, hitEnvelope)

    override fun levelMs(startLevel: Float, target: Int): Float = outlineLevelMs(startLevel, target, hitEnvelope)

    override fun levelHoldMs(startLevel: Float, target: Int): Float = outlineHoldMs(startLevel, target)

    override fun popAmount(valueAtHit: Float, msSinceHit: Float): Float = 0f

    override fun emblemAmount(hitsSinceCelebration: Int, valueAtHit: Float, msSinceHit: Float): Float =
        when {
            hitsSinceCelebration <= PadShapeStyle.GLOW_HITS -> GLOW.at(valueAtHit, msSinceHit)
            hitsSinceCelebration < formHits ->
                minOf(1f, steadyLight(hitsSinceCelebration, formHits) + GLOW.at(valueAtHit, msSinceHit))
            hitsSinceCelebration == formHits ->
                (1f - msSinceHit.coerceAtLeast(0f) / PadShapeStyle.GLOW_OUT_MS).coerceAtLeast(0f)
            else -> 0f
        }

    override fun envelope(valueAtHit: Float, msSinceHit: Float): Float = GLOW.at(valueAtHit, msSinceHit)

    override fun popMs(valueAtHit: Float): Float = 0f

    override val longestMs: Float = GLOW.endMs(0f)
}

private fun stepByHits(hitsSinceCelebration: Int, formHits: Int): Int =
    if (hitsSinceCelebration >= formHits) PadShapeStyle.STEP_FORM else PadShapeStyle.STEP_SQUARE

// An equal step per hit from the hit after GLOW_HITS to full at the form hit (a sixth each at the default 10).
private fun steadyLight(hitsSinceCelebration: Int, formHits: Int): Float =
    (hitsSinceCelebration - PadShapeStyle.GLOW_HITS).toFloat() / (formHits - PadShapeStyle.GLOW_HITS)

/**
 * The outline level [ms] after it set off from [start] toward [target]: up to the form in one blend over form-in (form-in 0 is at once),
 * down the whole way from the form to the square in one form-out once the sleigh has left (a celebration's return, owner 2026-12-17);
 * never past the target.
 */
private fun outlineLevel(start: Float, target: Int, ms: Float, envelope: HitEnvelope): Float {
    val from = start.coerceIn(PadShapeStyle.STEP_SQUARE.toFloat(), PadShapeStyle.STEP_FORM.toFloat())
    val to = target.toFloat()
    val elapsed = ms.coerceAtLeast(0f)
    return when {
        to > from -> if (envelope.formInMs == 0) to else minOf(to, from + elapsed / envelope.formInMs)
        to < from -> {
            val fallingMs = (elapsed - outlineHoldMs(from, target)).coerceAtLeast(0f)
            maxOf(to, from - fallingMs / envelope.formOutMs)
        }
        else -> to
    }
}

/** How long [outlineLevel] takes from [start] to [target], in ms. */
private fun outlineLevelMs(start: Float, target: Int, envelope: HitEnvelope): Float {
    val from = start.coerceIn(PadShapeStyle.STEP_SQUARE.toFloat(), PadShapeStyle.STEP_FORM.toFloat())
    val to = target.toFloat()
    return when {
        to > from -> (to - from) * envelope.formInMs
        to < from -> outlineHoldMs(from, target) + (from - to) * envelope.formOutMs
        else -> 0f
    }
}

// Only a celebration lowers a target (a layout change builds new shapes), so a fall always waits out the ride.
private fun outlineHoldMs(start: Float, target: Int): Float = if (target < start) FestiveRules.SLEIGH_RIDE_MS.toFloat() else 0f
