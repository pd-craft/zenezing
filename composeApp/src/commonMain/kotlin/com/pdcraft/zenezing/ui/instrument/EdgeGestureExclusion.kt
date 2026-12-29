package com.pdcraft.zenezing.ui.instrument

import androidx.compose.ui.Modifier

/** Keeps a touch that starts at the screen's side edge inside this element for the app instead of the system Back gesture. */
internal expect fun Modifier.edgeGestureExclusion(): Modifier
