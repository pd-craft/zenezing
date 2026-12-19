package com.dpcraft.zenezing.ui.instrument

import com.dpcraft.zenezing.domain.bank.BankFailure
import com.dpcraft.zenezing.domain.bank.BankId
import com.dpcraft.zenezing.domain.presets.PresetDocument
import com.dpcraft.zenezing.domain.presets.PresetId
import com.dpcraft.zenezing.domain.presets.PresetName
import com.dpcraft.zenezing.services.state.api.BankState
import com.dpcraft.zenezing.services.state.api.RequestId
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@Suppress("FunctionName")
class BankSpinnerTests {
    private val kit = BankId("kit")
    private val playing = PresetId("playing")
    private val other = PresetId("other")

    private fun favourite(id: PresetId): PresetDocument =
        PresetDocument(id = id, name = PresetName.Typed("Sape"), pinned = true, bank = kit)

    @Test
    fun Loading_IsEveryBankStateBeforeItsReadyOrFailedResult() {
        assertTrue(isBankLoading(BankState.None))
        assertTrue(isBankLoading(BankState.Loading(kit, RequestId(1))))
        assertFalse(isBankLoading(BankState.Ready(kit, RequestId(1))))
        assertFalse(isBankLoading(BankState.Failed(kit, BankFailure.UnreadableFile, RequestId(1))))
    }

    @Test
    fun Spinner_SitsInTheHeaderOnlyWhileNoFavouritePlays() {
        val loading = BankState.Loading(kit, RequestId(1))
        assertTrue(bankSpinnerInHeader(emptyList(), playing, loading))
        assertTrue(bankSpinnerInHeader(listOf(favourite(other)), playing, loading))
        assertFalse(bankSpinnerInHeader(listOf(favourite(playing)), playing, loading))
        assertFalse(bankSpinnerInHeader(listOf(favourite(playing)), playing, BankState.Ready(kit, RequestId(1))))
    }
}
