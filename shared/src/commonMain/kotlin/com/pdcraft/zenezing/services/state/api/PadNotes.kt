package com.pdcraft.zenezing.services.state.api

import com.pdcraft.zenezing.domain.bank.padNotes
import com.pdcraft.zenezing.domain.pitch.NO_MIDI

/** The note each pad of the chosen layout plays before pitch (the pad faces and labels): the engine's bank on it, [NO_MIDI] before one. */
fun shownPadNotes(state: State): List<Int> {
    val layout = state.settings.padLayout
    return when (val bank = state.engineBank) {
        EngineBank.None -> List(layout.padCount) { NO_MIDI }
        is EngineBank.Playing -> padNotes(bank.definition, layout)
    }
}
