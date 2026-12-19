package com.pdcraft.zenezing.services.state.impl

import com.pdcraft.zenezing.domain.bank.BANK_SAPE
import com.pdcraft.zenezing.domain.bank.BankId
import com.pdcraft.zenezing.domain.bank.FIRST_BANK
import com.pdcraft.zenezing.domain.catalogue.Effect
import com.pdcraft.zenezing.domain.catalogue.FxCardId
import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.catalogue.ParameterId
import com.pdcraft.zenezing.domain.pitch.PitchState
import com.pdcraft.zenezing.domain.presets.FactoryPresets
import com.pdcraft.zenezing.domain.presets.PresetCodec
import com.pdcraft.zenezing.domain.presets.PresetDecodeResult
import com.pdcraft.zenezing.domain.presets.PresetDocument
import com.pdcraft.zenezing.domain.presets.PresetId
import com.pdcraft.zenezing.domain.presets.PresetLibrary
import com.pdcraft.zenezing.domain.presets.PresetName
import com.pdcraft.zenezing.domain.settings.ThemeMode
import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.BankState
import com.pdcraft.zenezing.services.state.api.DeletePreset
import com.pdcraft.zenezing.services.state.api.DuplicatePreset
import com.pdcraft.zenezing.services.state.api.PresetsLoaded
import com.pdcraft.zenezing.services.state.api.RenamePreset
import com.pdcraft.zenezing.services.state.api.SelectBank
import com.pdcraft.zenezing.services.state.api.SelectPreset
import com.pdcraft.zenezing.services.state.api.SetEffect
import com.pdcraft.zenezing.services.state.api.SetFineTuneCents
import com.pdcraft.zenezing.services.state.api.captureActivePreset
import com.pdcraft.zenezing.services.state.api.isEffectOn
import com.pdcraft.zenezing.services.state.api.SetFxTabVisible
import com.pdcraft.zenezing.services.state.api.SetOctave
import com.pdcraft.zenezing.services.state.api.SetParameter
import com.pdcraft.zenezing.services.state.api.SetShowFxTabs
import com.pdcraft.zenezing.services.state.api.SetTheme
import com.pdcraft.zenezing.services.state.api.SetTranspose
import com.pdcraft.zenezing.services.state.api.SetVelocityRange
import com.pdcraft.zenezing.services.state.api.State
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

@Suppress("FunctionName")
class PresetReducerTests {
    private val rows = ParameterCatalogue.rows

    private fun id(key: String): ParameterId = ParameterCatalogue.find(rows, key)!!

    private fun loadedState(library: PresetLibrary = FactoryPresets.defaultLibrary()): State =
        assertIs<Result.Applied>(reduce(State.initial(rows), PresetsLoaded(library, FactoryPresets.defaultLibrary()))).state

    @Test
    fun SelectPreset_ActiveIsNoOp_SwitchCapturesEditsAndAppliesTarget() {
        var state = loadedState()
        assertSame(Result.NoChange, reduce(state, SelectPreset(FactoryPresets.ID_MID_HANDPAN, ActionSource.User)))

        // Edit active preset (Mid Handpan): delay mix + transpose + bank change.
        state = assertIs<Result.Applied>(reduce(state, SetParameter(id("delay.mix"), 45f, ActionSource.User))).state
        state = assertIs<Result.Applied>(reduce(state, SetTranspose(3, ActionSource.User))).state
        state = assertIs<Result.Applied>(reduce(state, SetFxTabVisible(FxCardId.Delay, visible = true, source = ActionSource.User))).state
        assertTrue(state.presets.dirtyRevision > 0L)

        // Switch to Sape -> resets delay.mix to default (0), pitch to 0, requests sape bank.
        state = assertIs<Result.Applied>(reduce(state, SelectPreset(FactoryPresets.ID_SAPE, ActionSource.User))).state
        assertEquals(FactoryPresets.ID_SAPE, state.presets.library?.activeId)
        assertEquals(0f, state.base(id("delay.mix")))
        assertEquals(PitchState(), state.pitch)
        assertEquals(FxCardId.DEFAULT_VISIBLE, state.visibleFxTabs)
        assertEquals(BankId("sape"), assertIs<BankState.Loading>(state.bank).bank)

        // Switch back to Mid Handpan -> previous edits survived!
        state = assertIs<Result.Applied>(reduce(state, SelectPreset(FactoryPresets.ID_MID_HANDPAN, ActionSource.User))).state
        assertEquals(45f, state.base(id("delay.mix")))
        assertEquals(PitchState(transpose = 3), state.pitch)
        assertTrue(FxCardId.Delay in state.visibleFxTabs)
        assertEquals(FIRST_BANK, assertIs<BankState.Loading>(state.bank).bank)
    }

    @Test
    fun ApplyPreset_DefaultsFirstThenClampedDocumentValues_RejectsNaN_KeepsPhoneSettings_ResetsFreeze() {
        var state = State.initial(rows)
        // Set phone-owned settings and Freeze latch before loading preset.
        state =
            assertIs<Result.Applied>(
                reduce(state, SetParameter(id(ParameterCatalogue.KEY_OUTPUT_LOW_CUT), 1f, ActionSource.User)),
            ).state
        state =
            assertIs<Result.Applied>(
                reduce(state, SetParameter(id(ParameterCatalogue.KEY_OUTPUT_LIMITER), 0f, ActionSource.User)),
            ).state
        state = assertIs<Result.Applied>(reduce(state, SetParameter(id("reverb.freeze"), 1f, ActionSource.User))).state
        state = assertIs<Result.Applied>(reduce(state, SetVelocityRange(30, 90, ActionSource.User))).state
        state = assertIs<Result.Applied>(reduce(state, SetParameter(id("reverb.mix"), 70f, ActionSource.User))).state

        val doc =
            PresetDocument(
                id = PresetId("custom"),
                name = PresetName.Default(1),
                pinned = true,
                bank = BankId("sape"),
                rows =
                    mapOf(
                        "delay.mix" to 250f, // out of range -> clamped to 100
                        "delay.feedback" to Float.NaN, // non-finite -> default (50)
                        "output.lowcut" to 0f, // phone setting -> ignored
                        "output.limiter" to 2f, // phone setting -> ignored
                    ),
                pitch = PitchState(),
            )
        val applied =
            assertIs<Result.Applied>(
                reduce(state, PresetsLoaded(PresetLibrary(activeId = doc.id, presets = listOf(doc)), FactoryPresets.defaultLibrary())),
            ).state
        assertEquals(100f, applied.base(id("delay.mix")))
        assertEquals(50f, applied.base(id("delay.feedback")))
        assertEquals(0f, applied.base(id("reverb.mix"))) // missing from doc -> reset to default
        assertEquals(0f, applied.base(id("reverb.freeze"))) // latch -> reset to default
        // Phone settings preserved untouched:
        assertEquals(1f, applied.base(id(ParameterCatalogue.KEY_OUTPUT_LOW_CUT)))
        assertEquals(0f, applied.base(id(ParameterCatalogue.KEY_OUTPUT_LIMITER)))
        assertEquals(30, applied.settings.minVelocity)
        assertEquals(90, applied.settings.maxVelocity)
    }

    // A preset saved before Pad Buses existed loads at its default (one bus); a saved choice comes back.
    @Test
    fun PadBuses_MissingKeyLoadsDefault_SavedChoiceLoads() {
        val padBuses = id("input.pad_buses")
        var state = assertIs<Result.Applied>(reduce(State.initial(rows), SetParameter(padBuses, 2f, ActionSource.User))).state
        val old = PresetDocument(id = PresetId("old"), name = PresetName.Default(1), pinned = true, bank = BankId("sape"))
        state =
            assertIs<Result.Applied>(
                reduce(state, PresetsLoaded(PresetLibrary(activeId = old.id, presets = listOf(old)), FactoryPresets.defaultLibrary())),
            ).state
        assertEquals(0f, state.base(padBuses))
        val saved = old.copy(id = PresetId("nine_buses"), rows = mapOf("input.pad_buses" to 2f))
        state =
            assertIs<Result.Applied>(
                reduce(state, PresetsLoaded(PresetLibrary(activeId = saved.id, presets = listOf(saved)), FactoryPresets.defaultLibrary())),
            ).state
        assertEquals(2f, state.base(padBuses))
    }

    @Test
    fun SetEffect_PresetLoadForgetsLastOn() {
        var state = loadedState()
        // Turn Delay on at 60%, then switch it off (parks 60% in lastOn).
        state = assertIs<Result.Applied>(reduce(state, SetParameter(id("delay.mix"), 60f, ActionSource.User))).state
        state = assertIs<Result.Applied>(reduce(state, SetEffect(Effect.Delay, on = false, source = ActionSource.User))).state
        assertEquals(60f, state.lastOn(id("delay.mix")))

        // Switch preset -> lastOn cleared!
        state = assertIs<Result.Applied>(reduce(state, SelectPreset(FactoryPresets.ID_SAPE, ActionSource.User))).state
        assertTrue(state.lastOn(id("delay.mix")).isNaN())

        // Turning Delay on now uses firstOn (30%), NOT the forgotten 60%.
        state = assertIs<Result.Applied>(reduce(state, SetEffect(Effect.Delay, on = true, source = ActionSource.User))).state
        assertEquals(30f, state.base(id("delay.mix")))
    }

    @Test
    fun RenameDuplicateDelete_UniversalLifecycle() {
        var state = loadedState()
        val bundledCount = FactoryPresets.defaultLibrary().presets.size
        state =
            assertIs<Result.Applied>(
                reduce(state, DuplicatePreset(FactoryPresets.ID_MID_HANDPAN, PresetId("u1"), ActionSource.User)),
            ).state
        assertEquals(bundledCount + 1, state.presets.library!!.presets.size)
        assertEquals(FactoryPresets.ID_MID_HANDPAN, state.presets.library.activeId)

        // Rename u1 (trimmed & clamped to 12 code points without splitting surrogate pair).
        assertSame(Result.NoChange, reduce(state, RenamePreset(PresetId("u1"), "   ", ActionSource.User)))
        state =
            assertIs<Result.Applied>(
                reduce(state, RenamePreset(PresetId("u1"), "  12345678901\uD83C\uDFB5\uD83C\uDFB6 ", ActionSource.User)),
            ).state
        assertEquals(PresetName.Typed("12345678901\uD83C\uDFB5"), state.presets.library!!.presets[1].name)

        // Duplicate u1 -> inserted right after u1, unpinned, gets Default(1) since u1 was renamed!
        state = assertIs<Result.Applied>(reduce(state, DuplicatePreset(PresetId("u1"), PresetId("u2"), ActionSource.User))).state
        var lib = state.presets.library!!
        assertEquals(bundledCount + 2, lib.presets.size)
        assertEquals(PresetId("u2"), lib.presets[2].id)
        assertEquals(PresetName.Default(1), lib.presets[2].name)
        assertFalse(lib.presets[2].pinned)

        // Delete down to 1 preset; the last preset cannot be deleted.
        val toDelete =
            listOf(
                FactoryPresets.ID_SAPE,
                FactoryPresets.ID_ELECTRO_FLUTE,
                FactoryPresets.ID_MID_HANDPAN_SHIMMER,
                PresetId("u1"),
                PresetId("u2"),
            )
        for (idToDelete in toDelete) {
            state = assertIs<Result.Applied>(reduce(state, DeletePreset(idToDelete, ActionSource.User))).state
        }
        lib = state.presets.library!!
        assertEquals(1, lib.presets.size)
        assertEquals(FactoryPresets.ID_MID_HANDPAN, lib.activeId)
        assertSame(Result.NoChange, reduce(state, DeletePreset(FactoryPresets.ID_MID_HANDPAN, ActionSource.User)))
    }

    @Test
    fun DirtyRules_UserPresetEditsDirty_NonUserAndPhoneSettingsDoNot() {
        var state = loadedState()
        assertEquals(0L, state.presets.dirtyRevision)

        // Non-dirtying actions: phone settings, Low Cut, Limiter, Freeze, non-User source.
        state = assertIs<Result.Applied>(reduce(state, SetTheme(ThemeMode.Light, ActionSource.User))).state
        state = assertIs<Result.Applied>(reduce(state, SetVelocityRange(20, 100, ActionSource.User))).state
        state = assertIs<Result.Applied>(reduce(state, SetShowFxTabs(show = false, source = ActionSource.User))).state
        state =
            assertIs<Result.Applied>(
                reduce(state, SetParameter(id(ParameterCatalogue.KEY_OUTPUT_LOW_CUT), 1f, ActionSource.User)),
            ).state
        state =
            assertIs<Result.Applied>(
                reduce(state, SetParameter(id(ParameterCatalogue.KEY_OUTPUT_LIMITER), 0f, ActionSource.User)),
            ).state
        state = assertIs<Result.Applied>(reduce(state, SetParameter(id("reverb.freeze"), 1f, ActionSource.User))).state
        state = assertIs<Result.Applied>(reduce(state, SetParameter(id("delay.mix"), 20f, ActionSource.Settings))).state
        assertEquals(0L, state.presets.dirtyRevision)

        // Equal-value write is NoChange -> does not dirty.
        assertSame(Result.NoChange, reduce(state, SetParameter(id("delay.mix"), 20f, ActionSource.User)))

        // Dirtying actions: User edit of Persist row, pitch, visibleFxTabs, bank change.
        state = assertIs<Result.Applied>(reduce(state, SetParameter(id("delay.mix"), 35f, ActionSource.User))).state
        assertEquals(1L, state.presets.dirtyRevision)
        state = assertIs<Result.Applied>(reduce(state, SetTranspose(1, ActionSource.User))).state
        assertEquals(2L, state.presets.dirtyRevision)
        state = assertIs<Result.Applied>(reduce(state, SetOctave(-1, ActionSource.User))).state
        assertEquals(3L, state.presets.dirtyRevision)
        state = assertIs<Result.Applied>(reduce(state, SetFineTuneCents(10, ActionSource.User))).state
        assertEquals(4L, state.presets.dirtyRevision)
        state = assertIs<Result.Applied>(reduce(state, SetFxTabVisible(FxCardId.Reverb, visible = true, source = ActionSource.User))).state
        assertEquals(5L, state.presets.dirtyRevision)
        // Bank change in header picker edits the active preset; a factory-kind name follows the new bank.
        state = assertIs<Result.Applied>(reduce(state, SelectBank(BANK_SAPE, ActionSource.User))).state
        assertEquals(6L, state.presets.dirtyRevision)
        assertEquals(PresetName.Factory(BANK_SAPE), state.presets.library!!.activePreset().name)
    }

    @Test
    fun SelectBank_FactorySoundName_FollowsTheInstrument() {
        val state = assertIs<Result.Applied>(reduce(loadedState(), SelectBank(BANK_SAPE, ActionSource.User))).state
        assertEquals(PresetName.Factory(BANK_SAPE), state.presets.library!!.activePreset().name)
    }

    @Test
    fun SelectBank_TypedName_IsKept() {
        var state = loadedState()
        state = assertIs<Result.Applied>(reduce(state, RenamePreset(FactoryPresets.ID_MID_HANDPAN, "Mine", ActionSource.User))).state
        state = assertIs<Result.Applied>(reduce(state, SelectBank(BANK_SAPE, ActionSource.User))).state
        assertEquals(PresetName.Typed("Mine"), state.presets.library!!.activePreset().name)
    }

    @Test
    fun SwitchDuringBankLoad_NewestPresetBankRequestWins() {
        val initial = loadedState()
        val firstLoading = assertIs<BankState.Loading>(initial.bank)
        assertEquals(BankId("mid-handpan"), firstLoading.bank)

        val switched = assertIs<Result.Applied>(reduce(initial, SelectPreset(FactoryPresets.ID_ELECTRO_FLUTE, ActionSource.User))).state
        val secondLoading = assertIs<BankState.Loading>(switched.bank)
        assertEquals(BankId("electro-flute"), secondLoading.bank)
        assertTrue(secondLoading.request.value > firstLoading.request.value)
    }

    @Test
    fun SavedResonator_LoadsOff_AndIsNotSaved() {
        val json =
            """{"schemaVersion":1,"activeId":"p","presets":[{"id":"p","nameKind":"default","nameNumber":1,"bank":"b",""" +
                """"rows":{"resonator.amount":30.0,"resonator.decay":9.0}}]}"""
        val lib = assertIs<PresetDecodeResult.Valid>(PresetCodec.decodeLibrary(json, rows)).library
        val state = loadedState(lib)
        assertEquals(rows[id("resonator.amount").index].default, state.base(id("resonator.amount")))
        assertFalse(isEffectOn(state, Effect.Resonator))
        assertNull(captureActivePreset(state)!!.activePreset().rows["resonator.amount"])
    }

    @Test
    fun ResonatorSetOutsideAPreset_BackToOff_OnASoundSwitch() {
        val amount = id("resonator.amount")
        val set = assertIs<Result.Applied>(reduce(loadedState(), SetParameter(amount, 30f, ActionSource.Settings))).state
        val switched = assertIs<Result.Applied>(reduce(set, SelectPreset(FactoryPresets.ID_ELECTRO_FLUTE, ActionSource.User)))
        assertEquals(0f, switched.state.base(amount))
        assertFalse(isEffectOn(switched.state, Effect.Resonator))
    }

    @Test
    fun PresetWithoutPitchKeys_ResetsNonZeroPitchToZero() {
        var state = loadedState()
        state = assertIs<Result.Applied>(reduce(state, SetTranspose(4, ActionSource.User))).state
        state = assertIs<Result.Applied>(reduce(state, SetOctave(-1, ActionSource.User))).state
        state = assertIs<Result.Applied>(reduce(state, SetFineTuneCents(25, ActionSource.User))).state
        assertEquals(PitchState(transpose = 4, octave = -1, fineTuneCents = 25), state.pitch)

        val noPitchJson =
            """{"schemaVersion":1,"activeId":"p1","presets":[{"id":"p1","nameKind":"default","nameNumber":1,"pinned":true,"bank":"sape"}]}"""
        val lib = assertIs<PresetDecodeResult.Valid>(PresetCodec.decodeLibrary(noPitchJson, rows)).library
        assertEquals(PitchState(0, 0, 0), lib.activePreset().pitch)

        val applied = assertIs<Result.Applied>(reduce(state, PresetsLoaded(lib, FactoryPresets.defaultLibrary()))).state
        assertEquals(PitchState(0, 0, 0), applied.pitch)
    }
}
