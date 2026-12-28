package com.pdcraft.zenezing.services.state.api

import com.pdcraft.zenezing.domain.catalogue.ParameterId
import com.pdcraft.zenezing.domain.catalogue.RowSaved
import com.pdcraft.zenezing.domain.presets.PresetLibrary
import com.pdcraft.zenezing.domain.statefile.StateFile

/** The base values of [state]'s RowSaved.Phone rows by row key. */
fun phoneRows(state: State): Map<String, Float> {
    val values = LinkedHashMap<String, Float>()
    for (i in state.rows.indices) {
        val row = state.rows[i]
        if (row.saved == RowSaved.Phone) values[row.key] = state.base(ParameterId(i))
    }
    return values
}

/** Everything of [state] that is saved, the playing Sound with its live edits; [library] is the one of [state]. */
fun stateFileOf(state: State, library: PresetLibrary): StateFile =
    StateFile(state.settings, phoneRows(state), captureActivePreset(state, library))
