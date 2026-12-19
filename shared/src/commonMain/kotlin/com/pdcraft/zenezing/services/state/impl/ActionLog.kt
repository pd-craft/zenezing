package com.pdcraft.zenezing.services.state.impl

import com.pdcraft.zenezing.services.state.api.Action

/** Ring size in debug and measure builds; release passes 0 and logs nothing per action. */
const val ACTION_LOG_CAPACITY = 512

/** Ring of the newest applied and rejected actions, oldest first by index; recording is a few array writes. */
// main thread only
class ActionLog(val capacity: Int) {
    private val timesNs = LongArray(capacity)
    private val actions = arrayOfNulls<Action>(capacity)
    private val olds = FloatArray(capacity)
    private val news = FloatArray(capacity)
    private val applied = BooleanArray(capacity)
    private var next = 0

    var count: Int = 0
        private set

    fun record(timeNs: Long, action: Action, old: Float, new: Float, applied: Boolean) {
        timesNs[next] = timeNs
        actions[next] = action
        olds[next] = old
        news[next] = new
        this.applied[next] = applied
        next = if (next + 1 == capacity) 0 else next + 1
        if (count < capacity) count++
    }

    fun timeNs(i: Int): Long = timesNs[slot(i)]

    fun action(i: Int): Action = checkNotNull(actions[slot(i)])

    /**
     * The row's base (SetParameter), the effect's activity as 1 or 0 (SetEffect), the open layer count (OpenLayer, Back) or the newest
     * bank request (bank actions) before the action.
     */
    fun old(i: Int): Float = olds[slot(i)]

    /** As [old], after an applied action; the value the action asked for when rejected. */
    fun new(i: Int): Float = news[slot(i)]

    fun isApplied(i: Int): Boolean = applied[slot(i)]

    private fun slot(i: Int): Int {
        require(i in 0 until count) { "action log index $i of $count" }
        val index = next - count + i
        return if (index < 0) index + capacity else index
    }
}
