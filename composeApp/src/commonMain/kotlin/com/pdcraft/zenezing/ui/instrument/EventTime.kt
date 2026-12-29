package com.pdcraft.zenezing.ui.instrument

import androidx.compose.ui.input.pointer.PointerEvent

/**
 * Touch time of [event] in ns of the uptime clock, from the platform event; [fallbackUptimeMillis] (a change's `uptimeMillis`) when the
 * event has none. Read before the next `awaitPointerEvent`: the platform event is gone after dispatch. Allocates nothing.
 */
internal expect fun pointerEventTimeNanos(event: PointerEvent, fallbackUptimeMillis: Long): Long
