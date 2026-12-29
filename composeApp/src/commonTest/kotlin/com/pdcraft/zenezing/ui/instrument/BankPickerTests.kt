package com.pdcraft.zenezing.ui.instrument

import kotlin.test.Test
import kotlin.test.assertEquals

@Suppress("FunctionName")
class BankPickerTests {
    @Test
    fun Picker_OffersEachBankOnce() {
        assertEquals(BANK_CHOICES.size, BANK_CHOICES.map { it.id }.toSet().size)
        assertEquals(14, BANK_CHOICES.size)
    }
}
