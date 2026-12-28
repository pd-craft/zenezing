package com.pdcraft.zenezing.services.state.impl

import com.pdcraft.zenezing.domain.catalogue.Effect
import com.pdcraft.zenezing.domain.catalogue.FxCardId
import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.catalogue.ParameterId
import com.pdcraft.zenezing.domain.catalogue.RowSwitch
import com.pdcraft.zenezing.domain.gesture.GestureMath.ZONE_DP
import com.pdcraft.zenezing.domain.gesture.GestureSpan
import com.pdcraft.zenezing.domain.gesture.MacroLink
import com.pdcraft.zenezing.domain.gesture.MacroPositions
import com.pdcraft.zenezing.domain.settings.Settings
import com.pdcraft.zenezing.services.state.api.Action
import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.GestureEnded
import com.pdcraft.zenezing.services.state.api.GestureMoved
import com.pdcraft.zenezing.services.state.api.GestureStarted
import com.pdcraft.zenezing.services.state.api.GestureState
import com.pdcraft.zenezing.services.state.api.PresetsLoaded
import com.pdcraft.zenezing.services.state.api.SetEffect
import com.pdcraft.zenezing.services.state.api.SetFxTabVisible
import com.pdcraft.zenezing.services.state.api.SetParameter
import com.pdcraft.zenezing.services.state.api.SetShowFxTabs
import com.pdcraft.zenezing.services.state.api.SettingsLoaded
import com.pdcraft.zenezing.services.state.api.State
import com.pdcraft.zenezing.services.state.api.cardsFor
import com.pdcraft.zenezing.services.state.api.isEffectOn
import com.pdcraft.zenezing.services.state.api.isSounding
import com.pdcraft.zenezing.services.state.api.sharesCardValues
import com.pdcraft.zenezing.services.state.api.staticCardsFor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

@Suppress("FunctionName")
class FxCardModelTests {
    @Test
    fun Resting_value_of_a_macro_row_is_its_base_with_no_saved_macro() {
        val id = macroRowId()
        val state = testStore(rows).state.value
        val card = cardsOf(state).first { id in it.rowIds }
        assertEquals(state.base(id), card.resting[card.rowIds.indexOf(id)])
    }

    @Test
    fun Resting_value_follows_the_saved_macro_position() {
        val rows = ParameterCatalogue.rows
        val id = macroRowId()
        val macro = assertIs<MacroLink>(rows[id.index].macro).macro
        val state = testStore(rows).state.value
        val moved = state.withMacros(MacroPositions().with(macro, 1f), state.presets)
        val card = cardsOf(moved).first { id in it.rowIds }
        assertNotEquals(moved.base(id), card.resting[card.rowIds.indexOf(id)])
    }

    private fun macroRowId(): ParameterId {
        val index = ParameterCatalogue.rows.indexOfFirst { it.macro is MacroLink }
        assertTrue(index >= 0)
        return ParameterId(index)
    }

    @Test
    fun CardsFor_ReturnsHeadItemsThen13CardsInSignalPathOrderWithSeparateEqs() {
        val store = testStore(ParameterCatalogue.rows)
        val cards = cardsOf(store.state.value)
        assertEquals(
            listOf(
                FxCardId.Instrument,
                FxCardId.Shape,
                FxCardId.Gestures,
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
        assertEquals(16, cards.size)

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
    fun CardsFor_StartStateShowsOutputEqOnAndShapeVisible() {
        val store = testStore(ParameterCatalogue.rows)
        val cards = cardsOf(store.state.value)
        val visibleIds = cards.filter { it.visible }.map { it.id }.toSet()
        assertEquals(FxCardId.DEFAULT_VISIBLE, visibleIds)
        assertEquals(setOf(FxCardId.Shape), visibleIds)

        val onSwitchable = cards.filter { it.hasSwitch && it.on }.map { it.id }
        assertEquals(listOf(FxCardId.OutputEq), onSwitchable)
    }

    @Test
    fun HeadItems_ShapeShownAtStart_ShownAndHiddenByTheirEyeLikeACard() {
        val store = testStore(ParameterCatalogue.rows)
        val head = cardsOf(store.state.value).filter { it.id in FxCardId.HEAD_ITEMS }
        assertEquals(listOf(FxCardId.Instrument, FxCardId.Shape, FxCardId.Gestures), head.map { it.id })
        assertEquals(listOf(FxCardId.Shape), head.filter { it.visible }.map { it.id })
        assertTrue(head.none { it.on || it.hasSwitch || it.rowIds.isNotEmpty() })

        store.dispatch(SetFxTabVisible(FxCardId.Gestures, visible = true, source = ActionSource.User))
        assertEquals(setOf(FxCardId.Shape, FxCardId.Gestures), store.state.value.visibleFxTabs)
        assertTrue(cardsOf(store.state.value).first { it.id == FxCardId.Gestures }.visible)

        store.dispatch(SetFxTabVisible(FxCardId.Gestures, visible = false, source = ActionSource.User))
        assertEquals(setOf(FxCardId.Shape), store.state.value.visibleFxTabs)
    }

    @Test
    fun CardsFor_InstrumentNamedByASavedSound_IsNoQuickTab_TheOthersStay() {
        val store = testStore(ParameterCatalogue.rows)
        store.dispatch(SetFxTabVisible(FxCardId.Instrument, visible = true, source = ActionSource.User))
        assertTrue(FxCardId.Instrument in store.state.value.visibleFxTabs)
        val visible = cardsOf(store.state.value).filter { it.visible }.map { it.id }
        assertEquals(listOf(FxCardId.Shape), visible)
    }

    @Test
    fun VisibleFxTabs_IndependentOfOnOffAndWorksForEveryCard() {
        val store = testStore(ParameterCatalogue.rows)
        val before = store.state.value
        // NoChange when already visible.
        store.dispatch(SetFxTabVisible(FxCardId.Shape, visible = true, source = ActionSource.User))
        assertSame(before, store.state.value)

        // Hide Shape -> empty visible set allowed.
        store.dispatch(SetFxTabVisible(FxCardId.Shape, visible = false, source = ActionSource.User))
        assertTrue(store.state.value.visibleFxTabs.isEmpty())

        // Show Pitch and Delay while Delay is still off -> visible = true, on = false.
        store.dispatch(SetFxTabVisible(FxCardId.Pitch, visible = true, source = ActionSource.User))
        store.dispatch(SetFxTabVisible(FxCardId.Delay, visible = true, source = ActionSource.User))
        val delay = cardsOf(store.state.value).first { it.id == FxCardId.Delay }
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
        val reverbCard = cardsOf(store.state.value).first { it.id == FxCardId.Reverb }
        assertEquals(listOf("room", "hall", "cave", "infinite"), reverbCard.chips.map { it.key })
        // Default reverb is Hall (50 % / 2 s / 20 ms).
        assertEquals(1, reverbCard.pickedChipIndex)

        // Apply Cave chip -> pickedChipIndex becomes 2.
        for ((key, value) in reverbCard.chips[2].values) {
            val id = ParameterCatalogue.idOf(ParameterCatalogue.rows, key)
            store.dispatch(SetParameter(id, value, ActionSource.User))
        }
        assertEquals(2, cardsOf(store.state.value).first { it.id == FxCardId.Reverb }.pickedChipIndex)

        // Tweak size away -> no chip matches (-1).
        val sizeId = ParameterCatalogue.idOf(ParameterCatalogue.rows, "reverb.size")
        store.dispatch(SetParameter(sizeId, 42f, ActionSource.User))
        assertEquals(-1, cardsOf(store.state.value).first { it.id == FxCardId.Reverb }.pickedChipIndex)
    }

    @Test
    fun EveryGateRow_HasNeutralAndDistinctFirstOn() {
        val gateRows = ParameterCatalogue.rows.filter { it.gate }
        assertTrue(gateRows.isNotEmpty())
        for (row in gateRows) {
            val switch = assertIs<RowSwitch.OffAt>(row.switch, "gate row ${row.key} must have neutral")
            assertTrue(switch.firstOn != switch.neutral, "gate row ${row.key} firstOn must differ from neutral")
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
        fresh.dispatch(SettingsLoaded(Settings(showFxTabs = false), emptyMap()))
        assertFalse(fresh.state.value.settings.showFxTabs)
    }

    @Test
    fun CardsFor_ACardSoundsWhileASlidePushesItsEffect_ItsSwitchKeepsTheSavedState() {
        val down = factoryDown()
        val atDown = cardsOf(down).associateBy { it.id }
        for (id in listOf(FxCardId.Shimmer, FxCardId.Chorus, FxCardId.Reverb)) {
            assertFalse(atDown.getValue(id).on, "$id")
        }
        for (effect in listOf(Effect.Shimmer, Effect.Chorus, Effect.Reverb)) {
            assertFalse(isSounding(down, effect), "$effect")
        }
        // Down is Magic on the factory Sounds: Shimmer and Chorus pushed, the Off Reverb opened for the Shimmer.
        val slid = down.slideDown()
        val byId = cardsOf(slid).associateBy { it.id }
        for (id in listOf(FxCardId.Shimmer, FxCardId.Chorus, FxCardId.Reverb)) {
            assertFalse(byId.getValue(id).on, "$id")
        }
        for (effect in listOf(Effect.Shimmer, Effect.Chorus, Effect.Reverb)) {
            assertTrue(isSounding(slid, effect), "$effect")
        }
        assertFalse(isSounding(slid, Effect.Distortion))
    }

    @Test
    fun CardsFor_AfterAHoldReleaseOverAnOffReverb_ItsSwitchReadsOffAndTurnsItOn() {
        // The factory slots release with Hold: the push stays after the lift.
        val held = factoryDown().slideDown().then(GestureEnded(1L, ActionSource.User))
        val reverb = cardsOf(held).single { it.id == FxCardId.Reverb }
        assertFalse(reverb.on)
        assertTrue(isSounding(held, Effect.Reverb))
        // A tap on the switch sends the toggled saved state (FxListScreen onToggleOn).
        val switched = held.then(SetEffect(Effect.Reverb, on = !reverb.on, source = ActionSource.User))
        assertTrue(isEffectOn(switched, Effect.Reverb))
        assertTrue(cardsOf(switched).single { it.id == FxCardId.Reverb }.on)
    }

    @Test
    fun CardsFor_ShimmerSwitchedOnOverAnOffReverb_TheReverbSoundsAndItsSwitchReadsOff() {
        val shimmer = factoryDown().then(SetEffect(Effect.Shimmer, on = true, source = ActionSource.User))
        val reverb = cardsOf(shimmer).single { it.id == FxCardId.Reverb }
        assertFalse(reverb.on)
        assertTrue(isSounding(shimmer, Effect.Reverb))
        val off = shimmer.then(SetEffect(Effect.Shimmer, on = false, source = ActionSource.User))
        assertFalse(isSounding(off, Effect.Reverb))
    }

    @Test
    fun StaticPart_HoldsTheRowsOnlyFieldsOfEveryCard_ForAnyValues() {
        val statics = staticCardsFor(rows)
        for (state in listOf(State.initial(rows), factoryDown())) {
            val cards = cardsFor(statics, state)
            assertEquals(statics.map { it.id }, cards.map { it.id })
            assertEquals(statics.map { it.hasSwitch }, cards.map { it.hasSwitch })
            assertEquals(statics.map { it.rowIds }, cards.map { it.rowIds })
            assertEquals(statics.map { it.chips }, cards.map { it.chips })
        }
    }

    @Test
    fun SharesCardValues_TrueAcrossAGestureOnlyChange() {
        val before = factoryDown()
        val slid = before.slideDown()
        assertNotSame(before, slid)
        assertTrue(sharesCardValues(before, slid))
    }

    @Test
    fun SharesCardValues_FalseWhenAnyCardValueChanges() {
        val before = factoryDown()
        val macro = assertIs<MacroLink>(rows[macroRowId().index].macro).macro
        val changed =
            listOf(
                "base value" to before.then(SetParameter(ParameterCatalogue.idOf(rows, "reverb.size"), 42f, ActionSource.User)),
                "macro position" to before.withMacros(MacroPositions().with(macro, 1f), before.presets),
                "macro strength" to before.withMacroStrengths(before.macroStrengths.with(Effect.Reverb, 50f), before.presets),
                "visible tab" to before.withVisibleFxTabs(before.visibleFxTabs - FxCardId.Shape),
            )
        for ((what, after) in changed) {
            assertFalse(sharesCardValues(before, after), what)
        }
    }

    @Test
    fun ChangingPart_IsTheSameWithAndWithoutALiveGesture() {
        val held = factoryDown().slideDown()
        assertTrue(isSounding(held, Effect.Shimmer), "the slide must push a row, or the test shows nothing")
        assertEquals(cardsOf(held.withGesture(GestureState.NONE)), cardsOf(held))
    }

    private val rows = ParameterCatalogue.rows

    private fun cardsOf(state: State) = cardsFor(staticCardsFor(rows), state)

    private fun State.then(action: Action) = assertIs<Result.Applied>(reduce(this, action)).state

    private fun factoryDown() =
        State.initial(rows)
            .then(PresetsLoaded(plainFactoryLibrary(), plainFactoryLibrary()))
            .then(GestureStarted(1L, 100f, 100f, ActionSource.User))

    private fun State.slideDown() = then(GestureMoved(1L, 100f, 100f + ZONE_DP + GestureSpan.DEFAULT.spanDp, ActionSource.User))
}
