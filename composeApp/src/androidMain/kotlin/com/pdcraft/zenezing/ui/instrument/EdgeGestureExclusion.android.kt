package com.pdcraft.zenezing.ui.instrument

import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.ui.Modifier

// Android 10+ honours at most 200 dp of exclusion height per side edge; no effect below API 29.
internal actual fun Modifier.edgeGestureExclusion(): Modifier = systemGestureExclusion()
