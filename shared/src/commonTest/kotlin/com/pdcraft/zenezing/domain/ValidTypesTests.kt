package com.pdcraft.zenezing.domain

import com.pdcraft.zenezing.domain.bank.BankId
import com.pdcraft.zenezing.domain.bank.FIRST_BANK
import com.pdcraft.zenezing.domain.catalogue.Effect
import com.pdcraft.zenezing.domain.catalogue.MacroStrengths
import com.pdcraft.zenezing.domain.demo.DemoLayout
import com.pdcraft.zenezing.domain.demo.DemoTake
import com.pdcraft.zenezing.domain.demo.DemoTakeTouch
import com.pdcraft.zenezing.domain.demo.FINGER_COUNT
import com.pdcraft.zenezing.domain.demo.MAX_TAKE_MS
import com.pdcraft.zenezing.domain.gesture.GestureMath
import com.pdcraft.zenezing.domain.gesture.GestureRelease
import com.pdcraft.zenezing.domain.gesture.GestureSlot
import com.pdcraft.zenezing.domain.gesture.GestureTarget
import com.pdcraft.zenezing.domain.gesture.Macro
import com.pdcraft.zenezing.domain.gesture.MacroPositions
import com.pdcraft.zenezing.domain.pitch.PitchState
import com.pdcraft.zenezing.domain.presets.PresetDocument
import com.pdcraft.zenezing.domain.presets.PresetId
import com.pdcraft.zenezing.domain.presets.PresetLibrary
import com.pdcraft.zenezing.domain.presets.PresetName
import com.pdcraft.zenezing.domain.settings.Settings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** No invalid value can be built, by the constructor or by `copy`; the ends of each range can. */
@Suppress("FunctionName")
class ValidTypesTests {
    private val space = GestureTarget.MacroTarget(Macro.Space)
    private val bend = GestureTarget.PitchBend(reverse = false)
    private val notFinite = listOf(Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY)

    private fun refused(what: Any, build: () -> Any?) {
        assertFailsWith<IllegalArgumentException>("$what") { build() }
    }

    private fun sound(id: String, pinned: Boolean = false) =
        PresetDocument(id = PresetId(id), name = PresetName.Factory, pinned = pinned, bank = FIRST_BANK)

    @Test
    fun GestureSlot_AmountWithinItsTargetsTop() {
        for ((target, top) in listOf(GestureTarget.Off to 100f, space to 100f, bend to 12f)) {
            val slot = GestureSlot(target, amount = top)
            assertEquals(0f, slot.copy(amount = 0f).amount)
            for (amount in notFinite + listOf(-0.5f, top + 0.5f)) {
                refused("$target $amount") { GestureSlot(target, amount) }
                refused("$target copy $amount") { slot.copy(amount = amount) }
            }
        }
        refused("a macro's percent as semitones") { GestureSlot(space, amount = 100f).copy(target = bend) }
    }

    @Test
    fun Glide_WithinItsRange() {
        for (ms in listOf(GestureMath.GLIDE_MIN_MS, GestureMath.GLIDE_MAX_MS)) assertEquals(ms, GestureRelease.Glide(ms).ms)
        for (ms in listOf(Int.MIN_VALUE, 0, 9, 601, Int.MAX_VALUE)) {
            refused(ms) { GestureRelease.Glide(ms) }
            refused("copy $ms") { GestureRelease.Glide(100).copy(ms = ms) }
        }
    }

    @Test
    fun MacroPositions_WithinZeroToOne() {
        for (macro in Macro.entries) {
            for (position in listOf(0f, 1f)) assertEquals(position, MacroPositions().with(macro, position).of(macro))
            for (position in notFinite + listOf(-0.01f, 1.01f)) refused("$macro $position") { MacroPositions().with(macro, position) }
        }
        refused("constructor") { MacroPositions(tone = 2f) }
    }

    @Test
    fun MacroStrengths_Finite() {
        for (percent in notFinite) refused(percent) { MacroStrengths.FULL.with(Effect.Delay, percent) }
        assertEquals(100f, MacroStrengths.FULL.with(Effect.Delay, 101f).percent(Effect.Delay))
    }

    @Test
    fun PresetLibrary_UniqueIds_PinsWithinTheLimit() {
        val pinned = List(PresetLibrary.MAX_PINNED_PRESETS) { sound("p$it", pinned = true) }
        val library = PresetLibrary(pinned[0].id, pinned + sound("own"))
        refused("a repeated id") { PresetLibrary(pinned[0].id, listOf(pinned[0], sound("a"), sound("a"))) }
        refused("copy with a repeated id") { library.copy(presets = library.presets + sound("own")) }
        refused("one pin too many") { library.copy(presets = library.presets + sound("more", pinned = true)) }
    }

    @Test
    fun PresetDocument_RowValuesFinite() {
        for (value in notFinite) {
            refused(value) { sound("a").copy(rows = mapOf("delay.mix" to 10f, "delay.time" to value)) }
        }
    }

    @Test
    fun TypedName_IsItsOwnClampedForm() {
        assertEquals("twelve chars", PresetName.Typed("twelve chars").text)
        for (text in listOf("", " ", " a", "a ", "thirteen char")) {
            refused("'$text'") { PresetName.Typed(text) }
            refused("copy '$text'") { PresetName.Typed("a").copy(text = text) }
        }
    }

    @Test
    fun NumberedName_FromOne() {
        assertEquals(1, PresetName.Default(1).number)
        for (number in listOf(Int.MIN_VALUE, 0)) refused(number) { PresetName.Default(1).copy(number = number) }
    }

    @Test
    fun Ids_NotBlank() {
        for (id in listOf("", " ", "\n")) {
            refused("bank '$id'") { BankId(id) }
            refused("Sound '$id'") { PresetId(id) }
        }
    }

    @Test
    fun Pitch_WithinItsRanges() {
        assertEquals(PitchState(6, 1, 50), PitchState().copy(transpose = 6, octave = 1, fineTuneCents = 50))
        for (sign in listOf(-1, 1)) {
            refused("transpose") { PitchState().copy(transpose = 7 * sign) }
            refused("octave") { PitchState().copy(octave = 2 * sign) }
            refused("fine tune") { PitchState().copy(fineTuneCents = 51 * sign) }
        }
    }

    @Test
    fun Settings_WithinTheirRanges() {
        val settings = Settings()
        for (velocity in listOf(0, 128)) {
            refused("min $velocity") { settings.copy(minVelocity = velocity) }
            refused("max $velocity") { settings.copy(maxVelocity = velocity) }
            refused("medium $velocity") { settings.copy(mediumFrom = velocity) }
            refused("loud $velocity") { settings.copy(loudFrom = velocity) }
        }
        refused("min over max") { settings.copy(minVelocity = 101, maxVelocity = 100) }
        refused("loud not above medium") { settings.copy(mediumFrom = 60, loudFrom = 60) }
        for (value in listOf(-1, Int.MAX_VALUE)) {
            refused("form in $value") { settings.copy(formInMs = value) }
            refused("form out $value") { settings.copy(formOutMs = value) }
            refused("form hits $value") { settings.copy(formHits = value) }
        }
    }

    @Test
    fun DemoTake_WithinItsLimits() {
        val touch = DemoTakeTouch(downMs = 0, finger = 0, pad = 0, xFraction = 0f, yFraction = 1f, holdMs = 1, moves = emptyList())
        assertEquals(1, DemoTake(listOf(touch)).touches.size)
        refused("finger") { DemoTake(listOf(touch.copy(finger = FINGER_COUNT))) }
        refused("pad") { DemoTake(listOf(touch.copy(pad = 9))) }
        refused("place") { DemoTake(listOf(touch.copy(xFraction = Float.NaN))) }
        refused("hold") { DemoTake(listOf(touch.copy(holdMs = 0))) }
        refused("lift after the limit") { DemoTake(listOf(touch.copy(downMs = MAX_TAKE_MS))) }
        refused("finger down twice") { DemoTake(listOf(touch, touch)) }
    }

    @Test
    fun DemoLayout_NinePadPlaces() {
        refused("pads") { DemoLayout(padLeftPx = listOf(0f), padTopPx = listOf(0f), padWidthPx = 1f, padHeightPx = 1f, pxPerDp = 1f) }
    }
}
