package com.pdcraft.zenezing.services.state.impl

import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.settings.Settings
import com.pdcraft.zenezing.domain.touch.PadLayoutMode
import com.pdcraft.zenezing.domain.touch.PadTiling
import com.pdcraft.zenezing.domain.touch.PianoShown
import com.pdcraft.zenezing.domain.touch.PianoView
import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.PlayView
import com.pdcraft.zenezing.services.state.api.ShowView
import com.pdcraft.zenezing.services.state.api.ShownPiano
import com.pdcraft.zenezing.services.state.api.State
import com.pdcraft.zenezing.services.state.api.shownPiano
import kotlin.test.Test
import kotlin.test.assertEquals

/** What is shown on every layout: the keys on one of piano keys, none on one of pads. */
@Suppress("FunctionName")
class ShownPianoTests {
    private fun start(layout: PadLayoutMode, view: PianoView): Store {
        val rows = ParameterCatalogue.rows
        return testStore(rows, initial = State.initial(rows).withSettings(Settings(padLayout = layout, pianoView = view, showPro = true)))
    }

    private fun assertShown(keys: PianoShown, viewOpen: Boolean, store: Store) {
        val state = store.state.value
        val layout = state.settings.padLayout
        val expected = if (layout.tiling == PadTiling.Keys) ShownPiano.Keys(keys, viewOpen) else ShownPiano.None
        assertEquals(expected, shownPiano(state), "$layout, ${state.settings.pianoView}, ${state.playView}")
    }

    // No bank yet counts as pitched. Quick and Pro both leave the keys half the height, where two rows turn dense.
    @Test
    fun ShownPiano_FollowsTheChosenViewAndTheOpenOne() {
        for (layout in PadLayoutMode.entries) {
            assertShown(PianoShown.Wide, viewOpen = false, start(layout, PianoView.Wide))
            assertShown(PianoShown.Dense, viewOpen = false, start(layout, PianoView.Dense))
            val twoRows = start(layout, PianoView.TwoRows)
            assertShown(PianoShown.TwoRows, viewOpen = false, twoRows)
            for (open in listOf(PlayView.Quick, PlayView.Pro)) {
                twoRows.dispatch(ShowView(open, ActionSource.User))
                assertShown(PianoShown.Dense, viewOpen = true, twoRows)
            }
            twoRows.dispatch(ShowView(PlayView.Stage, ActionSource.User))
            assertShown(PianoShown.TwoRows, viewOpen = false, twoRows)
        }
    }

    // The bank the engine plays decides, not the one still loading.
    @Test
    fun ShownPiano_IsAKitsOnlyWhileTheEnginePlaysOne() {
        for (layout in PadLayoutMode.entries) {
            val store = start(layout, PianoView.TwoRows)
            store.loadBank("t", pitched = true)
            store.applyBank()
            assertShown(PianoShown.TwoRows, viewOpen = false, store)
            store.loadBank("kit", pitched = false)
            assertShown(PianoShown.TwoRows, viewOpen = false, store)
            store.applyBank()
            assertShown(PianoShown.Kit, viewOpen = false, store)
            store.loadBank("t", pitched = true)
            assertShown(PianoShown.Kit, viewOpen = false, store)
        }
    }
}
