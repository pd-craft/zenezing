package com.pdcraft.zenezing.services.state.impl

import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.catalogue.ParameterId
import com.pdcraft.zenezing.domain.festive.HitEnvelope
import com.pdcraft.zenezing.domain.festive.PadShapeMode
import com.pdcraft.zenezing.domain.festive.SnowMode
import com.pdcraft.zenezing.domain.festive.StageBackground
import com.pdcraft.zenezing.domain.gesture.GestureSpan
import com.pdcraft.zenezing.domain.gesture.SlideEffect
import com.pdcraft.zenezing.domain.presets.FactoryPresets
import com.pdcraft.zenezing.domain.settings.AnimationRate
import com.pdcraft.zenezing.domain.settings.AppLanguage
import com.pdcraft.zenezing.domain.settings.Settings
import com.pdcraft.zenezing.domain.settings.ThemeMode
import com.pdcraft.zenezing.domain.touch.HitStrength
import com.pdcraft.zenezing.domain.touch.PadLayoutMode
import com.pdcraft.zenezing.domain.touch.PianoView
import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.ChangeSubscriber
import com.pdcraft.zenezing.services.state.api.SetAnimationRate
import com.pdcraft.zenezing.services.state.api.SetCpuReadout
import com.pdcraft.zenezing.services.state.api.SetFormInMs
import com.pdcraft.zenezing.services.state.api.SetFormHits
import com.pdcraft.zenezing.services.state.api.SetFormOutMs
import com.pdcraft.zenezing.services.state.api.SetFullScreenSnow
import com.pdcraft.zenezing.services.state.api.SetGestureSpan
import com.pdcraft.zenezing.services.state.api.SetLanguage
import com.pdcraft.zenezing.services.state.api.SetLayerStarts
import com.pdcraft.zenezing.services.state.api.SetPadLayout
import com.pdcraft.zenezing.services.state.api.SetPadShape
import com.pdcraft.zenezing.services.state.api.SetPianoView
import com.pdcraft.zenezing.services.state.api.SetShowNoteLabels
import com.pdcraft.zenezing.services.state.api.SetShowPro
import com.pdcraft.zenezing.services.state.api.SetSlideEffect
import com.pdcraft.zenezing.services.state.api.SetSnowMode
import com.pdcraft.zenezing.services.state.api.SetSparkles
import com.pdcraft.zenezing.services.state.api.SetStageBackground
import com.pdcraft.zenezing.services.state.api.SetTheme
import com.pdcraft.zenezing.services.state.api.SetVelocityRange
import com.pdcraft.zenezing.services.state.api.SettingsLoaded
import com.pdcraft.zenezing.services.state.api.State
import com.pdcraft.zenezing.services.state.api.StateImported
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertSame

class SettingsStateTests {
    @Test
    fun Initial_HasDefaultSettings() {
        val state = State.initial(ParameterCatalogue.rows)
        assertEquals(Settings(ThemeMode.Christmas, HitStrength.MIN, HitStrength.MAX), state.settings)
    }

    @Test
    fun SetTheme_AppliesChangeAndIgnoresSame() {
        val initial = State.initial(ParameterCatalogue.rows)
        assertSame(Result.NoChange, reduce(initial, SetTheme(ThemeMode.Christmas, ActionSource.User)))
        val applied = assertIs<Result.Applied>(reduce(initial, SetTheme(ThemeMode.Light, ActionSource.User)))
        assertEquals(ThemeMode.Light, applied.state.settings.theme)
        assertSame(Result.NoChange, reduce(applied.state, SetTheme(ThemeMode.Light, ActionSource.User)))
    }

    @Test
    fun LayerStarts_ClampedSoSoftAndMediumKeepAStrength() {
        val initial = State.initial(ParameterCatalogue.rows)
        assertSame(
            Result.NoChange,
            reduce(initial, SetLayerStarts(Settings.DEFAULT_MEDIUM_FROM, Settings.DEFAULT_LOUD_FROM, ActionSource.User)),
        )
        val moved = assertIs<Result.Applied>(reduce(initial, SetLayerStarts(30, 100, ActionSource.User))).state
        assertEquals(30, moved.settings.mediumFrom)
        assertEquals(100, moved.settings.loudFrom)
        // Equal thumbs: loud starts one above medium; the lowest medium start is 2, the highest 126.
        val equal = assertIs<Result.Applied>(reduce(moved, SetLayerStarts(60, 60, ActionSource.User))).state
        assertEquals(60, equal.settings.mediumFrom)
        assertEquals(61, equal.settings.loudFrom)
        val lowest = assertIs<Result.Applied>(reduce(equal, SetLayerStarts(1, 1, ActionSource.User))).state
        assertEquals(2, lowest.settings.mediumFrom)
        assertEquals(3, lowest.settings.loudFrom)
        val highest = assertIs<Result.Applied>(reduce(lowest, SetLayerStarts(127, 127, ActionSource.User))).state
        assertEquals(126, highest.settings.mediumFrom)
        assertEquals(127, highest.settings.loudFrom)
        assertSame(Result.NoChange, reduce(highest, SetLayerStarts(200, 300, ActionSource.User)))
    }

    @Test
    fun VelocityRange_ClampedAndOrdered() {
        val initial = State.initial(ParameterCatalogue.rows)

        // Below MIN and above MAX clamp to [MIN, MAX] (which equals initial → NoChange).
        assertSame(Result.NoChange, reduce(initial, SetVelocityRange(-10, 200, ActionSource.User)))
        assertSame(Result.NoChange, reduce(initial, SetVelocityRange(0, 128, ActionSource.User)))

        // Normal subrange.
        val sub = assertIs<Result.Applied>(reduce(initial, SetVelocityRange(20, 100, ActionSource.User)))
        assertEquals(20, sub.state.settings.minVelocity)
        assertEquals(100, sub.state.settings.maxVelocity)

        // maxVelocity below MIN_MAX_VELOCITY (30) clamps up to 30; min above max clamps to max.
        val lowMax = assertIs<Result.Applied>(reduce(sub.state, SetVelocityRange(50, 10, ActionSource.User)))
        assertEquals(Settings.MIN_MAX_VELOCITY, lowMax.state.settings.minVelocity)
        assertEquals(Settings.MIN_MAX_VELOCITY, lowMax.state.settings.maxVelocity)

        // min above max clamps min down to max (cannot exceed max, can equal max).
        val minAboveMax = assertIs<Result.Applied>(reduce(lowMax.state, SetVelocityRange(110, 60, ActionSource.User)))
        assertEquals(60, minAboveMax.state.settings.minVelocity)
        assertEquals(60, minAboveMax.state.settings.maxVelocity)

        // Equal bounds give fixed velocity.
        val fixed = assertIs<Result.Applied>(reduce(minAboveMax.state, SetVelocityRange(90, 90, ActionSource.User)))
        assertEquals(90, fixed.state.settings.minVelocity)
        assertEquals(90, fixed.state.settings.maxVelocity)

        // Same after clamp is NoChange.
        assertSame(Result.NoChange, reduce(fixed.state, SetVelocityRange(90, 90, ActionSource.User)))
    }

    @Test
    fun Store_NotifiesSubscriberOncePerFlushOnSettingsChange() {
        val scheduler = CountingScheduler()
        val store = testStore(ParameterCatalogue.rows, scheduler)
        var settingsNotifications = 0
        store.subscribe(
            object : ChangeSubscriber {
                override fun onParameterChanged(id: ParameterId, state: State) = Unit

                override fun onBankChanged(state: State) = Unit

                override fun onSettingsChanged(state: State) {
                    settingsNotifications++
                }
            },
        )
        store.dispatch(SetTheme(ThemeMode.Light, ActionSource.User))
        store.dispatch(SetVelocityRange(30, 90, ActionSource.User))
        assertEquals(1, scheduler.requests)
        store.flush()
        assertEquals(1, settingsNotifications)
        assertEquals(ThemeMode.Light, store.state.value.settings.theme)
        assertEquals(30, store.state.value.settings.minVelocity)
        assertEquals(90, store.state.value.settings.maxVelocity)
    }

    @Test
    fun SettingsLoaded_AppliesClampedSettingsAndOutputRows() {
        val rows = ParameterCatalogue.rows
        val lowCutId = ParameterCatalogue.idOf(rows, "output.lowcut")
        val limiterId = ParameterCatalogue.idOf(rows, "output.limiter")
        val initial = State.initial(rows)

        // Defaults matching initial state → NoChange.
        assertSame(Result.NoChange, reduce(initial, SettingsLoaded(Settings(), emptyMap())))

        // Valid settings and output rows are applied; out-of-range row values clamp to row bounds.
        val applied =
            assertIs<Result.Applied>(
                reduce(initial, SettingsLoaded(Settings(ThemeMode.Light, 20, 100), mapOf("output.lowcut" to 5f, "output.limiter" to -2f))),
            )
        assertEquals(ThemeMode.Light, applied.state.settings.theme)
        assertEquals(20, applied.state.settings.minVelocity)
        assertEquals(100, applied.state.settings.maxVelocity)
        assertEquals(1f, applied.state.base(lowCutId))
        assertEquals(0f, applied.state.base(limiterId))

        // A missing row value is the row's default.
        val missing = assertIs<Result.Applied>(reduce(applied.state, SettingsLoaded(Settings(), emptyMap()))).state
        assertEquals(rows[lowCutId.index].default, missing.base(lowCutId))
        assertEquals(rows[limiterId.index].default, missing.base(limiterId))
    }

    // No file gives one (the codec drops or refuses it), so it is a caller's error.
    @Test
    fun LoadedOrImportedPhoneRow_NotFinite_IsRejected() {
        val initial = State.initial(ParameterCatalogue.rows)
        for (bad in listOf(Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY)) {
            val phoneRows = mapOf("output.lowcut" to 1f, "output.limiter" to bad)
            assertSame(Result.Rejected, reduce(initial, SettingsLoaded(Settings(ThemeMode.Light), phoneRows)))
            val imported = StateImported(Settings(ThemeMode.Light), phoneRows, FactoryPresets.defaultLibrary())
            assertSame(Result.Rejected, reduce(initial, imported))
        }
    }

    // The layout and the note labels are phone settings: a change applies, the same value is NoChange, a load carries both.
    @Test
    fun PadLayoutAndNoteLabels_SetAndLoad() {
        val initial = State.initial(ParameterCatalogue.rows)
        assertEquals(PadLayoutMode.Grid3x3, initial.settings.padLayout)
        // Note names start off (owner 2026-12-17, P11 phone test).
        assertEquals(false, initial.settings.showNoteLabels)
        val wicki = assertIs<Result.Applied>(reduce(initial, SetPadLayout(PadLayoutMode.WickiFull, ActionSource.User))).state
        assertEquals(PadLayoutMode.WickiFull, wicki.settings.padLayout)
        assertSame(Result.NoChange, reduce(wicki, SetPadLayout(PadLayoutMode.WickiFull, ActionSource.User)))
        assertSame(Result.NoChange, reduce(wicki, SetShowNoteLabels(show = false, ActionSource.User)))
        val labelled = assertIs<Result.Applied>(reduce(wicki, SetShowNoteLabels(show = true, ActionSource.User))).state
        assertEquals(true, labelled.settings.showNoteLabels)
        assertSame(Result.NoChange, reduce(labelled, SetShowNoteLabels(show = true, ActionSource.User)))
        val stored = Settings(padLayout = PadLayoutMode.HarmonicCompact, showNoteLabels = true)
        val loaded = assertIs<Result.Applied>(reduce(initial, SettingsLoaded(stored, emptyMap()))).state
        assertEquals(PadLayoutMode.HarmonicCompact, loaded.settings.padLayout)
        assertEquals(true, loaded.settings.showNoteLabels)
    }

    // The piano starts on its wide keys; another view applies and changes nothing else, the same one is NoChange, a load carries it.
    @Test
    fun PianoView_DefaultWide_SetAndLoad() {
        val initial = State.initial(ParameterCatalogue.rows)
        assertEquals(PianoView.Wide, initial.settings.pianoView)
        assertSame(Result.NoChange, reduce(initial, SetPianoView(PianoView.Wide, ActionSource.User)))
        val dense = assertIs<Result.Applied>(reduce(initial, SetPianoView(PianoView.Dense, ActionSource.User))).state
        assertEquals(initial.settings.copy(pianoView = PianoView.Dense), dense.settings)
        assertSame(Result.NoChange, reduce(dense, SetPianoView(PianoView.Dense, ActionSource.User)))
        val stored = Settings(pianoView = PianoView.TwoRows)
        val loaded = assertIs<Result.Applied>(reduce(initial, SettingsLoaded(stored, emptyMap()))).state
        assertEquals(PianoView.TwoRows, loaded.settings.pianoView)
    }

    // Pro's switch is off by default; the same value is NoChange, a change applies.
    @Test
    fun ShowPro_SetIgnoresSameAndDefaultsOff() {
        val initial = State.initial(ParameterCatalogue.rows)
        assertEquals(false, initial.settings.showPro)
        assertSame(Result.NoChange, reduce(initial, SetShowPro(show = false, ActionSource.User)))
        val shown = assertIs<Result.Applied>(reduce(initial, SetShowPro(show = true, ActionSource.User))).state
        assertEquals(true, shown.settings.showPro)
    }

    // The full-screen snow starts off (the Stage area only, the lower-CPU default); a change applies, the same value is NoChange.
    @Test
    fun FullScreenSnow_SetIgnoresSame_DefaultOff() {
        val initial = State.initial(ParameterCatalogue.rows)
        assertEquals(false, initial.settings.fullScreenSnow)
        assertSame(Result.NoChange, reduce(initial, SetFullScreenSnow(on = false, ActionSource.User)))
        val full = assertIs<Result.Applied>(reduce(initial, SetFullScreenSnow(on = true, ActionSource.User))).state
        assertEquals(true, full.settings.fullScreenSnow)
        assertSame(Result.NoChange, reduce(full, SetFullScreenSnow(on = true, ActionSource.User)))
    }

    // The gesture length is a phone setting: Long by default, a change applies, the same value is NoChange, a load carries it.
    @Test
    fun GestureSpan_SetAndLoad() {
        val initial = State.initial(ParameterCatalogue.rows)
        assertEquals(GestureSpan.Medium, initial.settings.gestureSpan)
        assertSame(Result.NoChange, reduce(initial, SetGestureSpan(GestureSpan.Medium, ActionSource.User)))
        val extraLong = assertIs<Result.Applied>(reduce(initial, SetGestureSpan(GestureSpan.ExtraLong, ActionSource.User))).state
        assertEquals(GestureSpan.ExtraLong, extraLong.settings.gestureSpan)
        assertSame(Result.NoChange, reduce(extraLong, SetGestureSpan(GestureSpan.ExtraLong, ActionSource.User)))
        val stored = Settings(gestureSpan = GestureSpan.Short)
        val loaded = assertIs<Result.Applied>(reduce(initial, SettingsLoaded(stored, emptyMap()))).state
        assertEquals(GestureSpan.Short, loaded.settings.gestureSpan)
    }

    @Test
    fun PadShape_SetIgnoresSame_DefaultGlowByHits() {
        val initial = State.initial(ParameterCatalogue.rows)
        assertEquals(PadShapeMode.GlowByHits, initial.settings.padShape)
        assertSame(Result.NoChange, reduce(initial, SetPadShape(PadShapeMode.GlowByHits, ActionSource.User)))
        val pop = assertIs<Result.Applied>(reduce(initial, SetPadShape(PadShapeMode.Pop, ActionSource.User))).state
        assertEquals(PadShapeMode.Pop, pop.settings.padShape)
        assertSame(Result.NoChange, reduce(pop, SetPadShape(PadShapeMode.Pop, ActionSource.User)))
    }

    @Test
    fun FormTimes_ClampedToTheirRanges_EqualAfterClampIsNoChange() {
        val initial = State.initial(ParameterCatalogue.rows)
        assertEquals(720, initial.settings.formInMs)
        assertEquals(1_850, initial.settings.formOutMs)
        assertSame(Result.NoChange, reduce(initial, SetFormInMs(HitEnvelope.FORM_IN_DEFAULT_MS, ActionSource.User)))
        val formIn = assertIs<Result.Applied>(reduce(initial, SetFormInMs(5_000, ActionSource.User))).state
        assertEquals(3_000, formIn.settings.formInMs)
        assertSame(Result.NoChange, reduce(formIn, SetFormInMs(4_000, ActionSource.User)))
        assertEquals(2_500, assertIs<Result.Applied>(reduce(initial, SetFormInMs(2_500, ActionSource.User))).state.settings.formInMs)
        assertEquals(0, assertIs<Result.Applied>(reduce(initial, SetFormInMs(-10, ActionSource.User))).state.settings.formInMs)
        val formOut = assertIs<Result.Applied>(reduce(initial, SetFormOutMs(10, ActionSource.User))).state
        assertEquals(50, formOut.settings.formOutMs)
        assertEquals(3_000, assertIs<Result.Applied>(reduce(formOut, SetFormOutMs(9_999, ActionSource.User))).state.settings.formOutMs)
        assertEquals(700, assertIs<Result.Applied>(reduce(initial, SetFormOutMs(700, ActionSource.User))).state.settings.formOutMs)
    }

    // The form hit starts at 10, clamps to 5..30 (wave 8 P29); the same value is NoChange.
    @Test
    fun FormHits_ClampsToItsRange_SameIsNoChange() {
        val initial = State.initial(ParameterCatalogue.rows)
        assertEquals(10, initial.settings.formHits)
        assertSame(Result.NoChange, reduce(initial, SetFormHits(10, ActionSource.User)))
        assertEquals(5, assertIs<Result.Applied>(reduce(initial, SetFormHits(1, ActionSource.User))).state.settings.formHits)
        val most = assertIs<Result.Applied>(reduce(initial, SetFormHits(99, ActionSource.User))).state
        assertEquals(30, most.settings.formHits)
        assertSame(Result.NoChange, reduce(most, SetFormHits(31, ActionSource.User)))
        assertEquals(12, assertIs<Result.Applied>(reduce(initial, SetFormHits(12, ActionSource.User))).state.settings.formHits)
    }

    // Sparkles and the CPU readout start off (owner 2026-12-17); a change applies, the same value is NoChange.
    @Test
    fun SparklesAndCpuReadout_SetIgnoresSame_Defaults() {
        val initial = State.initial(ParameterCatalogue.rows)
        assertEquals(false, initial.settings.sparkles)
        assertEquals(false, initial.settings.cpuReadout)
        assertSame(Result.NoChange, reduce(initial, SetSparkles(on = false, ActionSource.User)))
        assertSame(Result.NoChange, reduce(initial, SetCpuReadout(on = false, ActionSource.User)))
        val sparkles = assertIs<Result.Applied>(reduce(initial, SetSparkles(on = true, ActionSource.User))).state
        assertEquals(true, sparkles.settings.sparkles)
        assertEquals(false, sparkles.settings.cpuReadout)
        val readout = assertIs<Result.Applied>(reduce(initial, SetCpuReadout(on = true, ActionSource.User))).state
        assertEquals(true, readout.settings.cpuReadout)
        assertSame(Result.NoChange, reduce(readout, SetCpuReadout(on = true, ActionSource.User)))
    }

    // The animation rate starts at 45 Hz (owner 2026-12-17, P18); a change applies, the same value is NoChange.
    @Test
    fun AnimationRate_SetIgnoresSame_DefaultFortyFive() {
        val initial = State.initial(ParameterCatalogue.rows)
        assertEquals(AnimationRate.Hz45, initial.settings.animationRate)
        assertSame(Result.NoChange, reduce(initial, SetAnimationRate(AnimationRate.Hz45, ActionSource.User)))
        val fast = assertIs<Result.Applied>(reduce(initial, SetAnimationRate(AnimationRate.Hz90, ActionSource.User))).state
        assertEquals(AnimationRate.Hz90, fast.settings.animationRate)
        assertSame(Result.NoChange, reduce(fast, SetAnimationRate(AnimationRate.Hz90, ActionSource.User)))
    }

    // The slide effect starts as the magic trail (owner 2026-12-17); a change applies, the same value is NoChange.
    @Test
    fun SlideEffect_SetIgnoresSame_DefaultMagicTrail() {
        val initial = State.initial(ParameterCatalogue.rows)
        assertEquals(SlideEffect.MagicTrail, initial.settings.slideEffect)
        assertSame(Result.NoChange, reduce(initial, SetSlideEffect(SlideEffect.MagicTrail, ActionSource.User)))
        val crosshair = assertIs<Result.Applied>(reduce(initial, SetSlideEffect(SlideEffect.Crosshair, ActionSource.User))).state
        assertEquals(SlideEffect.Crosshair, crosshair.settings.slideEffect)
        assertSame(Result.NoChange, reduce(crosshair, SetSlideEffect(SlideEffect.Crosshair, ActionSource.User)))
    }

    // The Stage starts on the moonlit cabin (owner 2026-12-21); another choice applies, the same value is NoChange,
    // and the default goes back.
    @Test
    fun StageBackground_DefaultMoonlitCabin_SetAppliesAndIgnoresSame() {
        val initial = State.initial(ParameterCatalogue.rows)
        assertEquals(StageBackground.MoonlitCabin, initial.settings.stageBackground)
        assertSame(Result.NoChange, reduce(initial, SetStageBackground(StageBackground.MoonlitCabin, ActionSource.User)))
        val village =
            assertIs<Result.Applied>(reduce(initial, SetStageBackground(StageBackground.PaintedVillage, ActionSource.User))).state
        assertEquals(StageBackground.PaintedVillage, village.settings.stageBackground)
        assertEquals(initial.settings.copy(stageBackground = StageBackground.PaintedVillage), village.settings)
        assertSame(Result.NoChange, reduce(village, SetStageBackground(StageBackground.PaintedVillage, ActionSource.User)))
        val back =
            assertIs<Result.Applied>(reduce(village, SetStageBackground(StageBackground.MoonlitCabin, ActionSource.User))).state
        assertEquals(initial.settings, back.settings)
    }

    // The snow starts with a flake per hit (owner 2026-12-24); another mode applies, the same value is NoChange.
    @Test
    fun SnowMode_DefaultEveryHit_SetAppliesAndIgnoresSame() {
        val initial = State.initial(ParameterCatalogue.rows)
        assertEquals(SnowMode.EveryHit, initial.settings.snowMode)
        assertSame(Result.NoChange, reduce(initial, SetSnowMode(SnowMode.EveryHit, ActionSource.User)))
        val background = assertIs<Result.Applied>(reduce(initial, SetSnowMode(SnowMode.HitsAndBackground, ActionSource.User))).state
        assertEquals(initial.settings.copy(snowMode = SnowMode.HitsAndBackground), background.settings)
        assertSame(Result.NoChange, reduce(background, SetSnowMode(SnowMode.HitsAndBackground, ActionSource.User)))
    }

    // The texts follow the phone until the player chooses (owner 2026-12-24); another language applies, the same value is NoChange.
    @Test
    fun Language_DefaultSystem_SetAppliesAndIgnoresSame() {
        val initial = State.initial(ParameterCatalogue.rows)
        assertEquals(AppLanguage.System, initial.settings.language)
        assertSame(Result.NoChange, reduce(initial, SetLanguage(AppLanguage.System, ActionSource.User)))
        val hungarian = assertIs<Result.Applied>(reduce(initial, SetLanguage(AppLanguage.Hungarian, ActionSource.User))).state
        assertEquals(initial.settings.copy(language = AppLanguage.Hungarian), hungarian.settings)
        assertSame(Result.NoChange, reduce(hungarian, SetLanguage(AppLanguage.Hungarian, ActionSource.User)))
    }

    // A load carries every phone setting, the festive ones too (the pad shape and its times were dropped before P13).
    @Test
    fun SettingsLoaded_CarriesThePadShapeItsTimesAndTheFestiveSwitches() {
        val initial = State.initial(ParameterCatalogue.rows)
        val stored =
            Settings(
                padShape = PadShapeMode.Pop,
                formInMs = 400,
                formOutMs = 900,
                sparkles = false,
                cpuReadout = true,
                animationRate = AnimationRate.Hz15,
                slideEffect = SlideEffect.Off,
            )
        val loaded = assertIs<Result.Applied>(reduce(initial, SettingsLoaded(stored, emptyMap()))).state
        assertEquals(stored, loaded.settings)
    }
}
