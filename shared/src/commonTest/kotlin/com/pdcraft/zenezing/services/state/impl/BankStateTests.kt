package com.pdcraft.zenezing.services.state.impl

import com.pdcraft.zenezing.services.state.api.Action
import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.BankApplied
import com.pdcraft.zenezing.services.state.api.BankLoadFailed
import com.pdcraft.zenezing.services.state.api.BankLoaded
import com.pdcraft.zenezing.services.state.api.BankPayload
import com.pdcraft.zenezing.services.state.api.BankState
import com.pdcraft.zenezing.services.state.api.EngineBank
import com.pdcraft.zenezing.services.state.api.PresetsLoaded
import com.pdcraft.zenezing.services.state.api.RequestId
import com.pdcraft.zenezing.services.state.api.SelectBank
import com.pdcraft.zenezing.services.state.api.State
import com.pdcraft.zenezing.services.state.api.captureActivePreset
import com.pdcraft.zenezing.services.state.api.hitsPlay
import com.pdcraft.zenezing.domain.bank.BANK_PIANO
import com.pdcraft.zenezing.domain.bank.BankDefinition
import com.pdcraft.zenezing.domain.bank.BankFailure
import com.pdcraft.zenezing.domain.bank.BankId
import com.pdcraft.zenezing.domain.bank.FIRST_BANK
import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.presets.FactoryPresets
import com.pdcraft.zenezing.domain.presets.PresetLibrary
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.test.assertTrue

@Suppress("FunctionName")
class BankStateTests {
    private val a = BankId("a")
    private val b = BankId("b")
    private val start = State.initial(ParameterCatalogue.rows)

    private fun applied(state: State, action: Action): State = assertIs<Result.Applied>(reduce(state, action)).state

    private fun loaded(id: String): BankPayload =
        object : BankPayload {
            override val definition = BankDefinition(BankId(id), pads = emptyList())
        }

    @Test
    fun SelectBank_EachPickIsANewerRequest() {
        assertSame(BankState.None, start.bank)
        val first = applied(start, SelectBank(a, ActionSource.Settings))
        assertEquals(BankState.Loading(a, RequestId(1)), first.bank)
        assertSame(Result.NoChange, reduce(first, SelectBank(a, ActionSource.User)))
        assertEquals(BankState.Loading(b, RequestId(2)), applied(first, SelectBank(b, ActionSource.User)).bank)
    }

    @Test
    fun Result_OnlyForTheNewestRequestApplies() {
        val loadingB = applied(applied(start, SelectBank(a, ActionSource.User)), SelectBank(b, ActionSource.User))
        val stale = BankLoaded(loaded("a"), RequestId(1))
        assertTrue(isStaleBankResult(loadingB, stale))
        assertSame(Result.NoChange, reduce(loadingB, stale))
        assertSame(Result.NoChange, reduce(loadingB, BankLoadFailed(a, BankFailure.InvalidClip, RequestId(1), ActionSource.Loader)))
        val fresh = BankLoaded(loaded("b"), RequestId(2))
        val loadedB = applied(loadingB, fresh)
        assertSame(fresh.bank, assertIs<BankState.Loaded>(loadedB.bank).bank)
        // Applied only once: the same result again is stale.
        assertTrue(isStaleBankResult(loadedB, fresh))
        assertSame(Result.NoChange, reduce(loadedB, BankApplied(RequestId(1), ActionSource.Engine)))
        val readyB = applied(loadedB, BankApplied(RequestId(2), ActionSource.Engine))
        assertEquals(BankState.Ready(b, RequestId(2)), readyB.bank)
        assertEquals(b, engineBankOf(readyB))
    }

    // The loader never mixes them up; the state must not depend on it.
    @Test
    fun Result_ForAnotherBankThanRequested_IsDropped() {
        val loadingA = applied(start, SelectBank(a, ActionSource.User))
        val wrong = BankLoaded(loaded("b"), RequestId(1))
        assertTrue(isStaleBankResult(loadingA, wrong))
        assertSame(Result.NoChange, reduce(loadingA, wrong))
        val wrongFailure = BankLoadFailed(b, BankFailure.InvalidClip, RequestId(1), ActionSource.Loader)
        assertSame(Result.NoChange, reduce(loadingA, wrongFailure))
        assertSame(Result.NoChange, reduce(applied(loadingA, BankLoaded(loaded("a"), RequestId(1))), wrongFailure))
    }

    private fun unknown(state: State, bank: BankId): State =
        applied(state, BankLoadFailed(bank, BankFailure.UnknownBank, state.bank.request, ActionSource.Loader))

    private fun engineBankOf(state: State): BankId = assertIs<EngineBank.Playing>(state.engineBank).definition.id

    private fun playingBank(state: State): BankId = state.loadedSounds().library.activePreset().bank

    /** The Sound `factory-cello` of a library plays with [bank]; its factory Sound has the piano, or is missing. */
    private fun celloSoundWith(bank: BankId, hasFactorySound: Boolean = true): State {
        val factory = FactoryPresets.defaultLibrary()
        val saved = factory.presets.map { if (it.id == FactoryPresets.ID_CELLO) it.copy(bank = bank) else it }
        val known = if (hasFactorySound) factory else factory.copy(presets = factory.presets.filter { it.id != FactoryPresets.ID_CELLO })
        return applied(start, PresetsLoaded(PresetLibrary(FactoryPresets.ID_CELLO, saved), known))
    }

    @Test
    fun UnknownBank_FallsBackToTheFactorySoundsBank_AndTheSoundKeepsIt() {
        val missing = celloSoundWith(a)
        assertEquals(BankState.Loading(a, RequestId(1)), missing.bank)
        val fallback = unknown(missing, a)
        assertEquals(BankState.Loading(BANK_PIANO, RequestId(2)), fallback.bank)
        assertEquals(BANK_PIANO, playingBank(fallback))
        // Not the user's edit: it starts no save, and the other Sounds stay.
        assertEquals(missing.presets.dirtyRevision, fallback.presets.dirtyRevision)
        assertEquals(FactoryPresets.defaultLibrary().presets, fallback.loadedSounds().library.presets)
        val ready =
            applied(applied(fallback, BankLoaded(loaded("piano"), RequestId(2))), BankApplied(RequestId(2), ActionSource.Engine))
        assertEquals(BankState.Ready(BANK_PIANO, RequestId(2)), ready.bank)
        assertEquals(BANK_PIANO, captureActivePreset(ready, ready.loadedSounds().library).activePreset().bank)
    }

    @Test
    fun UnknownBank_EachFallbackIsTriedOnce_ThenFails() {
        val last = unknown(unknown(celloSoundWith(a), a), BANK_PIANO)
        assertEquals(BankState.Loading(FIRST_BANK, RequestId(3)), last.bank)
        assertEquals(FIRST_BANK, playingBank(last))
        assertEquals(BankState.Failed(FIRST_BANK, BankFailure.UnknownBank, RequestId(3)), unknown(last, FIRST_BANK).bank)
    }

    @Test
    fun UnknownBank_OfASoundWithoutAFactorySound_FallsBackToTheFirstBank() {
        assertEquals(BankState.Loading(FIRST_BANK, RequestId(2)), unknown(celloSoundWith(a, hasFactorySound = false), a).bank)
    }

    // Any other failure (no manifest, a damaged file) keeps the Sound's bank.
    @Test
    fun OtherFailures_DoNotFallBack() {
        val missing = celloSoundWith(a)
        for (reason in BankFailure.entries - BankFailure.UnknownBank) {
            val failed = applied(missing, BankLoadFailed(a, reason, RequestId(1), ActionSource.Loader))
            assertEquals(BankState.Failed(a, reason, RequestId(1)), failed.bank)
            assertEquals(a, playingBank(failed))
        }
    }

    @Test
    fun Failure_AppliesWhileLoadingOrLoaded_AndAFailedBankMayBePickedAgain() {
        val loading = applied(start, SelectBank(a, ActionSource.User))
        val failed = applied(loading, BankLoadFailed(a, BankFailure.NoSamples, RequestId(1), ActionSource.Loader))
        assertEquals(BankState.Failed(a, BankFailure.NoSamples, RequestId(1)), failed.bank)
        assertEquals(BankState.Loading(a, RequestId(2)), applied(failed, SelectBank(a, ActionSource.User)).bank)
        val loaded = applied(loading, BankLoaded(loaded("a"), RequestId(1)))
        val full = applied(loaded, BankLoadFailed(a, BankFailure.EngineFull, RequestId(1), ActionSource.Engine))
        assertEquals(BankState.Failed(a, BankFailure.EngineFull, RequestId(1)), full.bank)
    }

    @Test
    fun EngineBank_IsTheLastAppliedBank_KeptThroughALaterRequest() {
        val loadedA = applied(applied(start, SelectBank(a, ActionSource.User)), BankLoaded(loaded("a"), RequestId(1)))
        val readyA = applied(loadedA, BankApplied(RequestId(1), ActionSource.Engine))
        assertEquals(a, engineBankOf(readyA))
        val loadingB = applied(readyA, SelectBank(b, ActionSource.User))
        assertEquals(BankState.Loading(b, RequestId(2)), loadingB.bank)
        assertEquals(a, engineBankOf(loadingB))
        val loadedB = applied(loadingB, BankLoaded(loaded("b"), RequestId(2)))
        assertEquals(a, engineBankOf(loadedB))
        val full = applied(loadedB, BankLoadFailed(b, BankFailure.EngineFull, RequestId(2), ActionSource.Engine))
        assertEquals(BankState.Failed(b, BankFailure.EngineFull, RequestId(2)), full.bank)
        assertEquals(a, engineBankOf(full))
        assertEquals(BankState.Loading(a, RequestId(3)), applied(full, SelectBank(a, ActionSource.User)).bank)
    }

    /** [start] with [bank] and, when [engineHas] is set, that bank in the engine. */
    private fun withBank(bank: BankState, engineHas: BankId? = null): State =
        start.withBank(bank, engineBank = engineHas?.let { EngineBank.Playing(BankDefinition(it, pads = emptyList())) } ?: EngineBank.None)

    @Test
    fun HitsPlay_WhenReady_OrWhenTheEngineRefusedANewBankAndKeepsTheOldOne() {
        assertTrue(hitsPlay(withBank(BankState.Ready(a, RequestId(1)), engineHas = a)))
        assertTrue(hitsPlay(withBank(BankState.Failed(b, BankFailure.EngineFull, RequestId(2)), engineHas = a)))
        assertFalse(hitsPlay(withBank(BankState.Failed(b, BankFailure.EngineFull, RequestId(1)))))
        assertFalse(hitsPlay(withBank(BankState.Loading(b, RequestId(2)), engineHas = a)))
        assertFalse(hitsPlay(start))
    }

    @Test
    fun HitsPlay_AfterAFailureOtherThanEngineFull_WhileTheEngineHoldsABank() {
        assertTrue(hitsPlay(withBank(BankState.Failed(b, BankFailure.InvalidClip, RequestId(2)), engineHas = a)))
    }

    @Test
    fun HitsDoNotPlay_AfterAFailureWithNoBankInTheEngine() {
        assertFalse(hitsPlay(withBank(BankState.Failed(b, BankFailure.InvalidClip, RequestId(2)))))
    }

    @Test
    fun Flush_RaisesABankChangeOncePerPass() {
        val scheduler = CountingScheduler()
        val store = testStore(ParameterCatalogue.rows, scheduler)
        val events = Recorder().also { store.subscribe(it) }
        store.dispatch(SelectBank(a, ActionSource.User))
        store.dispatch(SelectBank(b, ActionSource.User))
        assertEquals(1, scheduler.requests)
        store.flush()
        assertEquals(1, events.bankChanges)
        store.flush()
        assertEquals(1, events.bankChanges)
    }
}
