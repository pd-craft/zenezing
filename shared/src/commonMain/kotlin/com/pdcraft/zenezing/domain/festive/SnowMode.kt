package com.pdcraft.zenezing.domain.festive

import com.pdcraft.zenezing.domain.wire.WireKeyed

/**
 * Which flakes the Christmas snow drops (a phone setting, owner 2026-12-24): a played hit always starts one flake. [backgroundSnow]:
 * flakes also fall without a hit. [wireKey] is the persisted name: never renamed.
 */
enum class SnowMode(override val wireKey: String, val backgroundSnow: Boolean) : WireKeyed {
    /** One flake for every played hit, and no other. */
    EveryHit("every_hit", backgroundSnow = false),

    /** One flake for every played hit, over the steady snow. */
    HitsAndBackground("hits_and_background", backgroundSnow = true),
    ;

    companion object {
        /** The mode a fresh install and a missing or unknown stored value get (owner 2026-12-24). */
        val DEFAULT = EveryHit
    }
}
