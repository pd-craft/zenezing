package com.pdcraft.zenezing.services.state.impl

import com.pdcraft.zenezing.domain.bank.BankFailure
import com.pdcraft.zenezing.domain.bank.BankId
import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.catalogue.ParameterId
import com.pdcraft.zenezing.domain.presets.FactoryPresets
import com.pdcraft.zenezing.domain.settings.Settings
import com.pdcraft.zenezing.domain.settings.ThemeMode
import com.pdcraft.zenezing.domain.touch.PadIndex
import com.pdcraft.zenezing.domain.touch.PadLayoutMode
import com.pdcraft.zenezing.services.state.api.Action
import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.BankLoadFailed
import com.pdcraft.zenezing.services.state.api.Celebrate
import com.pdcraft.zenezing.services.state.api.ChangeSubscriber
import com.pdcraft.zenezing.services.state.api.DemoCause
import com.pdcraft.zenezing.services.state.api.GestureEnded
import com.pdcraft.zenezing.services.state.api.GestureStarted
import com.pdcraft.zenezing.services.state.api.Layer
import com.pdcraft.zenezing.services.state.api.OpenLayer
import com.pdcraft.zenezing.services.state.api.PadHit
import com.pdcraft.zenezing.services.state.api.PlayView
import com.pdcraft.zenezing.services.state.api.PresetsLoaded
import com.pdcraft.zenezing.services.state.api.SelectBank
import com.pdcraft.zenezing.services.state.api.SelectPreset
import com.pdcraft.zenezing.services.state.api.SetDemoPlaying
import com.pdcraft.zenezing.services.state.api.SetPadLayout
import com.pdcraft.zenezing.services.state.api.SetShowPro
import com.pdcraft.zenezing.services.state.api.SetTheme
import com.pdcraft.zenezing.services.state.api.SettingsLoaded
import com.pdcraft.zenezing.services.state.api.ShowView
import com.pdcraft.zenezing.services.state.api.State
import com.pdcraft.zenezing.services.state.api.demoDue
import com.pdcraft.zenezing.services.state.api.demoOffered
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.test.assertTrue

@Suppress("FunctionName")
class DemoStateTests {
    private val rows = ParameterCatalogue.rows
    private val user = ActionSource.User
    private val on = SetDemoPlaying(on = true, DemoCause.FirstStart)
    private val off = SetDemoPlaying(on = false, DemoCause.TakeEnd)

    /** The first start once its bank plays: the bare Stage, 3 × 3, no demo yet. */
    private val ready = readyStore().state.value
    private val playing = applied(ready, on)

    private fun readyStore(): Store =
        testStore(rows).apply {
            loadBank("a", pitched = true)
            applyBank()
        }

    private fun applied(state: State, vararg actions: Action): State =
        actions.fold(state) { before, action -> assertIs<Result.Applied>(reduce(before, action), "$action").state }

    @Test
    fun On_SetsPlayingAndPlayed_AndNoOtherSetting() {
        assertFalse(ready.demoPlaying)
        assertTrue(playing.demoPlaying)
        assertEquals(ready.settings.copy(demoPlayed = true), playing.settings)
        assertSame(ready.bank, playing.bank)
        assertSame(Result.NoChange, reduce(playing, SetDemoPlaying(on = true, DemoCause.PlayButton)))
    }

    @Test
    fun On_FromTheHelpPage_ClosesEveryLayerAndShowsStage() {
        val help =
            applied(
                ready,
                SetShowPro(show = true, user),
                ShowView(PlayView.Pro, user),
                OpenLayer(Layer.Settings, user),
                OpenLayer(Layer.Help, user),
            )
        val started = applied(help, SetDemoPlaying(on = true, DemoCause.HelpPage))
        assertTrue(started.demoPlaying)
        assertEquals(emptyList(), started.layers)
        assertEquals(PlayView.Stage, started.playView)
    }

    @Test
    fun On_WithoutAPlayingBank_IsRefused() {
        assertSame(Result.NoChange, reduce(State.initial(rows), on))
        val loading = applied(ready, SelectBank(BankId("b"), user))
        assertSame(Result.NoChange, reduce(loading, on))
        // The engine keeps the bank before a failed one, so hits play.
        val failed = applied(loading, BankLoadFailed(BankId("b"), BankFailure.InvalidClip, loading.bank.request, ActionSource.Loader))
        assertTrue(applied(failed, on).demoPlaying)
    }

    @Test
    fun On_OffTheGridLayout_IsRefused() {
        for (layout in PadLayoutMode.entries - PadLayoutMode.Grid3x3) {
            assertSame(Result.NoChange, reduce(applied(ready, SetPadLayout(layout, user)), on), "$layout")
        }
    }

    @Test
    fun Off_ChangesNothingElse() {
        val stopped = applied(playing, off)
        assertFalse(stopped.demoPlaying)
        assertSame(playing.settings, stopped.settings)
        assertSame(playing.layers, stopped.layers)
        assertEquals(playing.playView, stopped.playView)
        assertSame(playing.bank, stopped.bank)
        assertSame(Result.NoChange, reduce(stopped, off))
    }

    // A touch in the calm before the first start: the player has begun by themselves.
    @Test
    fun Off_BeforeTheFirstStart_CountsAsPlayed() {
        val givenUp = applied(ready, SetDemoPlaying(on = false, DemoCause.Touch))
        assertFalse(givenUp.demoPlaying)
        assertEquals(ready.settings.copy(demoPlayed = true), givenUp.settings)
        assertFalse(demoDue(givenUp))
        assertSame(Result.NoChange, reduce(givenUp, off))
        assertTrue(applied(givenUp, SetDemoPlaying(on = true, DemoCause.PlayButton)).demoPlaying)
    }

    @Test
    fun ViewLayerLayoutOrBankChange_StopsIt_AndStillApplies() {
        val bothViews = applied(ready, SetShowPro(show = true, user), on)
        for (view in PlayView.entries - PlayView.Stage) {
            val state = applied(bothViews, ShowView(view, user))
            assertFalse(state.demoPlaying, "$view")
            assertEquals(view, state.playView)
        }
        for (layer in Layer.entries) {
            val state = applied(playing, OpenLayer(layer, user))
            assertFalse(state.demoPlaying, "$layer")
            assertEquals(listOf(layer), state.layers)
        }
        val otherLayout = applied(playing, SetPadLayout(PadLayoutMode.Major15, user))
        assertFalse(otherLayout.demoPlaying)
        assertEquals(PadLayoutMode.Major15, otherLayout.settings.padLayout)
        val loadedLayout = applied(playing, SettingsLoaded(Settings(padLayout = PadLayoutMode.WickiFull), emptyMap()))
        assertFalse(loadedLayout.demoPlaying)
        val otherBank = applied(playing, SelectBank(BankId("b"), user))
        assertFalse(otherBank.demoPlaying)
        assertEquals(1L, otherBank.bank.request.value - playing.bank.request.value)
    }

    @Test
    fun SoundOfAnotherBank_StopsIt() {
        val library = FactoryPresets.defaultLibrary()
        val store = testStore(rows)
        store.dispatch(PresetsLoaded(library, library))
        store.loadBank(library.activePreset().bank.value, pitched = true)
        store.applyBank()
        store.dispatch(on)
        assertTrue(store.state.value.demoPlaying)
        val other = library.presets.first { it.bank != library.activePreset().bank }
        store.dispatch(SelectPreset(other.id, user))
        assertFalse(store.state.value.demoPlaying)
    }

    @Test
    fun WhatTheDemoItselfCauses_AndOtherSettings_KeepItPlaying() {
        val slid = applied(playing, GestureStarted(1L, 10f, 10f, user), GestureEnded(1L, user), Celebrate(1, user))
        assertTrue(slid.demoPlaying)
        assertTrue(applied(playing, SetTheme(ThemeMode.Dark, user)).demoPlaying)
        assertSame(Result.NoChange, reduce(playing, PadHit(PadIndex(0), user)))
        assertSame(Result.NoChange, reduce(playing, ShowView(PlayView.Stage, user)))
    }

    @Test
    fun DemoDue_NeedsEachConditionAlone() {
        assertTrue(demoDue(ready))
        assertFalse(demoDue(ready.withSettings(ready.settings.copy(demoPlayed = true))), "played")
        assertFalse(demoDue(State.initial(rows)), "no bank")
        assertFalse(demoDue(applied(ready, OpenLayer(Layer.About, user))), "layer")
        assertFalse(demoDue(applied(ready, ShowView(PlayView.Quick, user))), "view")
        assertFalse(demoDue(applied(ready, SetPadLayout(PadLayoutMode.HarmonicFull, user))), "layout")
    }

    @Test
    fun DemoOffered_NeedsEachConditionAlone() {
        assertTrue(demoOffered(ready))
        assertTrue(demoOffered(applied(playing, off)), "played before")
        assertTrue(demoOffered(State.initial(rows)), "no bank yet")
        assertFalse(demoOffered(applied(ready, OpenLayer(Layer.About, user))), "layer")
        assertFalse(demoOffered(applied(ready, ShowView(PlayView.Quick, user))), "view")
        assertFalse(demoOffered(applied(ready, SetPadLayout(PadLayoutMode.HarmonicFull, user))), "layout")
    }

    // The save handler saves on a settings event: the first start raises one, a stop or a second start none.
    @Test
    fun Played_IsASettingsChangeOnlyOnTheFirstStart() {
        val store = readyStore()
        store.flush()
        var settingsChanges = 0
        store.subscribe(
            object : ChangeSubscriber {
                override fun onParameterChanged(id: ParameterId, state: State) = Unit

                override fun onBankChanged(state: State) = Unit

                override fun onSettingsChanged(state: State) {
                    settingsChanges++
                }
            },
        )
        store.dispatch(on)
        assertTrue(store.isDirty)
        store.flush()
        assertEquals(1, settingsChanges)
        for (action in listOf(off, SetDemoPlaying(on = true, DemoCause.PlayButton))) {
            store.dispatch(action)
            assertEquals(action.on, store.state.value.demoPlaying)
            assertFalse(store.isDirty, "$action")
        }
    }

    @Test
    fun Log_NamesTheSwitchAndItsCause() {
        val store = readyStore()
        val before = store.actionLog.count
        store.dispatch(on)
        store.dispatch(SetDemoPlaying(on = false, DemoCause.Touch))
        val lines = actionLogLines(store.actionLog, rows, nowNs = 0L).drop(1 + before)
        assertEquals(2, lines.size)
        assertTrue(lines[0].endsWith("User SetDemoPlaying on FirstStart 0.0 -> 1.0 Applied"), lines[0])
        assertTrue(lines[1].endsWith("User SetDemoPlaying off Touch 1.0 -> 0.0 Applied"), lines[1])
    }
}
