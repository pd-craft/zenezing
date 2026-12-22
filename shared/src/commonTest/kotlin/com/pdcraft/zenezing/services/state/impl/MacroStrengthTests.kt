package com.pdcraft.zenezing.services.state.impl

import com.pdcraft.zenezing.domain.catalogue.Effect
import com.pdcraft.zenezing.domain.catalogue.MacroStrengths
import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.catalogue.ParameterId
import com.pdcraft.zenezing.domain.gesture.GestureMath.ZONE_DP
import com.pdcraft.zenezing.domain.gesture.GestureSpan
import com.pdcraft.zenezing.domain.presets.FactoryPresets
import com.pdcraft.zenezing.domain.presets.libraryOf
import com.pdcraft.zenezing.domain.presets.savedSounds
import com.pdcraft.zenezing.domain.presets.soundWith
import com.pdcraft.zenezing.domain.presets.soundsText
import com.pdcraft.zenezing.services.state.api.Action
import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.GestureMoved
import com.pdcraft.zenezing.services.state.api.GestureStarted
import com.pdcraft.zenezing.services.state.api.PresetsLoaded
import com.pdcraft.zenezing.services.state.api.SetMacroStrength
import com.pdcraft.zenezing.services.state.api.State
import com.pdcraft.zenezing.services.state.api.captureActivePreset
import com.pdcraft.zenezing.services.state.api.output
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.test.assertTrue

@Suppress("FunctionName")
class MacroStrengthTests {
    private val rows = ParameterCatalogue.rows
    private val user = ActionSource.User
    private val full = ZONE_DP + GestureSpan.DEFAULT.spanDp

    private fun id(key: String): ParameterId = ParameterCatalogue.find(rows, key)!!

    private fun applied(state: State, action: Action): State = assertIs<Result.Applied>(reduce(state, action)).state

    private fun factory(): State =
        applied(State.initial(rows), PresetsLoaded(FactoryPresets.defaultLibrary(), FactoryPresets.defaultLibrary()))

    // Factory: Up drives Space (Delay and Reverb Mix, both at base 0).
    private fun State.slideUp(): State =
        applied(applied(this, GestureStarted(1L, 100f, 100f, user)), GestureMoved(1L, 100f, 100f - full, user))

    @Test
    fun SetMacroStrength_Clamps_SameIsNoChange_NaNRejected_MarksTheSoundDirty() {
        val s = factory()
        assertEquals(MacroStrengths.FULL, s.macroStrengths)
        val half = applied(s, SetMacroStrength(Effect.Delay, 50f, user))
        assertEquals(50f, half.macroStrengths.percent(Effect.Delay))
        assertEquals(100f, half.macroStrengths.percent(Effect.Reverb))
        assertTrue(half.presets.dirtyRevision > s.presets.dirtyRevision)
        assertEquals(0f, applied(s, SetMacroStrength(Effect.Delay, -20f, user)).macroStrengths.percent(Effect.Delay))
        assertSame(Result.NoChange, reduce(s, SetMacroStrength(Effect.Delay, 250f, user)))
        assertSame(Result.NoChange, reduce(half, SetMacroStrength(Effect.Delay, 50f, user)))
        assertSame(Result.Rejected, reduce(s, SetMacroStrength(Effect.Delay, Float.NaN, user)))
    }

    @Test
    fun Slide_AtHalfStrength_MovesHalfTheTravel_OtherEffectsWhole() {
        val s = applied(factory(), SetMacroStrength(Effect.Delay, 50f, user)).slideUp()
        assertEquals(50f, output(s, id("delay.mix")), 1e-3f)
        assertEquals(100f, output(s, id("reverb.mix")), 1e-3f)
        assertEquals(0f, s.base(id("delay.mix")))
    }

    @Test
    fun Codec_RoundTrip_WritesEveryEffect() {
        val s = applied(applied(factory(), SetMacroStrength(Effect.Delay, 25f, user)), SetMacroStrength(Effect.Filter, 0f, user))
        val sound = captureActivePreset(s)!!.activePreset()
        val text = soundsText(sound)
        assertTrue(""""filter":0,"input_eq":100,"lofi":100,"distortion":100,"delay":25,""" in text, text)
        assertEquals(sound, savedSounds(text).presets.single())
    }

    @Test
    fun Codec_MissingBlockOrEffect_ReadsFull_OutOfRangeClamped() {
        assertEquals(MacroStrengths.FULL, soundWith("").macroStrengths)
        val read = soundWith(""","macroStrengths":{"delay":40,"reverb":300,"chorus":"x"}""").macroStrengths
        assertEquals(40f, read.percent(Effect.Delay))
        assertEquals(100f, read.percent(Effect.Reverb))
        assertEquals(100f, read.percent(Effect.Chorus))
        assertEquals(100f, read.percent(Effect.Shimmer))
    }

    @Test
    fun PresetApply_SetsTheSoundsStrengths_APresetWithoutTheBlockClearsThem() {
        val set = applied(factory(), SetMacroStrength(Effect.Reverb, 30f, user))
        val saved = savedSounds(soundsText(captureActivePreset(set)!!.activePreset())).presets.single()
        val reloaded = applied(State.initial(rows), PresetsLoaded(libraryOf(saved), FactoryPresets.defaultLibrary()))
        assertEquals(30f, reloaded.macroStrengths.percent(Effect.Reverb))
        val cleared = applied(reloaded, PresetsLoaded(libraryOf(soundWith("")), FactoryPresets.defaultLibrary()))
        assertEquals(MacroStrengths.FULL, cleared.macroStrengths)
    }

    @Test
    fun Store_AStrengthChangeRaisesOnlyItsEffectsMovedRows() {
        val store = testStore(rows)
        val recorder = Recorder()
        store.subscribe(recorder)
        store.dispatch(PresetsLoaded(FactoryPresets.defaultLibrary(), FactoryPresets.defaultLibrary()))
        store.dispatch(GestureStarted(1L, 100f, 100f, user))
        store.dispatch(GestureMoved(1L, 100f, 100f - full / 2f, user))
        store.flush()
        recorder.ids.clear()
        store.dispatch(SetMacroStrength(Effect.Delay, 50f, user))
        store.flush()
        assertEquals(listOf(id("delay.mix").index), recorder.ids)
        recorder.ids.clear()
        // No slide on the Filter's macro: its strength moves nothing.
        store.dispatch(SetMacroStrength(Effect.Filter, 10f, user))
        store.flush()
        assertEquals(emptyList(), recorder.ids)
    }
}
