package com.pdcraft.zenezing.services.state.api

import com.pdcraft.zenezing.domain.bank.padNotes
import com.pdcraft.zenezing.domain.pitch.NO_MIDI
import com.pdcraft.zenezing.domain.touch.PadIndex
import com.pdcraft.zenezing.domain.touch.PadLayoutMode

/** The note each pad of the chosen layout plays before pitch (the pad faces and labels): the engine's bank on it, [NO_MIDI] before one. */
fun shownPadNotes(state: State): List<Int> {
    val layout = state.settings.padLayout
    return when (val bank = state.engineBank) {
        EngineBank.None -> List(layout.padCount) { NO_MIDI }
        is EngineBank.Playing -> padNotes(bank.definition, layout)
    }
}

/**
 * The pad the Settings preview plays: the layout's centre pad, or on a kit (not pitched) the 3 × 3 centre, pad 4 of a nine-pad kit,
 * since a kit sounds only on its own pads.
 */
fun previewPad(state: State): PadIndex =
    if (isPitched(state.engineBank)) state.settings.padLayout.centrePad else PadLayoutMode.Grid3x3.centrePad
