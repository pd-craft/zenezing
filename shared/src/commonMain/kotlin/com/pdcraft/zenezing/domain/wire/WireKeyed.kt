package com.pdcraft.zenezing.domain.wire

/** An enum entry with the name it is saved and sent by; a wire key is never renamed or reused. */
interface WireKeyed {
    val wireKey: String
}

/** The entry named [wireKey]; null for a missing or unknown key, so each caller names its own fallback. Cold paths only. */
fun <E : WireKeyed> List<E>.byWireKey(wireKey: String?): E? = firstOrNull { it.wireKey == wireKey }
