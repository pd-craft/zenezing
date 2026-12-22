package com.pdcraft.zenezing.services.state.impl

import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.festive.FestiveRules.HITS_PER_CELEBRATION
import com.pdcraft.zenezing.domain.touch.PadConfig
import com.pdcraft.zenezing.domain.touch.PadIndex
import com.pdcraft.zenezing.domain.touch.PadLayoutMode
import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.Celebrate
import com.pdcraft.zenezing.services.state.api.PadHit
import com.pdcraft.zenezing.services.state.api.SetPadLayout
import com.pdcraft.zenezing.services.state.api.State
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertSame

@Suppress("FunctionName")
class HitCounterTests {
    private val store = testStore(ParameterCatalogue.rows)

    private fun hit(pad: Int, times: Int = 1) = repeat(times) { store.dispatch(PadHit(PadIndex(pad), ActionSource.User)) }

    @Test
    fun PadHit_CountsPerPadAndInTotal_WithoutANewState() {
        val before = store.state.value
        hit(PAD_A, times = 3)
        hit(PAD_B)
        assertEquals(3, store.hits.count(PadIndex(PAD_A)))
        assertEquals(1, store.hits.count(PadIndex(PAD_B)))
        assertEquals(0, store.hits.count(PadIndex(PAD_C)))
        assertEquals(4L, store.hits.total)
        assertSame(before, store.state.value)
    }

    @Test
    fun PadHit_OnNoPad_IsRefused_AndCountsNothing() {
        val failures = ArrayList<Exception>()
        val release = testStore(ParameterCatalogue.rows, failures = failures::add, checksState = false)
        for (pad in listOf(-1, PadConfig.MAX_PAD_COUNT)) release.dispatch(PadHit(PadIndex(pad), ActionSource.User))
        assertEquals(0L, release.hits.total)
        assertEquals(1, failures.size)
        release.dispatch(PadHit(PadIndex(PadConfig.MAX_PAD_COUNT - 1), ActionSource.User))
        assertEquals(1L, release.hits.total)
    }

    @Test
    fun TheCelebrationHit_DispatchesCelebrateWithItsIndex() {
        hit(PAD_A, times = HITS_PER_CELEBRATION - 1)
        assertEquals(0, store.state.value.celebration)
        hit(PAD_B)
        assertEquals(1, store.state.value.celebration)
        hit(PAD_A, times = HITS_PER_CELEBRATION)
        assertEquals(2, store.state.value.celebration)
    }

    @Test
    fun TheCelebrationHit_StartsEveryPadsCountSinceCelebrationAgain_KeepsTheCounts() {
        hit(PAD_A, times = 3)
        hit(PAD_B, times = HITS_PER_CELEBRATION - 4)
        assertEquals(3, store.hits.sinceCelebration(PadIndex(PAD_A)))
        hit(PAD_B)
        assertEquals(0, store.hits.sinceCelebration(PadIndex(PAD_A)))
        assertEquals(0, store.hits.sinceCelebration(PadIndex(PAD_B)))
        assertEquals(3, store.hits.count(PadIndex(PAD_A)))
        hit(PAD_A)
        assertEquals(1, store.hits.sinceCelebration(PadIndex(PAD_A)))
        store.dispatch(SetPadLayout(OTHER_LAYOUT, ActionSource.User))
        assertEquals(0, store.hits.sinceCelebration(PadIndex(PAD_A)))
    }

    @Test
    fun LayoutChange_ResetsThePadCounts_KeepsTheTotal() {
        hit(PAD_A, times = 5)
        store.dispatch(SetPadLayout(OTHER_LAYOUT, ActionSource.User))
        assertEquals(0, store.hits.count(PadIndex(PAD_A)))
        assertEquals(5L, store.hits.total)
        hit(PAD_A)
        assertEquals(1, store.hits.count(PadIndex(PAD_A)))
    }

    @Test
    fun SameLayout_KeepsThePadCounts() {
        store.dispatch(SetPadLayout(OTHER_LAYOUT, ActionSource.User))
        hit(PAD_A, times = 2)
        store.dispatch(SetPadLayout(OTHER_LAYOUT, ActionSource.User))
        assertEquals(2, store.hits.count(PadIndex(PAD_A)))
    }

    @Test
    fun Reduce_Celebrate_AppliesANewerIndexOnly() {
        val start = State.initial(ParameterCatalogue.rows)
        val first = assertIs<Result.Applied>(reduce(start, Celebrate(1, ActionSource.User))).state
        assertEquals(1, first.celebration)
        assertSame(Result.NoChange, reduce(first, Celebrate(1, ActionSource.User)))
        assertSame(Result.NoChange, reduce(first, Celebrate(0, ActionSource.User)))
        assertEquals(3, assertIs<Result.Applied>(reduce(first, Celebrate(3, ActionSource.User))).state.celebration)
    }

    private companion object {
        const val PAD_A = 0
        const val PAD_B = 4
        const val PAD_C = 8
        val OTHER_LAYOUT = PadLayoutMode.Major15
    }
}
