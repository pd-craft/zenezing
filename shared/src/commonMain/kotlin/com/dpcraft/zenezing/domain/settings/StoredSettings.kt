package com.dpcraft.zenezing.domain.settings

/** One snapshot of the phone-local settings: the [Settings] slice plus the two phone-owned output catalogue rows. */
data class StoredSettings(
    val settings: Settings,
    val lowCut: Float?,
    val limiter: Float?,
)
