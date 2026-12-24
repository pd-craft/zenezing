package com.pdcraft.zenezing.domain.settings

import com.pdcraft.zenezing.domain.wire.WireKeyed

/** The language of the app's texts (a phone setting, owner 2026-12-24). [wireKey] is the persisted name: never renamed. */
enum class AppLanguage(override val wireKey: String) : WireKeyed {
    /** The phone's language for this app; English when that is not Hungarian. */
    System("system"),

    Hungarian("hu"),

    English("en"),
    ;

    companion object {
        /** The language a fresh install and a missing or unknown stored value get (owner 2026-12-24). */
        val DEFAULT = System
    }
}
