package com.pdcraft.zenezing.domain.gesture

/**
 * The gesture length, a phone setting: how far past the dead width a slide goes to full travel, [spanDp] = the step's multiplier ×
 * [GestureMath.SPAN_DP]. Entries run shortest first (the Settings slider's step order). [wireKey] is the persisted name (DataStore
 * `gesture_span`): never renamed.
 */
@Suppress("MagicNumber") // Each step's multiplier is its own definition, named by its entry (owner 2026-12-17).
enum class GestureSpan(val wireKey: String, multiplier: Float) {
    Short("short", 1f),
    Medium("medium", 1.5f),
    Long("long", 2f),
    ExtraLong("extra_long", 2.5f),
    ;

    val spanDp: Float = GestureMath.SPAN_DP * multiplier

    companion object {
        /** The length a fresh install and a missing or unknown stored value get (owner 2026-12-21). */
        val DEFAULT = Medium

        /** The length persisted as [wireKey]; [DEFAULT] for a missing or unknown key. */
        fun fromWireKey(wireKey: String?): GestureSpan = entries.firstOrNull { it.wireKey == wireKey } ?: DEFAULT
    }
}
