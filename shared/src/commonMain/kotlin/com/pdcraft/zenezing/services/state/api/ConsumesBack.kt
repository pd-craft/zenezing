package com.pdcraft.zenezing.services.state.api

/** True when system Back is for the app: a layer is open, or Quick or Pro is on screen (Back then goes to Stage). */
fun consumesBack(state: State): Boolean = state.layers.isNotEmpty() || state.playView != PlayView.Stage
