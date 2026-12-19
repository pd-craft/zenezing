package com.dpcraft.zenezing.services.presets.api

import com.dpcraft.zenezing.domain.presets.PresetLibrary

/** Where [PresetStore.load] obtained the active library. */
enum class PresetLoadSource { Main, Backup, Factory }

/** Result of loading the preset library on start-up; [factory] is the bundled factory library, read at every start. */
data class PresetLoadResult(
    val library: PresetLibrary,
    val source: PresetLoadSource,
    val factory: PresetLibrary,
)

/** Log callback for one-shot preset load-path and write-failure diagnostics (`ZENEZING presets:` tag). */
fun interface PresetLog {
    fun log(message: String)
}

/** Persistence seam for the preset library (`presets.v1.json`); runs on a single serial IO dispatcher. */
interface PresetStore {
    suspend fun load(): PresetLoadResult

    /** Writes [library] if [sequence] is newer than the last completed write and the on-disk schema is writable. */
    suspend fun save(library: PresetLibrary, sequence: Long): Boolean
}
