package com.pdcraft.zenezing.domain.wire

/** An enum entry with the name it is saved and sent by; a wire key is never renamed or reused. */
interface WireKeyed {
    val wireKey: String
}
