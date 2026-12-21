package com.pdcraft.zenezing.services.state.impl

import com.pdcraft.zenezing.domain.catalogue.CUTOFF_SWEEP_TOP_HZ
import com.pdcraft.zenezing.domain.catalogue.Effect
import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.catalogue.ParameterId
import com.pdcraft.zenezing.domain.gesture.GestureDirection
import com.pdcraft.zenezing.domain.gesture.GestureMath.SPAN_DP
import com.pdcraft.zenezing.domain.gesture.GestureMath.ZONE_DP
import com.pdcraft.zenezing.domain.gesture.GestureRelease
import com.pdcraft.zenezing.domain.gesture.GestureSlot
import com.pdcraft.zenezing.domain.gesture.GestureSlots
import com.pdcraft.zenezing.domain.gesture.GestureSpan
import com.pdcraft.zenezing.domain.gesture.GestureTarget
import com.pdcraft.zenezing.domain.gesture.Macro
import com.pdcraft.zenezing.domain.gesture.MacroPositions
import com.pdcraft.zenezing.domain.json.Json
import com.pdcraft.zenezing.domain.presets.FactoryPresets
import com.pdcraft.zenezing.domain.presets.PresetCodec
import com.pdcraft.zenezing.domain.presets.PresetDecodeResult
import com.pdcraft.zenezing.services.state.api.Action
import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.GestureEnded
import com.pdcraft.zenezing.services.state.api.GestureMoved
import com.pdcraft.zenezing.services.state.api.GestureStarted
import com.pdcraft.zenezing.services.state.api.GestureState
import com.pdcraft.zenezing.services.state.api.GestureTick
import com.pdcraft.zenezing.services.state.api.Lane
import com.pdcraft.zenezing.services.state.api.PresetsLoaded
import com.pdcraft.zenezing.services.state.api.SelectPreset
import com.pdcraft.zenezing.services.state.api.SetGestureSlot
import com.pdcraft.zenezing.services.state.api.SetGestureSpan
import com.pdcraft.zenezing.services.state.api.SetMacro
import com.pdcraft.zenezing.services.state.api.SetParameter
import com.pdcraft.zenezing.services.state.api.State
import com.pdcraft.zenezing.services.state.api.bendSemitones
import com.pdcraft.zenezing.services.state.api.captureActivePreset
import com.pdcraft.zenezing.services.state.api.isPushed
import com.pdcraft.zenezing.services.state.api.macroLevel
import com.pdcraft.zenezing.services.state.api.output
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

@Suppress("FunctionName")
class GestureStateTests {
    private val rows = ParameterCatalogue.rows
    private val user = ActionSource.User
    private val full = ZONE_DP + GestureSpan.DEFAULT.spanDp
    private val half = ZONE_DP + GestureSpan.DEFAULT.spanDp / 2f

    private fun id(key: String): ParameterId = ParameterCatalogue.find(rows, key)!!

    private fun applied(state: State, action: Action): State = assertIs<Result.Applied>(reduce(state, action)).state

    private fun State.then(vararg actions: Action): State = actions.fold(this) { s, a -> applied(s, a) }

    private fun library(text: String) = assertIs<PresetDecodeResult.Valid>(PresetCodec.decodeLibrary(text, rows)).library

    // A Sound saved by a newer build: its gestures and macros blocks are version 2.
    private val otherVersionJson =
        """{"schemaVersion":1,"activeId":"p","presets":[{"id":"p","nameKind":"default","nameNumber":1,"bank":"b",""" +
            """"gestures":{"version":2,"up":{"target":"space","curve":"s"}},"macros":{"version":2,"space":0.5}}]}"""
    private val otherGestures =
        Json.Obj(mapOf("version" to Json.Num(2.0), "up" to Json.Obj(mapOf("target" to Json.Str("space"), "curve" to Json.Str("s")))))
    private val otherMacros = Json.Obj(mapOf("version" to Json.Num(2.0), "space" to Json.Num(0.5)))

    private fun factory(): State =
        applied(State.initial(rows), PresetsLoaded(FactoryPresets.defaultLibrary(), FactoryPresets.defaultLibrary()))

    private fun withSlot(state: State, direction: GestureDirection, slot: GestureSlot): State =
        applied(state, SetGestureSlot(direction, slot, user))

    // Finger 1 down at (100, 100) dp.
    private fun State.down(pointer: Long = 1L): State = applied(this, GestureStarted(pointer, 100f, 100f, user))

    private fun State.move(dx: Float, dy: Float, pointer: Long = 1L): State =
        applied(this, GestureMoved(pointer, 100f + dx, 100f - dy, user))

    @Test
    fun Moves_SetSignedLanes_XRightYUp() {
        val s = factory().down().move(dx = full, dy = 0f)
        assertEquals(1f, s.gesture.x)
        assertEquals(0f, s.gesture.y)
        val t = s.move(dx = 0f, dy = -half)
        assertEquals(0f, t.gesture.x)
        assertEquals(-0.5f, t.gesture.y, 1e-6f)
    }

    @Test
    fun Moves_DefaultMedium_EachGestureLengthScalesTheSpan() {
        val oneSpan = ZONE_DP + SPAN_DP
        assertEquals(GestureSpan.Medium, factory().settings.gestureSpan)
        assertEquals(1f / 1.5f, factory().down().move(dx = oneSpan, dy = 0f).gesture.x, 1e-6f)
        val short = factory().then(SetGestureSpan(GestureSpan.Short, user)).down().move(dx = oneSpan, dy = 0f)
        assertEquals(1f, short.gesture.x, 1e-6f)
        val extraLong = factory().then(SetGestureSpan(GestureSpan.ExtraLong, user)).down().move(dx = oneSpan, dy = 0f)
        assertEquals(0.4f, extraLong.gesture.x, 1e-6f)
        assertEquals(1f, extraLong.move(dx = ZONE_DP + SPAN_DP * 2.5f, dy = 0f).gesture.x, 1e-6f)
    }

    @Test
    fun Move_InsideTheZone_IsNoChange() {
        val s = factory().down()
        assertSame(Result.NoChange, reduce(s, GestureMoved(1L, 100f + ZONE_DP / 2f, 100f, user)))
    }

    @Test
    fun SecondFinger_PlaysButChangesNoLane() {
        val s = factory().down(pointer = 1L).move(dx = half, dy = 0f)
        // Finger 2 hits another pad and the same pad: no new gesture, its moves are ignored.
        assertSame(Result.NoChange, reduce(s, GestureStarted(2L, 300f, 300f, user)))
        assertSame(Result.NoChange, reduce(s, GestureStarted(2L, 100f, 100f, user)))
        assertSame(Result.NoChange, reduce(s, GestureMoved(2L, 400f, 0f, user)))
        assertSame(Result.NoChange, reduce(s, GestureEnded(2L, user)))
        assertEquals(0.5f, s.gesture.x, 1e-6f)
        assertEquals(1L, assertIs<GestureState.Touching>(s.gesture).finger.pointerId)
    }

    @Test
    fun Release_HoldKeeps_OffReturnsAtOnce() {
        val held = factory().down().move(dx = full, dy = 0f).then(GestureEnded(1L, user))
        assertEquals(Lane.Held(1f), assertIs<GestureState.Released>(held.gesture).laneX)
        assertIs<GestureState.Released>(held.gesture)
        val right = GestureSlot(GestureTarget.MacroTarget(Macro.Tone), release = GestureRelease.Off)
        val off = withSlot(factory(), GestureDirection.Right, right).down().move(dx = full, dy = 0f).then(GestureEnded(1L, user))
        assertEquals(0f, off.gesture.x)
        assertEquals(output(factory(), id("filter.cutoff")), output(off, id("filter.cutoff")))
    }

    @Test
    fun Release_GlideStartsOnItsFirstFrame_LinearToZero() {
        val right = GestureSlot(GestureTarget.MacroTarget(Macro.Tone), release = GestureRelease.Glide(100))
        val ended = withSlot(factory(), GestureDirection.Right, right).down().move(dx = full, dy = 0f).then(GestureEnded(1L, user))
        assertTrue(ended.gesture.isGliding)
        val first = applied(ended, GestureTick(1_000_000_000L, user))
        assertEquals(1f, first.gesture.x)
        val mid = applied(first, GestureTick(1_050_000_000L, user))
        assertEquals(0.5f, mid.gesture.x, 1e-6f)
        val end = applied(mid, GestureTick(1_100_000_000L, user))
        assertEquals(0f, end.gesture.x)
        assertSame(Result.NoChange, reduce(end, GestureTick(1_200_000_000L, user)))
    }

    @Test
    fun Tick_WhileTouching_IsNoChange() {
        val s = factory().down().move(dx = full, dy = 0f)
        assertSame(Result.NoChange, reduce(s, GestureTick(1_000_000_000L, user)))
    }

    @Test
    fun NextHit_ClearsHeldValues_AndBecomesTheGestureFinger() {
        val held = factory().down().move(dx = full, dy = full).then(GestureEnded(1L, user))
        val next = held.down(pointer = 7L)
        assertEquals(0f, next.gesture.x)
        assertEquals(0f, next.gesture.y)
        assertEquals(7L, assertIs<GestureState.Touching>(next.gesture).finger.pointerId)
    }

    @Test
    fun Cancel_WithASecondFingerDown_ThenMovesOfThatFingerAreIgnored() {
        val s = factory().down(pointer = 1L).move(dx = half, dy = 0f)
        assertSame(Result.NoChange, reduce(s, GestureStarted(2L, 200f, 200f, user)))
        val cancelled = applied(s, GestureEnded(1L, user))
        assertSame(Result.NoChange, reduce(cancelled, GestureMoved(1L, 400f, 100f, user)))
        // No other finger takes over.
        assertSame(Result.NoChange, reduce(cancelled, GestureMoved(2L, 400f, 100f, user)))
    }

    @Test
    fun StopWhileSliding_EndsTheGesture_NoLaneMovesWithoutAFinger() {
        val stopped = factory().down().move(dx = half, dy = 0f).then(GestureEnded(null, user))
        assertIs<GestureState.Released>(stopped.gesture)
        assertSame(Result.NoChange, reduce(stopped, GestureMoved(1L, 300f, 100f, user)))
        assertSame(Result.NoChange, reduce(stopped, GestureEnded(null, user)))
    }

    @Test
    fun PresetAppliedWithAFingerDown_GetsNoLaneWriteFromTheOldDrag() {
        val sliding = factory().down().move(dx = full, dy = 0f)
        val switched = applied(sliding, SelectPreset(FactoryPresets.ID_CELLO, user))
        assertIs<GestureState.Released>(switched.gesture)
        assertEquals(0f, switched.gesture.x)
        assertSame(Result.NoChange, reduce(switched, GestureMoved(1L, 400f, 100f, user)))
    }

    @Test
    fun MacroPush_OnEachTarget_BaseNeverChanges() {
        val base = factory()
        val expected =
            mapOf(
                "reverb.mix" to 100f, "delay.mix" to 100f, "shimmer.amount" to 100f, "chorus.mix" to 100f, "chorus.depth" to 100f,
                "distortion.drive" to 100f, "lofi.wobble" to 100f, "filter.cutoff" to 400f,
            )
        for (macro in Macro.entries) {
            val pushed = applied(base, SetMacro(macro, 1f, user))
            assertEquals(1f, macroLevel(pushed, macro))
            for ((key, top) in expected) {
                val row = rows[id(key).index]
                val value = output(pushed, id(key))
                val unpushed = if (row.openedBy == Effect.Shimmer && macro == Macro.Magic) row.firstOn!! else base.base(id(key))
                if (row.macro?.macro == macro) assertEquals(top, value, 1f, key) else assertEquals(unpushed, value, key)
                assertEquals(base.base(id(key)), pushed.base(id(key)), key)
            }
        }
    }

    @Test
    fun Slide_MovesTheMacroFromItsSavedPosition_Clamped() {
        // Factory: Up drives Space. Saved at 0.3, half travel adds 0.5.
        val s = applied(factory(), SetMacro(Macro.Space, 0.3f, user)).down().move(dx = 0f, dy = half)
        assertEquals(0.8f, macroLevel(s, Macro.Space), 1e-6f)
        assertEquals(80f, output(s, id("reverb.mix")), 1e-3f)
        assertEquals(1f, macroLevel(s.move(dx = 0f, dy = full), Macro.Space))
    }

    @Test
    fun TwoSlotsOnOneMacro_TheLargerPushWins() {
        val space = GestureTarget.MacroTarget(Macro.Space)
        val right = withSlot(factory(), GestureDirection.Right, GestureSlot(space, 50f))
        val s = withSlot(right, GestureDirection.Up, GestureSlot(space, 80f))
        // A clear diagonal: both axes past their widened dead width.
        val diagonal = s.down().move(dx = 100f, dy = 90f)
        val x = diagonal.gesture.x
        val y = diagonal.gesture.y
        assertTrue(x > 0f && y > 0f)
        assertEquals(maxOf(x * 0.5f, y * 0.8f), macroLevel(diagonal, Macro.Space), 1e-6f)
    }

    @Test
    fun PitchBend_NormalBendsUp_ReverseDown_InSemitones() {
        val up = GestureSlot(GestureTarget.PitchBend(reverse = false), amount = 12f)
        val down = GestureSlot(GestureTarget.PitchBend(reverse = true), amount = 7f)
        val s = withSlot(withSlot(factory(), GestureDirection.Up, up), GestureDirection.Left, down)
        assertEquals(12f, bendSemitones(s.down().move(dx = 0f, dy = full)))
        assertEquals(-3.5f, bendSemitones(s.down().move(dx = -half, dy = 0f)), 1e-5f)
        assertEquals(0f, bendSemitones(s.down().move(dx = full, dy = 0f)))
    }

    @Test
    fun EffectOff_CountsAsOnWhilePushed_OffAgainAtZero() {
        val gate = id("distortion.mix")
        // Distortion off by its gate (Mix 0), Drive 0: the Crunch macro still sounds while it pushes.
        val off = factory().then(SetParameter(gate, 0f, user))
        assertFalse(isPushed(off, Effect.Distortion))
        assertEquals(0f, output(off, gate))
        val pushed = off.down().move(dx = -full, dy = 0f)
        assertTrue(isPushed(pushed, Effect.Distortion))
        assertEquals(rows[gate.index].firstOn!!, output(pushed, gate))
        assertTrue(output(pushed, id("distortion.drive")) > 0f)
        assertEquals(0f, pushed.base(gate))
        val released = withSlot(pushed, GestureDirection.Left, pushed.gestureSlots.left.copy(release = GestureRelease.Off))
            .then(GestureEnded(1L, user))
        assertEquals(0f, output(released, gate))
    }

    @Test
    fun MagicSlide_OpensAnOffReverb_ForItsShimmer() {
        val mix = id("reverb.mix")
        val off = factory()
        assertEquals(rows[mix.index].neutral, off.base(mix))
        val pushed = off.down().move(dx = 0f, dy = -full)
        assertTrue(isPushed(pushed, Effect.Shimmer))
        assertEquals(rows[mix.index].firstOn!!, output(pushed, mix))
        assertEquals(rows[mix.index].neutral, pushed.base(mix))
        val on = factory().then(SetParameter(mix, 50f, user))
        assertEquals(50f, output(on.down().move(dx = 0f, dy = -full), mix))
    }

    @Test
    fun TargetChange_WhileTouching_ZeroesTheAxisAndKeepsTheFinger() {
        val s = factory().down().move(dx = full, dy = 0f)
        val changed = withSlot(s, GestureDirection.Right, GestureSlot(GestureTarget.PitchBend(reverse = false), amount = 100f))
        assertEquals(0f, changed.gesture.x)
        assertEquals(1L, assertIs<GestureState.Touching>(changed.gesture).finger.pointerId)
    }

    @Test
    fun TargetChange_ClearsTheHeldValue_AmountResetsByKind() {
        val held = factory().down().move(dx = full, dy = 0f).then(GestureEnded(1L, user))
        val changed = withSlot(held, GestureDirection.Right, GestureSlot(GestureTarget.PitchBend(reverse = false), amount = 100f))
        assertEquals(0f, changed.gesture.x)
        assertEquals(12f, changed.gestureSlots.right.amount)
        val none = withSlot(held, GestureDirection.Right, GestureSlot(GestureTarget.Off))
        assertEquals(0f, none.gesture.x)
        assertTrue(none.presets.dirtyRevision > held.presets.dirtyRevision)
    }

    @Test
    fun SetMacro_ClampsAndRejectsNaN() {
        assertEquals(1f, applied(factory(), SetMacro(Macro.Tone, 3f, user)).macros.tone)
        assertSame(Result.Rejected, reduce(factory(), SetMacro(Macro.Tone, Float.NaN, user)))
        assertSame(Result.NoChange, reduce(factory(), SetMacro(Macro.Tone, 0f, user)))
    }

    @Test
    fun Preset_RoundTripsDirectionsAndMacroPositions() {
        val slots =
            GestureSlots(
                up = GestureSlot(GestureTarget.PitchBend(reverse = true), 5f, GestureRelease.Glide(120)),
                down = GestureSlot(GestureTarget.MacroTarget(Macro.Crunch), 40f, GestureRelease.Off),
                right = GestureSlot(GestureTarget.MacroTarget(Macro.Space), 100f, GestureRelease.Hold),
            )
        val macros = MacroPositions(space = 0.25f, magic = 0.5f, crunch = 0f, tone = 1f)
        var s = factory()
        for (direction in GestureDirection.entries) s = withSlot(s, direction, slots.of(direction))
        for (macro in Macro.entries) if (macros.of(macro) != 0f) s = applied(s, SetMacro(macro, macros.of(macro), user))
        val library = captureActivePreset(s)!!
        val decoded = assertIs<PresetDecodeResult.Valid>(PresetCodec.decodeLibrary(PresetCodec.encodeLibrary(library), rows)).library
        assertEquals(slots, decoded.activePreset().gestures)
        assertEquals(macros, decoded.activePreset().macros)
        assertEquals(library, decoded)
    }

    @Test
    fun PresetSavedDuringASlide_HoldsTheBaseAndNoLaneValue() {
        val sliding = factory().down().move(dx = 0f, dy = full)
        val doc = captureActivePreset(sliding)!!.activePreset()
        assertEquals(0f, doc.rows.getValue("reverb.mix"))
        assertEquals(0f, doc.macros.space)
        assertEquals(GestureSlots.FACTORY, doc.gestures)
    }

    @Test
    fun PresetWithoutGestureBlock_OrUnknownVersion_LoadsAllOff() {
        fun decode(gestures: String): GestureSlots {
            val json =
                """{"schemaVersion":1,"activeId":"p","presets":[{"id":"p","nameKind":"default","nameNumber":1,"bank":"b"$gestures}]}"""
            return assertIs<PresetDecodeResult.Valid>(PresetCodec.decodeLibrary(json, rows)).library.activePreset().gestures
        }
        assertEquals(GestureSlots.OFF, decode(""))
        assertEquals(GestureSlots.OFF, decode(""","gestures":{"version":2,"up":{"target":"space"}}"""))
        assertEquals(GestureTarget.MacroTarget(Macro.Space), decode(""","gestures":{"version":1,"up":{"target":"space"}}""").up.target)
    }

    @Test
    fun OtherVersionBlocks_SurviveASave_UntilADirectionIsSet() {
        val loaded = applied(State.initial(rows), PresetsLoaded(library(otherVersionJson), FactoryPresets.defaultLibrary()))
        val savedText = PresetCodec.encodeLibrary(captureActivePreset(loaded)!!)
        assertTrue(""""curve":"s"""" in savedText)
        val saved = library(savedText).activePreset()
        assertEquals(otherGestures, saved.unknownFields["gestures"])
        assertEquals(otherMacros, saved.unknownFields["macros"])
        assertEquals(GestureSlots.OFF, saved.gestures)

        val edited = withSlot(loaded, GestureDirection.Up, GestureSlot(GestureTarget.MacroTarget(Macro.Magic), 100f))
        val resaved = library(PresetCodec.encodeLibrary(captureActivePreset(edited)!!)).activePreset()
        assertEquals(GestureTarget.MacroTarget(Macro.Magic), resaved.gestures.up.target)
        assertNull(resaved.unknownFields["gestures"])
        assertEquals(otherMacros, resaved.unknownFields["macros"])
    }

    @Test
    fun OtherVersionBlocks_StayGone_AfterTheSoundSetsAndClearsItsOwn() {
        val cleared =
            applied(State.initial(rows), PresetsLoaded(library(otherVersionJson), FactoryPresets.defaultLibrary())).then(
                SetGestureSlot(GestureDirection.Up, GestureSlot(GestureTarget.MacroTarget(Macro.Magic), 100f), user),
                SetGestureSlot(GestureDirection.Up, GestureSlot(), user),
                SetMacro(Macro.Space, 0.25f, user),
                SetMacro(Macro.Space, 0f, user),
            )
        assertEquals(GestureSlots.OFF, cleared.gestureSlots)
        assertEquals(MacroPositions(), cleared.macros)
        val resaved = library(PresetCodec.encodeLibrary(captureActivePreset(cleared)!!)).activePreset()
        assertNull(resaved.unknownFields["gestures"])
        assertNull(resaved.unknownFields["macros"])
    }

    @Test
    fun FactorySounds_PutTheFourMacrosOnTheFourDirections() {
        val s = factory()
        assertEquals(GestureSlots.FACTORY, s.gestureSlots)
        assertEquals(GestureTarget.MacroTarget(Macro.Space), s.gestureSlots.up.target)
        assertEquals(GestureTarget.MacroTarget(Macro.Tone), s.gestureSlots.right.target)
    }

    @Test
    fun ToneSlide_LowersTheCutoffFromTheSweepTop() {
        val s = factory().down().move(dx = full, dy = 0f)
        assertEquals(400f, output(s, id("filter.cutoff")), 1f)
        val small = factory().down().move(dx = ZONE_DP + 1e-3f, dy = 0f)
        assertEquals(CUTOFF_SWEEP_TOP_HZ, output(small, id("filter.cutoff")), 1f)
    }

    @Test
    fun Store_AMoveRaisesOnlyTheRowsItMoves_ABendRaisesPitch() {
        val store = testStore(rows)
        val recorder = Recorder()
        store.subscribe(recorder)
        store.dispatch(PresetsLoaded(FactoryPresets.defaultLibrary(), FactoryPresets.defaultLibrary()))
        store.flush()
        recorder.ids.clear()
        store.dispatch(GestureStarted(1L, 100f, 100f, user))
        store.dispatch(GestureMoved(1L, 100f, 100f - half, user))
        assertTrue(store.isAudioDirty)
        store.flush()
        assertEquals(setOf(id("reverb.mix").index, id("delay.mix").index), recorder.ids.toSet())
        store.dispatch(SetGestureSlot(GestureDirection.Up, GestureSlot(GestureTarget.PitchBend(reverse = false), 2f), user))
        store.flush()
        assertFalse(store.isAudioDirty)
        store.dispatch(GestureMoved(1L, 100f, 100f - full, user))
        assertTrue(store.isAudioDirty)
    }
}
