package com.pdcraft.zenezing.ui.instrument

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView
import com.pdcraft.zenezing.domain.time.secondsToNanos

// The highest mode, not the current rate: a display that switches rates (60 ↔ 90 Hz on a Pixel 7) never shows frames closer together.
@Composable
internal actual fun shortestFramePeriodNs(): Long {
    val display = LocalView.current.display ?: return UNKNOWN_FRAME_PERIOD_NS
    return remember(display) { secondsToNanos(1f / display.supportedModes.maxOf { it.refreshRate }) }
}
