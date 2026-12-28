package com.pdcraft.zenezing.domain.cpu

import com.pdcraft.zenezing.domain.time.nanosToSeconds

/** A `/proc/<pid>[/task/<tid>]/stat` line (proc(5)): the task's name and its CPU time so far. */
object ProcStat {
    /** [cpuTicks] of a line it cannot read. */
    const val NO_TICKS = -1L

    // utime and stime are fields 14 and 15; counted from the state (field 3) after the name's closing bracket, the 12th and 13th.
    private const val UTIME_AFTER_NAME = 11
    private const val STIME_AFTER_NAME = 12

    /** Whether the task's name (between the first `(` and the last `)`, which a name may hold) is [name]; false without one. */
    fun isNamed(line: String, name: String): Boolean {
        val open = line.indexOf('(')
        val close = line.lastIndexOf(')')
        return open >= 0 && close > open && line.substring(open + 1, close) == name
    }

    /** The task's user plus system CPU time in clock ticks, or [NO_TICKS]. */
    fun cpuTicks(line: String): Long {
        val fields = line.substringAfterLast(')', missingDelimiterValue = "").trim().split(' ')
        val user = fields.getOrNull(UTIME_AFTER_NAME)?.toLongOrNull()
        val system = fields.getOrNull(STIME_AFTER_NAME)?.toLongOrNull()
        return if (user == null || system == null) NO_TICKS else user + system
    }
}

/** A take of the process's and the audio thread's CPU time in clock ticks ([ProcStat.NO_TICKS]: unread), at monotonic [atNs]. */
data class CpuTicks(val processTicks: Long, val audioTicks: Long, val atNs: Long)

/** The process's and the audio thread's CPU between two takes, each in % of one core (the process can pass 100 % on several). */
data class CpuLoad(val processPercent: Float, val audioPercent: Float) {
    companion object {
        /** The load from [before] to [after] with [ticksPerSecond] clock ticks a second; an unread or restarted count reads 0. */
        fun between(before: CpuTicks, after: CpuTicks, ticksPerSecond: Long): CpuLoad {
            val seconds = nanosToSeconds(after.atNs - before.atNs)
            return CpuLoad(
                percent(before.processTicks, after.processTicks, seconds, ticksPerSecond),
                percent(before.audioTicks, after.audioTicks, seconds, ticksPerSecond),
            )
        }

        private fun percent(before: Long, after: Long, seconds: Float, ticksPerSecond: Long): Float =
            if (before == ProcStat.NO_TICKS || after <= before || seconds <= 0f) {
                0f
            } else {
                (after - before).toFloat() / ticksPerSecond / seconds * PERCENT
            }

        private const val PERCENT = 100f
    }
}

/** The readout's window: each value's peak over its takes; full after [TAKES], and the next take starts a new one. */
data class CpuPeakWindow(val peak: CpuLoad = CpuLoad(0f, 0f), val takes: Int = 0) {
    val isFull: Boolean get() = takes >= TAKES

    fun add(load: CpuLoad): CpuPeakWindow =
        if (isFull) {
            CpuPeakWindow(load, 1)
        } else {
            CpuPeakWindow(CpuLoad(maxOf(peak.processPercent, load.processPercent), maxOf(peak.audioPercent, load.audioPercent)), takes + 1)
        }

    companion object {
        /** A take every 250 ms; the readout shows the peak of the last 2 s, once every 2 s (owner 2026-12-17, P13). */
        const val TAKE_MS = 250L
        const val TAKES = 8
    }
}
