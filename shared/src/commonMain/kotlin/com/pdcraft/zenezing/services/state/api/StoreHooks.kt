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

/** Flushes pending store changes before a note is queued on the hot path; constructed once with the app's wiring. */
fun interface PreNoteFlush {
    fun flushIfDirty()
}

/** Releases resources held by a background result that was never dispatched (stale, cancelled, or late). Any thread but audio. */
fun interface ResultReleaser {
    fun release(action: Action)
}

/**
 * Told of a failure the store caught, a programmer error: a subscriber or a background result that threw, or an action it refused (once
 * per action type; in a debug build `dispatch` throws that one itself). The store goes on when this returns (release builds log it); a
 * debug build crashes on it. Main thread, also on the note path.
 */
fun interface StoreFailureHandler {
    fun onFailure(failure: Exception)
}

/** Hands a background result to the store's main-thread queue. Any thread. */
fun interface ResultSink {
    fun send(action: Action)
}

/**
 * An effect handler: told once per pass for each row whose base changed, and once when the bank state changed, with the state current
 * at that moment. A call that throws is not repeated ([StoreFailureHandler]). Main thread.
 */
interface ChangeSubscriber {
    fun onParameterChanged(id: ParameterId, state: State)

    fun onBankChanged(state: State)

    /** The settings or a row saved with the phone (RowSaved.Phone) changed; never raised by the flush before a note. */
    fun onSettingsChanged(state: State) {}

    fun onPitchChanged(state: State) {}

    fun onPresetsChanged(state: State) {}
}
