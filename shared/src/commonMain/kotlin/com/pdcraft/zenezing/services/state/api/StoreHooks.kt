package com.pdcraft.zenezing.services.state.api

import com.pdcraft.zenezing.domain.catalogue.ParameterId

/** Monotonic time for the action log (the holder passes the platform clock; tests a counter). */
fun interface Clock {
    fun nowNs(): Long
}

/** Debug builds pass a check of the main thread; release passes none. */
fun interface MainThreadCheck {
    fun isMainThread(): Boolean
}

/** Asks the main thread for one `Store.flush` in a later pass; called when the first change of a pass is pending. */
fun interface FlushScheduler {
    fun scheduleFlush()
}

/** Flushes pending store changes before a note is queued on the hot path; constructed once at holder creation. */
fun interface PreNoteFlush {
    fun flushIfDirty()
}

/** Releases resources held by a background result that was never dispatched (stale, cancelled, or late). Any thread but audio. */
fun interface ResultReleaser {
    fun release(action: Action)
}

/** Hands a background result to the store's main-thread queue. Any thread. */
fun interface ResultSink {
    fun send(action: Action)
}

/**
 * An effect handler: told once per pass for each row whose base changed, and once when the bank state changed, with the state current
 * at that moment. Main thread.
 */
interface ChangeSubscriber {
    fun onParameterChanged(id: ParameterId, state: State)

    fun onBankChanged(state: State)

    fun onSettingsChanged(state: State) {}

    fun onPitchChanged(state: State) {}

    fun onPresetsChanged(state: State) {}
}
