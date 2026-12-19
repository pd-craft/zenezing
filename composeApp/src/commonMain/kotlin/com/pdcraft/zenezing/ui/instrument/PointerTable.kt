package com.pdcraft.zenezing.ui.instrument

import com.pdcraft.zenezing.domain.touch.GridHitTest
import com.pdcraft.zenezing.domain.touch.PadIndex

/**
 * The fingers down on the pad canvas, keyed by pointer id, each with the pad of its down (a move never changes it); fixed capacity,
 * made once, nothing allocates. A finger beyond the capacity still plays but is not held here. Main thread only.
 */
class PointerTable(capacity: Int) {
    private val ids = LongArray(capacity)
    private val pads = IntArray(capacity)
    private val used = BooleanArray(capacity)

    /** Holds [pointerId] with [pad]; false when every slot is taken. */
    fun add(pointerId: Long, pad: PadIndex): Boolean {
        for (i in used.indices) {
            if (!used[i]) {
                used[i] = true
                ids[i] = pointerId
                pads[i] = pad.value
                return true
            }
        }
        return false
    }

    /** Lets go of [pointerId] (its up or cancel); false when it was not held. */
    fun remove(pointerId: Long): Boolean {
        val i = slotOf(pointerId)
        if (i < 0) return false
        used[i] = false
        return true
    }

    /** The pad [pointerId] went down on, [GridHitTest.NO_HIT] when not held; first reader: wave 7 gestures (the finger that hit a pad). */
    fun padOf(pointerId: Long): PadIndex {
        val i = slotOf(pointerId)
        return if (i < 0) GridHitTest.NO_HIT else PadIndex(pads[i])
    }

    fun clear() {
        used.fill(false)
    }

    private fun slotOf(pointerId: Long): Int {
        for (i in used.indices) if (used[i] && ids[i] == pointerId) return i
        return -1
    }
}
