package com.pdcraft.zenezing.domain.cpu

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@Suppress("FunctionName")
class CpuLoadTests {
    // /proc/<pid>/stat: utime is field 14, stime field 15 (1-based), after a name that may hold spaces and brackets.
    @Test
    fun AStatLine_GivesItsNameAndItsUserPlusSystemTicks() {
        val line = "4242 (zenezing-audio) S 1 2 3 4 5 6 7 8 9 10 1234 567 0 0 20 0 30 0 99 0 0"
        assertTrue(ProcStat.isNamed(line, "zenezing-audio"))
        assertFalse(ProcStat.isNamed(line, "zenezing"))
        assertEquals(1_234L + 567L, ProcStat.cpuTicks(line))
        val odd = "17 (a (b) c) R 1 2 3 4 5 6 7 8 9 10 11 22 0 0"
        assertTrue(ProcStat.isNamed(odd, "a (b) c"))
        assertFalse(ProcStat.isNamed(odd, "a (b)"))
        assertEquals(33L, ProcStat.cpuTicks(odd))
    }

    @Test
    fun AMalformedLine_GivesNoTicksAndNoName() {
        assertEquals(ProcStat.NO_TICKS, ProcStat.cpuTicks(""))
        assertEquals(ProcStat.NO_TICKS, ProcStat.cpuTicks("12 (x) S 1 2"))
        assertEquals(ProcStat.NO_TICKS, ProcStat.cpuTicks("12 (x) S 1 2 3 4 5 6 7 8 9 10 a b"))
        assertEquals(ProcStat.NO_TICKS, ProcStat.cpuTicks("no brackets at all"))
        assertFalse(ProcStat.isNamed("no brackets at all", ""))
    }

    // % of one core: 100 ticks a second (CLK_TCK) for 2 s busy over 2 s is 100 %; the process can pass 100 % on several cores.
    @Test
    fun TwoTakes_GiveCpuAsAShareOfOneCore() {
        val before = CpuTicks(processTicks = 1_000L, audioTicks = 500L, atNs = 10 * SECOND_NS)
        val after = CpuTicks(processTicks = 1_330L, audioTicks = 556L, atNs = 12 * SECOND_NS)
        val load = CpuLoad.between(before, after, ticksPerSecond = 100L)
        assertEquals(165f, load.processPercent, TOLERANCE)
        assertEquals(28f, load.audioPercent, TOLERANCE)
    }

    // A missing audio thread (no stream yet) or a new one (a reopen restarts its ticks) reads 0, never below; no time passed, 0.
    @Test
    fun AMissingOrNewAudioThread_ReadsZero_NoTimeReadsZero() {
        val before = CpuTicks(processTicks = 1_000L, audioTicks = 500L, atNs = SECOND_NS)
        val reopened = CpuTicks(processTicks = 1_100L, audioTicks = 3L, atNs = 2 * SECOND_NS)
        assertEquals(0f, CpuLoad.between(before, reopened, ticksPerSecond = 100L).audioPercent)
        val missing = reopened.copy(audioTicks = ProcStat.NO_TICKS)
        assertEquals(0f, CpuLoad.between(before, missing, ticksPerSecond = 100L).audioPercent)
        assertEquals(0f, CpuLoad.between(missing, missing.copy(atNs = 3 * SECOND_NS), ticksPerSecond = 100L).audioPercent)
        assertEquals(100f, CpuLoad.between(before, reopened, ticksPerSecond = 100L).processPercent, TOLERANCE)
        assertEquals(0f, CpuLoad.between(before, before, ticksPerSecond = 100L).processPercent)
    }

    // The readout shows each value's peak over the last 2 s: 8 takes of 250 ms, then a new window.
    @Test
    fun ThePeakWindow_KeepsEachPeak_OverEightTakes_ThenStartsAgain() {
        assertEquals(250L, CpuPeakWindow.TAKE_MS)
        assertEquals(8, CpuPeakWindow.TAKES)
        var window = CpuPeakWindow()
        assertFalse(window.isFull)
        val loads = listOf(10f to 5f, 80f to 2f, 30f to 28f, 20f to 1f, 15f to 3f, 12f to 4f, 11f to 6f, 9f to 7f)
        for ((process, audio) in loads) window = window.add(CpuLoad(process, audio))
        assertTrue(window.isFull)
        assertEquals(CpuLoad(80f, 28f), window.peak)
        window = window.add(CpuLoad(5f, 1f))
        assertFalse(window.isFull)
        assertEquals(CpuLoad(5f, 1f), window.peak)
    }

    private companion object {
        const val SECOND_NS = 1_000_000_000L
        const val TOLERANCE = 1e-3f
    }
}
