package com.pdcraft.zenezing.effects.statefile

import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

@Suppress("FunctionName")
class StartGateTests {
    private val gate = StartGate()
    private val calls = ArrayList<String>()

    @Test
    fun Waiting_IsCalledOnceAfterTheLoads_LaterOnesAtOnce() = runTest {
        val _ = gate.whenOpen { calls.add("first") }
        gate.openAfter { calls.add("loads") }
        assertEquals(listOf("loads", "first"), calls)
        val _ = gate.whenOpen { calls.add("second") }
        assertEquals(listOf("loads", "first", "second"), calls)
    }

    @Test
    fun LoadsThatThrow_StillOpenIt_AndTheThrowGoesOn() = runTest {
        val _ = gate.whenOpen { calls.add("frame") }
        // An Error, which no catch of an Exception holds.
        assertFailsWith<AssertionError> { gate.openAfter { throw AssertionError("ZENEZING test: load failed") } }
        assertEquals(listOf("frame"), calls)
    }

    @Test
    fun TakenBack_IsNeverCalled() = runTest {
        val stopWaiting = gate.whenOpen { calls.add("destroyed") }
        val _ = gate.whenOpen { calls.add("frame") }
        val loads = launch { gate.openAfter { awaitCancellation() } }
        testScheduler.runCurrent()
        stopWaiting()
        loads.cancel()
        loads.join()
        assertEquals(listOf("frame"), calls)
    }
}
