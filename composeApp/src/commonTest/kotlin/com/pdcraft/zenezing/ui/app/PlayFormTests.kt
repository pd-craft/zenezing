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
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@Suppress("FunctionName")
class PlayFormTests {
    private fun keys(shown: PianoShown, viewOpen: Boolean = false) = ShownPiano.Keys(shown, viewOpen)

    private fun padsForm(pages: PageForm) =
        PlayForm(
            header = HeaderForm.Row,
            favourites = FavouritesPlace.OwnRow,
            pages = pages,
            quick = QuickLayout.TabsAbove,
            hasPadsOverlay = true,
        )

    private fun pianoForm(favourites: FavouritesPlace) =
        PlayForm(
            header = HeaderForm.Strip(PianoViewButton.Shown(PianoView.Wide)),
            favourites = favourites,
            pages = PageForm.FullScreen,
            quick = QuickLayout.TabsBeside,
            hasPadsOverlay = false,
        )

    private val pianoWithRoom = ScreenArrangement.Piano(PianoHeights(viewDp = 1f, keysDp = 300f))
    private val pianoWithoutRoom = ScreenArrangement.Piano(PianoHeights(viewDp = 0f, keysDp = 300f))

    /** The snow's condition as the app joins it from the view, the cover and the arrangement. */
    private fun snowStarts(fullScreenSnow: Boolean, view: PlayView, isUncovered: Boolean, arrangement: ScreenArrangement): Boolean =
        canSnowStart(fullScreenSnow, isUncovered, isStageOnScreen(isStageOpen(view, isUncovered), arrangement))

    @Test
    fun Pads_OpenPagesFullScreenOnlyOnCompact() {
        val pages =
            mapOf(
                WindowSizeClassBucket.Compact to PageForm.FullScreen,
                WindowSizeClassBucket.Medium to PageForm.SidePane,
                WindowSizeClassBucket.Expanded to PageForm.SidePane,
            )
        for (sizeClass in WindowSizeClassBucket.entries) {
            assertEquals(padsForm(pages.getValue(sizeClass)), playForm(ShownPiano.None, PianoView.Wide, sizeClass), "$sizeClass")
        }
    }

    @Test
    fun Pads_DoNotReadThePianoView() {
        for (view in PianoView.entries) {
            assertEquals(padsForm(PageForm.FullScreen), playForm(ShownPiano.None, view, WindowSizeClassBucket.Compact), "$view")
        }
    }

    @Test
    fun Piano_KeepsTheFavouritesInItsStripExceptOnCompact() {
        val places =
            mapOf(
                WindowSizeClassBucket.Compact to FavouritesPlace.OwnRow,
                WindowSizeClassBucket.Medium to FavouritesPlace.Strip,
                WindowSizeClassBucket.Expanded to FavouritesPlace.Strip,
            )
        for (sizeClass in WindowSizeClassBucket.entries) {
            val form = playForm(keys(PianoShown.Wide), PianoView.Wide, sizeClass)
            assertEquals(pianoForm(places.getValue(sizeClass)), form, "$sizeClass")
        }
    }

    @Test
    fun PianoViewButton_ShowsTheChosenView_AlsoWhereTwoRowsTurnDense() {
        val shownByView =
            mapOf(
                PianoView.Wide to keys(PianoShown.Wide),
                PianoView.Dense to keys(PianoShown.Dense),
                PianoView.TwoRows to keys(PianoShown.TwoRows),
            )
        for ((view, piano) in shownByView) {
            val header = playForm(piano, view, WindowSizeClassBucket.Expanded).header
            assertEquals(HeaderForm.Strip(PianoViewButton.Shown(view)), header, "$view")
        }
        val withQuickOpen = playForm(keys(PianoShown.Dense, viewOpen = true), PianoView.TwoRows, WindowSizeClassBucket.Expanded)
        assertEquals(HeaderForm.Strip(PianoViewButton.Shown(PianoView.TwoRows)), withQuickOpen.header)
    }

    @Test
    fun DrumKit_KeepsThePianosFormWithoutAViewButton() {
        for (view in PianoView.entries) {
            val form = playForm(keys(PianoShown.Kit), view, WindowSizeClassBucket.Expanded)
            assertEquals(pianoForm(FavouritesPlace.Strip).copy(header = HeaderForm.Strip(PianoViewButton.None)), form, "$view")
        }
    }

    @Test
    fun PopUp_CoversTheInstrumentInEachPageForm() {
        for (pages in PageForm.entries) {
            assertTrue(isUncovered(emptyList(), pages), "$pages")
            for (popUp in listOf(Layer.BankPicker, Layer.PadLayoutPicker)) {
                assertFalse(isUncovered(listOf(popUp), pages), "$popUp $pages")
                assertFalse(isUncovered(listOf(Layer.Settings, popUp), pages), "$popUp over Settings, $pages")
            }
        }
    }

    @Test
    fun Page_CoversTheInstrumentOnlyFullScreen() {
        for (page in listOf(Layer.Settings, Layer.About, Layer.Help)) {
            assertTrue(isUncovered(listOf(page), PageForm.SidePane), "$page")
            assertFalse(isUncovered(listOf(page), PageForm.FullScreen), "$page")
        }
        assertTrue(isUncovered(listOf(Layer.Settings, Layer.About), PageForm.SidePane))
        assertFalse(isUncovered(listOf(Layer.Settings, Layer.About), PageForm.FullScreen))
    }

    @Test
    fun Stage_IsOpenOnlyAsTheUncoveredView() {
        for (view in PlayView.entries) {
            assertEquals(view == PlayView.Stage, isStageOpen(view, isUncovered = true), "$view")
            assertFalse(isStageOpen(view, isUncovered = false), "$view covered")
        }
    }

    @Test
    fun Stage_IsNotOnScreenWhereThePianoLeavesItNoRoom() {
        for (arrangement in listOf(ScreenArrangement.PhonePortrait, ScreenArrangement.ExpandedLandscape, pianoWithRoom)) {
            assertTrue(isStageOnScreen(isStageOpen = true, arrangement), "$arrangement")
            assertFalse(isStageOnScreen(isStageOpen = false, arrangement), "$arrangement, not open")
        }
        assertFalse(isStageOnScreen(isStageOpen = true, pianoWithoutRoom))
    }

    @Test
    fun Snow_StartsInEachUncoveredViewWithFullScreenSnow() {
        for (view in PlayView.entries) {
            for (arrangement in listOf(ScreenArrangement.PhonePortrait, pianoWithRoom, pianoWithoutRoom)) {
                assertTrue(snowStarts(fullScreenSnow = true, view, isUncovered = true, arrangement), "$view $arrangement")
                assertFalse(snowStarts(fullScreenSnow = true, view, isUncovered = false, arrangement), "$view $arrangement covered")
            }
        }
    }

    @Test
    fun Snow_StartsOnlyInAStageOnScreenWithoutFullScreenSnow() {
        for (view in PlayView.entries) {
            for (arrangement in listOf(ScreenArrangement.PhonePortrait, pianoWithRoom)) {
                val starts = snowStarts(fullScreenSnow = false, view, isUncovered = true, arrangement)
                assertEquals(view == PlayView.Stage, starts, "$view $arrangement")
                assertFalse(snowStarts(fullScreenSnow = false, view, isUncovered = false, arrangement), "$view $arrangement covered")
            }
            assertFalse(snowStarts(fullScreenSnow = false, view, isUncovered = true, pianoWithoutRoom), "$view, no room")
        }
    }

    @Test
    fun Instrument_IsPlayableUnlessCoveredOrUnderAFullScreenView() {
        for (view in PlayView.entries) {
            for (arrangement in listOf(ScreenArrangement.PhonePortrait, pianoWithRoom, pianoWithoutRoom)) {
                assertTrue(isInstrumentPlayable(view, isUncovered = true, arrangement), "$view $arrangement")
                assertFalse(isInstrumentPlayable(view, isUncovered = false, arrangement), "$view $arrangement covered")
            }
            val besideFullScreenFx = isInstrumentPlayable(view, isUncovered = true, ScreenArrangement.PhonePortraitFullScreenFx)
            assertEquals(view == PlayView.Stage, besideFullScreenFx, "$view, full-screen effects")
        }
    }
}
