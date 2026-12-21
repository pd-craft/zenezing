package com.pdcraft.zenezing.ui.instrument

import com.pdcraft.zenezing.domain.bank.BankFailure
import com.pdcraft.zenezing.domain.bank.BankId
import com.pdcraft.zenezing.services.state.api.BankState
import com.pdcraft.zenezing.services.state.api.RequestId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@Suppress("FunctionName")
class PickedBankTests {
    private val cello = BankId("cello")

    @Test
    fun Picked_IsTheRequestedBankInEveryPhase() {
        assertNull(pickedBank(BankState.None))
        assertEquals(cello, pickedBank(BankState.Loading(cello, RequestId(2))))
        assertEquals(cello, pickedBank(BankState.Ready(cello, RequestId(2))))
        assertEquals(cello, pickedBank(BankState.Failed(cello, BankFailure.UnreadableFile, RequestId(2))))
    }

    @Test
    fun Picker_OffersEachBankOnce() {
        assertEquals(BANK_CHOICES.size, BANK_CHOICES.map { it.id }.toSet().size)
        assertEquals(13, BANK_CHOICES.size)
    }
}
