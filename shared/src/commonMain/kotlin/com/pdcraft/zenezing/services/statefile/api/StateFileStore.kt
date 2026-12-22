package com.pdcraft.zenezing.services.statefile.api

import com.pdcraft.zenezing.domain.presets.PresetLibrary
import com.pdcraft.zenezing.domain.statefile.StateFile

/** What [StateFileStore.load] gives at a start: the saved state or the defaults, and the bundled [factory] library it was read with. */
data class StateFileLoad(val file: StateFile, val factory: PresetLibrary)

/** Log callback for the store's load source and failures (`ZENEZING statefile:` lines). */
fun interface StateFileLog {
    fun log(message: String)
}

/** The app's one private file of everything it saves (format: `StateFileCodec`). Both calls run on one serial IO dispatcher. */
interface StateFileStore {
    suspend fun load(): StateFileLoad

    /** False when [file] could not be written; true also when a newer app's file is kept instead. */
    suspend fun save(file: StateFile): Boolean
}
