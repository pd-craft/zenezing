@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.dpcraft.zenezing.effects.settings

import com.dpcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.dpcraft.zenezing.domain.settings.Settings
import com.dpcraft.zenezing.domain.settings.StoredSettings
import com.dpcraft.zenezing.domain.settings.ThemeMode
import com.dpcraft.zenezing.services.settings.api.SettingsReadResult
import com.dpcraft.zenezing.services.settings.api.SettingsStore
import com.dpcraft.zenezing.services.state.api.State
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private class FakeSettingsStore(
    private var stored: StoredSettings = StoredSettings(Settings(), lowCut = null, limiter = null),
    private val newerVersion: Boolean = false,
) : SettingsStore {
    var writeCount = 0
    var lastSaved: StoredSettings? = null

    override suspend fun load(): SettingsReadResult = SettingsReadResult(stored, newerVersion)

    override suspend fun save(snapshot: StoredSettings) {
        writeCount++
        lastSaved = snapshot
        stored = snapshot
    }
}

class SettingsPersistenceTests {
    @Test
    fun DebouncedSave_WritesSettingsAndPhoneOutputRowsAfterDelay() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val fakeStore = FakeSettingsStore()
            val rows = ParameterCatalogue.rows
            val lowCutId = ParameterCatalogue.find(rows, ParameterCatalogue.KEY_OUTPUT_LOW_CUT)!!
            val limiterId = ParameterCatalogue.find(rows, ParameterCatalogue.KEY_OUTPUT_LIMITER)!!

            val initial = State.initial(rows)
            val persistence = SettingsPersistence(fakeStore, rows, this, dispatcher, debounceMs = 100L)
            persistence.loadInitial(initial)
            assertEquals(0, fakeStore.writeCount)

            val base = initial.copyBase()
            base[lowCutId.index] = 1f
            base[limiterId.index] = 1f
            val updated = initial.withSettingsAndBase(Settings(ThemeMode.Light, minVelocity = 25, maxVelocity = 110), base)
            persistence.onSettingsChanged(updated)
            persistence.onParameterChanged(lowCutId, updated)
            persistence.onParameterChanged(limiterId, updated)
            assertTrue(persistence.hasPendingWork())

            advanceTimeBy(150L)
            runCurrent()
            assertEquals(1, fakeStore.writeCount)
            assertFalse(persistence.hasPendingWork())
            assertEquals(
                StoredSettings(Settings(ThemeMode.Light, minVelocity = 25, maxVelocity = 110), lowCut = 1f, limiter = 1f),
                fakeStore.lastSaved,
            )
        }

    @Test
    fun NewerSchemaVersion_NeverOverwritesOnChangeOrFlush() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val fakeStore = FakeSettingsStore(newerVersion = true)
            val rows = ParameterCatalogue.rows
            val initial = State.initial(rows)
            val persistence = SettingsPersistence(fakeStore, rows, this, dispatcher, debounceMs = 100L)

            val read = persistence.loadInitial(initial)
            assertTrue(read.newerVersion)

            val changed = initial.withSettings(Settings(ThemeMode.Light, minVelocity = 50, maxVelocity = 90))
            persistence.onSettingsChanged(changed)
            advanceTimeBy(500L)
            runCurrent()
            persistence.flushPending()

            assertEquals(0, fakeStore.writeCount)
        }

    @Test
    fun FlushPending_WritesImmediatelyBeforeDebounceExpires() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val fakeStore = FakeSettingsStore()
            val rows = ParameterCatalogue.rows
            val initial = State.initial(rows)
            val persistence = SettingsPersistence(fakeStore, rows, this, dispatcher, debounceMs = 10_000L)
            persistence.loadInitial(initial)

            val changed = initial.withSettings(Settings(ThemeMode.Light))
            persistence.onSettingsChanged(changed)
            assertTrue(persistence.hasPendingWork())

            persistence.flushPending()
            assertFalse(persistence.hasPendingWork())
            assertEquals(1, fakeStore.writeCount)
            assertEquals(ThemeMode.Light, fakeStore.lastSaved?.settings?.theme)

            // Calling flushPending again when clean does not write again.
            persistence.flushPending()
            assertEquals(1, fakeStore.writeCount)
        }
}
