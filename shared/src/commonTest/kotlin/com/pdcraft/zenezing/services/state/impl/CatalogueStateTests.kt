package com.pdcraft.zenezing.services.state.impl

import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.SetEffect
import com.pdcraft.zenezing.services.state.api.State
import com.pdcraft.zenezing.services.state.api.anyAwayFromOff
import com.pdcraft.zenezing.services.state.api.hitVolumeDb
import com.pdcraft.zenezing.services.state.api.isEffectOn
import com.pdcraft.zenezing.domain.catalogue.Effect
import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.catalogue.ParameterId
import com.pdcraft.zenezing.domain.bank.dbToLinear
import com.pdcraft.zenezing.domain.touch.HitStrength
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@Suppress("FunctionName")
class CatalogueStateTests {
    private val rows = ParameterCatalogue.rows

    @Test
    fun Catalogue_StartStateFromDefaults() {
        val start = State.initial(rows)
        for (effect in Effect.entries) assertEquals(effect == Effect.OutputEq, isEffectOn(start, effect), effect.name)
        assertEquals(6f, start.base(ParameterCatalogue.find(rows, "eq.out.treble")!!))
        assertEquals(0f, start.base(ParameterCatalogue.find(rows, "output.lowcut")!!))
        assertEquals(2f, start.base(ParameterCatalogue.find(rows, "output.limiter")!!))
        assertEquals(false, anyAwayFromOff(start, Effect.Input))
        for (index in rows.indices) assertEquals(rows[index].default, start.base(ParameterId(index)), rows[index].key)
    }

    // The note path's hit gain ends: the Input Volume rows' values, packed; the start state plays their defaults.
    @Test
    fun HitVolume_PacksTheVolumeRows() {
        val store = testStore(rows)
        assertEquals(ParameterCatalogue.defaultHitVolumeDb, hitVolumeDb(store.state.value))
        store.set(ParameterCatalogue.find(rows, "input.volume_min")!!.index, -40f)
        store.set(ParameterCatalogue.find(rows, "input.volume_max")!!.index, -2f)
        val packed = hitVolumeDb(store.state.value)
        assertEquals(HitStrength.packDbRange(minDb = -40f, maxDb = -2f), packed)
        assertEquals(dbToLinear(-40f), HitStrength.gain(HitStrength.MIN, packed), 1e-6f)
        assertEquals(dbToLinear(-2f), HitStrength.gain(HitStrength.MAX, packed), 1e-6f)
        // A catalogue without the rows plays the defaults.
        assertEquals(ParameterCatalogue.defaultHitVolumeDb, hitVolumeDb(State.initial(rows.filter { it.drivesEngine })))
    }

    @Test
    fun Reverb_OnOffUsesMix() {
        val store = testStore(rows)
        val mix = ParameterCatalogue.find(rows, "reverb.mix")!!.index
        val freeze = ParameterCatalogue.find(rows, "reverb.freeze")!!.index
        assertFalse(isEffectOn(store.state.value, Effect.Reverb))
        store.dispatch(SetEffect(Effect.Reverb, on = true, source = ActionSource.User))
        assertEquals(30f, store.base(mix)) // the first-on value
        assertTrue(isEffectOn(store.state.value, Effect.Reverb))
        store.dispatch(SetEffect(Effect.Reverb, on = false, source = ActionSource.User))
        assertEquals(0f, store.base(mix))
        // Freeze has no off value, so Freeze on alone does not make the effect active.
        val fresh = testStore(rows)
        fresh.set(freeze, 1f)
        assertEquals(1f, fresh.base(freeze))
        assertFalse(isEffectOn(fresh.state.value, Effect.Reverb))
    }

    @Test
    fun Shimmer_OnOffUsesAmount() {
        val id = ParameterCatalogue.find(rows, "shimmer.amount")!!.index
        val store = testStore(rows)
        assertFalse(isEffectOn(store.state.value, Effect.Shimmer))
        store.dispatch(SetEffect(Effect.Shimmer, on = true, source = ActionSource.User))
        assertEquals(30f, store.base(id))
        assertTrue(isEffectOn(store.state.value, Effect.Shimmer))
        store.dispatch(SetEffect(Effect.Shimmer, on = false, source = ActionSource.User))
        assertEquals(0f, store.base(id))
        assertFalse(isEffectOn(store.state.value, Effect.Shimmer))
    }
}
