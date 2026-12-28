package com.pdcraft.zenezing.services.state.impl

import com.pdcraft.zenezing.domain.bank.FIRST_BANK
import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.catalogue.ParameterId
import com.pdcraft.zenezing.domain.json.SavedValue
import com.pdcraft.zenezing.domain.pitch.PitchState
import com.pdcraft.zenezing.domain.presets.FactoryPresets
import com.pdcraft.zenezing.domain.presets.PresetId
import com.pdcraft.zenezing.domain.presets.PresetLibrary
import com.pdcraft.zenezing.domain.presets.PresetName
import com.pdcraft.zenezing.domain.presets.SavedPresets
import com.pdcraft.zenezing.domain.presets.mergeSaved
import com.pdcraft.zenezing.domain.presets.savedPresets
import com.pdcraft.zenezing.services.state.api.Action
import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.BankState
import com.pdcraft.zenezing.services.state.api.DuplicatePreset
import com.pdcraft.zenezing.services.state.api.PresetsLoaded
import com.pdcraft.zenezing.services.state.api.ResetAllPresets
import com.pdcraft.zenezing.services.state.api.ResetPreset
import com.pdcraft.zenezing.services.state.api.SelectPreset
import com.pdcraft.zenezing.services.state.api.SetParameter
import com.pdcraft.zenezing.services.state.api.SetTranspose
import com.pdcraft.zenezing.services.state.api.State
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertSame

@Suppress("FunctionName")
class PresetFavouriteTests {
    private val rows = ParameterCatalogue.rows
    private val factory = FactoryPresets.defaultLibrary()
    private val u1 = PresetId("u1")

    private fun id(key: String): ParameterId = ParameterCatalogue.idOf(rows, key)

    private fun rowDefault(key: String): Float = rows[id(key).index].default

    private fun loadedState(library: PresetLibrary = factory): State =
        applied(State.initial(rows), PresetsLoaded(library, factory))

    private fun applied(state: State, action: Action): State = assertIs<Result.Applied>(reduce(state, action)).state

    @Test
    fun ResetPreset_PlayingFactorySound_BackToBundledValues() {
        var state = loadedState()
        state = applied(state, SetParameter(id("delay.mix"), 80f, ActionSource.User))
        state = applied(state, SetTranspose(3, ActionSource.User))
        val switchRevisionBefore = state.presets.switchRevision

        state = applied(state, ResetPreset(FactoryPresets.ID_RECORDER, ActionSource.User))

        assertEquals(rowDefault("delay.mix"), state.base(id("delay.mix")))
        assertEquals(PitchState(), state.pitch)
        assertEquals(factory.activePreset(), state.loadedSounds().library.activePreset())
        assertEquals(switchRevisionBefore + 1L, state.presets.switchRevision)
    }

    @Test
    fun ResetPreset_FavouriteWithRows_RestoresItsRows() {
        var state = loadedState()
        state = applied(state, SelectPreset(FactoryPresets.ID_TUBULAR_GLOCKENSPIEL_SHIMMER, ActionSource.User))
        state = applied(state, SetParameter(id("reverb.size"), 10f, ActionSource.User))

        state = applied(state, ResetPreset(FactoryPresets.ID_TUBULAR_GLOCKENSPIEL_SHIMMER, ActionSource.User))

        val bundled = factory.presets.first { it.id == FactoryPresets.ID_TUBULAR_GLOCKENSPIEL_SHIMMER }
        assertEquals(bundled.rows.getValue("reverb.size"), state.base(id("reverb.size")))
    }

    // An own Sound took the place of the unpinned Cello; the reset pins it again, one too many.
    @Test
    fun ResetPreset_BringsBackAPin_TheLimitHolds_AsAfterARestart() {
        val cello = factory.presets.first { it.id == FactoryPresets.ID_CELLO }
        val own = cello.copy(id = u1, name = PresetName.Default(1))
        val library = mergeSaved(SavedPresets(SavedValue.Present(cello.id), listOf(cello.copy(pinned = false), own)), factory)
        assertEquals(listOf(false, true), listOf(cello.id, u1).map { id -> library.presets.first { it.id == id }.pinned })

        val reset = applied(loadedState(library), ResetPreset(cello.id, ActionSource.User)).loadedSounds().library

        assertEquals(factory.presets + own.copy(pinned = false), reset.presets)
        val restarted = mergeSaved(savedPresets(reset, factory, rows), factory)
        assertEquals(reset.presets.map { it.id to it.pinned }, restarted.presets.map { it.id to it.pinned })
    }

    @Test
    fun ResetPreset_OtherIdOrOwnSound_NoChange() {
        var state = loadedState()
        assertSame(Result.NoChange, reduce(state, ResetPreset(FactoryPresets.ID_CELLO, ActionSource.User)))

        state = applied(state, DuplicatePreset(FactoryPresets.ID_RECORDER, u1, ActionSource.User))
        state = applied(state, SelectPreset(u1, ActionSource.User))
        assertSame(Result.NoChange, reduce(state, ResetPreset(u1, ActionSource.User)))
    }

    @Test
    fun ResetAllPresets_OwnSoundPlaying_FallsBackToTheFirstFavourite() {
        var state = loadedState()
        state = applied(state, DuplicatePreset(FactoryPresets.ID_RECORDER, u1, ActionSource.User))
        state = applied(state, SelectPreset(u1, ActionSource.User))

        state = applied(state, ResetAllPresets(ActionSource.User))

        assertEquals(factory.presets, state.loadedSounds().library.presets)
        assertEquals(factory.activeId, state.loadedSounds().library.activeId)
        assertEquals(FIRST_BANK, assertIs<BankState.Requested>(state.bank).bankId)
    }

    @Test
    fun ResetAllPresets_OtherFactoryFavouritePlaying_FactoryActiveSoundPlays() {
        var state = loadedState()
        state = applied(state, SelectPreset(FactoryPresets.ID_HAND_CHIMES, ActionSource.User))
        state = applied(state, SetParameter(id("delay.mix"), 80f, ActionSource.User))

        state = applied(state, ResetAllPresets(ActionSource.User))

        assertEquals(factory.activeId, state.loadedSounds().library.activeId)
        assertEquals(rowDefault("delay.mix"), state.base(id("delay.mix")))
        assertEquals(FIRST_BANK, assertIs<BankState.Requested>(state.bank).bankId)
    }

}
