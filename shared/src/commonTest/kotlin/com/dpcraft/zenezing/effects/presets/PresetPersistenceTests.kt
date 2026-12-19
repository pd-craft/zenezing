package com.dpcraft.zenezing.effects.presets

import com.dpcraft.zenezing.domain.bank.BankId
import com.dpcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.dpcraft.zenezing.domain.presets.FactoryPresets
import com.dpcraft.zenezing.domain.presets.PresetLibrary
import com.dpcraft.zenezing.services.presets.api.PresetLoadResult
import com.dpcraft.zenezing.services.presets.api.PresetLoadSource
import com.dpcraft.zenezing.services.presets.api.PresetStore
import com.dpcraft.zenezing.services.state.api.BankState
import com.dpcraft.zenezing.services.state.api.PresetState
import com.dpcraft.zenezing.services.state.api.RequestId
import com.dpcraft.zenezing.services.state.api.State
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
@Suppress("FunctionName")
class PresetPersistenceTests {
    private val rows = ParameterCatalogue.rows

    private fun id(key: String) = ParameterCatalogue.find(rows, key)!!

    private fun stateWith(
        lib: PresetLibrary,
        dirtyRev: Long = 0L,
        switchRev: Long = 0L,
        param: Pair<String, Float>? = null,
        bank: BankState = BankState.Ready(lib.activePreset().bank, RequestId(1)),
    ): State {
        val baseState = State.initial(rows)
        val base = baseState.copyBase()
        if (param != null) base[id(param.first).index] = param.second
        return baseState
            .with(base = base, presets = PresetState(lib, dirtyRevision = dirtyRev, switchRevision = switchRev))
            .withBank(bank)
    }

    @Test
    fun EditsDebounceToOneWriteAfterTwoSeconds() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val initialLib = FactoryPresets.defaultLibrary()
        val fakeStore = FakePresetStore(initialLib)
        val persistence = PresetPersistence(fakeStore, this, dispatcher)

        val loaded = persistence.loadInitial()
        persistence.onPresetsChanged(stateWith(loaded.library, dirtyRev = 0L))
        runCurrent()
        assertEquals(0, fakeStore.writes.size)

        persistence.onPresetsChanged(stateWith(loaded.library, dirtyRev = 1L, param = "delay.mix" to 20f))
        advanceTimeBy(1500L)
        runCurrent()
        assertEquals(0, fakeStore.writes.size)

        // Second edit resets the 2.0 s timer.
        persistence.onPresetsChanged(stateWith(loaded.library, dirtyRev = 2L, param = "delay.mix" to 50f))
        advanceTimeBy(1500L)
        runCurrent()
        assertEquals(0, fakeStore.writes.size)

        advanceTimeBy(501L)
        runCurrent()
        assertEquals(1, fakeStore.writes.size)
        assertEquals(50f, fakeStore.writes.single().first.activePreset().rows["delay.mix"])
    }

    @Test
    fun SwitchFlushesPendingEditImmediately_AndBankChangeDirtiesActivePreset() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val initialLib = FactoryPresets.defaultLibrary()
        val fakeStore = FakePresetStore(initialLib)
        val persistence = PresetPersistence(fakeStore, this, dispatcher)

        val loaded = persistence.loadInitial()
        persistence.onPresetsChanged(stateWith(loaded.library, dirtyRev = 0L))

        // Bank change dirties active preset (Mid Handpan).
        val editedBank = BankState.Loading(BankId("electro-flute"), RequestId(2))
        persistence.onPresetsChanged(stateWith(loaded.library, dirtyRev = 1L, bank = editedBank))
        assertTrue(persistence.hasPendingWork())

        // Preset switch before 2 s debounce flushes immediately.
        val switchedLib =
            loaded.library.copy(
                activeId = FactoryPresets.ID_SAPE,
                presets =
                    loaded.library.presets.map {
                        if (it.id == FactoryPresets.ID_MID_HANDPAN) it.copy(bank = BankId("electro-flute")) else it
                    },
            )
        persistence.onPresetsChanged(stateWith(switchedLib, dirtyRev = 1L, switchRev = 1L))
        runCurrent()

        assertEquals(1, fakeStore.writes.size)
        val savedLib = fakeStore.writes.single().first
        assertEquals(FactoryPresets.ID_SAPE, savedLib.activeId)
        assertEquals(BankId("electro-flute"), savedLib.presets.first { it.id == FactoryPresets.ID_MID_HANDPAN }.bank)
    }

    @Test
    fun FlushPending_WritesImmediatelyWhenDirty_NoOpWhenClean() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val initialLib = FactoryPresets.defaultLibrary()
        val fakeStore = FakePresetStore(initialLib)
        val persistence = PresetPersistence(fakeStore, this, dispatcher)

        val loaded = persistence.loadInitial()
        persistence.onPresetsChanged(stateWith(loaded.library, dirtyRev = 0L))

        assertFalse(persistence.hasPendingWork())
        persistence.flushPending()
        assertEquals(0, fakeStore.writes.size)

        persistence.onPresetsChanged(stateWith(loaded.library, dirtyRev = 1L, param = "reverb.mix" to 42f))
        assertTrue(persistence.hasPendingWork())

        persistence.flushPending()
        assertEquals(1, fakeStore.writes.size)
        assertEquals(42f, fakeStore.writes.single().first.activePreset().rows["reverb.mix"])
        assertFalse(persistence.hasPendingWork())
    }

    private class FakePresetStore(private val initial: PresetLibrary) : PresetStore {
        val writes = ArrayList<Pair<PresetLibrary, Long>>()

        override suspend fun load(): PresetLoadResult = PresetLoadResult(initial, PresetLoadSource.Main, FactoryPresets.defaultLibrary())

        override suspend fun save(library: PresetLibrary, sequence: Long): Boolean {
            writes.add(library to sequence)
            return true
        }
    }
}
