package com.pdcraft.zenezing.services.state.impl

import com.pdcraft.zenezing.domain.bank.FIRST_BANK
import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.catalogue.ParameterId
import com.pdcraft.zenezing.domain.pitch.PitchState
import com.pdcraft.zenezing.domain.presets.FactoryPresets
import com.pdcraft.zenezing.domain.presets.PresetId
import com.pdcraft.zenezing.domain.presets.PresetLibrary
import com.pdcraft.zenezing.services.state.api.Action
import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.DuplicatePreset
import com.pdcraft.zenezing.services.state.api.PresetsLoaded
import com.pdcraft.zenezing.services.state.api.ResetAllPresets
import com.pdcraft.zenezing.services.state.api.ResetPreset
import com.pdcraft.zenezing.services.state.api.SelectPreset
import com.pdcraft.zenezing.services.state.api.SetParameter
import com.pdcraft.zenezing.services.state.api.SetTranspose
import com.pdcraft.zenezing.services.state.api.State
import com.pdcraft.zenezing.services.state.api.currentBankId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertSame

@Suppress("FunctionName")
class PresetFavouriteTests {
    private val rows = ParameterCatalogue.rows
    private val factory = FactoryPresets.defaultLibrary()
    private val u1 = PresetId("u1")

    private fun id(key: String): ParameterId = ParameterCatalogue.find(rows, key)!!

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
        assertEquals(factory.activePreset(), state.presets.library!!.activePreset())
        assertEquals(switchRevisionBefore + 1L, state.presets.switchRevision)
    }

    @Test
    fun ResetPreset_FavouriteWithShimmer_RestoresItsRows() {
        var state = loadedState()
        state = applied(state, SelectPreset(FactoryPresets.ID_TUBULAR_GLOCKENSPIEL_SHIMMER, ActionSource.User))
        state = applied(state, SetParameter(id("shimmer.amount"), 10f, ActionSource.User))

        state = applied(state, ResetPreset(FactoryPresets.ID_TUBULAR_GLOCKENSPIEL_SHIMMER, ActionSource.User))

        val bundled = factory.presets.first { it.id == FactoryPresets.ID_TUBULAR_GLOCKENSPIEL_SHIMMER }
        assertEquals(bundled.rows.getValue("shimmer.amount"), state.base(id("shimmer.amount")))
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
    fun ResetPreset_ReadOnlyNewerSchema_NoChange() {
        val newer = factory.copy(schemaVersion = PresetLibrary.CURRENT_SCHEMA_VERSION + 1, readOnlyNewerSchema = true)
        val state = loadedState(newer)
        assertSame(Result.NoChange, reduce(state, ResetPreset(newer.activeId, ActionSource.User)))
    }

    @Test
    fun ResetAllPresets_OwnSoundPlaying_FallsBackToTheFirstFavourite() {
        var state = loadedState()
        state = applied(state, DuplicatePreset(FactoryPresets.ID_RECORDER, u1, ActionSource.User))
        state = applied(state, SelectPreset(u1, ActionSource.User))

        state = applied(state, ResetAllPresets(ActionSource.User))

        assertEquals(factory.presets, state.presets.library!!.presets)
        assertEquals(factory.activeId, state.presets.library.activeId)
        assertEquals(FIRST_BANK, currentBankId(state.bank))
    }

    @Test
    fun ResetAllPresets_OtherFactoryFavouritePlaying_FactoryActiveSoundPlays() {
        var state = loadedState()
        state = applied(state, SelectPreset(FactoryPresets.ID_HAND_CHIMES, ActionSource.User))
        state = applied(state, SetParameter(id("delay.mix"), 80f, ActionSource.User))

        state = applied(state, ResetAllPresets(ActionSource.User))

        assertEquals(factory.activeId, state.presets.library!!.activeId)
        assertEquals(rowDefault("delay.mix"), state.base(id("delay.mix")))
        assertEquals(FIRST_BANK, currentBankId(state.bank))
    }

    @Test
    fun ResetAllPresets_ReadOnlyNewerSchema_NoChange() {
        val newer = factory.copy(schemaVersion = PresetLibrary.CURRENT_SCHEMA_VERSION + 1, readOnlyNewerSchema = true)
        val state = loadedState(newer)
        assertSame(Result.NoChange, reduce(state, ResetAllPresets(ActionSource.User)))
    }
}
