package com.dpcraft.zenezing.services.state.impl

import com.dpcraft.zenezing.domain.catalogue.Effect
import com.dpcraft.zenezing.domain.catalogue.FxCardId
import com.dpcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.dpcraft.zenezing.domain.catalogue.ParameterId
import com.dpcraft.zenezing.domain.gesture.GestureMath.ZONE_DP
import com.dpcraft.zenezing.domain.gesture.GestureSpan
import com.dpcraft.zenezing.domain.gesture.MacroPositions
import com.dpcraft.zenezing.domain.presets.FactoryPresets
import com.dpcraft.zenezing.domain.settings.Settings
import com.dpcraft.zenezing.services.state.api.Action
import com.dpcraft.zenezing.services.state.api.ActionSource
import com.dpcraft.zenezing.services.state.api.GestureEnded
import com.dpcraft.zenezing.services.state.api.GestureMoved
import com.dpcraft.zenezing.services.state.api.GestureStarted
import com.dpcraft.zenezing.services.state.api.PresetsLoaded
import com.dpcraft.zenezing.services.state.api.SetEffect
import com.dpcraft.zenezing.services.state.api.SetFxTabVisible
import com.dpcraft.zenezing.services.state.api.SetParameter
import com.dpcraft.zenezing.services.state.api.SetShowFxTabs
import com.dpcraft.zenezing.services.state.api.SettingsLoaded
import com.dpcraft.zenezing.services.state.api.State
import com.dpcraft.zenezing.services.state.api.activeEffectCount
import com.dpcraft.zenezing.services.state.api.cardsFor
import com.dpcraft.zenezing.services.state.api.isEffectOn
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

@Suppress("FunctionName")
class FxCardModelTests {
    @Test
    fun Resting_value_of_a_macro_row_is_its_base_with_no_saved_macro() {
        val rows = ParameterCatalogue.rows
        val id = macroRowId()
        val state = testStore(rows).state.value
        val card = cardsFor(rows, state).first { id in it.rowIds }
        assertEquals(state.base(id), card.resting[card.rowIds.indexOf(id)])
    }

    @Test
    fun Resting_value_follows_the_saved_macro_position() {
        val rows = ParameterCatalogue.rows
        val id = macroRowId()
        val macro = rows[id.index].macro!!.macro
        val state = testStore(rows).state.value
        val moved = state.withMacros(MacroPositions().with(macro, 1f), state.presets)
        val card = cardsFor(rows, moved).first { id in it.rowIds }
        assertNotEquals(moved.base(id), card.resting[card.rowIds.indexOf(id)])
    }

    private fun macroRowId(): ParameterId {
        val index = ParameterCatalogue.rows.indexOfFirst { it.macro != null }
        assertTrue(index >= 0)
        return ParameterId(index)
    }

    @Test
    fun CardsFor_Returns13CardsInSignalPathOrderWithSeparateEqs() {
        val store = testStore(ParameterCatalogue.rows)
        val cards = cardsFor(ParameterCatalogue.rows, store.state.value)
        assertEquals(
            listOf(
                FxCardId.Pitch,
                FxCardId.Input,
                FxCardId.Filter,
                FxCardId.InputEq,
                FxCardId.LoFi,
                FxCardId.Distortion,
                FxCardId.Delay,
                FxCardId.Chorus,
                FxCardId.Shimmer,
                FxCardId.Reverb,
                FxCardId.OutputEq,
                FxCardId.Compressor,
                FxCardId.Output,
            ),
            cards.map { it.id },
        )
        assertEquals(13, cards.size)

        val byId = cards.associateBy { it.id }
        assertFalse(byId.getValue(FxCardId.Pitch).hasSwitch)
        assertFalse(byId.getValue(FxCardId.Input).hasSwitch)
        assertFalse(byId.getValue(FxCardId.Output).hasSwitch)
        assertTrue(byId.getValue(FxCardId.InputEq).hasSwitch)
        assertTrue(byId.getValue(FxCardId.OutputEq).hasSwitch)
        assertEquals(
            listOf("eq.in.bass", "eq.in.mid", "eq.in.treble"),
            byId.getValue(FxCardId.InputEq).rowIds.map { ParameterCatalogue.rows[it.index].key },
        )
        assertEquals(
            listOf("eq.out.bass", "eq.out.mid", "eq.out.treble"),
            byId.getValue(FxCardId.OutputEq).rowIds.map { ParameterCatalogue.rows[it.index].key },
        )
    }

    @Test
    fun CardsFor_StartStateShowsCount1OutputEqOnAndInputOutputVisible() {
        val store = testStore(ParameterCatalogue.rows)
        val cards = cardsFor(ParameterCatalogue.rows, store.state.value)
        assertEquals(1, activeEffectCount(store.state.value))

        val visibleIds = cards.filter { it.visible }.map { it.id }.toSet()
        assertEquals(FxCardId.DEFAULT_VISIBLE, visibleIds)
        assertEquals(setOf(FxCardId.Input, FxCardId.Output), visibleIds)

        val onSwitchable = cards.filter { it.hasSwitch && it.on }.map { it.id }
        assertEquals(listOf(FxCardId.OutputEq), onSwitchable)
    }

    @Test
    fun ActiveCount_ExcludesOutputPitchInputAndZeroCompressor() {
        val store = testStore(ParameterCatalogue.rows)
        // Turn off Output EQ -> count becomes 0.
        store.dispatch(SetEffect(Effect.OutputEq, on = false, source = ActionSource.User))
        assertEquals(0, activeEffectCount(store.state.value))

        // Turning Input Damping on does not increment the active count (Input has no switch).
        val dampingId = ParameterCatalogue.find(ParameterCatalogue.rows, "input.damping")!!
        store.dispatch(SetParameter(dampingId, 1f, ActionSource.User))
        assertTrue(cardsFor(ParameterCatalogue.rows, store.state.value).first { it.id == FxCardId.Input }.on)
        assertEquals(0, activeEffectCount(store.state.value))

        // Changing Output Volume does not increment the active count.
        val volumeId = ParameterCatalogue.find(ParameterCatalogue.rows, "master.volume")!!
        store.dispatch(SetParameter(volumeId, -10f, ActionSource.User))
        assertEquals(0, activeEffectCount(store.state.value))

        // Compressor at Amount 0 is not counted; switching it on sets 50 % and counts 1.
        val compAmountId = ParameterCatalogue.find(ParameterCatalogue.rows, "compressor.amount")!!
        store.dispatch(SetParameter(compAmountId, 0f, ActionSource.User))
        assertEquals(0, activeEffectCount(store.state.value))
        store.dispatch(SetEffect(Effect.Compressor, on = true, source = ActionSource.User))
        assertEquals(50f, store.state.value.base(compAmountId))
        assertEquals(1, activeEffectCount(store.state.value))
    }

    @Test
    fun VisibleFxTabs_IndependentOfOnOffAndWorksForEveryCard() {
        val store = testStore(ParameterCatalogue.rows)
        val before = store.state.value
        // NoChange when already visible.
        store.dispatch(SetFxTabVisible(FxCardId.Input, visible = true, source = ActionSource.User))
        assertSame(before, store.state.value)

        // Hide Input & Output -> empty visible set allowed.
        store.dispatch(SetFxTabVisible(FxCardId.Input, visible = false, source = ActionSource.User))
        store.dispatch(SetFxTabVisible(FxCardId.Output, visible = false, source = ActionSource.User))
        assertTrue(store.state.value.visibleFxTabs.isEmpty())

        // Show Pitch and Delay while Delay is still off -> visible = true, on = false.
        store.dispatch(SetFxTabVisible(FxCardId.Pitch, visible = true, source = ActionSource.User))
        store.dispatch(SetFxTabVisible(FxCardId.Delay, visible = true, source = ActionSource.User))
        val delay = cardsFor(ParameterCatalogue.rows, store.state.value).first { it.id == FxCardId.Delay }
        assertTrue(delay.visible)
        assertFalse(delay.on)

        // Turning Delay on then off never changes its visibility.
        store.dispatch(SetEffect(Effect.Delay, on = true, source = ActionSource.User))
        assertTrue(FxCardId.Delay in store.state.value.visibleFxTabs)
        store.dispatch(SetEffect(Effect.Delay, on = false, source = ActionSource.User))
        assertTrue(FxCardId.Delay in store.state.value.visibleFxTabs)
    }

    @Test
    fun ReverbChips_MatchExpectedValuesAndPickIndex() {
        val store = testStore(ParameterCatalogue.rows)
        val reverbCard = cardsFor(ParameterCatalogue.rows, store.state.value).first { it.id == FxCardId.Reverb }
        assertEquals(listOf("room", "hall", "cave", "infinite"), reverbCard.chips.map { it.key })
        // Default reverb is Hall (50 % / 2 s / 20 ms).
        assertEquals(1, reverbCard.pickedChipIndex)

        // Apply Cave chip -> pickedChipIndex becomes 2.
        for ((key, value) in reverbCard.chips[2].values) {
            val id = ParameterCatalogue.find(ParameterCatalogue.rows, key)!!
            store.dispatch(SetParameter(id, value, ActionSource.User))
        }
        assertEquals(2, cardsFor(ParameterCatalogue.rows, store.state.value).first { it.id == FxCardId.Reverb }.pickedChipIndex)

        // Tweak size away -> no chip matches (-1).
        val sizeId = ParameterCatalogue.find(ParameterCatalogue.rows, "reverb.size")!!
        store.dispatch(SetParameter(sizeId, 42f, ActionSource.User))
        assertEquals(-1, cardsFor(ParameterCatalogue.rows, store.state.value).first { it.id == FxCardId.Reverb }.pickedChipIndex)
    }

    @Test
    fun EveryGateRow_HasNeutralAndDistinctFirstOn() {
        val gateRows = ParameterCatalogue.rows.filter { it.gate }
        assertTrue(gateRows.isNotEmpty())
        for (row in gateRows) {
            assertNotNull(row.neutral, "gate row ${row.key} must have neutral")
            assertNotNull(row.firstOn, "gate row ${row.key} must have firstOn")
            assertTrue(row.firstOn != row.neutral, "gate row ${row.key} firstOn must differ from neutral")
        }
    }

    @Test
    fun SetShowFxTabs_UpdatesSettingsAndPersistsThroughSettingsLoaded() {
        val store = testStore(ParameterCatalogue.rows)
        assertTrue(store.state.value.settings.showFxTabs)

        val before = store.state.value
        store.dispatch(SetShowFxTabs(show = true, source = ActionSource.User))
        assertSame(before, store.state.value)

        store.dispatch(SetShowFxTabs(show = false, source = ActionSource.User))
        assertFalse(store.state.value.settings.showFxTabs)

        val fresh = testStore(ParameterCatalogue.rows)
        fresh.dispatch(SettingsLoaded(Settings(showFxTabs = false), lowCut = null, limiter = null))
        assertFalse(fresh.state.value.settings.showFxTabs)
    }

    @Test
    fun CardsFor_ACardSoundsWhileASlidePushesItsEffect_ItsSwitchKeepsTheSavedState() {
        val down = factoryDown()
        val atDown = cardsFor(rows, down).associateBy { it.id }
        for (id in listOf(FxCardId.Shimmer, FxCardId.Chorus, FxCardId.Reverb)) {
            assertFalse(atDown.getValue(id).on, "$id")
            assertFalse(atDown.getValue(id).sounding, "$id")
        }
        // Down is Magic on the factory Sounds: Shimmer and Chorus pushed, the Off Reverb opened for the Shimmer.
        val byId = cardsFor(rows, down.slideDown()).associateBy { it.id }
        for (id in listOf(FxCardId.Shimmer, FxCardId.Chorus, FxCardId.Reverb)) {
            assertFalse(byId.getValue(id).on, "$id")
            assertTrue(byId.getValue(id).sounding, "$id")
        }
        assertFalse(byId.getValue(FxCardId.Distortion).sounding)
    }

    @Test
    fun CardsFor_AfterAHoldReleaseOverAnOffReverb_ItsSwitchReadsOffAndTurnsItOn() {
        // The factory slots release with Hold: the push stays after the lift.
        val held = factoryDown().slideDown().then(GestureEnded(1L, ActionSource.User))
        val reverb = cardsFor(rows, held).single { it.id == FxCardId.Reverb }
        assertFalse(reverb.on)
        assertTrue(reverb.sounding)
        // A tap on the switch sends the toggled saved state (FxListScreen onToggleOn).
        val switched = held.then(SetEffect(Effect.Reverb, on = !reverb.on, source = ActionSource.User))
        assertTrue(isEffectOn(switched, Effect.Reverb))
        assertTrue(cardsFor(rows, switched).single { it.id == FxCardId.Reverb }.on)
    }

    @Test
    fun CardsFor_ShimmerSwitchedOnOverAnOffReverb_TheReverbSoundsAndItsSwitchReadsOff() {
        val shimmer = factoryDown().then(SetEffect(Effect.Shimmer, on = true, source = ActionSource.User))
        val reverb = cardsFor(rows, shimmer).single { it.id == FxCardId.Reverb }
        assertFalse(reverb.on)
        assertTrue(reverb.sounding)
        val off = shimmer.then(SetEffect(Effect.Shimmer, on = false, source = ActionSource.User))
        assertFalse(cardsFor(rows, off).single { it.id == FxCardId.Reverb }.sounding)
    }

    private val rows = ParameterCatalogue.rows

    private fun State.then(action: Action) = assertIs<Result.Applied>(reduce(this, action)).state

    private fun factoryDown() =
        State.initial(rows)
            .then(PresetsLoaded(FactoryPresets.defaultLibrary(), FactoryPresets.defaultLibrary()))
            .then(GestureStarted(1L, 100f, 100f, ActionSource.User))

    private fun State.slideDown() = then(GestureMoved(1L, 100f, 100f + ZONE_DP + GestureSpan.DEFAULT.spanDp, ActionSource.User))
}
