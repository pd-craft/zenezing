package com.pdcraft.zenezing.ui.instrument

import com.pdcraft.zenezing.domain.touch.GridHitTest
import com.pdcraft.zenezing.domain.touch.PadConfig
import com.pdcraft.zenezing.domain.touch.PadIndex
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@Suppress("FunctionName")
class PointerTableTests {
    @Test
    fun Table_HoldsTheSlotsOnlyAndAFreedSlotIsReused() {
        val table = PointerTable(POINTER_SLOTS)
        for (id in 0 until POINTER_SLOTS) assertTrue(table.add(id.toLong(), PadIndex(id % PadConfig.MAX_PAD_COUNT)), "finger $id")
        assertFalse(table.add(POINTER_SLOTS.toLong(), PadIndex(4)))
        assertEquals(GridHitTest.NO_HIT, table.padOf(POINTER_SLOTS.toLong()))
        assertFalse(table.remove(POINTER_SLOTS.toLong()))
        assertTrue(table.remove(3L))
        assertTrue(table.add(42L, PadIndex(8)))
        assertEquals(PadIndex(8), table.padOf(42L))
    }

    @Test
    fun Table_AFingerKeepsThePadOfItsDownUntilUp() {
        val table = PointerTable(POINTER_SLOTS)
        assertTrue(table.add(7L, PadIndex(2)))
        assertTrue(table.add(9L, PadIndex(6)))
        assertEquals(PadIndex(2), table.padOf(7L))
        assertTrue(table.remove(7L))
        assertEquals(GridHitTest.NO_HIT, table.padOf(7L))
        assertEquals(PadIndex(6), table.padOf(9L))
        table.clear()
        assertEquals(GridHitTest.NO_HIT, table.padOf(9L))
    }
}
