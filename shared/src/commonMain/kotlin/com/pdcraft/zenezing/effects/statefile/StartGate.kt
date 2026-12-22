package com.pdcraft.zenezing.effects.statefile

/** Holds back what must follow the start-up loads (the first frame) until they end, well or not. Main thread only. */
class StartGate {
    private var isOpen = false
    private val waiting = ArrayList<() -> Unit>()

    /** Runs [loads] and opens the gate, also when they throw (the throw goes on) or are cancelled. */
    suspend fun openAfter(loads: suspend () -> Unit) {
        try {
            loads()
        } finally {
            isOpen = true
            for (i in 0 until waiting.size) waiting[i]()
            waiting.clear()
        }
    }

    /** Calls [callback] once the gate is open, at once when it is; the returned call takes a waiting one back. */
    fun whenOpen(callback: () -> Unit): () -> Unit {
        if (isOpen) callback() else waiting.add(callback)
        return { waiting.remove(callback) }
    }
}
