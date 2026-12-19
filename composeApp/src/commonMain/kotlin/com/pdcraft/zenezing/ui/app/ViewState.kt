package com.pdcraft.zenezing.ui.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.remember
import com.pdcraft.zenezing.services.state.api.GestureState
import com.pdcraft.zenezing.services.state.api.State
import com.pdcraft.zenezing.ui.instrument.NO_FRAME
import com.pdcraft.zenezing.ui.instrument.nextGridStep
import com.pdcraft.zenezing.ui.instrument.rememberGridPace
import kotlinx.coroutines.flow.StateFlow
import androidx.compose.runtime.State as ComposeState

/**
 * The store's [State] for the views: each new one at once, but while a slide is live or its lanes glide, at most one per animation
 * grid step (the latest), so a slide recomposes and redraws at the grid rate. The store still takes every move, so the sound follows
 * each one (owner 2026-12-18, wave 8 P34).
 */
@Composable
fun StateFlow<State>.collectForViews(): ComposeState<State> {
    val shown = remember(this) { mutableStateOf(value, referentialEqualityPolicy()) }
    val pace = rememberGridPace(shown.value.settings.animationRate)
    LaunchedEffect(this) {
        collect {
            if (isSliding(shown.value) && isSliding(value)) nextGridStep(NO_FRAME, pace.value)
            shown.value = value
        }
    }
    return shown
}

private fun isSliding(state: State): Boolean = state.gesture is GestureState.Touching || state.gesture.isGliding
