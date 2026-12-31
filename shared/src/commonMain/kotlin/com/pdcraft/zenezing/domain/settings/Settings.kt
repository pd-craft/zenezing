package com.pdcraft.zenezing.domain.settings

import com.pdcraft.zenezing.domain.festive.HitEnvelope
import com.pdcraft.zenezing.domain.festive.PadShapeMode
import com.pdcraft.zenezing.domain.festive.PadShapeStyle
import com.pdcraft.zenezing.domain.festive.SnowMode
import com.pdcraft.zenezing.domain.festive.StageBackground
import com.pdcraft.zenezing.domain.gesture.GestureSpan
import com.pdcraft.zenezing.domain.gesture.SlideEffect
import com.pdcraft.zenezing.domain.touch.HitStrength
import com.pdcraft.zenezing.domain.touch.PadLayoutMode
import com.pdcraft.zenezing.domain.touch.PianoView
import com.pdcraft.zenezing.domain.wire.WireKeyed

/** App theme: Studio Dark, Studio Light, or Christmas (the festive look on the dark base). [wireKey] is the persisted name. */
enum class ThemeMode(override val wireKey: String) : WireKeyed {
    Dark("dark"),
    Light("light"),
    Christmas("christmas"),
}

/**
 * Phone-local instrument settings owned by the store; Low Cut and Limiter stay catalogue rows (RowSaved.Phone), saved beside this slice.
 * A saved field has its row in [SettingsCodec].
 */
data class Settings(
    /** Christmas for a fresh install: the first start shows the stage's scene. */
    val theme: ThemeMode = ThemeMode.Christmas,
    val minVelocity: Int = HitStrength.MIN,
    val maxVelocity: Int = HitStrength.MAX,
    /** The strengths where the medium and the loud sample layer start ([HitStrength.layer]). */
    val mediumFrom: Int = DEFAULT_MEDIUM_FROM,
    val loudFrom: Int = DEFAULT_LOUD_FROM,
    val showFxTabs: Boolean = true,
    /** The pads the instrument plays on; kept across preset and bank switches. */
    val padLayout: PadLayoutMode = PadLayoutMode.Grid3x3,
    /** The piano view the player chose; what is shown is computed from it (`pianoShown`). */
    val pianoView: PianoView = PianoView.Wide,
    /** Note names on the pads; off for a fresh install. */
    val showNoteLabels: Boolean = false,
    val gestureSpan: GestureSpan = GestureSpan.DEFAULT,
    val slideEffect: SlideEffect = SlideEffect.DEFAULT,
    /** The festive look's pad shape and its hit envelope's form-in and form-out times. */
    val padShape: PadShapeMode = PadShapeMode.DEFAULT,
    val formInMs: Int = HitEnvelope.FORM_IN_DEFAULT_MS,
    val formOutMs: Int = HitEnvelope.FORM_OUT_DEFAULT_MS,
    /** The hit since the last celebration that turns a pad into its form (By hits, Glow by hits). */
    val formHits: Int = PadShapeStyle.FORM_HITS,
    /** The festive look's sparkle burst on a hit; off by default because the bursts make the CPU swing. */
    val sparkles: Boolean = false,
    /** The play screen's CPU readout (debug and measure builds only; off by default). */
    val cpuReadout: Boolean = false,
    /** The rate every decorative motion steps at. */
    val animationRate: AnimationRate = AnimationRate.DEFAULT,
    /** Shows the Pro view's header segment; off for a fresh install. */
    val showPro: Boolean = false,
    /** The Christmas snow over the whole window (on) or in the Stage scene only (off, the default: lower CPU). */
    val fullScreenSnow: Boolean = false,
    /** Which flakes the Christmas snow drops: of played hits, and the steady snow. */
    val snowMode: SnowMode = SnowMode.DEFAULT,
    /** The Christmas Stage's drawn sky or an owner image (the moonlit cabin by default). */
    val stageBackground: StageBackground = StageBackground.DEFAULT,
    /** Whether the demo song ever started on this phone or a touch gave its first start up; it starts by itself only before that. */
    val demoPlayed: Boolean = false,
    val language: AppLanguage = AppLanguage.DEFAULT,
) {
    init {
        require(formInMs == HitEnvelope.clampFormInMs(formInMs)) { "formInMs out of range: $formInMs" }
        require(formOutMs == HitEnvelope.clampFormOutMs(formOutMs)) { "formOutMs out of range: $formOutMs" }
        require(formHits == PadShapeStyle.clampFormHits(formHits)) { "formHits out of range: $formHits" }
        require(maxVelocity == clampMaxVelocity(maxVelocity)) { "maxVelocity out of range: $maxVelocity" }
        require(minVelocity == clampMinVelocity(minVelocity, maxVelocity)) { "minVelocity ($minVelocity) out of 1..$maxVelocity" }
        require(mediumFrom == clampMediumFrom(mediumFrom)) { "mediumFrom out of range: $mediumFrom" }
        require(loudFrom == clampLoudFrom(loudFrom, mediumFrom)) { "loudFrom ($loudFrom) not above mediumFrom ($mediumFrom)" }
    }

    companion object {
        /** Lowest allowed [maxVelocity] so the instrument cannot be accidentally muted via the velocity range. */
        const val MIN_MAX_VELOCITY = 30

        /** The least distance, in strengths, between the layer starts; the settings screen keeps its thumbs this far apart. */
        const val MIN_LAYER_GAP = 1

        // Sample layers: 1–42 soft, 43–104 medium, 105–127 loud.
        const val DEFAULT_MEDIUM_FROM = 43
        const val DEFAULT_LOUD_FROM = 105

        fun clampMaxVelocity(maxVelocity: Int): Int = maxVelocity.coerceIn(MIN_MAX_VELOCITY, HitStrength.MAX)

        /** At most [maxVelocity] (already clamped); equal bounds give one fixed strength. */
        fun clampMinVelocity(minVelocity: Int, maxVelocity: Int): Int = minVelocity.coerceIn(HitStrength.MIN, maxVelocity)

        /** The medium layer's start, kept [MIN_LAYER_GAP] inside both ends, so soft and medium each keep a strength. */
        fun clampMediumFrom(mediumFrom: Int): Int = mediumFrom.coerceIn(HitStrength.MIN + MIN_LAYER_GAP, HitStrength.MAX - MIN_LAYER_GAP)

        /** The loud layer's start: [MIN_LAYER_GAP] or more above [mediumFrom] (already clamped), at most [HitStrength.MAX]. */
        fun clampLoudFrom(loudFrom: Int, mediumFrom: Int): Int = loudFrom.coerceIn(mediumFrom + MIN_LAYER_GAP, HitStrength.MAX)
    }
}
