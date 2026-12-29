package com.pdcraft.zenezing.services.state.impl

import com.pdcraft.zenezing.domain.bank.BANK_CELLO
import com.pdcraft.zenezing.domain.bank.BANK_HAND_CHIMES
import com.pdcraft.zenezing.domain.bank.BANK_KIT_FUN
import com.pdcraft.zenezing.domain.bank.BANK_PIANO
import com.pdcraft.zenezing.domain.bank.BankFailure
import com.pdcraft.zenezing.domain.bank.BankId
import com.pdcraft.zenezing.domain.bank.FIRST_BANK
import com.pdcraft.zenezing.domain.catalogue.Effect
import com.pdcraft.zenezing.domain.catalogue.FxCardId
import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.catalogue.ParameterId
import com.pdcraft.zenezing.domain.pitch.PitchState
import com.pdcraft.zenezing.domain.presets.FactoryPresets
import com.pdcraft.zenezing.domain.presets.PresetDocument
import com.pdcraft.zenezing.domain.presets.PresetId
import com.pdcraft.zenezing.domain.presets.PresetLibrary
import com.pdcraft.zenezing.domain.presets.PresetName
import com.pdcraft.zenezing.domain.presets.libraryOf
import com.pdcraft.zenezing.domain.presets.soundWith
import com.pdcraft.zenezing.domain.settings.Settings
import com.pdcraft.zenezing.domain.settings.ThemeMode
import com.pdcraft.zenezing.services.state.api.Action
import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.BankLoadFailed
import com.pdcraft.zenezing.services.state.api.BankState
import com.pdcraft.zenezing.services.state.api.DeletePreset
import com.pdcraft.zenezing.services.state.api.DuplicatePreset
import com.pdcraft.zenezing.services.state.api.PresetsLoaded
import com.pdcraft.zenezing.services.state.api.RenamePreset
import com.pdcraft.zenezing.services.state.api.ResetAllPresets
import com.pdcraft.zenezing.services.state.api.ResetPreset
import com.pdcraft.zenezing.services.state.api.ResetToFactory
import com.pdcraft.zenezing.services.state.api.SelectBank
import com.pdcraft.zenezing.services.state.api.SelectPreset
import com.pdcraft.zenezing.services.state.api.SetEffect
import com.pdcraft.zenezing.services.state.api.SetFineTuneCents
import com.pdcraft.zenezing.services.state.api.SetFxTabVisible
import com.pdcraft.zenezing.services.state.api.SetOctave
import com.pdcraft.zenezing.services.state.api.SetParameter
import com.pdcraft.zenezing.services.state.api.SetShowFxTabs
import com.pdcraft.zenezing.services.state.api.SetTheme
import com.pdcraft.zenezing.services.state.api.SetTranspose
import com.pdcraft.zenezing.services.state.api.SetVelocityRange
import com.pdcraft.zenezing.services.state.api.State
import com.pdcraft.zenezing.services.state.api.StateImported
import com.pdcraft.zenezing.services.state.api.canResetAllSounds
import com.pdcraft.zenezing.services.state.api.canResetPlayingSound
import com.pdcraft.zenezing.services.state.api.captureActivePreset
import com.pdcraft.zenezing.services.state.api.isEffectOn
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

@Suppress("FunctionName")
class PresetReducerTests {
    private val rows = ParameterCatalogue.rows

    private fun id(key: String): ParameterId = ParameterCatalogue.idOf(rows, key)

    private fun loadedState(library: PresetLibrary = FactoryPresets.defaultLibrary()): State =
        assertIs<Result.Applied>(reduce(State.initial(rows), PresetsLoaded(library, FactoryPresets.defaultLibrary()))).state

    private fun applied(state: State, action: Action): State = assertIs<Result.Applied>(reduce(state, action)).state

    private fun pick(state: State, bank: BankId): State = applied(state, SelectBank(bank, ActionSource.User))

    private fun setAmount(state: State, percent: Float): State =
        applied(state, SetParameter(id("compressor.amount"), percent, ActionSource.User))

    private fun compressor(state: State): Float = state.base(id("compressor.amount"))

    private fun treble(state: State): Float = state.base(id("eq.out.treble"))

    @Test
    fun SelectPreset_ActiveIsNoOp_SwitchCapturesEditsAndAppliesTarget() {
        var state = loadedState()
        assertSame(Result.NoChange, reduce(state, SelectPreset(FactoryPresets.ID_RECORDER, ActionSource.User)))

        // Edit active preset: delay mix + transpose + bank change.
        state = assertIs<Result.Applied>(reduce(state, SetParameter(id("delay.mix"), 45f, ActionSource.User))).state
        state = assertIs<Result.Applied>(reduce(state, SetTranspose(3, ActionSource.User))).state
        state = assertIs<Result.Applied>(reduce(state, SetFxTabVisible(FxCardId.Delay, visible = true, source = ActionSource.User))).state
        assertTrue(state.presets.dirtyRevision > 0L)

        // Switch to the second favourite -> resets delay.mix to default (0), pitch to 0, requests its bank.
        state = assertIs<Result.Applied>(reduce(state, SelectPreset(FactoryPresets.ID_CELLO, ActionSource.User))).state
        assertEquals(FactoryPresets.ID_CELLO, state.loadedSounds().library.activeId)
        assertEquals(0f, state.base(id("delay.mix")))
        assertEquals(PitchState(), state.pitch)
        assertEquals(FxCardId.DEFAULT_VISIBLE, state.visibleFxTabs)
        assertEquals(BankId("piano"), assertIs<BankState.Loading>(state.bank).bankId)

        // Switch back -> previous edits survived!
        state = assertIs<Result.Applied>(reduce(state, SelectPreset(FactoryPresets.ID_RECORDER, ActionSource.User))).state
        assertEquals(45f, state.base(id("delay.mix")))
        assertEquals(PitchState(transpose = 3), state.pitch)
        assertTrue(FxCardId.Delay in state.visibleFxTabs)
        assertEquals(FIRST_BANK, assertIs<BankState.Loading>(state.bank).bankId)
    }

    @Test
    fun SoundActions_BeforeTheSoundsAreLoaded_ChangeNothing() {
        val start = State.initial(rows)
        val library = FactoryPresets.defaultLibrary()
        val user = ActionSource.User
        val actions =
            listOf(
                StateImported(Settings(ThemeMode.Dark), emptyMap(), library),
                SelectPreset(FactoryPresets.ID_CELLO, user),
                ResetPreset(library.activeId, user),
                ResetAllPresets(user),
                ResetToFactory(user),
                RenamePreset(library.activeId, "Mine", user),
                DuplicatePreset(library.activeId, PresetId("copy"), user),
                DeletePreset(library.activeId, user),
            )
        for (action in actions) assertSame(Result.NoChange, reduce(start, action), "$action")
        assertFalse(canResetPlayingSound(start))
        assertFalse(canResetAllSounds(start))
    }

    @Test
    fun CanResetPlayingSound_OnlyForAFactorySound() {
        val state = loadedState()
        assertTrue(canResetPlayingSound(state))
        val own = PresetId("own")
        val copied = assertIs<Result.Applied>(reduce(state, DuplicatePreset(FactoryPresets.ID_RECORDER, own, ActionSource.User))).state
        assertTrue(canResetPlayingSound(copied))
        assertFalse(canResetPlayingSound(assertIs<Result.Applied>(reduce(copied, SelectPreset(own, ActionSource.User))).state))
    }

    @Test
    fun ApplyPreset_DefaultsFirstThenClampedDocumentValues_KeepsPhoneSettings_ResetsFreeze() {
        var state = State.initial(rows)
        // Set phone-owned settings and Freeze before loading preset.
        state =
            assertIs<Result.Applied>(
                reduce(state, SetParameter(id("output.lowcut"), 1f, ActionSource.User)),
            ).state
        state =
            assertIs<Result.Applied>(
                reduce(state, SetParameter(id("output.limiter"), 0f, ActionSource.User)),
            ).state
        state = assertIs<Result.Applied>(reduce(state, SetParameter(id("reverb.freeze"), 1f, ActionSource.User))).state
        state = assertIs<Result.Applied>(reduce(state, SetVelocityRange(30, 90, ActionSource.User))).state
        state = assertIs<Result.Applied>(reduce(state, SetParameter(id("reverb.mix"), 70f, ActionSource.User))).state

        val doc =
            PresetDocument(
                id = PresetId("custom"),
                name = PresetName.Default(1),
                pinned = true,
                bank = BankId("cello"),
                rows =
                    mapOf(
                        "delay.mix" to 250f, // out of range -> clamped to 100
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
        assertEquals(0f, applied.base(id("reverb.mix"))) // missing from doc -> reset to default
        assertEquals(0f, applied.base(id("reverb.freeze"))) // never saved -> reset to default
        // Phone settings preserved untouched:
        assertEquals(1f, applied.base(id("output.lowcut")))
        assertEquals(0f, applied.base(id("output.limiter")))
        assertEquals(30, applied.settings.minVelocity)
        assertEquals(90, applied.settings.maxVelocity)
    }

    // The file codec gives such a library; an action built any other way is held to the same.
    @Test
    fun LoadedAndImportedLibraries_KeepOnlySoundRows_Clamped() {
        val sound = PresetDocument(id = PresetId("own"), name = PresetName.Factory, pinned = false, bank = FIRST_BANK)
        val rowValues = mapOf("delay.mix" to 250f, "delay.mode" to 0.7f, "output.limiter" to 1f, "reverb.freeze" to 1f, "gone" to 1f)
        val library = PresetLibrary(sound.id, listOf(sound.copy(rows = rowValues), sound.copy(id = PresetId("other"), rows = rowValues)))
        val expected = mapOf("delay.mix" to 100f, "delay.mode" to 1f)
        val loaded = assertIs<Result.Applied>(reduce(State.initial(rows), PresetsLoaded(library, library))).state
        val imported = assertIs<Result.Applied>(reduce(loadedState(), StateImported(loaded.settings, emptyMap(), library))).state
        for (stored in listOf(loaded.loadedSounds().library, loaded.loadedSounds().factory, imported.loadedSounds().library)) {
            assertEquals(listOf(expected, expected), stored.presets.map { it.rows })
        }
    }

    // A preset saved before Pad Buses existed loads at its default (one bus); a saved choice comes back.
    @Test
    fun PadBuses_MissingKeyLoadsDefault_SavedChoiceLoads() {
        val padBuses = id("input.pad_buses")
        var state = assertIs<Result.Applied>(reduce(State.initial(rows), SetParameter(padBuses, 2f, ActionSource.User))).state
        val old = PresetDocument(id = PresetId("old"), name = PresetName.Default(1), pinned = true, bank = BankId("cello"))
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
        state = assertIs<Result.Applied>(reduce(state, SelectPreset(FactoryPresets.ID_CELLO, ActionSource.User))).state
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
                reduce(state, DuplicatePreset(FactoryPresets.ID_RECORDER, PresetId("u1"), ActionSource.User)),
            ).state
        assertEquals(bundledCount + 1, state.loadedSounds().library.presets.size)
        assertEquals(FactoryPresets.ID_RECORDER, state.loadedSounds().library.activeId)

        // Rename u1 (trimmed & clamped to 12 code points without splitting surrogate pair).
        assertSame(Result.NoChange, reduce(state, RenamePreset(PresetId("u1"), "   ", ActionSource.User)))
        state =
            assertIs<Result.Applied>(
                reduce(state, RenamePreset(PresetId("u1"), "  12345678901\uD83C\uDFB5\uD83C\uDFB6 ", ActionSource.User)),
            ).state
        assertEquals(PresetName.Typed("12345678901\uD83C\uDFB5"), state.loadedSounds().library.presets[1].name)

        // Duplicate u1 -> inserted right after u1, unpinned, gets Default(1) since u1 was renamed!
        state = assertIs<Result.Applied>(reduce(state, DuplicatePreset(PresetId("u1"), PresetId("u2"), ActionSource.User))).state
        var lib = state.loadedSounds().library
        assertEquals(bundledCount + 2, lib.presets.size)
        assertEquals(PresetId("u2"), lib.presets[2].id)
        assertEquals(PresetName.Default(1), lib.presets[2].name)
        assertFalse(lib.presets[2].pinned)

        // Delete down to 1 preset; the last preset cannot be deleted.
        val toDelete =
            listOf(
                FactoryPresets.ID_CELLO,
                FactoryPresets.ID_HAND_CHIMES,
                FactoryPresets.ID_TUBULAR_GLOCKENSPIEL_SHIMMER,
                PresetId("u1"),
                PresetId("u2"),
            )
        for (idToDelete in toDelete) {
            state = assertIs<Result.Applied>(reduce(state, DeletePreset(idToDelete, ActionSource.User))).state
        }
        lib = state.loadedSounds().library
        assertEquals(1, lib.presets.size)
        assertEquals(FactoryPresets.ID_RECORDER, lib.activeId)
        assertSame(Result.NoChange, reduce(state, DeletePreset(FactoryPresets.ID_RECORDER, ActionSource.User)))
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
                reduce(state, SetParameter(id("output.lowcut"), 1f, ActionSource.User)),
            ).state
        state =
            assertIs<Result.Applied>(
                reduce(state, SetParameter(id("output.limiter"), 0f, ActionSource.User)),
            ).state
        state = assertIs<Result.Applied>(reduce(state, SetParameter(id("reverb.freeze"), 1f, ActionSource.User))).state
        state = assertIs<Result.Applied>(reduce(state, SetParameter(id("delay.mix"), 20f, ActionSource.Settings))).state
        assertEquals(0L, state.presets.dirtyRevision)

        // Equal-value write is NoChange -> does not dirty.
        assertSame(Result.NoChange, reduce(state, SetParameter(id("delay.mix"), 20f, ActionSource.User)))

        // Dirtying actions: User edit of a RowSaved.Sound row, pitch, visibleFxTabs, bank change.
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
        // Bank change in header picker edits the active preset; a name by the bank follows it.
        state = assertIs<Result.Applied>(reduce(state, SelectBank(BANK_CELLO, ActionSource.User))).state
        assertEquals(6L, state.presets.dirtyRevision)
        assertEquals(PresetName.Factory to BANK_CELLO, state.loadedSounds().library.activePreset().let { it.name to it.bank })
    }

    @Test
    fun SelectBank_FactorySoundName_FollowsTheInstrument() {
        val state = assertIs<Result.Applied>(reduce(loadedState(), SelectBank(BANK_CELLO, ActionSource.User))).state
        assertEquals(PresetName.Factory to BANK_CELLO, state.loadedSounds().library.activePreset().let { it.name to it.bank })
    }

    @Test
    fun SelectBank_TypedName_IsKept() {
        var state = loadedState()
        state = assertIs<Result.Applied>(reduce(state, RenamePreset(FactoryPresets.ID_RECORDER, "Mine", ActionSource.User))).state
        state = assertIs<Result.Applied>(reduce(state, SelectBank(BANK_CELLO, ActionSource.User))).state
        assertEquals(PresetName.Typed("Mine"), state.loadedSounds().library.activePreset().name)
    }

    @Test
    fun SwitchDuringBankLoad_NewestPresetBankRequestWins() {
        val initial = loadedState()
        val firstLoading = assertIs<BankState.Loading>(initial.bank)
        assertEquals(BankId("tubular-glockenspiel"), firstLoading.bankId)

        val switched = assertIs<Result.Applied>(reduce(initial, SelectPreset(FactoryPresets.ID_HAND_CHIMES, ActionSource.User))).state
        val secondLoading = assertIs<BankState.Loading>(switched.bank)
        assertEquals(BankId("kit-fun"), secondLoading.bankId)
        assertTrue(secondLoading.request.value > firstLoading.request.value)
    }

    @Test
    fun SelectBank_PickAndLeaveHandChimes_KeepsTheCompressorAmount() {
        val fromOff = pick(loadedState(), BANK_HAND_CHIMES)
        assertEquals(0f, compressor(fromOff))
        assertEquals(0f, compressor(pick(fromOff, BANK_CELLO)))
        val fromOn = pick(setAmount(loadedState(), 85f), BANK_HAND_CHIMES)
        assertEquals(85f, compressor(fromOn))
        assertEquals(85f, compressor(pick(fromOn, BANK_CELLO)))
    }

    @Test
    fun SelectBank_PickHandChimesWithCompressorAt40_KeepsIt() {
        assertEquals(40f, compressor(pick(setAmount(loadedState(), 40f), BANK_HAND_CHIMES)))
    }

    @Test
    fun SelectBank_LeaveHandChimesAt60_KeepsIt() {
        assertEquals(60f, compressor(pick(setAmount(pick(loadedState(), BANK_HAND_CHIMES), 60f), BANK_CELLO)))
    }

    @Test
    fun SelectBank_LoadSavedHandChimesSoundWithCompressorOff_StaysOff() {
        val sound = soundWith(""","rows":{"compressor.amount":0.0}""").copy(bank = BANK_HAND_CHIMES)
        val state = loadedState(libraryOf(sound))
        assertEquals(BANK_HAND_CHIMES, state.loadedSounds().library.activePreset().bank)
        assertEquals(0f, compressor(state))
    }

    @Test
    fun SelectBank_OtherInstruments_NeverChangeTheCompressor() {
        var state = pick(setAmount(loadedState(), 85f), BANK_CELLO)
        assertEquals(85f, compressor(state))
        state = pick(state, BANK_PIANO)
        assertEquals(85f, compressor(state))
        state = pick(setAmount(state, 0f), BANK_KIT_FUN)
        assertEquals(0f, compressor(state))
    }

    @Test
    fun SelectBank_RetryOfAFailedHandChimes_KeepsTheCompressorAmount() {
        var state = pick(setAmount(loadedState(), 40f), BANK_HAND_CHIMES)
        val request = assertIs<BankState.Loading>(state.bank).request
        state = applied(state, BankLoadFailed(BANK_HAND_CHIMES, BankFailure.InvalidManifest, request, ActionSource.Loader))
        state = pick(state, BANK_HAND_CHIMES)
        assertEquals(40f, compressor(state))
    }

    @Test
    fun SelectBank_PickHandChimesWithTrebleAtDefault_TurnsTrebleOff_AndTheOutputEqCardIsOff() {
        val state = pick(setAmount(loadedState(), 40f), BANK_HAND_CHIMES)
        assertEquals(0f, treble(state))
        assertFalse(isEffectOn(state, Effect.OutputEq))
        assertEquals(40f, compressor(state))
    }

    @Test
    fun SelectBank_LeaveHandChimesWithTrebleOff_TurnsTrebleBackToDefault() {
        val state = pick(pick(setAmount(loadedState(), 40f), BANK_HAND_CHIMES), BANK_CELLO)
        assertEquals(6f, treble(state))
        assertTrue(isEffectOn(state, Effect.OutputEq))
        assertEquals(40f, compressor(state))
    }

    @Test
    fun SelectBank_HandChimesWithTrebleOf3Db_KeepsItOnPickAndLeave() {
        val set = applied(loadedState(), SetParameter(id("eq.out.treble"), 3f, ActionSource.User))
        val picked = pick(set, BANK_HAND_CHIMES)
        assertEquals(3f, treble(picked))
        assertEquals(3f, treble(pick(picked, BANK_CELLO)))
    }

    @Test
    fun SelectBank_RetryOfAFailedHandChimes_KeepsTheTrebleAtOff() {
        var state = pick(loadedState(), BANK_HAND_CHIMES)
        val request = assertIs<BankState.Loading>(state.bank).request
        state = applied(state, BankLoadFailed(BANK_HAND_CHIMES, BankFailure.InvalidManifest, request, ActionSource.Loader))
        state = pick(state, BANK_HAND_CHIMES)
        assertEquals(0f, treble(state))
    }

    @Test
    fun SelectBank_RetryOfAFailedHandChimes_KeepsTheTreblePlayerSetBackToDefault() {
        var state = applied(pick(loadedState(), BANK_HAND_CHIMES), SetParameter(id("eq.out.treble"), 6f, ActionSource.User))
        val request = assertIs<BankState.Loading>(state.bank).request
        state = applied(state, BankLoadFailed(BANK_HAND_CHIMES, BankFailure.InvalidManifest, request, ActionSource.Loader))
        state = pick(state, BANK_HAND_CHIMES)
        assertEquals(6f, treble(state))
    }

    @Test
    fun SelectBank_LoadSavedHandChimesSoundWithTrebleSix_PlaysAsSaved() {
        val sound = soundWith(""","rows":{"eq.out.treble":6.0}""").copy(bank = BANK_HAND_CHIMES)
        val state = loadedState(libraryOf(sound))
        assertEquals(BANK_HAND_CHIMES, state.loadedSounds().library.activePreset().bank)
        assertEquals(6f, treble(state))
    }

    @Test
    fun SelectBank_HandChimesTrebleChange_IsMarkedAndSavedWithTheSound() {
        val before = loadedState()
        val state = pick(before, BANK_HAND_CHIMES)
        assertEquals(before.presets.dirtyRevision + 1L, state.presets.dirtyRevision)
        assertEquals(0f, captureActivePreset(state, state.loadedSounds().library).activePreset().rows["eq.out.treble"])
    }

    @Test
    fun SavedResonator_LoadsOff_AndIsNotSaved() {
        val state = loadedState(libraryOf(soundWith(""","rows":{"resonator.amount":30.0,"resonator.decay":9.0}""")))
        assertEquals(rows[id("resonator.amount").index].default, state.base(id("resonator.amount")))
        assertFalse(isEffectOn(state, Effect.Resonator))
        assertNull(captureActivePreset(state, state.loadedSounds().library).activePreset().rows["resonator.amount"])
    }

    // The reducer lets no such value in: a broken state fails here instead of saving the Sound without the row.
    @Test
    fun Capture_OfARowThatIsNotFinite_FailsNamingTheRow() {
        val state = loadedState()
        for (value in listOf(Float.NaN, Float.POSITIVE_INFINITY)) {
            val broken = state.with(base = state.copyBase().also { it[id("delay.mix").index] = value })
            val failure = assertFailsWith<IllegalArgumentException> { captureActivePreset(broken, broken.loadedSounds().library) }
            assertTrue("row delay.mix" in failure.message!!, failure.message)
        }
    }

    @Test
    fun ResonatorSetOutsideAPreset_BackToOff_OnASoundSwitch() {
        val amount = id("resonator.amount")
        val set = assertIs<Result.Applied>(reduce(loadedState(), SetParameter(amount, 30f, ActionSource.Settings))).state
        val switched = assertIs<Result.Applied>(reduce(set, SelectPreset(FactoryPresets.ID_HAND_CHIMES, ActionSource.User)))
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

        val lib = libraryOf(soundWith(""))

        val applied = assertIs<Result.Applied>(reduce(state, PresetsLoaded(lib, FactoryPresets.defaultLibrary()))).state
        assertEquals(PitchState(0, 0, 0), applied.pitch)
    }
}
