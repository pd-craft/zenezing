package com.pdcraft.zenezing.services.settings.impl

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import com.pdcraft.zenezing.domain.festive.HitEnvelope
import com.pdcraft.zenezing.domain.festive.PadShapeMode
import com.pdcraft.zenezing.domain.festive.StageBackground
import com.pdcraft.zenezing.domain.gesture.GestureSpan
import com.pdcraft.zenezing.domain.gesture.SlideEffect
import com.pdcraft.zenezing.domain.settings.AnimationRate
import com.pdcraft.zenezing.domain.settings.Settings
import com.pdcraft.zenezing.domain.settings.SettingsCodec
import com.pdcraft.zenezing.domain.settings.SettingsDecode
import com.pdcraft.zenezing.domain.settings.StoredSettings
import com.pdcraft.zenezing.domain.settings.ThemeMode
import com.pdcraft.zenezing.domain.touch.PadLayoutMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// The typed keys the store writes, built from the codec's key names as DataStoreSettingsStore.encode builds them.
private val KEY_SCHEMA_VERSION = intPreferencesKey(SettingsCodec.KEY_SCHEMA_VERSION)
private val KEY_THEME = stringPreferencesKey(SettingsCodec.KEY_THEME)
private val KEY_MIN_VELOCITY = intPreferencesKey(SettingsCodec.KEY_MIN_VELOCITY)
private val KEY_MAX_VELOCITY = intPreferencesKey(SettingsCodec.KEY_MAX_VELOCITY)
private val KEY_SHOW_PRO = booleanPreferencesKey(SettingsCodec.KEY_SHOW_PRO)
private val KEY_FULL_SCREEN_SNOW = booleanPreferencesKey(SettingsCodec.KEY_FULL_SCREEN_SNOW)
private val KEY_PAD_LAYOUT = stringPreferencesKey(SettingsCodec.KEY_PAD_LAYOUT)
private val KEY_GESTURE_SPAN = stringPreferencesKey(SettingsCodec.KEY_GESTURE_SPAN)
private val KEY_SLIDE_EFFECT = stringPreferencesKey(SettingsCodec.KEY_SLIDE_EFFECT)
private val KEY_STAGE_BACKGROUND = stringPreferencesKey(SettingsCodec.KEY_STAGE_BACKGROUND)
private val KEY_PAD_SHAPE = stringPreferencesKey(SettingsCodec.KEY_PAD_SHAPE)
private val KEY_FORM_IN_MS = intPreferencesKey(SettingsCodec.KEY_FORM_IN_MS)
private val KEY_FORM_OUT_MS = intPreferencesKey(SettingsCodec.KEY_FORM_OUT_MS)
private val KEY_FORM_HITS = intPreferencesKey(SettingsCodec.KEY_FORM_HITS)
private val KEY_SPARKLES = booleanPreferencesKey(SettingsCodec.KEY_SPARKLES)
private val KEY_CPU_READOUT = booleanPreferencesKey(SettingsCodec.KEY_CPU_READOUT)
private val KEY_ANIMATION_HZ = intPreferencesKey(SettingsCodec.KEY_ANIMATION_HZ)

private class InMemoryPreferencesDataStore(initial: Preferences = emptyPreferences()) : DataStore<Preferences> {
    private val state = MutableStateFlow(initial)
    var writeCount = 0

    override val data: Flow<Preferences> = state

    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
        val next = transform(state.value)
        writeCount++
        state.value = next
        return next
    }

    fun current(): Preferences = state.value
}

class DataStoreSettingsStoreTests {
    @Test
    fun SaveAndLoad_RoundTripsSettingsAndPhoneOutputRows() =
        runTest {
            val backing = InMemoryPreferencesDataStore()
            val store = DataStoreSettingsStore(backing)
            val snapshot =
                StoredSettings(
                    Settings(
                        ThemeMode.Light,
                        minVelocity = 25,
                        maxVelocity = 110,
                        showFxTabs = false,
                        padLayout = PadLayoutMode.WickiFull,
                        showNoteLabels = false,
                        gestureSpan = GestureSpan.Medium,
                        padShape = PadShapeMode.GlowByHits,
                        formInMs = 350,
                        formOutMs = 2_400,
                        sparkles = false,
                        cpuReadout = true,
                        animationRate = AnimationRate.Hz90,
                        showPro = false,
                        fullScreenSnow = true,
                    ),
                    lowCut = 1f,
                    limiter = 1f,
                )

            store.save(snapshot)
            assertEquals(1, backing.writeCount)
            assertEquals(DataStoreSettingsStore.SCHEMA_VERSION, backing.current()[KEY_SCHEMA_VERSION])

            val reloaded = DataStoreSettingsStore(backing).load()
            assertFalse(reloaded.newerVersion)
            assertEquals(snapshot, reloaded.stored)
        }

    @Test
    fun Theme_ChristmasRoundTrips_MissingReadsAsChristmas_StoredDarkStays() =
        runTest {
            val backing = InMemoryPreferencesDataStore()
            DataStoreSettingsStore(backing).save(StoredSettings(Settings(ThemeMode.Christmas), lowCut = null, limiter = null))
            assertEquals("christmas", backing.current()[KEY_THEME])
            assertEquals(ThemeMode.Christmas, DataStoreSettingsStore(backing).load().stored.settings.theme)

            assertEquals(ThemeMode.Christmas, DataStoreSettingsStore(InMemoryPreferencesDataStore()).load().stored.settings.theme)
            val dark = InMemoryPreferencesDataStore(mutablePreferencesOf(KEY_THEME to "dark"))
            assertEquals(ThemeMode.Dark, DataStoreSettingsStore(dark).load().stored.settings.theme)
        }

    @Test
    fun UnknownTheme_ReadsAsDarkDefault() =
        runTest {
            val backing =
                InMemoryPreferencesDataStore(
                    mutablePreferencesOf(
                        KEY_SCHEMA_VERSION to DataStoreSettingsStore.SCHEMA_VERSION,
                        KEY_THEME to "neon_pink",
                        KEY_MIN_VELOCITY to 10,
                        KEY_MAX_VELOCITY to 95,
                        KEY_PAD_LAYOUT to "hex_99",
                        KEY_GESTURE_SPAN to "huge",
                    ),
                )
            val result = DataStoreSettingsStore(backing).load()
            assertFalse(result.newerVersion)
            assertEquals(ThemeMode.Dark, result.stored.settings.theme)
            assertEquals(10, result.stored.settings.minVelocity)
            assertEquals(95, result.stored.settings.maxVelocity)
            assertTrue(result.stored.settings.showFxTabs)
            assertEquals(PadLayoutMode.Grid3x3, result.stored.settings.padLayout)
            // A missing key reads as off (owner 2026-12-17, P11 phone test).
            assertFalse(result.stored.settings.showNoteLabels)
            assertEquals(GestureSpan.Medium, result.stored.settings.gestureSpan)
        }

    // A file saved before the gesture length existed has no key, one saved by the two-step build may hold "normal": both read as Medium.
    @Test
    fun MissingOrOldGestureSpan_ReadsAsMedium() =
        runTest {
            val missing =
                InMemoryPreferencesDataStore(
                    mutablePreferencesOf(KEY_SCHEMA_VERSION to DataStoreSettingsStore.SCHEMA_VERSION),
                )
            assertEquals(GestureSpan.Medium, DataStoreSettingsStore(missing).load().stored.settings.gestureSpan)
            val old =
                InMemoryPreferencesDataStore(
                    mutablePreferencesOf(
                        KEY_SCHEMA_VERSION to DataStoreSettingsStore.SCHEMA_VERSION,
                        KEY_GESTURE_SPAN to "normal",
                    ),
                )
            assertEquals(GestureSpan.Medium, DataStoreSettingsStore(old).load().stored.settings.gestureSpan)
        }

    // Each of the four steps survives a save and load under its own stored value.
    @Test
    fun EveryGestureSpan_RoundTrips() =
        runTest {
            val stored =
                mapOf(
                    GestureSpan.Short to "short",
                    GestureSpan.Medium to "medium",
                    GestureSpan.Long to "long",
                    GestureSpan.ExtraLong to "extra_long",
                )
            assertEquals(GestureSpan.entries.toSet(), stored.keys)
            for ((span, value) in stored) {
                val backing = InMemoryPreferencesDataStore()
                DataStoreSettingsStore(backing).save(StoredSettings(Settings(gestureSpan = span), lowCut = null, limiter = null))
                assertEquals(value, backing.current()[KEY_GESTURE_SPAN])
                assertEquals(span, DataStoreSettingsStore(backing).load().stored.settings.gestureSpan)
            }
        }

    // Note names: a saved value stays either way.
    @Test
    fun ShowNoteLabels_ASavedValueStays() =
        runTest {
            for (shown in listOf(true, false)) {
                val backing = InMemoryPreferencesDataStore()
                DataStoreSettingsStore(backing).save(StoredSettings(Settings(showNoteLabels = shown), lowCut = null, limiter = null))
                assertEquals(shown, DataStoreSettingsStore(backing).load().stored.settings.showNoteLabels)
            }
        }

    // Pro's switch: a saved value stays either way, under its own key.
    @Test
    fun ShowPro_ASavedValueStays() =
        runTest {
            for (shown in listOf(true, false)) {
                val backing = InMemoryPreferencesDataStore()
                DataStoreSettingsStore(backing).save(StoredSettings(Settings(showPro = shown), lowCut = null, limiter = null))
                assertEquals(shown, backing.current()[KEY_SHOW_PRO])
                assertEquals(shown, DataStoreSettingsStore(backing).load().stored.settings.showPro)
            }
        }

    // A file saved before Pro's switch existed has no key: the Pro segment shows.
    @Test
    fun ShowPro_MissingReadsOn() =
        runTest {
            val missing =
                InMemoryPreferencesDataStore(
                    mutablePreferencesOf(KEY_SCHEMA_VERSION to DataStoreSettingsStore.SCHEMA_VERSION),
                )
            assertTrue(DataStoreSettingsStore(missing).load().stored.settings.showPro)
        }

    // The full-screen snow's switch: a saved value stays either way, under its own key.
    @Test
    fun FullScreenSnow_ASavedValueStays() =
        runTest {
            for (on in listOf(true, false)) {
                val backing = InMemoryPreferencesDataStore()
                DataStoreSettingsStore(backing).save(StoredSettings(Settings(fullScreenSnow = on), lowCut = null, limiter = null))
                assertEquals(on, backing.current()[KEY_FULL_SCREEN_SNOW])
                assertEquals(on, DataStoreSettingsStore(backing).load().stored.settings.fullScreenSnow)
            }
            assertEquals("full_screen_snow", KEY_FULL_SCREEN_SNOW.name)
        }

    // A file saved before the full-screen snow existed has no key: the snow stays in the Stage area.
    @Test
    fun FullScreenSnow_MissingReadsOff() =
        runTest {
            val missing =
                InMemoryPreferencesDataStore(
                    mutablePreferencesOf(KEY_SCHEMA_VERSION to DataStoreSettingsStore.SCHEMA_VERSION),
                )
            assertFalse(DataStoreSettingsStore(missing).load().stored.settings.fullScreenSnow)
        }

    // A file saved before the pad shape existed has no keys: the defaults; an unknown shape or a time out of range reads safely.
    @Test
    fun PadShape_MissingReadsDefaults_UnknownOrOutOfRangeReadsSafe() =
        runTest {
            val missing =
                InMemoryPreferencesDataStore(
                    mutablePreferencesOf(KEY_SCHEMA_VERSION to DataStoreSettingsStore.SCHEMA_VERSION),
                )
            val defaults = DataStoreSettingsStore(missing).load().stored.settings
            assertEquals(PadShapeMode.GlowByHits, defaults.padShape)
            assertEquals(HitEnvelope.FORM_IN_DEFAULT_MS, defaults.formInMs)
            assertEquals(HitEnvelope.FORM_OUT_DEFAULT_MS, defaults.formOutMs)
            assertEquals(10, defaults.formHits)
            val odd =
                InMemoryPreferencesDataStore(
                    mutablePreferencesOf(
                        KEY_SCHEMA_VERSION to DataStoreSettingsStore.SCHEMA_VERSION,
                        KEY_PAD_SHAPE to "wobble",
                        KEY_FORM_IN_MS to 99_999,
                        KEY_FORM_OUT_MS to -4,
                        KEY_FORM_HITS to 99,
                    ),
                )
            val read = DataStoreSettingsStore(odd).load().stored.settings
            assertEquals(PadShapeMode.GlowByHits, read.padShape)
            assertEquals(HitEnvelope.FORM_IN_MAX_MS, read.formInMs)
            assertEquals(HitEnvelope.FORM_OUT_MIN_MS, read.formOutMs)
            assertEquals(30, read.formHits)
        }

    // Every shape survives a save and load under its own stored value; the keys are the persisted names.
    @Test
    fun EveryPadShape_RoundTrips() =
        runTest {
            val stored =
                mapOf(
                    PadShapeMode.Off to "off",
                    PadShapeMode.Glow to "glow",
                    PadShapeMode.Pop to "pop",
                    PadShapeMode.ByHits to "by_hits",
                    PadShapeMode.GlowByHits to "glow_by_hits",
                )
            assertEquals(PadShapeMode.entries.toSet(), stored.keys)
            for ((mode, value) in stored) {
                val backing = InMemoryPreferencesDataStore()
                val settings = Settings(padShape = mode, formInMs = 0, formHits = 7)
                DataStoreSettingsStore(backing).save(StoredSettings(settings, lowCut = null, limiter = null))
                assertEquals(value, backing.current()[KEY_PAD_SHAPE])
                assertEquals(0, backing.current()[KEY_FORM_IN_MS])
                assertEquals(7, backing.current()[KEY_FORM_HITS])
                assertEquals(settings, DataStoreSettingsStore(backing).load().stored.settings)
            }
            assertEquals("pad_shape", KEY_PAD_SHAPE.name)
            assertEquals("pad_shape_form_in_ms", KEY_FORM_IN_MS.name)
            assertEquals("pad_shape_form_out_ms", KEY_FORM_OUT_MS.name)
            assertEquals("pad_shape_form_hits", KEY_FORM_HITS.name)
        }

    // A file saved before the festive switches existed: sparkles and the CPU readout off; the keys are the persisted names.
    @Test
    fun FestiveSwitchesAndCpuReadout_MissingReadDefaults_SavedValuesStay() =
        runTest {
            val missing =
                InMemoryPreferencesDataStore(
                    mutablePreferencesOf(KEY_SCHEMA_VERSION to DataStoreSettingsStore.SCHEMA_VERSION),
                )
            val defaults = DataStoreSettingsStore(missing).load().stored.settings
            assertFalse(defaults.sparkles)
            assertFalse(defaults.cpuReadout)
            for (on in listOf(true, false)) {
                val backing = InMemoryPreferencesDataStore()
                val settings = Settings(sparkles = on, cpuReadout = !on)
                DataStoreSettingsStore(backing).save(StoredSettings(settings, lowCut = null, limiter = null))
                assertEquals(on, backing.current()[KEY_SPARKLES])
                assertEquals(settings, DataStoreSettingsStore(backing).load().stored.settings)
            }
            assertEquals("festive_sparkles", KEY_SPARKLES.name)
            assertEquals("cpu_readout", KEY_CPU_READOUT.name)
        }

    // A file saved before the setting existed, or holding a rate no step has, reads 45 Hz; each step round-trips as its Hz under the
    // persisted key name.
    @Test
    fun AnimationRate_MissingOrUnknownReadsFortyFive_EveryStepRoundTrips() =
        runTest {
            val version = KEY_SCHEMA_VERSION to DataStoreSettingsStore.SCHEMA_VERSION
            val missing = InMemoryPreferencesDataStore(mutablePreferencesOf(version))
            assertEquals(AnimationRate.Hz45, DataStoreSettingsStore(missing).load().stored.settings.animationRate)
            val unknown = InMemoryPreferencesDataStore(mutablePreferencesOf(version, KEY_ANIMATION_HZ to 120))
            assertEquals(AnimationRate.Hz45, DataStoreSettingsStore(unknown).load().stored.settings.animationRate)
            for ((rate, hz) in listOf(AnimationRate.Hz15 to 15, AnimationRate.Hz30 to 30, AnimationRate.Hz90 to 90)) {
                val backing = InMemoryPreferencesDataStore()
                DataStoreSettingsStore(backing).save(StoredSettings(Settings(animationRate = rate), lowCut = null, limiter = null))
                assertEquals(hz, backing.current()[KEY_ANIMATION_HZ])
                assertEquals(rate, DataStoreSettingsStore(backing).load().stored.settings.animationRate)
            }
            assertEquals("animation_hz", KEY_ANIMATION_HZ.name)
        }

    // A file saved before the setting existed, or holding an unknown key, reads the magic trail; each effect round-trips as its wire
    // key under the persisted key name.
    @Test
    fun SlideEffect_MissingOrUnknownReadsMagicTrail_EveryEffectRoundTrips() =
        runTest {
            val version = KEY_SCHEMA_VERSION to DataStoreSettingsStore.SCHEMA_VERSION
            val missing = InMemoryPreferencesDataStore(mutablePreferencesOf(version))
            assertEquals(SlideEffect.MagicTrail, DataStoreSettingsStore(missing).load().stored.settings.slideEffect)
            val unknown = InMemoryPreferencesDataStore(mutablePreferencesOf(version, KEY_SLIDE_EFFECT to "sparks"))
            assertEquals(SlideEffect.MagicTrail, DataStoreSettingsStore(unknown).load().stored.settings.slideEffect)
            val keys = listOf(SlideEffect.Off to "off", SlideEffect.Crosshair to "crosshair", SlideEffect.MagicTrail to "magic_trail")
            for ((effect, key) in keys) {
                val backing = InMemoryPreferencesDataStore()
                DataStoreSettingsStore(backing).save(StoredSettings(Settings(slideEffect = effect), lowCut = null, limiter = null))
                assertEquals(key, backing.current()[KEY_SLIDE_EFFECT])
                assertEquals(effect, DataStoreSettingsStore(backing).load().stored.settings.slideEffect)
            }
            assertEquals("slide_effect", KEY_SLIDE_EFFECT.name)
        }

    // A file saved before the setting existed, or naming an image this build does not know, reads the default; each background
    // round-trips as its wire key under the persisted key name.
    @Test
    fun StageBackground_MissingOrUnknownReadsMoonlitCabin_EveryBackgroundRoundTrips() =
        runTest {
            val version = KEY_SCHEMA_VERSION to DataStoreSettingsStore.SCHEMA_VERSION
            val missing = InMemoryPreferencesDataStore(mutablePreferencesOf(version))
            assertEquals(StageBackground.MoonlitCabin, DataStoreSettingsStore(missing).load().stored.settings.stageBackground)
            val unknown = InMemoryPreferencesDataStore(mutablePreferencesOf(version, KEY_STAGE_BACKGROUND to "harbour"))
            assertEquals(StageBackground.MoonlitCabin, DataStoreSettingsStore(unknown).load().stored.settings.stageBackground)
            val keys =
                listOf(
                    StageBackground.Drawn to "drawn",
                    StageBackground.PaintedVillage to "painted_village",
                    StageBackground.MoonlitCabin to "moonlit_cabin",
                )
            assertEquals(StageBackground.entries.toList(), keys.map { it.first })
            for ((background, key) in keys) {
                val backing = InMemoryPreferencesDataStore()
                DataStoreSettingsStore(backing).save(StoredSettings(Settings(stageBackground = background), lowCut = null, limiter = null))
                assertEquals(key, backing.current()[KEY_STAGE_BACKGROUND])
                assertEquals(background, DataStoreSettingsStore(backing).load().stored.settings.stageBackground)
            }
            assertEquals("stage_background", KEY_STAGE_BACKGROUND.name)
        }

    // The store reads through the settings codec: typed preferences decode as the codec decodes the same values as JSON numbers.
    @Test
    fun TypedPreferences_DecodeAsTheCodecDecodesTheSameValues() {
        val prefs =
            mutablePreferencesOf(
                KEY_SCHEMA_VERSION to DataStoreSettingsStore.SCHEMA_VERSION,
                KEY_THEME to "light",
                KEY_MIN_VELOCITY to 20,
                KEY_MAX_VELOCITY to 100,
                KEY_PAD_SHAPE to "pop",
                KEY_FORM_HITS to 5,
                KEY_SHOW_PRO to false,
                KEY_ANIMATION_HZ to 30,
                DataStoreSettingsStore.KEY_LOW_CUT to 1f,
            )
        val expected =
            StoredSettings(
                Settings(
                    ThemeMode.Light,
                    minVelocity = 20,
                    maxVelocity = 100,
                    padShape = PadShapeMode.Pop,
                    formHits = 5,
                    showPro = false,
                    animationRate = AnimationRate.Hz30,
                ),
                lowCut = 1f,
                limiter = null,
            )
        assertEquals(expected, DataStoreSettingsStore.decode(prefs).stored)
        val asJsonNumbers =
            mapOf(
                "schema_version" to 1.0, "theme" to "light", "min_velocity" to 20.0, "max_velocity" to 100.0, "pad_shape" to "pop",
                "pad_shape_form_hits" to 5.0, "show_pro" to false, "animation_hz" to 30.0, "output_lowcut" to 1.0,
            )
        assertEquals(SettingsDecode.Decoded(expected), SettingsCodec.decode(asJsonNumbers))
        assertEquals(StoredSettings(Settings(), lowCut = null, limiter = null), DataStoreSettingsStore.decode(emptyPreferences()).stored)
    }

    @Test
    fun NewerSchemaVersion_FlagsNewerVersionAndReturnsDefaults() =
        runTest {
            val futureVersion = DataStoreSettingsStore.SCHEMA_VERSION + 5
            val backing =
                InMemoryPreferencesDataStore(
                    mutablePreferencesOf(
                        KEY_SCHEMA_VERSION to futureVersion,
                        KEY_THEME to "light",
                        KEY_MIN_VELOCITY to 40,
                        KEY_MAX_VELOCITY to 80,
                    ),
                )
            val result = DataStoreSettingsStore(backing).load()
            assertTrue(result.newerVersion)
            assertEquals(Settings(), result.stored.settings)
            assertEquals(0, backing.writeCount)
        }
}
