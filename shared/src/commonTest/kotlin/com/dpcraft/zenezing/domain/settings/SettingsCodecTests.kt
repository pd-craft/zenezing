package com.dpcraft.zenezing.domain.settings

import com.dpcraft.zenezing.domain.festive.HitEnvelope
import com.dpcraft.zenezing.domain.festive.PadShapeMode
import com.dpcraft.zenezing.domain.gesture.GestureSpan
import com.dpcraft.zenezing.domain.gesture.SlideEffect
import com.dpcraft.zenezing.domain.touch.PadLayoutMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

@Suppress("FunctionName")
class SettingsCodecTests {
    private val stored =
        StoredSettings(
            Settings(
                ThemeMode.Light,
                minVelocity = 25,
                maxVelocity = 110,
                showFxTabs = false,
                padLayout = PadLayoutMode.WickiFull,
                showNoteLabels = true,
                gestureSpan = GestureSpan.Medium,
                slideEffect = SlideEffect.Crosshair,
                padShape = PadShapeMode.Pop,
                formInMs = 350,
                formOutMs = 2_400,
                formHits = 7,
                sparkles = true,
                cpuReadout = true,
                animationRate = AnimationRate.Hz90,
                showPro = false,
                fullScreenSnow = true,
            ),
            lowCut = 1f,
            limiter = 0.25f,
        )

    private fun decoded(values: Map<String, Any>): StoredSettings = assertIs<SettingsDecode.Decoded>(SettingsCodec.decode(values)).stored

    @Test
    fun EmptyMap_DecodesToDefaultsWithoutOutputRows() {
        assertEquals(StoredSettings(Settings(), lowCut = null, limiter = null), decoded(emptyMap()))
    }

    @Test
    fun EncodeThenDecode_RoundTrips_AndWritesEveryKey() {
        val values = SettingsCodec.encode(stored)
        assertEquals(stored, decoded(values))
        val keys =
            listOf(
                "schema_version", "theme", "min_velocity", "max_velocity", "show_fx_tabs", "show_pro", "full_screen_snow", "pad_layout",
                "show_note_labels", "gesture_span", "pad_shape", "pad_shape_form_in_ms", "pad_shape_form_out_ms", "pad_shape_form_hits",
                "festive_sparkles", "cpu_readout", "animation_hz", "slide_effect", "output_lowcut", "output_limiter",
            )
        assertEquals(keys, values.keys.toList())
        assertEquals(SettingsCodec.SCHEMA_VERSION, values["schema_version"])
        assertEquals("light", values["theme"])
        assertEquals(90, values["animation_hz"])
    }

    // A JSON reader hands every number over as a Double: whole values read as the Int keys, fractions read as missing.
    @Test
    fun DoubleNumbers_ReadAsWholeInts_FractionsReadAsDefault() {
        val read = decoded(mapOf("min_velocity" to 10.0, "max_velocity" to 95.0, "pad_shape_form_in_ms" to 12.5, "output_lowcut" to 0.5))
        assertEquals(10, read.settings.minVelocity)
        assertEquals(95, read.settings.maxVelocity)
        assertEquals(HitEnvelope.FORM_IN_DEFAULT_MS, read.settings.formInMs)
        assertEquals(0.5f, read.lowCut)
    }

    @Test
    fun WrongTypeOrUnknownKey_ReadsAsDefault() {
        val read = decoded(mapOf("theme" to 3, "show_pro" to "no", "future_switch" to true))
        assertEquals(Settings(), read.settings)
    }

    @Test
    fun NewerSchemaVersion_DecodesAsNewerVersion() {
        val newer = SettingsCodec.SCHEMA_VERSION + 1
        assertEquals(SettingsDecode.NewerVersion(newer), SettingsCodec.decode(mapOf("schema_version" to newer, "theme" to "light")))
    }

    @Test
    fun OutOfRangeVelocity_IsClampedAndOrdered() {
        val read = decoded(mapOf("min_velocity" to 120, "max_velocity" to 10))
        assertEquals(Settings.MIN_MAX_VELOCITY, read.settings.maxVelocity)
        assertEquals(Settings.MIN_MAX_VELOCITY, read.settings.minVelocity)
    }
}
