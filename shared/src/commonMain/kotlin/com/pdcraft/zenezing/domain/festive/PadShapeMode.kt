package com.pdcraft.zenezing.domain.festive

import com.pdcraft.zenezing.domain.touch.PadLayoutMode
import com.pdcraft.zenezing.domain.wire.WireKeyed

/**
 * How the festive look shapes a pad (a phone setting; Studio themes draw no shape). [wireKey] is the persisted name and the start
 * extra's value: never renamed.
 */
enum class PadShapeMode(override val wireKey: String) : WireKeyed {
    /** No form: the pads keep their outline and show no emblem. */
    Off("off"),

    /** The pad keeps its outline; its form glows inside it on a hit. */
    Glow("glow"),

    /** The pad's outline springs into its form on a hit and back. */
    Pop("pop"),

    /** The pad's resting outline turns into its form at its tenth hit since the last celebration, until the next one. */
    ByHits("by_hits"),

    /** [ByHits]'s outline with a glow by the hits: per hit, then a steady light rising until the form (PadShapeStyle). */
    GlowByHits("glow_by_hits"),
    ;

    /** The mode [layout] draws: outlines change on the 3 × 3 grid only (the other layouts' pads touch), the glow on every layout. */
    fun forLayout(layout: PadLayoutMode): PadShapeMode =
        if (layout == PadLayoutMode.Grid3x3) {
            this
        } else {
            when (this) {
                Off, Pop, ByHits -> Off
                Glow, GlowByHits -> Glow
            }
        }

    companion object {
        /** The mode a fresh install and a missing or unknown stored value get (owner 2026-12-17, P11 phone test). */
        val DEFAULT = GlowByHits
    }
}
