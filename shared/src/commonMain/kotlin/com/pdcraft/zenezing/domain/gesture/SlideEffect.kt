package com.pdcraft.zenezing.domain.gesture

/**
 * What the pads draw while a finger slides (a phone setting, owner 2026-12-17). [wireKey] is the persisted name (DataStore
 * `slide_effect`) and the `slideEffect` start extra's value: never renamed.
 */
enum class SlideEffect(val wireKey: String) {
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

        /** The effect persisted as [wireKey]; [DEFAULT] for a missing or unknown key. */
        fun fromWireKey(wireKey: String?): SlideEffect = entries.firstOrNull { it.wireKey == wireKey } ?: DEFAULT
    }
}
