package com.pdcraft.zenezing.services.state.impl

import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.catalogue.ParameterId
import com.pdcraft.zenezing.domain.gesture.Macro
import com.pdcraft.zenezing.domain.presets.FactoryPresets
import com.pdcraft.zenezing.domain.settings.Settings
import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.GestureMoved
import com.pdcraft.zenezing.services.state.api.Layer
import com.pdcraft.zenezing.services.state.api.OpenLayer
import com.pdcraft.zenezing.services.state.api.SetMacro
import com.pdcraft.zenezing.services.state.api.SetParameter
import com.pdcraft.zenezing.services.state.api.SettingsLoaded
import com.pdcraft.zenezing.services.state.api.State
import com.pdcraft.zenezing.services.state.api.StateImported
import kotlinx.coroutines.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** What the store does with an action it cannot apply and with an invalid state: a debug build throws, a release build goes on. */
@Suppress("FunctionName")
class StoreRefusalTests {
    private val rows = ParameterCatalogue.rows
    private val volume = ParameterCatalogue.idOf(rows, "master.volume")
    private val user = ActionSource.User
    private val nan = SetParameter(volume, Float.NaN, user)
    private val valid = SetParameter(volume, -10f, user)
    private val failures = ArrayList<Exception>()
    private val release = testStore(rows, failures = failures::add, checksState = false)
    private val debug = testStore(rows, failures = failures::add)

    /** An action whose reduce throws [failure], as a state type's `require` does when a reducer forgets to clamp. */
    private fun throwing(failure: () -> Nothing) =
        SettingsLoaded(
            Settings(),
            object : Map<String, Float> by emptyMap() {
                override fun get(key: String): Float = failure()
            },
        )

    private val brokenLimit = throwing { throw IllegalArgumentException("limit") }

    @Test
    fun Release_RefusedValue_KeepsTheState_ReportsOncePerActionType_AndGoesOn() {
        val before = release.state.value
        repeat(3) { release.dispatch(nan) }
        repeat(3) { release.dispatch(GestureMoved(1L, Float.NaN, 0f, user)) }
        release.dispatch(SetMacro(Macro.Space, Float.POSITIVE_INFINITY, user))
        assertSame(before, release.state.value)
        assertFalse(release.isDirty)
        assertEquals(3, failures.size, failures.toString())
        assertTrue("SetParameter master.volume" in failures[0].message!!, failures[0].message)
        assertTrue("GestureMoved" in failures[1].message!!, failures[1].message)
        release.dispatch(valid)
        assertEquals(-10f, release.state.value.base(volume))
    }

    @Test
    fun Release_TwoRefusedActionsOfDifferentTypes_AreBothReported_EachOnce() {
        val notFinite = mapOf("master.volume" to Float.NaN)
        repeat(2) {
            release.dispatch(SettingsLoaded(Settings(), notFinite))
            release.dispatch(StateImported(Settings(), notFinite, FactoryPresets.defaultLibrary()))
        }
        assertEquals(2, failures.size, failures.toString())
        assertTrue("SettingsLoaded" in failures[0].message!!, failures[0].message)
        assertTrue("StateImported" in failures[1].message!!, failures[1].message)
    }

    @Test
    fun Release_BrokenLimitOfAStateType_KeepsTheState_ReportsOnce_AndGoesOn() {
        val before = release.state.value
        repeat(3) { release.dispatch(brokenLimit) }
        assertSame(before, release.state.value)
        assertEquals("limit", failures.single().cause?.message)
        release.dispatch(valid)
        assertEquals(-10f, release.state.value.base(volume))
    }

    @Test
    fun Debug_RefusedValueOrBrokenLimit_ThrowsAtTheAction_EveryTime() {
        val before = debug.state.value
        repeat(2) {
            val refused = assertFailsWith<IllegalStateException> { debug.dispatch(nan) }
            assertTrue("SetParameter master.volume" in refused.message!!, refused.message)
            assertNull(refused.cause)
            val broken = assertFailsWith<IllegalStateException> { debug.dispatch(brokenLimit) }
            assertTrue("SettingsLoaded" in broken.message!!, broken.message)
            assertEquals("limit", broken.cause?.message)
        }
        assertSame(before, debug.state.value)
        assertEquals(emptyList(), failures)
        assertFalse(debug.actionLog.isApplied(0))
    }

    @Test
    fun ACancellation_IsNeverSwallowed() {
        val cancelled = throwing { throw CancellationException("ended") }
        assertFailsWith<CancellationException> { release.dispatch(cancelled) }
        assertFailsWith<CancellationException> { debug.dispatch(cancelled) }
        assertEquals(emptyList(), failures)
    }

    // The initial state is broken on purpose: no action can break one.
    @Test
    fun Debug_InvalidState_ThrowsNamingTheAction_BeforeItIsPublished_OnlyWhenItsSliceChanged() {
        val start = State.initial(rows)
        val broken = start.with(base = start.copyBase().also { it[ParameterCatalogue.idOf(rows, "delay.mix").index] = 250f })
        val store = testStore(rows, initial = broken)
        store.dispatch(OpenLayer(Layer.Settings, user))
        val before = store.state.value
        val failure = assertFailsWith<IllegalStateException> { store.dispatch(valid) }
        assertTrue("SetParameter master.volume" in failure.message!! && "delay.mix" in failure.message!!, failure.message)
        assertSame(before, store.state.value)
        assertFalse(store.isDirty)
        // A release build runs no check.
        val unchecked = testStore(rows, initial = broken, checksState = false)
        unchecked.dispatch(valid)
        assertEquals(-10f, unchecked.state.value.base(ParameterId(volume.index)))
    }
}
