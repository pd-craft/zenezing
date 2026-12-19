package com.dpcraft.zenezing.services.state.api

import com.dpcraft.zenezing.domain.bank.padNotes
import com.dpcraft.zenezing.domain.pitch.NO_MIDI

/** The note each pad of the chosen layout plays before pitch (the pad faces and labels): the engine's bank on it, [NO_MIDI] before one. */
fun shownPadNotes(state: State): List<Int> {
    val layout = state.settings.padLayout
    val bank = state.engineBank ?: return List(layout.padCount) { NO_MIDI }
    return padNotes(bank, layout)
}
