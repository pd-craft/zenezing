package com.pdcraft.zenezing.ui.instrument

import android.os.Build
import androidx.compose.ui.input.pointer.PointerEvent
import com.pdcraft.zenezing.domain.time.millisToNanos

// MotionEvent times are SystemClock.uptimeMillis based (CLOCK_MONOTONIC); getEventTimeNanos (API 34) keeps the full resolution.
internal actual fun pointerEventTimeNanos(event: PointerEvent, fallbackUptimeMillis: Long): Long {
    val motionEvent = event.motionEvent ?: return millisToNanos(fallbackUptimeMillis)
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        motionEvent.eventTimeNanos
    } else {
        millisToNanos(motionEvent.eventTime)
    }
}
