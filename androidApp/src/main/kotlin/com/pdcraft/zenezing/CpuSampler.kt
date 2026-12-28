package com.pdcraft.zenezing

import android.system.Os
import android.system.OsConstants
import com.pdcraft.zenezing.domain.cpu.CpuLoad
import com.pdcraft.zenezing.domain.cpu.CpuPeakWindow
import com.pdcraft.zenezing.domain.cpu.CpuTicks
import com.pdcraft.zenezing.domain.cpu.ProcStat
import com.pdcraft.zenezing.services.state.api.Clock
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.io.File
import java.io.IOException

// The engine names its audio thread so (engine/io/oboe/audio_output.cpp kAudioThreadName).
private const val AUDIO_THREAD_NAME = "zenezing-audio"
private const val PROCESS_STAT = "/proc/self/stat"
private const val TASK_DIR = "/proc/self/task"

/**
 * The debug and measure builds' CPU readout: every 2 s the peak of the last 2 s of the process and the audio thread, read from `/proc`
 * on [dispatcher] (a background one, never the main thread) at [clock]'s times, only while the activity is started ([started]); no
 * engine call.
 */
internal class CpuSampler(dispatcher: CoroutineDispatcher, private val clock: Clock) {
    private val ticksPerSecond = Os.sysconf(OsConstants._SC_CLK_TCK)
    private val started = MutableStateFlow(false)

    // cpu thread only (the dispatcher): the audio thread's id once found (a stream reopen names a new thread, found again).
    private var audioTid: String? = null

    /** The activity's started state: the readouts pause while it is stopped. */
    fun started(on: Boolean) {
        started.value = on
    }

    /** The readouts; cold, so they run only while the readout is shown. */
    val readouts: Flow<CpuLoad> =
        flow {
            var window = CpuPeakWindow()
            var before: CpuTicks? = null
            while (true) {
                if (!started.value) {
                    started.first { it }
                    window = CpuPeakWindow()
                    before = null
                }
                val now = take()
                if (before != null) {
                    window = window.add(CpuLoad.between(before, now, ticksPerSecond))
                    if (window.isFull) emit(window.peak)
                }
                before = now
                delay(CpuPeakWindow.TAKE_MS)
            }
        }.flowOn(dispatcher)

    private fun take(): CpuTicks = CpuTicks(ProcStat.cpuTicks(read(PROCESS_STAT)), audioTicks(), clock.nowNs())

    private fun audioTicks(): Long {
        val known = audioTid?.let { read("$TASK_DIR/$it/stat") }.orEmpty()
        return ProcStat.cpuTicks(if (ProcStat.isNamed(known, AUDIO_THREAD_NAME)) known else findAudioThread())
    }

    // The audio thread's stat line from the process's threads, its id kept; "" while there is none (no stream yet).
    private fun findAudioThread(): String {
        audioTid = File(TASK_DIR).list().orEmpty().firstOrNull { ProcStat.isNamed(read("$TASK_DIR/$it/stat"), AUDIO_THREAD_NAME) }
        return audioTid?.let { read("$TASK_DIR/$it/stat") }.orEmpty()
    }

    // A task that ended between the listing and the read gives an empty line.
    private fun read(path: String): String =
        try {
            File(path).readText()
        } catch (_: IOException) {
            ""
        }
}
