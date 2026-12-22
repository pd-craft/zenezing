package com.pdcraft.zenezing.domain.statefile

import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.json.Json
import com.pdcraft.zenezing.domain.json.JsonParse
import com.pdcraft.zenezing.domain.json.JsonProblem
import com.pdcraft.zenezing.domain.json.parseJson
import com.pdcraft.zenezing.domain.json.writeJson
import com.pdcraft.zenezing.domain.presets.FactoryPresets
import com.pdcraft.zenezing.domain.presets.PresetDocument
import com.pdcraft.zenezing.domain.presets.PresetLibrary
import com.pdcraft.zenezing.domain.presets.PresetName
import com.pdcraft.zenezing.domain.settings.AnimationRate
import com.pdcraft.zenezing.domain.settings.Settings
import com.pdcraft.zenezing.domain.settings.ThemeMode
import com.pdcraft.zenezing.domain.touch.PadLayoutMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

@Suppress("FunctionName")
class StateFileCodecTests {
    private val rows = ParameterCatalogue.rows
    private val factory = FactoryPresets.defaultLibrary()

    private fun PresetLibrary.with(sound: PresetDocument): PresetLibrary =
        copy(presets = presets.map { if (it.id == sound.id) sound else it })

    private val edited = factory.presets[1].copy(name = PresetName.Typed("Mine"), rows = mapOf("reverb.mix" to 40f, "delay.mode" to 1f))

    private val file =
        StateFile(
            Settings(ThemeMode.Dark, padLayout = PadLayoutMode.WickiFull, animationRate = AnimationRate.Hz30, showPro = false),
            phoneRows = mapOf("output.lowcut" to 1f, "output.limiter" to 0f),
            library = factory.with(edited).copy(activeId = edited.id),
        )

    private fun encode(file: StateFile): String = StateFileCodec.encode(file, rows, factory).decodeToString()

    private fun decode(text: String, factory: PresetLibrary = this.factory): StateFileDecode =
        StateFileCodec.decode(text.encodeToByteArray(), rows, factory)

    private fun valid(text: String, factory: PresetLibrary = this.factory): StateFile =
        assertIs<StateFileDecode.Valid>(decode(text, factory)).file

    private fun refused(text: String): String = assertIs<StateFileDecode.Refused>(decode(text)).reason

    private fun root(text: String = encode(file)): Map<String, Json> =
        (assertIs<JsonParse.Parsed>(parseJson(text)).value as Json.Obj).fields

    private fun Map<String, Json>.obj(key: String): Map<String, Json> = (getValue(key) as Json.Obj).fields

    private fun text(fields: Map<String, Json>): String = writeJson(Json.Obj(fields))

    // The saved Sound comes back whole (every row written), so a second pass is the exact round trip.
    @Test
    fun EncodeThenDecode_GivesTheSameState() {
        val read = valid(encode(file))
        assertEquals(file.settings, read.settings)
        assertEquals(file.phoneRows, read.phoneRows)
        assertEquals(edited.id, read.library.activeId)
        val sound = read.library.activePreset()
        assertEquals(edited, sound.copy(rows = sound.rows.filterKeys { it in edited.rows }))
        assertEquals(factory.presets - factory.presets[1], read.library.presets - sound)
        assertEquals(read, valid(encode(read)))
    }

    @Test
    fun Encode_Header_AndPhoneRowsByWireKey() {
        val fields = root()
        assertEquals(Json.Str("zenezing-state"), fields["format"])
        assertEquals(Json.Num(2.0), fields["version"])
        assertEquals(Json.Str("dark"), fields.obj("settings")["look.theme"])
        assertEquals(mapOf<String, Json>("output.lowcut" to Json.Str("on"), "output.limiter" to Json.Str("off")), fields.obj("phoneRows"))
    }

    @Test
    fun Defaults_GiveEmptySections_AndReadBack() {
        val defaults = StateFileCodec.defaults(rows, factory)
        val text = encode(defaults)
        val sections = """"settings":{},"phoneRows":{},"presets":{"activeId":"factory-recorder","presets":[]}"""
        assertEquals("""{"format":"zenezing-state","version":2,$sections}""", text)
        assertEquals(defaults, valid(text))
        assertEquals(mapOf("output.lowcut" to 0f, "output.limiter" to 2f), defaults.phoneRows)
    }

    // A build with another factory file: the untouched Sounds follow it, the touched one keeps what it was.
    @Test
    fun ChangedFactory_MovesUntouchedSoundsOnly() {
        val newer = factory.copy(presets = factory.presets.map { it.copy(rows = mapOf("reverb.mix" to 11f)) })
        val read = valid(encode(file), newer)
        assertEquals(11f, read.library.presets[0].rows["reverb.mix"])
        assertEquals(40f, read.library.activePreset().rows["reverb.mix"])
    }

    // A build with other defaults: the file holds every row of a touched Sound, so none reads a new default.
    @Test
    fun ChangedRowDefaults_LeaveATouchedSoundAsItWas() {
        val otherDefaults = rows.map { it.copy(default = if (it.default == it.max) it.min else it.max) }
        val before = valid(encode(file)).library.activePreset()
        val read = assertIs<StateFileDecode.Valid>(StateFileCodec.decode(encode(file).encodeToByteArray(), otherDefaults, factory)).file
        assertEquals(before, read.library.activePreset())
        assertEquals(rows.first { it.key == "delay.time" }.default, before.rows["delay.time"])
    }

    @Test
    fun ShuffledKeyOrder_DecodesTheSame() {
        fun shuffled(json: Json): Json =
            when (json) {
                is Json.Obj -> Json.Obj(json.fields.entries.reversed().associate { it.key to shuffled(it.value) })
                is Json.Arr, is Json.Bool, is Json.Num, is Json.Str, Json.Null -> json
            }
        assertEquals(valid(encode(file)), valid(writeJson(shuffled(Json.Obj(root())))))
    }

    @Test
    fun UnknownKeysAndChoices_Skipped_TheRestKept() {
        val fields = root().toMutableMap()
        fields["settings"] = Json.Obj(fields.obj("settings") + ("future.switch" to Json.Bool(true)))
        fields["phoneRows"] =
            Json.Obj(mapOf("output.lowcut" to Json.Str("on"), "output.limiter" to Json.Str("minus_9_db"), "delay.mix" to Json.Num(3.0)))
        fields["presets"] = Json.Obj(fields.obj("presets") + ("future" to Json.Num(3.0)))
        fields["comment"] = Json.Str("take state")
        val read = valid(text(fields))
        assertEquals(file.settings, read.settings)
        assertEquals(mapOf("output.lowcut" to 1f, "output.limiter" to 2f), read.phoneRows)
        assertEquals(valid(encode(file)).library, read.library)
    }

    @Test
    fun OtherVersions_NotRead() {
        fun withVersion(version: Json): String = text(root() + ("version" to version))
        assertEquals(StateFileDecode.Newer(3), decode(withVersion(Json.Num(3.0))))
        assertEquals("version 1 is older than 2", refused(withVersion(Json.Num(1.0))))
        for (bad in listOf(Json.Num(0.0), Json.Num(-2.0), Json.Num(2.5), Json.Num(3e10), Json.Str("2"), Json.Null)) {
            assertEquals("missing or bad version", refused(withVersion(bad)))
        }
        assertEquals("missing or bad version", refused(text(root() - "version")))
    }

    // A newer file's sections may have another shape: its version is read before them.
    @Test
    fun NewerVersion_WithoutThisVersionsSections_IsNewer() {
        assertEquals(StateFileDecode.Newer(9), decode("""{"format":"zenezing-state","version":9,"settings":[]}"""))
    }

    @Test
    fun WrongFormatTooLargeBadUtf8OrBadJson_IsRefused() {
        assertEquals("format is not zenezing-state", refused(text(root() + ("format" to Json.Str("zenezing-presets")))))
        assertEquals("not a JSON object", refused("[1,2]"))
        assertTrue(refused("{\"format\":").startsWith("not JSON"))
        assertTrue(refused("[".repeat(5_000)).startsWith("not JSON"))
        val badUtf8 = encode(file).encodeToByteArray().also { it[it.size / 2] = 0xFF.toByte() }
        assertEquals(StateFileDecode.Refused("not UTF-8"), StateFileCodec.decode(badUtf8, rows, factory))
        assertTrue(refused(encode(file) + " ".repeat(StateFileCodec.MAX_FILE_BYTES)).startsWith("file exceeds"))
    }

    @Test
    fun ByteOrderMark_IsSkipped() {
        assertEquals(valid(encode(file)), valid("\uFEFF" + encode(file)))
    }

    @Test
    fun MissingOrUnreadableSection_ReadsAsDefaults_TheRestKept() {
        val whole = valid(encode(file))
        val defaults = StateFileCodec.defaults(rows, factory)
        for (bad in listOf(null, Json.Null, Json.Num(1.0))) {
            fun without(key: String): StateFile = valid(text(if (bad == null) root() - key else root() + (key to bad)))
            assertEquals(whole.copy(settings = defaults.settings), without("settings"))
            assertEquals(whole.copy(phoneRows = defaults.phoneRows), without("phoneRows"))
            assertEquals(whole.copy(library = factory), without("presets"))
        }
    }

    // The private file loses the damaged item only; an import with it is refused, one with mere differences is not.
    @Test
    fun Damage_CostsThePrivateFileOneItem_AndRefusesAnImport() {
        fun import(text: String): StateFileDecode = StateFileCodec.decodeImport(text.encodeToByteArray(), rows, factory)
        val good = encode(file)
        assertEquals(StateFileDecode.Valid(valid(good), emptyList()), import(good))

        val other = good.replace(""""output.lowcut":"on"""", """"output.lowcut":"half"""")
        val withoutLowCut = valid(good).copy(phoneRows = file.phoneRows + ("output.lowcut" to 0f))
        assertEquals(withoutLowCut, assertIs<StateFileDecode.Valid>(import(other)).file)

        val damaged = good.replace(""""output.lowcut":"on"""", """"output.lowcut":1e999""")
        val problem = JsonProblem("phoneRows.output.lowcut", JsonProblem.Kind.Damage, "not a text")
        assertEquals(StateFileDecode.Valid(withoutLowCut, listOf(problem)), decode(damaged))
        assertEquals(StateFileDecode.Refused("Damage at phoneRows.output.lowcut: not a text"), import(damaged))
        assertIs<StateFileDecode.Refused>(import(text(root() + ("settings" to Json.Null))))
        assertIs<StateFileDecode.Refused>(import("{"))
    }

    // A short file may leave every value out, but the app saves its Sounds whole: accepted, it could never be written.
    @Test
    fun ImportThatWouldBeTooLargeToSave_IsRefused() {
        fun import(sounds: Int): StateFileDecode {
            val list = (0 until sounds).joinToString(",") { """{"id":"own-$it","bank":"cello"}""" }
            val text = """{"format":"zenezing-state","version":2,"presets":{"presets":[$list]}}"""
            assertTrue(text.length < StateFileCodec.MAX_FILE_BYTES)
            return StateFileCodec.decodeImport(text.encodeToByteArray(), rows, factory)
        }
        val accepted = assertIs<StateFileDecode.Valid>(import(sounds = 100)).file
        assertTrue(StateFileCodec.encode(accepted, rows, factory).size <= StateFileCodec.MAX_FILE_BYTES)
        assertIs<StateFileDecode.Refused>(import(sounds = 1_000))
    }

    // No JSON at all, unlike 1e999: the text is refused whole.
    @Test
    fun BareNaNOrInfinity_IsRefused() {
        for (bad in listOf("NaN", "-NaN", "Infinity", "-Infinity")) {
            val text = encode(file).replace(""""look.animation_hz":30""", """"look.animation_hz":$bad""")
            assertTrue(refused(text).startsWith("not JSON"), bad)
        }
    }

    @Test
    fun ProblemLines_AreLimited() {
        val problem = JsonProblem("a", JsonProblem.Kind.Difference, "unknown key")
        assertEquals(emptyList(), problemLines("f", emptyList()))
        assertEquals(listOf("ZENEZING statefile: file=f Difference at a: unknown key"), problemLines("f", listOf(problem)))
        val lines = problemLines("f", List(25) { problem })
        assertEquals(21, lines.size)
        assertEquals("ZENEZING statefile: file=f 5 more problems", lines.last())
    }
}
