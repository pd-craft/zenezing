package com.pdcraft.zenezing.services.state.api

import com.pdcraft.zenezing.domain.bank.BankFailure
import com.pdcraft.zenezing.domain.bank.BankId
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@Suppress("FunctionName")
class BankStateRulesTests {
    private val cello = BankId("cello")

    @Test
    fun Loading_IsEveryBankStateBeforeItsReadyOrFailedResult() {
        assertTrue(isBankLoading(BankState.None))
        assertTrue(isBankLoading(BankState.Loading(cello, RequestId(1))))
        assertFalse(isBankLoading(BankState.Ready(cello, RequestId(1))))
        assertFalse(isBankLoading(BankState.Failed(cello, BankFailure.UnreadableFile, RequestId(1))))
    }
}
