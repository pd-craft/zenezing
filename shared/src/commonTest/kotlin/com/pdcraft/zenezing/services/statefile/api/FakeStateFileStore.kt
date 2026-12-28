package com.pdcraft.zenezing.services.statefile.api

import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.presets.FactoryPresets
import com.pdcraft.zenezing.domain.statefile.StateFile
import com.pdcraft.zenezing.domain.statefile.StateFileCodec
import kotlinx.coroutines.delay

/** The state file in memory: gives [stored], the defaults unless a test sets it, and keeps what is saved in [writes]. */
class FakeStateFileStore : StateFileStore {
    private val factory = FactoryPresets.defaultLibrary()
    var stored = StateFileCodec.defaults(ParameterCatalogue.rows, factory)
    val writes = ArrayList<StateFile>()

    var loads = 0
        private set

    /** The saves asked for, the failed ones too. */
    var attempts = 0
        private set

    /** What a save answers and how long it takes. */
    var fails = false
    var saveMs = 0L

    var loadFailure: Exception? = null

    override suspend fun load(): StateFileLoad {
        loads++
        loadFailure?.let { throw it }
        return StateFileLoad(stored, factory)
    }

    override suspend fun save(file: StateFile): Boolean {
        attempts++
        delay(saveMs)
        if (!fails) writes.add(file)
        return !fails
    }
}
