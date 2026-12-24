package com.pdcraft.zenezing.services.state.impl

import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.settings.Settings
import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.Back
import com.pdcraft.zenezing.services.state.api.Layer
import com.pdcraft.zenezing.services.state.api.OpenLayer
import com.pdcraft.zenezing.services.state.api.PlayView
import com.pdcraft.zenezing.services.state.api.SetShowFxTabs
import com.pdcraft.zenezing.services.state.api.SetShowPro
import com.pdcraft.zenezing.services.state.api.SettingsLoaded
import com.pdcraft.zenezing.services.state.api.ShowView
import com.pdcraft.zenezing.services.state.api.State
import com.pdcraft.zenezing.services.state.api.consumesBack
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.test.assertTrue

@Suppress("FunctionName")
class PlayViewTests {
    // Both optional views shown: Pro is off by default.
    private val initial = State.initial(ParameterCatalogue.rows).withSettings(Settings(showPro = true))

    @Test
    fun ShowView_SwitchesBetweenShownViews() {
        val quick = assertIs<Result.Applied>(reduce(initial, ShowView(PlayView.Quick, ActionSource.User))).state
        assertEquals(PlayView.Quick, quick.playView)
        val pro = assertIs<Result.Applied>(reduce(quick, ShowView(PlayView.Pro, ActionSource.User))).state
        assertEquals(PlayView.Pro, pro.playView)
        val stage = assertIs<Result.Applied>(reduce(pro, ShowView(PlayView.Stage, ActionSource.User))).state
        assertEquals(PlayView.Stage, stage.playView)
        assertSame(Result.NoChange, reduce(stage, ShowView(PlayView.Stage, ActionSource.User)))
    }

    @Test
    fun ShowView_HiddenViewIsNoChange() {
        val noQuick = assertIs<Result.Applied>(reduce(initial, SetShowFxTabs(show = false, ActionSource.User))).state
        assertSame(Result.NoChange, reduce(noQuick, ShowView(PlayView.Quick, ActionSource.User)))
        assertEquals(PlayView.Stage, noQuick.playView)
        val noPro = assertIs<Result.Applied>(reduce(initial, SetShowPro(show = false, ActionSource.User))).state
        assertSame(Result.NoChange, reduce(noPro, ShowView(PlayView.Pro, ActionSource.User)))
        assertEquals(PlayView.Stage, noPro.playView)
    }

    @Test
    fun Back_ClosesTopLayerThenQuickOrProThenLeavesToSystem() {
        val pro = assertIs<Result.Applied>(reduce(initial, ShowView(PlayView.Pro, ActionSource.User))).state
        val layered = assertIs<Result.Applied>(reduce(pro, OpenLayer(Layer.Settings, ActionSource.User))).state
        assertTrue(consumesBack(layered))
        val closed = assertIs<Result.Applied>(reduce(layered, Back(ActionSource.User))).state
        assertEquals(emptyList(), closed.layers)
        assertEquals(PlayView.Pro, closed.playView)
        assertTrue(consumesBack(closed))
        val stage = assertIs<Result.Applied>(reduce(closed, Back(ActionSource.User))).state
        assertEquals(PlayView.Stage, stage.playView)
        assertFalse(consumesBack(stage))
        assertSame(Result.NoChange, reduce(stage, Back(ActionSource.User)))
    }

    @Test
    fun ConsumesBack_FalseOnStageWithNoLayer() {
        assertFalse(consumesBack(initial))
        val about = assertIs<Result.Applied>(reduce(initial, OpenLayer(Layer.About, ActionSource.User))).state
        assertTrue(consumesBack(about))
        val closed = assertIs<Result.Applied>(reduce(about, Back(ActionSource.User))).state
        assertFalse(consumesBack(closed))
        val quick = assertIs<Result.Applied>(reduce(closed, ShowView(PlayView.Quick, ActionSource.User))).state
        assertTrue(consumesBack(quick))
    }

    @Test
    fun HidingTheShownViewReturnsToStage() {
        val quick = assertIs<Result.Applied>(reduce(initial, ShowView(PlayView.Quick, ActionSource.User))).state
        val quickHidden = assertIs<Result.Applied>(reduce(quick, SetShowFxTabs(show = false, ActionSource.User))).state
        assertEquals(PlayView.Stage, quickHidden.playView)
        assertEquals(false, quickHidden.settings.showFxTabs)
        // A hidden view that is not on screen does not move the view on screen.
        val pro = assertIs<Result.Applied>(reduce(quickHidden, ShowView(PlayView.Pro, ActionSource.User))).state
        val quickBack = assertIs<Result.Applied>(reduce(pro, SetShowFxTabs(show = true, ActionSource.User))).state
        val quickOff = assertIs<Result.Applied>(reduce(quickBack, SetShowFxTabs(show = false, ActionSource.User))).state
        assertEquals(PlayView.Pro, quickOff.playView)
        val proHidden = assertIs<Result.Applied>(reduce(quickOff, SetShowPro(show = false, ActionSource.User))).state
        assertEquals(PlayView.Stage, proHidden.playView)
    }

    @Test
    fun LoadedSettingsThatHideTheShownView_ReturnToStage() {
        val pro = assertIs<Result.Applied>(reduce(initial, ShowView(PlayView.Pro, ActionSource.User))).state
        // With and without a phone row that changes too: the two take different ways.
        for (phoneRows in listOf(emptyMap(), mapOf("output.limiter" to 0f))) {
            val loaded = assertIs<Result.Applied>(reduce(pro, SettingsLoaded(Settings(showPro = false), phoneRows))).state
            assertEquals(PlayView.Stage, loaded.playView, "$phoneRows")
            val kept = assertIs<Result.Applied>(reduce(pro, SettingsLoaded(Settings(showFxTabs = false, showPro = true), phoneRows))).state
            assertEquals(PlayView.Pro, kept.playView, "$phoneRows")
        }
    }

    @Test
    fun BothHidden_OnlyStageLeft() {
        val noQuick = assertIs<Result.Applied>(reduce(initial, SetShowFxTabs(show = false, ActionSource.User))).state
        val noBoth = assertIs<Result.Applied>(reduce(noQuick, SetShowPro(show = false, ActionSource.User))).state
        assertEquals(PlayView.Stage, noBoth.playView)
        assertSame(Result.NoChange, reduce(noBoth, ShowView(PlayView.Quick, ActionSource.User)))
        assertSame(Result.NoChange, reduce(noBoth, ShowView(PlayView.Pro, ActionSource.User)))
        assertFalse(consumesBack(noBoth))
    }

    @Test
    fun Log_ShowViewLineNamesTheView() {
        var nowNs = 0L
        val store = testStore(ParameterCatalogue.rows, clock = { nowNs })
        nowNs = 1_000_000_000L
        store.dispatch(ShowView(PlayView.Quick, ActionSource.User))
        val lines = actionLogLines(store.actionLog, ParameterCatalogue.rows, nowNs = 3_000_000_000L)
        assertEquals("ZENEZING store: -2.000 s User ShowView Quick 0.0 -> 1.0 Applied", lines[1])
    }
}
