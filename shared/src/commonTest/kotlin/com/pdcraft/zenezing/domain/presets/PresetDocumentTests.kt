package com.pdcraft.zenezing.domain.presets

import com.pdcraft.zenezing.domain.bank.BankId
import com.pdcraft.zenezing.domain.bank.FIRST_BANK
import com.pdcraft.zenezing.domain.catalogue.FxCardId
import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.gesture.GestureSlots
import com.pdcraft.zenezing.domain.json.Json
import com.pdcraft.zenezing.domain.pitch.PitchMath
import com.pdcraft.zenezing.domain.pitch.PitchState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

@Suppress("FunctionName")
class PresetDocumentTests {
    private val rows = ParameterCatalogue.rows

    @Test
    fun RoundTrip_KnownFieldsAndNames_NoDisplayTextInFile() {
        val lib =
            PresetLibrary(
                activeId = PresetId("p2"),
                presets =
                    listOf(
                        PresetDocument(
                            id = PresetId("p1"),
                            name = PresetName.Factory(FIRST_BANK),
                            pinned = true,
                            bank = FIRST_BANK,
                            rows = mapOf("delay.mix" to 42f, "reverb.decay" to 4.5f),
                            visibleFxTabs = setOf(FxCardId.Delay, FxCardId.Reverb, FxCardId.Output),
                            pitch = PitchState(transpose = -3, octave = 1, fineTuneCents = 17),
                        ),
                        PresetDocument(
                            id = PresetId("p2"),
                            name = PresetName.Default(2),
                            pinned = true,
                            bank = BankId("cello"),
                            rows = mapOf("chorus.mix" to 55f),
                            visibleFxTabs = setOf(FxCardId.Input),
                            pitch = PitchState(transpose = 2, octave = -1, fineTuneCents = -25),
                        ),
                        PresetDocument(
                            id = PresetId("p3"),
                            name = PresetName.Typed("Warm Space"),
                            pinned = false,
                            bank = BankId("hand-chimes"),
                            rows = mapOf("master.volume" to -6.5f),
                            visibleFxTabs = FxCardId.DEFAULT_VISIBLE,
                            pitch = PitchState(),
                        ),
                    ),
            )
        val encoded = PresetCodec.encodeLibrary(lib)
        // Factory and Default names are stored as keys only, never English display text.
        assertFalse(encoded.contains("Preset 2"))
        assertFalse(encoded.contains("Recorders"))
        assertTrue(encoded.contains(""""nameKind":"factory""""))
        assertTrue(encoded.contains(""""nameKind":"default""""))
        assertTrue(encoded.contains(""""nameText":"Warm Space""""))

        val decoded = assertIs<PresetDecodeResult.Valid>(PresetCodec.decodeLibrary(encoded, rows)).library
        assertEquals(lib, decoded)
    }

    @Test
    fun RoundTrip_EveryLegalPitchValue_Unchanged() {
        val base = FactoryPresets.defaultLibrary().presets.first()
        var count = 0
        for (transpose in PitchMath.MIN_TRANSPOSE..PitchMath.MAX_TRANSPOSE) {
            for (octave in PitchMath.MIN_OCTAVE..PitchMath.MAX_OCTAVE) {
                for (cents in PitchMath.MIN_FINE_TUNE_CENTS..PitchMath.MAX_FINE_TUNE_CENTS) {
                    val pitch = PitchState(transpose = transpose, octave = octave, fineTuneCents = cents)
                    val lib = PresetLibrary(activeId = base.id, presets = listOf(base.copy(pitch = pitch)))
                    val decoded = assertIs<PresetDecodeResult.Valid>(
                        PresetCodec.decodeLibrary(PresetCodec.encodeLibrary(lib), rows),
                    ).library
                    assertEquals(pitch, decoded.activePreset().pitch)
                    count++
                }
            }
        }
        assertEquals(13 * 3 * 101, count)
    }

    @Test
    fun VisibleTabs_HeadItemKeysRoundTrip() {
        val base = FactoryPresets.defaultLibrary().presets.first()
        val tabs = setOf(FxCardId.Instrument, FxCardId.Shape, FxCardId.Gestures, FxCardId.Input)
        val lib = PresetLibrary(activeId = base.id, presets = listOf(base.copy(visibleFxTabs = tabs)))
        val encoded = PresetCodec.encodeLibrary(lib)
        assertTrue(encoded.contains(""""visibleFxTabs":["instrument","shape","gestures","input"]"""))

        val decoded = assertIs<PresetDecodeResult.Valid>(PresetCodec.decodeLibrary(encoded, rows)).library.activePreset()
        assertEquals(tabs, decoded.visibleFxTabs)
        assertTrue(decoded.unknownVisibleFxTabs.isEmpty())
    }

    @Test
    fun UnknownKeys_SurviveLoadAndSaveUnchanged() {
        val json =
            """
            {
              "schemaVersion": 1,
              "activeId": "p1",
              "futureLibFlag": true,
              "presets": [
                {
                  "id": "p1",
                  "nameKind": "typed",
                  "nameText": "Future",
                  "pinned": true,
                  "bank": "recorder",
                  "rows": { "delay.mix": 25, "future.param": 0.75 },
                  "visibleFxTabs": ["input", "future_card", "output"],
                  "pitch": { "transpose": 1, "octave": 0, "fineTuneCents": -5 },
                  "gestures": { "version": 1, "xTarget": "filter.cutoff", "yTarget": "reverb.mix", "releaseMode": "hold" },
                  "futurePresetMeta": { "tag": "ambient" }
                }
              ]
            }
            """.trimIndent()
        val first = assertIs<PresetDecodeResult.Valid>(PresetCodec.decodeLibrary(json, rows)).library
        assertEquals(Json.Bool(true), first.unknownFields["futureLibFlag"])
        val doc = first.activePreset()
        assertEquals(0.75f, doc.rows["future.param"])
        assertEquals(listOf("future_card"), doc.unknownVisibleFxTabs)
        // A gesture block without direction keys (an early draft's shape) loads with every direction Off.
        assertEquals(GestureSlots.OFF, doc.gestures)
        assertEquals(Json.Obj(mapOf("tag" to Json.Str("ambient"))), doc.unknownFields["futurePresetMeta"])

        val reEncoded = PresetCodec.encodeLibrary(first)
        val second = assertIs<PresetDecodeResult.Valid>(PresetCodec.decodeLibrary(reEncoded, rows)).library
        assertEquals(first, second)
    }

    @Test
    fun LowCut_Limiter_Freeze_NotInPreset_IgnoredOnDecode() {
        val json =
            """
            {
              "schemaVersion": 1,
              "activeId": "p1",
              "presets": [
                {
                  "id": "p1",
                  "nameKind": "factory",
                  "nameBank": "recorder",
                  "pinned": true,
                  "bank": "recorder",
                  "rows": {
                    "output.lowcut": 1,
                    "output.limiter": 0,
                    "reverb.freeze": 1,
                    "delay.mix": 50
                  }
                }
              ]
            }
            """.trimIndent()
        val decoded = assertIs<PresetDecodeResult.Valid>(PresetCodec.decodeLibrary(json, rows)).library
        val decodedRows = decoded.activePreset().rows
        assertFalse(ParameterCatalogue.KEY_OUTPUT_LOW_CUT in decodedRows)
        assertFalse(ParameterCatalogue.KEY_OUTPUT_LIMITER in decodedRows)
        assertFalse("reverb.freeze" in decodedRows)
        assertEquals(50f, decodedRows["delay.mix"])
    }

    @Test
    fun NewerSchema_LoadsAsReadOnly() {
        val json =
            """
            {
              "schemaVersion": 2,
              "activeId": "p1",
              "presets": [
                {
                  "id": "p1",
                  "nameKind": "default",
                  "nameNumber": 1,
                  "pinned": true,
                  "bank": "recorder"
                }
              ]
            }
            """.trimIndent()
        val decoded = assertIs<PresetDecodeResult.Valid>(PresetCodec.decodeLibrary(json, rows)).library
        assertTrue(decoded.readOnlyNewerSchema)
        assertEquals(2, decoded.schemaVersion)
    }

    @Test
    fun InvalidPayloads_Rejected() {
        assertIs<PresetDecodeResult.Invalid>(PresetCodec.decodeLibrary("{not json", rows))
        assertIs<PresetDecodeResult.Invalid>(PresetCodec.decodeLibrary("""{"schemaVersion":0,"presets":[]}""", rows))
        assertIs<PresetDecodeResult.Invalid>(PresetCodec.decodeLibrary("""{"schemaVersion":1,"presets":[]}""", rows))
        val dupIds =
            """{"schemaVersion":1,"activeId":"a","presets":[
              {"id":"a","nameKind":"default","nameNumber":1,"pinned":true,"bank":"recorder"},
              {"id":"a","nameKind":"default","nameNumber":2,"pinned":false,"bank":"cello"}
            ]}"""
        assertIs<PresetDecodeResult.Invalid>(PresetCodec.decodeLibrary(dupIds, rows))
        val oversized = " ".repeat(PresetLibrary.MAX_FILE_BYTES + 1)
        assertIs<PresetDecodeResult.Invalid>(PresetCodec.decodeLibrary(oversized, rows))
    }

    @Test
    fun OutOfRangeRowsAndPitch_ClampedOnDecode() {
        val json =
            """
            {
              "schemaVersion": 1,
              "activeId": "p1",
              "presets": [
                {
                  "id": "p1",
                  "nameKind": "default",
                  "nameNumber": 1,
                  "pinned": true,
                  "bank": "recorder",
                  "rows": { "delay.mix": 999, "delay.feedback": -10 },
                  "pitch": { "transpose": 99, "octave": -9, "fineTuneCents": 200 }
                }
              ]
            }
            """.trimIndent()
        val decoded = assertIs<PresetDecodeResult.Valid>(PresetCodec.decodeLibrary(json, rows)).library
        val doc = decoded.activePreset()
        assertEquals(100f, doc.rows["delay.mix"])
        assertEquals(0f, doc.rows["delay.feedback"])
        assertEquals(PitchState(PitchMath.MAX_TRANSPOSE, PitchMath.MIN_OCTAVE, PitchMath.MAX_FINE_TUNE_CENTS), doc.pitch)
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
