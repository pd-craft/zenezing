package com.dpcraft.zenezing.domain.settings

import com.dpcraft.zenezing.domain.time.AnimationGrid
import kotlin.test.Test
import kotlin.test.assertEquals

@Suppress("FunctionName")
class AnimationRateTests {
    // The slider's five steps, slowest first, 45 Hz by default (owner 2026-12-17, wave 8 P18).
    @Test
    fun Steps_FifteenToNinety_DefaultFortyFive() {
        assertEquals(listOf(15, 30, 45, 60, 90), AnimationRate.entries.map { it.hz })
        assertEquals(AnimationRate.Hz45, AnimationRate.DEFAULT)
        for (rate in AnimationRate.entries) assertEquals(AnimationGrid.periodNs(rate.hz), rate.periodNs)
    }

    @Test
    fun FromHz_EachStepRoundTrips_MissingOrUnknownReadsFortyFive() {
        for (rate in AnimationRate.entries) assertEquals(rate, AnimationRate.fromHz(rate.hz))
        assertEquals(AnimationRate.Hz45, AnimationRate.fromHz(null))
        assertEquals(AnimationRate.Hz45, AnimationRate.fromHz(0))
        assertEquals(AnimationRate.Hz45, AnimationRate.fromHz(120))
        assertEquals(null, AnimationRate.ofHz(50))
        assertEquals(AnimationRate.Hz90, AnimationRate.ofHz(90))
    }
}
