package com.pdcraft.zenezing.domain.gesture

import com.pdcraft.zenezing.domain.wire.WireKeyed

/**
 * What the pads draw while a finger slides (a phone setting, owner 2026-12-17). [wireKey] is the persisted name and the `slideEffect`
 * start extra's value: never renamed.
 */
enum class SlideEffect(override val wireKey: String) : WireKeyed {
    /** Nothing drawn while sliding. */
    Off("off"),

    /** A thin crosshair at the hit point and a trail to the finger's travel. */
    Crosshair("crosshair"),

    /** Tiny bright dots along the finger's path that fly apart and fade out. */
    MagicTrail("magic_trail"),
    ;

    companion object {
        /** The effect a fresh install and a missing or unknown stored value get (owner 2026-12-17). */
        val DEFAULT = MagicTrail
    }
}
