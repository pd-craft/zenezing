package com.pdcraft.zenezing.domain.statefile

import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.json.Json
import com.pdcraft.zenezing.domain.json.JsonParse
import com.pdcraft.zenezing.domain.json.parseJson
import com.pdcraft.zenezing.domain.json.writeJson
import com.pdcraft.zenezing.domain.presets.FactoryPresets
import com.pdcraft.zenezing.domain.presets.PresetCodec
import com.pdcraft.zenezing.domain.presets.PresetLibrary
import com.pdcraft.zenezing.domain.presets.PresetName
import com.pdcraft.zenezing.domain.settings.AnimationRate
import com.pdcraft.zenezing.domain.settings.Settings
import com.pdcraft.zenezing.domain.settings.SettingsCodec
import com.pdcraft.zenezing.domain.settings.StoredSettings
import com.pdcraft.zenezing.domain.settings.ThemeMode
import com.pdcraft.zenezing.domain.touch.PadLayoutMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

@Suppress("FunctionName")
class StateFileCodecTests {
    private val rows = ParameterCatalogue.rows

    private val library: PresetLibrary =
        FactoryPresets.defaultLibrary().let { factory ->
            val second = factory.presets[1]
            factory.copy(
                activeId = second.id,
                presets =
                    factory.presets.map {
                        if (it.id == second.id) it.copy(name = PresetName.Typed("Mine"), rows = mapOf("reverb.mix" to 40f)) else it
                    },
            )
        }

    private val file =
        StateFile(
            StoredSettings(
                Settings(ThemeMode.Dark, padLayout = PadLayoutMode.WickiFull, animationRate = AnimationRate.Hz30, showPro = false),
                lowCut = 1f,
                limiter = 0.5f,
            ),
            library,
        )

    private fun valid(text: String): StateFile = assertIs<StateFileDecode.Valid>(StateFileCodec.decode(text, rows)).file

    private fun refused(text: String): String = assertIs<StateFileDecode.Refused>(StateFileCodec.decode(text, rows)).reason

    private fun root(text: String = StateFileCodec.encode(file)): Map<String, Json> =
        (assertIs<JsonParse.Parsed>(parseJson(text)).value as Json.Obj).fields

    private fun Map<String, Json>.obj(key: String): Map<String, Json> = (getValue(key) as Json.Obj).fields

    private fun text(fields: Map<String, Json>): String = writeJson(Json.Obj(fields))

    @Test
    fun EncodeThenDecode_GivesTheSameSettingsAndLibrary() {
        val read = valid(StateFileCodec.encode(file))
        assertEquals(file, read)
        assertEquals(PresetName.Typed("Mine"), read.library.activePreset().name)
        assertEquals(40f, read.library.activePreset().rows["reverb.mix"])
    }

    @Test
    fun Encode_WritesTheHeaderEverySettingsKeyAndTheLibraryObject() {
        val fields = root()
        assertEquals(Json.Str("zenezing-state"), fields["format"])
        assertEquals(Json.Num(1.0), fields["version"])
        assertEquals(SettingsCodec.encode(file.settings).keys, fields.obj("settings").keys)
        assertEquals(Json.Str("dark"), fields.obj("settings")["theme"])
        assertEquals(parseJson(PresetCodec.encodeLibrary(library)), JsonParse.Parsed(fields.getValue("presets")))
    }

    @Test
    fun ShuffledKeyOrder_DecodesTheSame() {
        val fields = root()
        val settings = fields.obj("settings").entries.reversed().associate { it.key to it.value }
        val presets = fields.obj("presets").entries.reversed().associate { it.key to it.value }
        val shuffled = linkedMapOf<String, Json>("presets" to Json.Obj(presets), "settings" to Json.Obj(settings))
        shuffled["version"] = fields.getValue("version")
        shuffled["format"] = fields.getValue("format")
        assertEquals(file, valid(text(shuffled)))
    }

    @Test
    fun MissingSettingsKey_ReadsItsDefault() {
        val fields = root().toMutableMap()
        fields["settings"] = Json.Obj(fields.obj("settings") - "theme" - "animation_hz")
        val read = valid(text(fields))
        assertEquals(Settings().theme, read.settings.settings.theme)
        assertEquals(AnimationRate.DEFAULT, read.settings.settings.animationRate)
        assertEquals(PadLayoutMode.WickiFull, read.settings.settings.padLayout)
    }

    @Test
    fun UnknownKeys_SkippedInSettingsAndAtTop_KeptInPresets() {
        val fields = root().toMutableMap()
        fields["settings"] = Json.Obj(fields.obj("settings") + ("future_switch" to Json.Bool(true)))
        fields["presets"] = Json.Obj(fields.obj("presets") + ("futureLibraryKey" to Json.Num(3.0)))
        fields["comment"] = Json.Str("take state")
        val read = valid(text(fields))
        assertEquals(file.settings, read.settings)
        assertEquals(Json.Num(3.0), read.library.unknownFields["futureLibraryKey"])
    }

    @Test
    fun NewerFileVersion_IsRefused() {
        val fields = root().toMutableMap()
        fields["version"] = Json.Num((StateFileCodec.VERSION + 1).toDouble())
        assertTrue("newer" in refused(text(fields)))
    }

    @Test
    fun VersionBelowOne_IsRefused() {
        for (version in listOf(0.0, -1.0)) {
            val fields = root().toMutableMap()
            fields["version"] = Json.Num(version)
            assertEquals("missing or bad version", refused(text(fields)))
        }
    }

    @Test
    fun NewerSettingsSchemaOrPresetSchema_IsRefused() {
        val settingsNewer = root().toMutableMap()
        settingsNewer["settings"] =
            Json.Obj(settingsNewer.obj("settings") + ("schema_version" to Json.Num((SettingsCodec.SCHEMA_VERSION + 1).toDouble())))
        assertTrue(refused(text(settingsNewer)).startsWith("settings schema_version"))
        val presetsNewer = root().toMutableMap()
        presetsNewer["presets"] =
            Json.Obj(presetsNewer.obj("presets") + ("schemaVersion" to Json.Num((PresetLibrary.CURRENT_SCHEMA_VERSION + 1).toDouble())))
        assertTrue(refused(text(presetsNewer)).startsWith("presets schemaVersion"))
    }

    @Test
    fun WrongFormatNonObjectOrBadJson_IsRefused() {
        val fields = root().toMutableMap()
        fields["format"] = Json.Str("zenezing-presets")
        assertEquals("format is not zenezing-state", refused(text(fields)))
        assertEquals("not a JSON object", refused("[1,2]"))
        assertTrue(refused("{\"format\":").startsWith("not JSON"))
        val noPresets = root() - "presets"
        assertEquals("presets object missing", refused(text(noPresets)))
    }
}
