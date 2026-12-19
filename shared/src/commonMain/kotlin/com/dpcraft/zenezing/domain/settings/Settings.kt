package com.dpcraft.zenezing.domain.settings

import com.dpcraft.zenezing.domain.festive.HitEnvelope
import com.dpcraft.zenezing.domain.festive.PadShapeMode
import com.dpcraft.zenezing.domain.festive.PadShapeStyle
import com.dpcraft.zenezing.domain.gesture.GestureSpan
import com.dpcraft.zenezing.domain.gesture.SlideEffect
import com.dpcraft.zenezing.domain.touch.HitStrength
import com.dpcraft.zenezing.domain.touch.PadLayoutMode

/** App theme: Studio Dark, Studio Light, or Christmas (the festive look on the dark base). */
enum class ThemeMode { Dark, Light, Christmas }

/**
 * Phone-local instrument settings owned by the store; Low Cut and Limiter stay catalogue rows (`output.lowcut`, `output.limiter`) and are
 * persisted alongside this slice rather than copied into it.
 */
data class Settings(
    /** Christmas for a fresh install: the first start shows the stage's scene (owner 2026-12-17). */
    val theme: ThemeMode = ThemeMode.Christmas,
    val minVelocity: Int = HitStrength.MIN,
    val maxVelocity: Int = HitStrength.MAX,
    val showFxTabs: Boolean = true,
    /** The pads the instrument plays on; kept across preset and bank switches. */
    val padLayout: PadLayoutMode = PadLayoutMode.Grid3x3,
    /** Note names on the pads; off for a fresh install (owner 2026-12-17). */
    val showNoteLabels: Boolean = false,
    val gestureSpan: GestureSpan = GestureSpan.DEFAULT,
    val slideEffect: SlideEffect = SlideEffect.DEFAULT,
    /** The festive look's pad shape and its hit envelope's form-in and form-out times. */
    val padShape: PadShapeMode = PadShapeMode.DEFAULT,
    val formInMs: Int = HitEnvelope.FORM_IN_DEFAULT_MS,
    val formOutMs: Int = HitEnvelope.FORM_OUT_DEFAULT_MS,
    /** The hit since the last celebration that turns a pad into its form (By hits, Glow by hits; owner 2026-12-18, wave 8 P29). */
    val formHits: Int = PadShapeStyle.FORM_HITS,
    /** The festive look's sparkle burst on a hit; off by default because the bursts make the CPU swing (owner 2026-12-17). */
    val sparkles: Boolean = false,
    /** The play screen's CPU readout (debug and measure builds only; off by default, owner 2026-12-17, P13). */
    val cpuReadout: Boolean = false,
    /** The rate every decorative motion steps at (owner 2026-12-17, P17). */
    val animationRate: AnimationRate = AnimationRate.DEFAULT,
    /** Shows the Pro view's header segment; off hides it. */
    val showPro: Boolean = true,
    /** The Christmas snow over the whole window (on) or in the Stage scene only (off, the default: lower CPU; owner 2026-12-18). */
    val fullScreenSnow: Boolean = false,
) {
    init {
        require(formInMs == HitEnvelope.clampFormInMs(formInMs)) { "formInMs out of range: $formInMs" }
        require(formOutMs == HitEnvelope.clampFormOutMs(formOutMs)) { "formOutMs out of range: $formOutMs" }
        require(formHits == PadShapeStyle.clampFormHits(formHits)) { "formHits out of range: $formHits" }
        require(maxVelocity in MIN_MAX_VELOCITY..HitStrength.MAX) { "maxVelocity out of range: $maxVelocity" }
        require(minVelocity in HitStrength.MIN..maxVelocity) { "minVelocity ($minVelocity) out of 1..$maxVelocity" }
    }

    companion object {
        /** Lowest allowed [maxVelocity] so the instrument cannot be accidentally muted via the velocity range. */
        const val MIN_MAX_VELOCITY = 30
    }
}
