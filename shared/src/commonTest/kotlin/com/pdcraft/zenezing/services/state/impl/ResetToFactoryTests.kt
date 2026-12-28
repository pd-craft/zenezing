package com.pdcraft.zenezing.services.state.impl

import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.catalogue.ParameterId
import com.pdcraft.zenezing.domain.catalogue.RowSaved
import com.pdcraft.zenezing.domain.presets.FactoryPresets
import com.pdcraft.zenezing.domain.presets.PresetId
import com.pdcraft.zenezing.domain.settings.Settings
import com.pdcraft.zenezing.domain.settings.changedSettings
import com.pdcraft.zenezing.services.state.api.Action
import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.Celebrate
import com.pdcraft.zenezing.services.state.api.ChangeSubscriber
import com.pdcraft.zenezing.services.state.api.DemoCause
import com.pdcraft.zenezing.services.state.api.DuplicatePreset
import com.pdcraft.zenezing.services.state.api.Layer
import com.pdcraft.zenezing.services.state.api.OpenLayer
import com.pdcraft.zenezing.services.state.api.PlayView
import com.pdcraft.zenezing.services.state.api.PresetsLoaded
import com.pdcraft.zenezing.services.state.api.ResetToFactory
import com.pdcraft.zenezing.services.state.api.SelectPreset
import com.pdcraft.zenezing.services.state.api.SetDemoPlaying
import com.pdcraft.zenezing.services.state.api.SetParameter
import com.pdcraft.zenezing.services.state.api.SetShowPro
import com.pdcraft.zenezing.services.state.api.SettingsLoaded
import com.pdcraft.zenezing.services.state.api.ShowView
import com.pdcraft.zenezing.services.state.api.State
import com.pdcraft.zenezing.services.state.api.demoDue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

@Suppress("FunctionName")
class ResetToFactoryTests {
    private val rows = ParameterCatalogue.rows
    private val factory = FactoryPresets.defaultLibrary()
    private val user = ActionSource.User
    private val reset = ResetToFactory(user)
    private val own = PresetId("own")
    private val phoneRows = rows.filter { it.saved == RowSaved.Phone }

    // Each phone row at the end of its range away from its default.
    private val changedPhoneRows = phoneRows.associate { it.key to if (it.default == it.min) it.max else it.min }

    /** A first start whose bank plays. */
    private fun startedStore(): Store =
        testStore(rows).apply {
            dispatch(PresetsLoaded(factory, factory))
            loadBank(factory.activePreset().bank.value, pitched = true)
            applyBank()
            flush()
        }

    private val start = startedStore().state.value

    private fun id(key: String): ParameterId = ParameterCatalogue.idOf(rows, key)

    private fun applied(state: State, vararg actions: Action): State =
        actions.fold(state) { before, action -> assertIs<Result.Applied>(reduce(before, action), "$action").state }

    /** Every setting and phone row changed, the factory Sound edited, an edited own Sound playing, Settings open. */
    private val changes =
        arrayOf(
            SettingsLoaded(changedSettings, changedPhoneRows),
            SetParameter(id("reverb.mix"), 41f, user),
            DuplicatePreset(factory.activeId, own, user),
            SelectPreset(own, user),
            SetParameter(id("delay.mix"), 57f, user),
            Celebrate(3, ActionSource.Engine),
            OpenLayer(Layer.Settings, user),
        )

    private fun assertFirstStart(state: State) {
        assertEquals(Settings(), state.settings)
        for (row in phoneRows) assertEquals(row.default, state.base(id(row.key)), row.key)
        for (index in rows.indices) assertEquals(start.base(ParameterId(index)), state.base(ParameterId(index)), rows[index].key)
        assertEquals(factory, state.loadedSounds().library)
        assertEquals(emptyList(), state.layers)
        assertEquals(PlayView.Stage, state.playView)
    }

    @Test
    fun Reset_GivesTheFirstStart_AndKeepsTheSessionCounter() {
        val before = applied(start, *changes)
        for (row in phoneRows) assertNotEquals(row.default, before.base(id(row.key)), row.key)
        assertEquals(own, before.loadedSounds().library.activeId)
        assertNotEquals(factory.activePreset(), before.loadedSounds().library.presets.first { it.id == factory.activeId })
        assertFalse(demoDue(before))

        val after = applied(before, reset)
        assertFirstStart(after)
        assertEquals(before.celebration, after.celebration)
        assertTrue(demoDue(after))
    }

    @Test
    fun Reset_FromAnotherView_ClosesEveryLayerAndShowsStage() {
        val before =
            applied(
                start,
                SetShowPro(show = true, user),
                ShowView(PlayView.Pro, user),
                OpenLayer(Layer.Settings, user),
                OpenLayer(Layer.Help, user),
            )
        assertFirstStart(applied(before, reset))
    }

    // On the bare Stage nothing else stops it: the bank plays on and the layout is the demo's.
    @Test
    fun Reset_StopsAPlayingDemo() {
        val playing = applied(start, SetDemoPlaying(on = true, DemoCause.FirstStart))
        val after = applied(playing, reset)
        assertFalse(after.demoPlaying)
        assertTrue(demoDue(after))
    }

    @Test
    fun Reset_BeforeTheSoundsAreLoaded_IsNoChange() {
        val loading = applied(State.initial(rows), SettingsLoaded(changedSettings, changedPhoneRows))
        assertSame(Result.NoChange, reduce(loading, reset))
    }

    // The engine and the save handler hear of it only by these events.
    @Test
    fun Store_RaisesSettingsPresetsAndEveryChangedRow_OnceEach() {
        val store = startedStore()
        for (action in changes) store.dispatch(action)
        store.flush()
        val before = store.state.value
        val changedRows = ArrayList<Int>()
        var settingsChanges = 0
        var presetsChanges = 0
        store.subscribe(
            object : ChangeSubscriber {
                override fun onParameterChanged(id: ParameterId, state: State) {
                    changedRows.add(id.index)
                }

                override fun onBankChanged(state: State) = Unit

                override fun onSettingsChanged(state: State) {
                    settingsChanges++
                }

                override fun onPresetsChanged(state: State) {
                    presetsChanges++
                }
            },
        )
        store.dispatch(reset)
        store.flush()
        assertEquals(1, settingsChanges)
        assertEquals(1, presetsChanges)
        val expected = rows.indices.filter { before.base(ParameterId(it)) != start.base(ParameterId(it)) }
        assertTrue(expected.containsAll((phoneRows.map { it.key } + "reverb.mix" + "delay.mix").map { id(it).index }))
        assertEquals(expected, changedRows.sorted())
    }
}
