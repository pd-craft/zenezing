package com.dpcraft.zenezing.services.audio.api

import com.dpcraft.zenezing.services.state.api.PreNoteFlush
import com.dpcraft.zenezing.services.state.api.State
import com.dpcraft.zenezing.services.state.api.hitsPlay
import com.dpcraft.zenezing.domain.touch.PadIndex
import kotlinx.coroutines.flow.StateFlow

/**
 * The pad canvas's way to the engine (note path, main thread): no note while no bank plays ([hitsPlay]); otherwise the pass's pending
 * changes first.
 */
class NoteSender(
    private val state: StateFlow<State>,
    private val preNoteFlush: PreNoteFlush,
    private val engine: AudioEngine,
) {
    /**
     * Queues the note; false = no bank plays (it loads, or failed with none to fall back on), nothing sent. Changes dispatched earlier
     * in this pass are flushed first, so their `setParam`s apply before the note (the posted flush would come after it).
     */
    fun noteOn(pad: PadIndex, layer: Int, gain: Float, eventTimeNanos: Long): Boolean {
        if (!hitsPlay(state.value)) return false
        preNoteFlush.flushIfDirty()
        engine.noteOn(pad, layer, gain, eventTimeNanos)
        return true
    }

    /** The hit's `H2` trace record, after [noteOn] and outside the note path; also for a hit that played nothing. */
    fun traceHit(pad: PadIndex, strength: Int, layer: Int, gain: Float, heightFraction: Float) =
        engine.traceHit(pad, strength, layer, gain, heightFraction)
}
