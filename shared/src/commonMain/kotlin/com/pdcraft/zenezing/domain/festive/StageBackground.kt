package com.pdcraft.zenezing.domain.festive

import com.pdcraft.zenezing.domain.wire.WireKeyed

/**
 * What the Christmas Stage shows behind its snow (a phone setting, owner 2026-12-21): the drawn sky or one of the owner's images, which
 * only builds that carry them offer. [wireKey] is the persisted name and the image's asset name: never renamed.
 */
enum class StageBackground(override val wireKey: String) : WireKeyed {
    /** The drawn night sky, moon, stars and firs. */
    Drawn("drawn"),

    /** The owner's painted village image. */
    PaintedVillage("painted_village"),

    /** The owner's moonlit cabin image. */
    MoonlitCabin("moonlit_cabin"),
    ;

    companion object {
        /** The background a fresh install and a missing or unknown stored value get (owner 2026-12-21). */
        val DEFAULT = MoonlitCabin
    }
}
