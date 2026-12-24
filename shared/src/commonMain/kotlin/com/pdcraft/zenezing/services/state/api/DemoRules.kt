package com.pdcraft.zenezing.services.state.api

import com.pdcraft.zenezing.domain.touch.PadLayoutMode

/** Whether the demo song starts by itself: it never started on this phone, and it may play now ([demoMayPlay]). */
fun demoDue(state: State): Boolean = !state.settings.demoPlayed && demoMayPlay(state)

/** Whether the Stage offers the demo song's play button: the bare Stage on the demo's layout. */
fun demoOffered(state: State): Boolean = isBareStage(state) && isDemoLayout(state)

/** What a playing demo needs all the time; [SetDemoPlaying] brings the bare Stage itself. */
internal fun demoMayPlay(state: State): Boolean = demoOffered(state) && hitsPlay(state)

/** Whether the pads are the demo song's: a take's pads are the 3 × 3 grid's (`DemoTake.kt`). */
fun isDemoLayout(state: State): Boolean = state.settings.padLayout == PadLayoutMode.Grid3x3

private fun isBareStage(state: State): Boolean = !consumesBack(state)
