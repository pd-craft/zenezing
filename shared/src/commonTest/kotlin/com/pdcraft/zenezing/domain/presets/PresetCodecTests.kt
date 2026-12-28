package com.pdcraft.zenezing.domain.presets

import com.pdcraft.zenezing.domain.bank.BankId
import com.pdcraft.zenezing.domain.catalogue.FxCardId
import com.pdcraft.zenezing.domain.catalogue.MacroStrengths
import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.gesture.GestureRelease
import com.pdcraft.zenezing.domain.gesture.GestureSlot
import com.pdcraft.zenezing.domain.gesture.GestureSlots
import com.pdcraft.zenezing.domain.gesture.GestureTarget
import com.pdcraft.zenezing.domain.gesture.Macro
import com.pdcraft.zenezing.domain.gesture.MacroPositions
import com.pdcraft.zenezing.domain.json.JsonProblem
import com.pdcraft.zenezing.domain.json.SavedValue
import com.pdcraft.zenezing.domain.json.writeJson
import com.pdcraft.zenezing.domain.pitch.PitchMath
import com.pdcraft.zenezing.domain.pitch.PitchState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@Suppress("FunctionName")
class PresetCodecTests {
    private val plain = PresetDocument(id = PresetId("p"), name = PresetName.Factory, pinned = false, bank = BankId("b"))

    @Test
    fun RoundTrip_KnownFieldsAndNames_NoDisplayTextInFile() {
        val byBank =
            plain.copy(
                pinned = true,
                rows = mapOf("delay.mix" to 42f, "reverb.decay" to 4.5f),
                visibleFxTabs = setOf(FxCardId.Delay, FxCardId.Reverb, FxCardId.Output),
                pitch = PitchState(transpose = -3, octave = 1, fineTuneCents = 17),
            )
        val numbered = plain.copy(id = PresetId("p2"), name = PresetName.Default(2), rows = mapOf("chorus.mix" to 55f))
        val typed = plain.copy(id = PresetId("p3"), name = PresetName.Typed("Warm Space"), rows = mapOf("master.volume" to -6.5f))

        val text = soundsText(byBank, numbered, typed)

        // Names by bank or number are no text in the file.
        assertFalse("Preset 2" in text)
        assertTrue(""""nameNumber":2""" in text)
        assertTrue(""""nameText":"Warm Space"""" in text)
        assertEquals(1, Regex(""""nameText"""").findAll(text).count())
        assertEquals(listOf(byBank, numbered, typed), savedSounds(text).presets)
    }

    // An option added or moved in the enum must not change a saved Sound, so the file never holds an index.
    @Test
    fun ChoiceRows_SavedByWireKey_UnknownKeyOrIndexSkipped() {
        val text = soundsText(plain.copy(rows = mapOf("delay.mode" to 1f, "input.damping_curve" to 2f)))
        assertTrue(""""delay.mode":"ping_pong"""" in text)
        assertTrue(""""input.damping_curve":"hold_two_thirds"""" in text)
        assertEquals(mapOf("delay.mode" to 1f, "input.damping_curve" to 2f), savedSounds(text).presets.single().rows)
        assertEquals(emptyMap(), soundWith(""","rows":{"delay.mode":"echo","input.damping_curve":2}""").rows)
    }

    @Test
    fun RoundTrip_EveryLegalPitchValue_Unchanged() {
        var count = 0
        for (transpose in PitchMath.MIN_TRANSPOSE..PitchMath.MAX_TRANSPOSE) {
            for (octave in PitchMath.MIN_OCTAVE..PitchMath.MAX_OCTAVE) {
                for (cents in PitchMath.MIN_FINE_TUNE_CENTS..PitchMath.MAX_FINE_TUNE_CENTS) {
                    val pitch = PitchState(transpose = transpose, octave = octave, fineTuneCents = cents)
                    assertEquals(pitch, savedSounds(soundsText(plain.copy(pitch = pitch))).presets.single().pitch)
                    count++
                }
            }
        }
        assertEquals(13 * 3 * 101, count)
    }

    @Test
    fun VisibleTabs_HeadItemKeysRoundTrip() {
        val tabs = setOf(FxCardId.Instrument, FxCardId.Shape, FxCardId.Gestures, FxCardId.Input)
        val text = soundsText(plain.copy(visibleFxTabs = tabs))
        assertTrue(""""visibleFxTabs":["instrument","shape","gestures","input"]""" in text)
        assertEquals(tabs, savedSounds(text).presets.single().visibleFxTabs)
    }

    @Test
    fun UnknownKeysAndWrongTypes_Skipped_TheRestKept() {
        val read =
            soundWith(
                ""","future":{"tag":"ambient"},"rows":{"delay.mix":25,"future.param":0.75,"reverb.mix":"loud"},""" +
                    """"visibleFxTabs":["input","future_card",3],"pitch":{"transpose":1.5,"octave":1},""" +
                    """"gestures":{"up":{"target":"wobble"},"down":{"target":"magic","curve":"s"},"spin":{"target":"space"}}""",
            )
        assertEquals(mapOf("delay.mix" to 25f), read.rows)
        assertEquals(setOf(FxCardId.Input), read.visibleFxTabs)
        assertEquals(PitchState(octave = 1), read.pitch)
        assertEquals(GestureTarget.Off, read.gestures.up.target)
        assertEquals(GestureTarget.MacroTarget(Macro.Magic), read.gestures.down.target)
    }

    @Test
    fun MissingValues_ReadAsDefaults() {
        assertEquals(plain, soundWith(""))
        assertEquals(GestureSlots.OFF, soundWith("").gestures)
        assertEquals(MacroPositions(), soundWith("").macros)
        assertEquals(MacroStrengths.FULL, soundWith("").macroStrengths)
    }

    @Test
    fun PhoneAndNeverRows_NotInASound() {
        val read = soundWith(""","rows":{"output.lowcut":"on","output.limiter":"off","reverb.freeze":"on","delay.mix":50}""")
        assertEquals(mapOf("delay.mix" to 50f), read.rows)
        val text = soundsText(plain.copy(rows = mapOf("output.limiter" to 0f, "reverb.freeze" to 1f)))
        assertTrue(""""rows":{}""" in text)
    }

    @Test
    fun BadSounds_AreDamage_TheOthersKept() {
        val found = ArrayList<JsonProblem>()
        val saved =
            savedSounds(
                """{"activeId":7,"presets":[3,{"bank":"b"},{"id":" ","bank":"b"},{"id":"a"},{"id":"a","bank":"x"},""" +
                    """{"id":"a","bank":"y"},{"id":"c","bank":null},{"id":"d","bank":"z"}]}""",
                found,
            )
        assertEquals(listOf("a", "d"), saved.presets.map { it.id.value })
        assertEquals(BankId("x"), saved.presets.first().bank)
        assertEquals(SavedValue.Missing, saved.activeId)
        val sounds = listOf("presets[0]", "presets[1].id", "presets[2].id", "presets[3].bank", "presets[5].id", "presets[6].bank")
        assertEquals(sounds + "activeId", found.filter { it.kind == JsonProblem.Kind.Damage }.map { it.path })
    }

    // No build writes an empty id.
    @Test
    fun BlankActiveId_IsDamage() {
        val found = ArrayList<JsonProblem>()
        assertEquals(SavedValue.Missing, savedSounds("""{"activeId":" ","presets":[]}""", found).activeId)
        assertEquals(listOf(JsonProblem("activeId", JsonProblem.Kind.Damage, "blank")), found)
    }

    // Equal in sound but not as boxed values: it would make an untouched Sound look changed.
    @Test
    fun NegativeZero_ReadsAsZero() {
        assertEquals(plain, soundWith(""","macros":{"space":-0.0,"tone":-1e-300}"""))
    }

    @Test
    fun BadNames_ReadAsTheBanksName() {
        for (name in listOf(""","nameText":"  """", ""","nameNumber":0""", ""","nameNumber":1.5""", ""","nameText":4""")) {
            assertEquals(PresetName.Factory, soundWith(name).name, name)
        }
    }

    @Test
    fun NumbersBeyondFloatOrInt_AreClamped() {
        val read = soundWith(""","rows":{"delay.mix":1e300,"delay.time":-1e300},"pitch":{"transpose":-1e30,"octave":3000000000}""")
        val time = ParameterCatalogue.rows.first { it.key == "delay.time" }.min
        assertEquals(mapOf("delay.mix" to 100f, "delay.time" to time), read.rows)
        assertEquals(PitchState(transpose = PitchMath.MIN_TRANSPOSE, octave = PitchMath.MAX_OCTAVE), read.pitch)
    }

    @Test
    fun Slots_AmountAndReleaseOutOfRange_AreClamped() {
        val read =
            soundWith(
                ""","gestures":{"up":{"target":"space","amount":1e300,"release":-1e30},"down":{"target":"pitch_bend","amount":13,""" +
                    """"release":9},"left":{"target":"tone","amount":-1,"release":3000000000},"right":{"amount":50,"release":10}}""",
            ).gestures
        assertEquals(GestureSlot(GestureTarget.MacroTarget(Macro.Space), 100f, GestureRelease.Off), read.up)
        assertEquals(GestureSlot(GestureTarget.PitchBend(reverse = false), 12f, GestureRelease.Off), read.down)
        assertEquals(GestureSlot(GestureTarget.MacroTarget(Macro.Tone), 0f, GestureRelease.Glide(600)), read.left)
        assertEquals(GestureSlot(GestureTarget.Off, 50f, GestureRelease.Glide(10)), read.right)
    }

    // What a build of another age may write.
    @Test
    fun Differences_AreNoted_AndReadAsDefaultClampedOrIgnored() {
        val cases =
            mapOf(
                ""","future":1""" to "future",
                ""","rows":{"future.param":1}""" to "rows.future.param",
                ""","rows":{"output.limiter":"off"}""" to "rows.output.limiter",
                ""","rows":{"delay.mode":"echo"}""" to "rows.delay.mode",
                ""","rows":{"delay.mix":101}""" to "rows.delay.mix",
                ""","visibleFxTabs":["future_card"]""" to "visibleFxTabs",
                ""","pitch":{"octave":9}""" to "pitch.octave",
                ""","gestures":{"spin":{}}""" to "gestures.spin",
                ""","gestures":{"up":{"target":"wobble"}}""" to "gestures.up.target",
                ""","gestures":{"up":{"amount":101}}""" to "gestures.up.amount",
                ""","gestures":{"up":{"release":601}}""" to "gestures.up.release",
                ""","gestures":{"up":{"release":9}}""" to "gestures.up.release",
                ""","gestures":{"up":{"release":"later"}}""" to "gestures.up.release",
                ""","macros":{"space":1.5}""" to "macros.space",
                ""","macroStrengths":{"delay":-1}""" to "macroStrengths.delay",
                ""","nameNumber":0""" to "nameNumber",
                ""","nameText":" a"""" to "nameText",
            )
        for ((fields, path) in cases) assertEquals(listOf("presets[0].$path"), problems(fields, JsonProblem.Kind.Difference), fields)
        for (fields in cases.keys) assertEquals(emptyList(), problems(fields, JsonProblem.Kind.Damage), fields)
    }

    // What no build writes; the item reads as its default.
    @Test
    fun NullWrongTypeAndNonFinite_AreDamage() {
        for (bad in listOf("null", "[]", "1e999", "-1e999")) {
            for (key in listOf("pinned", "rows", "pitch", "gestures", "macros", "macroStrengths", "nameText")) {
                assertEquals(listOf("presets[0].$key"), problems(""","$key":$bad""", JsonProblem.Kind.Damage), "$key $bad")
                assertEquals(plain, soundWith(""","$key":$bad"""), "$key $bad")
            }
            for (key in listOf("delay.mix", "delay.mode")) {
                val rows = ""","rows":{"$key":$bad}"""
                assertEquals(listOf("presets[0].rows.$key"), problems(rows, JsonProblem.Kind.Damage), rows)
                assertEquals(plain, soundWith(rows), rows)
            }
        }
        assertEquals(listOf("presets[0].visibleFxTabs[1]"), problems(""","visibleFxTabs":["input",3]""", JsonProblem.Kind.Damage))
        assertEquals(listOf("presets[0].pitch.octave"), problems(""","pitch":{"octave":0.5}""", JsonProblem.Kind.Damage))
        assertEquals(listOf("presets[0].rows.delay.mode"), problems(""","rows":{"delay.mode":1}""", JsonProblem.Kind.Damage))
    }

    private fun problems(fields: String, kind: JsonProblem.Kind): List<String> {
        val found = ArrayList<JsonProblem>()
        soundWith(fields, found)
        return found.filter { it.kind == kind }.map { it.path }
    }

    @Test
    fun WrittenSound_HasNoProblem() {
        val found = ArrayList<JsonProblem>()
        val library = PresetLibrary(plain.id, listOf(plain))
        val whole = savedPresets(library, FactoryPresets.defaultLibrary(), ParameterCatalogue.rows)
        savedSounds(writeJson(PresetCodec.encode(whole, ParameterCatalogue.rows)), found)
        assertEquals(emptyList(), found)
    }

    @Test
    fun TypedNames_WithAnyText_RoundTrip() {
        val clampedAtASpace = clampPresetName("elevenchars      x")
        for (text in listOf("a\"b\\c", "a\nb\tc", "\uD83C\uDFB5", "a\uD83C", "\uDFB5a", "\uDFB5\uD83C", clampedAtASpace)) {
            val sound = plain.copy(name = PresetName.Typed(text))
            // Through bytes: a lone surrogate has no UTF-8 form.
            val file = soundsText(sound).encodeToByteArray().decodeToString()
            assertEquals(sound, savedSounds(file).presets.single(), text)
        }
    }

    @Test
    fun OutOfRangeRowsAndPitch_ClampedOnDecode() {
        val read = soundWith(""","rows":{"delay.mix":999,"delay.feedback":-10},"pitch":{"transpose":99,"octave":-9,"fineTuneCents":200}""")
        assertEquals(mapOf("delay.mix" to 100f, "delay.feedback" to 0f), read.rows)
        assertEquals(PitchState(PitchMath.MAX_TRANSPOSE, PitchMath.MIN_OCTAVE, PitchMath.MAX_FINE_TUNE_CENTS), read.pitch)
    }

    @Test
    fun ClampPresetName_TrimsAndNeverSplitsSurrogatePair() {
        assertEquals("Warm Pad", clampPresetName("  Warm Pad  "))
        // 11 ASCII chars + 1 emoji (2 UTF-16 code units) = 12 code points -> fits intact.
        val elevenPlusEmoji = "12345678901\uD83C\uDFB5"
        assertEquals(elevenPlusEmoji, clampPresetName(elevenPlusEmoji))
        // 11 ASCII chars + 2 emojis -> keeps first emoji intact, drops second (never leaves orphan high surrogate).
        val elevenPlusTwoEmojis = "12345678901\uD83C\uDFB5\uD83C\uDFB6"
        val clamped = clampPresetName(elevenPlusTwoEmojis)
        assertEquals(elevenPlusEmoji, clamped)
        assertFalse(clamped.last().isHighSurrogate())
    }
}
