package com.dpcraft.zenezing.services.state.impl

import com.dpcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.dpcraft.zenezing.domain.pitch.PitchMath
import com.dpcraft.zenezing.domain.pitch.PitchState
import com.dpcraft.zenezing.services.state.api.ActionSource
import com.dpcraft.zenezing.services.state.api.SetFineTuneCents
import com.dpcraft.zenezing.services.state.api.SetOctave
import com.dpcraft.zenezing.services.state.api.SetTranspose
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

@Suppress("FunctionName")
class PitchStateTests {
    @Test
    fun Reducer_ClampsPitchFieldsAndIgnoresNoOp() {
        val store = testStore(ParameterCatalogue.rows)
        val initial = store.state.value
        assertEquals(PitchState(0, 0, 0), initial.pitch)

        store.dispatch(SetTranspose(0, ActionSource.User))
        assertSame(initial, store.state.value)

        store.dispatch(SetTranspose(99, ActionSource.User))
        assertEquals(PitchMath.MAX_TRANSPOSE, store.state.value.pitch.transpose)
        store.dispatch(SetTranspose(-99, ActionSource.User))
        assertEquals(PitchMath.MIN_TRANSPOSE, store.state.value.pitch.transpose)

        store.dispatch(SetOctave(5, ActionSource.User))
        assertEquals(PitchMath.MAX_OCTAVE, store.state.value.pitch.octave)
        store.dispatch(SetOctave(-5, ActionSource.User))
        assertEquals(PitchMath.MIN_OCTAVE, store.state.value.pitch.octave)

        store.dispatch(SetFineTuneCents(120, ActionSource.User))
        assertEquals(PitchMath.MAX_FINE_TUNE_CENTS, store.state.value.pitch.fineTuneCents)
        store.dispatch(SetFineTuneCents(-120, ActionSource.User))
        assertEquals(PitchMath.MIN_FINE_TUNE_CENTS, store.state.value.pitch.fineTuneCents)
    }
}
