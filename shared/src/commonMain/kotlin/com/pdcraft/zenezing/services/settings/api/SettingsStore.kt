package com.pdcraft.zenezing.services.settings.api

import com.pdcraft.zenezing.domain.settings.StoredSettings

/** Outcome of reading the settings store once at start. [newerVersion] means a newer schema was found and must never be overwritten. */
data class SettingsReadResult(
    val stored: StoredSettings,
    val newerVersion: Boolean,
)

/** Persistence seam for phone-local settings; implementations run IO on a background dispatcher. */
interface SettingsStore {
    suspend fun load(): SettingsReadResult

    suspend fun save(snapshot: StoredSettings)
}
