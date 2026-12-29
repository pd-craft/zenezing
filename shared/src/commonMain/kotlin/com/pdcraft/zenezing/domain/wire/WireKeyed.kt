package com.pdcraft.zenezing.domain.wire

/** An enum entry with the name it is saved and sent by; a wire key is never renamed or reused. */
// A settings row lists the entries of such an enum in their order here: sorting them reorders the page.
interface WireKeyed {
    val wireKey: String
}
