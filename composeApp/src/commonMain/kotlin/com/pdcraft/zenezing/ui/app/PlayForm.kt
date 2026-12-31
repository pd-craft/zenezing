package com.pdcraft.zenezing.ui.app

import com.pdcraft.zenezing.domain.touch.PianoShown
import com.pdcraft.zenezing.domain.touch.PianoView
import com.pdcraft.zenezing.services.state.api.Layer
import com.pdcraft.zenezing.services.state.api.PlayView
import com.pdcraft.zenezing.services.state.api.ShownPiano
import com.pdcraft.zenezing.ui.fx.QuickLayout
import com.pdcraft.zenezing.ui.instrument.HeaderForm
import com.pdcraft.zenezing.ui.instrument.PianoViewButton
import com.pdcraft.zenezing.ui.theme.WindowSizeClassBucket

/** How an open page (Settings, About, Help) stands: beside the instrument or over all of it. */
internal enum class PageForm { SidePane, FullScreen }

/** Where the favourites stand: in the header's strip or in a row of their own. */
internal enum class FavouritesPlace { Strip, OwnRow }

/** What the layout in use asks of each part of the play screen; [hasPadsOverlay] also gives the Stage its ledge. */
internal data class PlayForm(
    val header: HeaderForm,
    val favourites: FavouritesPlace,
    val pages: PageForm,
    val quick: QuickLayout,
    val hasPadsOverlay: Boolean,
)

/** The one builder of [PlayForm]: for [piano], the view [pianoView] the player chose for it, and the window's width [sizeClass]. */
internal fun playForm(piano: ShownPiano, pianoView: PianoView, sizeClass: WindowSizeClassBucket): PlayForm {
    val isCompact = sizeClass == WindowSizeClassBucket.Compact
    return when (piano) {
        ShownPiano.None ->
            PlayForm(
                header = HeaderForm.Row,
                favourites = FavouritesPlace.OwnRow,
                pages = if (isCompact) PageForm.FullScreen else PageForm.SidePane,
                quick = QuickLayout.TabsAbove,
                hasPadsOverlay = true,
            )
        is ShownPiano.Keys ->
            PlayForm(
                header = HeaderForm.Strip(pianoViewButton(piano.shown, pianoView)),
                // The strip has room for the favourites from 600 dp of width; a split window gives them their own row.
                favourites = if (isCompact) FavouritesPlace.OwnRow else FavouritesPlace.Strip,
                // A side pane would cover part of the keys.
                pages = PageForm.FullScreen,
                quick = QuickLayout.TabsBeside,
                // The overlay lays out a pad grid, which the keys are not.
                hasPadsOverlay = false,
            )
    }
}

/** A kit's keys have no views. The button shows the chosen [view], not [shown]: two rows turn dense while Quick or Pro is open. */
private fun pianoViewButton(shown: PianoShown, view: PianoView): PianoViewButton =
    when (shown) {
        PianoShown.Kit -> PianoViewButton.None
        PianoShown.Wide, PianoShown.Dense, PianoShown.TwoRows -> PianoViewButton.Shown(view)
    }

/** Whether none of the open [layers] covers the instrument: a pop-up always does, a page where [pages] says it opens full screen. */
internal fun isUncovered(layers: List<Layer>, pages: PageForm): Boolean =
    layers.none { layer ->
        when (layer) {
            Layer.BankPicker, Layer.PadLayoutPicker -> true
            Layer.Settings, Layer.About, Layer.Help -> pages == PageForm.FullScreen
        }
    }

/** Whether the Stage's backdrop and scene run: Stage is the [playView] and nothing covers it, so no animation ticks under a cover. */
internal fun isStageOpen(playView: PlayView, isUncovered: Boolean): Boolean = playView == PlayView.Stage && isUncovered

/** Whether an open Stage has room in [arrangement]: a phone's piano leaves the view none. */
internal fun isStageOnScreen(isStageOpen: Boolean, arrangement: ScreenArrangement): Boolean =
    isStageOpen && (arrangement !is ScreenArrangement.Piano || arrangement.heights.hasView)

/** Whether a hit may start snow: over the window in every view with [fullScreenSnow], else only in a Stage that is on screen. */
internal fun canSnowStart(fullScreenSnow: Boolean, isUncovered: Boolean, isStageOnScreen: Boolean): Boolean =
    if (fullScreenSnow) isUncovered else isStageOnScreen

/** Whether the pads or keys can be played: nothing covers them, nor does Quick or Pro where [arrangement] opens it over them. */
internal fun isInstrumentPlayable(playView: PlayView, isUncovered: Boolean, arrangement: ScreenArrangement): Boolean =
    isUncovered && (playView == PlayView.Stage || !arrangement.usesFullScreenFxOverlay())
