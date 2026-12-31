package com.pdcraft.zenezing.services.state.api

import com.pdcraft.zenezing.domain.touch.PadTiling
import com.pdcraft.zenezing.domain.touch.PianoShown
import com.pdcraft.zenezing.domain.touch.pianoShown

/** What the instrument area shows of the piano: its [Keys], or [None] on a layout of pads. */
sealed interface ShownPiano {
    data object None : ShownPiano

    /** The keys [shown], shorter while [viewOpen] (Quick or Pro over them). */
    data class Keys(val shown: PianoShown, val viewOpen: Boolean) : ShownPiano
}

/** The keys the piano shows now, a kit's when the engine plays one. */
fun shownPiano(state: State): ShownPiano {
    val settings = state.settings
    if (settings.padLayout.tiling != PadTiling.Keys) return ShownPiano.None
    val viewOpen = state.playView != PlayView.Stage
    val shown = pianoShown(settings.pianoView, viewOpen = viewOpen, pitched = isPitched(state.engineBank))
    return ShownPiano.Keys(shown, viewOpen)
}
