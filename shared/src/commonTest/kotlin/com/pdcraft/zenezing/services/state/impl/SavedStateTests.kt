package com.pdcraft.zenezing.services.state.impl

import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.presets.FactoryPresets
import com.pdcraft.zenezing.domain.statefile.StateFile
import com.pdcraft.zenezing.domain.statefile.StateFileCodec
import com.pdcraft.zenezing.services.state.api.Action
import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.PresetsLoaded
import com.pdcraft.zenezing.services.state.api.ResetPreset
import com.pdcraft.zenezing.services.state.api.SelectPreset
import com.pdcraft.zenezing.services.state.api.SetParameter
import com.pdcraft.zenezing.services.state.api.State
import com.pdcraft.zenezing.services.state.api.stateFileOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

@Suppress("FunctionName")
class SavedStateTests {
    private val rows = ParameterCatalogue.rows
    private val factory = FactoryPresets.defaultLibrary()
    private val defaults = textOf(StateFileCodec.defaults(rows, factory))

    private fun textOf(file: StateFile): String = StateFileCodec.encode(file, rows, factory).decodeToString()

    private fun saved(state: State): String = textOf(stateFileOf(state)!!)

    private fun State.then(action: Action): State = assertIs<Result.Applied>(reduce(this, action)).state

    private fun edit(value: Float) =
        SetParameter(ParameterCatalogue.find(rows, "reverb.mix")!!, value, ActionSource.User)

    // The playing Sound is captured with every row; the factory file holds only some.
    @Test
    fun LoadedFactory_SavesNoSound_WhicheverSoundPlays() {
        assertNull(stateFileOf(State.initial(rows)))
        val loaded = State.initial(rows).then(PresetsLoaded(factory, factory))
        assertEquals(defaults, saved(loaded))
        for (sound in factory.presets.drop(1)) {
            val playing = loaded.then(SelectPreset(sound.id, ActionSource.User))
            assertTrue(""""activeId":"${sound.id.value}","presets":[]""" in saved(playing), sound.id.value)
        }
    }

    @Test
    fun EditedSound_IsSaved_UntilItIsReset() {
        val edited = State.initial(rows).then(PresetsLoaded(factory, factory)).then(edit(40f))
        assertTrue(""""id":"factory-recorder"""" in saved(edited))
        assertEquals(defaults, saved(edited.then(ResetPreset(factory.activeId, ActionSource.User))))
        assertEquals(defaults, saved(edited.then(edit(factory.activePreset().rows.getValue("reverb.mix")))))
    }
}
