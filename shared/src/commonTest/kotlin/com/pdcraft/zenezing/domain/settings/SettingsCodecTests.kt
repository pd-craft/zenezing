package com.pdcraft.zenezing.domain.settings

import com.pdcraft.zenezing.domain.festive.HitEnvelope
import com.pdcraft.zenezing.domain.festive.PadShapeMode
import com.pdcraft.zenezing.domain.festive.SnowMode
import com.pdcraft.zenezing.domain.festive.StageBackground
import com.pdcraft.zenezing.domain.gesture.GestureSpan
import com.pdcraft.zenezing.domain.gesture.SlideEffect
import com.pdcraft.zenezing.domain.json.Json
import com.pdcraft.zenezing.domain.json.JsonObjectReader
import com.pdcraft.zenezing.domain.json.JsonParse
import com.pdcraft.zenezing.domain.json.JsonProblem
import com.pdcraft.zenezing.domain.json.parseJson
import com.pdcraft.zenezing.domain.json.writeJson
import com.pdcraft.zenezing.domain.touch.PadLayoutMode
import com.pdcraft.zenezing.domain.touch.PianoView
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** Every field away from its default. */
internal val changedSettings =
    Settings(
        ThemeMode.Light,
        minVelocity = 25,
        maxVelocity = 110,
        mediumFrom = 30,
        loudFrom = 100,
        showFxTabs = false,
        padLayout = PadLayoutMode.WickiFull,
        pianoView = PianoView.TwoRows,
        showNoteLabels = true,
        gestureSpan = GestureSpan.Long,
        slideEffect = SlideEffect.Crosshair,
        padShape = PadShapeMode.Pop,
        formInMs = 350,
        formOutMs = 2_400,
        formHits = 7,
        sparkles = true,
        cpuReadout = true,
        animationRate = AnimationRate.Hz90,
        showPro = true,
        fullScreenSnow = true,
        snowMode = SnowMode.HitsAndBackground,
        stageBackground = StageBackground.Drawn,
        demoPlayed = true,
        language = AppLanguage.Hungarian,
    )

@Suppress("FunctionName")
class SettingsCodecTests {
    private fun decoded(json: String, problems: MutableList<JsonProblem> = ArrayList()): Settings {
        val root = assertIs<Json.Obj>(assertIs<JsonParse.Parsed>(parseJson(json)).value)
        return SettingsCodec.decode(JsonObjectReader(root.fields, "settings", problems, complete = false))
    }

    // The keys and values are a file format: never renamed.
    @Test
    fun Encode_WritesEveryChangedSettingUnderItsKey_AndReadsBack() {
        val expected =
            """{"play.velocity_min":25,"play.velocity_max":110,"play.layer_medium_from":30,"play.layer_loud_from":100,""" +
                """"play.pad_layout":"wicki_full","play.piano_view":"two_rows","play.gesture_span":"long","look.theme":"light",""" +
                """"look.note_labels":true,""" +
                """"look.slide_effect":"crosshair","look.animation_hz":90,"look.show_fx_tabs":false,"look.show_pro":true,""" +
                """"festive.pad_shape":"pop","festive.form_in_ms":350,"festive.form_out_ms":2400,"festive.form_hits":7,""" +
                """"festive.sparkles":true,"festive.snow_full_screen":true,"festive.snow_mode":"hits_and_background",""" +
                """"festive.stage_background":"drawn","debug.cpu_readout":true,"play.demo_played":true,""" +
                """"app.language":"hu"}"""
        val encoded = SettingsCodec.encode(changedSettings)
        assertEquals(parseJson(expected), JsonParse.Parsed(encoded))
        assertEquals(changedSettings, decoded(writeJson(encoded)))
    }

    @Test
    fun Defaults_WriteNothing_AndAreReadFromNothing() {
        assertEquals(Json.Obj(emptyMap()), SettingsCodec.encode(Settings()))
        assertEquals(Settings(), decoded("{}"))
    }

    @Test
    fun DemoPlayed_IsWrittenOnlyWhenTrue_AndReadsFalseWithoutItsRow() {
        assertEquals(Json.Obj(mapOf("play.demo_played" to Json.Bool(true))), SettingsCodec.encode(Settings(demoPlayed = true)))
        assertEquals(Json.Obj(emptyMap()), SettingsCodec.encode(Settings(demoPlayed = false)))
        assertEquals(Settings(demoPlayed = true), decoded("""{"play.demo_played":true}"""))
        assertEquals(Settings(demoPlayed = false), decoded("""{"play.demo_played":false}"""))
        // A file from before the row.
        assertEquals(Settings(showNoteLabels = true, demoPlayed = false), decoded("""{"look.note_labels":true}"""))
    }

    @Test
    fun DemoPlayed_Damaged_ReadsAsFalse_AndIsNoted() {
        for (value in listOf("null", "1", "\"true\"", "[true]")) {
            val found = ArrayList<JsonProblem>()
            val read = decoded("""{"play.demo_played":$value,"look.note_labels":true}""", found)
            assertEquals(Settings(showNoteLabels = true, demoPlayed = false), read, value)
            assertEquals(listOf("settings.play.demo_played" to JsonProblem.Kind.Damage), found.map { it.path to it.kind }, value)
        }
    }

    @Test
    fun EveryChoice_RoundTrips() {
        fun check(settings: Settings) = assertEquals(settings, decoded(writeJson(SettingsCodec.encode(settings))))
        for (theme in ThemeMode.entries) check(Settings(theme = theme))
        for (language in AppLanguage.entries) check(Settings(language = language))
        for (layout in PadLayoutMode.entries) check(Settings(padLayout = layout))
        for (view in PianoView.entries) check(Settings(pianoView = view))
        for (span in GestureSpan.entries) check(Settings(gestureSpan = span))
        for (effect in SlideEffect.entries) check(Settings(slideEffect = effect))
        for (shape in PadShapeMode.entries) check(Settings(padShape = shape))
        for (mode in SnowMode.entries) check(Settings(snowMode = mode))
        for (background in StageBackground.entries) check(Settings(stageBackground = background))
        for (rate in AnimationRate.entries) check(Settings(animationRate = rate))
    }

    @Test
    fun SnowMode_EachWireKeyIsRead_AMissingOrUnknownOneIsTheDefault() {
        val byKey = listOf("hits_paced", "every_hit", "hits_and_background").map { decoded("""{"festive.snow_mode":"$it"}""").snowMode }
        // A removed mode's stored value reads as the default.
        assertEquals(listOf(SnowMode.EveryHit, SnowMode.EveryHit, SnowMode.HitsAndBackground), byKey)
        // A file from before the row.
        assertEquals(SnowMode.EveryHit, decoded("""{"festive.snow_full_screen":true}""").snowMode)
        val found = ArrayList<JsonProblem>()
        assertEquals(SnowMode.EveryHit, decoded("""{"festive.snow_mode":"blizzard"}""", found).snowMode)
        assertEquals(listOf("settings.festive.snow_mode" to JsonProblem.Kind.Difference), found.map { it.path to it.kind })
    }

    @Test
    fun Language_EachWireKeyIsRead_AMissingOrUnknownOneIsTheSystems() {
        val byKey = listOf("system", "hu", "en").map { decoded("""{"app.language":"$it"}""").language }
        assertEquals(listOf(AppLanguage.System, AppLanguage.Hungarian, AppLanguage.English), byKey)
        // A file from before the row.
        assertEquals(AppLanguage.System, decoded("""{"look.theme":"light"}""").language)
        val found = ArrayList<JsonProblem>()
        assertEquals(AppLanguage.System, decoded("""{"app.language":"de"}""", found).language)
        assertEquals(listOf("settings.app.language" to JsonProblem.Kind.Difference), found.map { it.path to it.kind })
    }

    @Test
    fun DifferencesAndDamage_ReadAsDefault_AreNoted_TheRestKept() {
        val found = ArrayList<JsonProblem>()
        val read =
            decoded(
                """{"look.theme":"neon","look.show_pro":"no","look.animation_hz":120,"festive.form_in_ms":12.5,"play.pad_layout":3,""" +
                    """"play.velocity_min":1e999,"debug.cpu_readout":null,"future.switch":true,"look.note_labels":true,""" +
                    """"play.gesture_span":"Long"}""",
                found,
            )
        assertEquals(Settings(showNoteLabels = true), read)
        fun paths(kind: JsonProblem.Kind): Set<String> = found.filter { it.kind == kind }.map { it.path.removePrefix("settings.") }.toSet()
        assertEquals(setOf("look.theme", "look.animation_hz", "future.switch", "play.gesture_span"), paths(JsonProblem.Kind.Difference))
        val damaged = setOf("look.show_pro", "festive.form_in_ms", "play.pad_layout", "play.velocity_min", "debug.cpu_readout")
        assertEquals(damaged, paths(JsonProblem.Kind.Damage))
        assertEquals(emptySet(), paths(JsonProblem.Kind.LeftOut))
    }

    // Each bound is read alone and together, in either order of the file.
    @Test
    fun OutOfRangeOrCrossedNumbers_AreClampedAndOrdered() {
        assertEquals(Settings(minVelocity = 30, maxVelocity = 30), decoded("""{"play.velocity_min":120,"play.velocity_max":10}"""))
        assertEquals(Settings(minVelocity = 30, maxVelocity = 30), decoded("""{"play.velocity_max":-3e10,"play.velocity_min":3e10}"""))
        assertEquals(Settings(mediumFrom = 2, loudFrom = 3), decoded("""{"play.layer_loud_from":-3,"play.layer_medium_from":0}"""))
        assertEquals(Settings(mediumFrom = 126, loudFrom = 127), decoded("""{"play.layer_medium_from":200,"play.layer_loud_from":500}"""))
        assertEquals(Settings(mediumFrom = 90, loudFrom = 91), decoded("""{"play.layer_loud_from":40,"play.layer_medium_from":90}"""))
        assertEquals(Settings(mediumFrom = 10, loudFrom = 20), decoded("""{"play.layer_loud_from":20,"play.layer_medium_from":10}"""))
        assertEquals(HitEnvelope.clampFormOutMs(Int.MAX_VALUE), decoded("""{"festive.form_out_ms":2000000000}""").formOutMs)
    }
}
