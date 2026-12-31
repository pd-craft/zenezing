package com.pdcraft.zenezing.ui.instrument

import com.pdcraft.zenezing.domain.touch.PianoView

/** The Play header's look: the [Row] with captions where they fit, or the glyphs-only [Strip] over the piano's keys. */
internal sealed interface HeaderForm {
    data object Row : HeaderForm

    data class Strip(val viewButton: PianoViewButton) : HeaderForm
}

/** The strip's piano view button: [Shown] with the view the player chose, or [None] where the keys have no views to step through. */
internal sealed interface PianoViewButton {
    data object None : PianoViewButton

    data class Shown(val view: PianoView) : PianoViewButton
}
