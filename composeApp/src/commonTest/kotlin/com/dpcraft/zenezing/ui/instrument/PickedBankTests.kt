package com.dpcraft.zenezing.ui.instrument

import com.dpcraft.zenezing.domain.bank.BankFailure
import com.dpcraft.zenezing.domain.bank.BankId
import com.dpcraft.zenezing.services.state.api.BankState
import com.dpcraft.zenezing.services.state.api.RequestId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@Suppress("FunctionName")
class PickedBankTests {
    private val sape = BankId("sape")

    @Test
    fun Picked_IsTheRequestedBankInEveryPhase() {
        assertNull(pickedBank(BankState.None))
        assertEquals(sape, pickedBank(BankState.Loading(sape, RequestId(2))))
        assertEquals(sape, pickedBank(BankState.Ready(sape, RequestId(2))))
        assertEquals(sape, pickedBank(BankState.Failed(sape, BankFailure.UnreadableFile, RequestId(2))))
    }

    @Test
    fun Picker_OffersEachBankOnce() {
        assertEquals(BANK_CHOICES.size, BANK_CHOICES.map { it.id }.toSet().size)
        assertEquals(3, BANK_CHOICES.size)
    }
}
