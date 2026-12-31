package com.pdcraft.zenezing.effects.statefile

import com.pdcraft.zenezing.domain.catalogue.FxCardId
import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.catalogue.ParameterUnit
import com.pdcraft.zenezing.domain.catalogue.RowSaved
import com.pdcraft.zenezing.domain.catalogue.toJson
import com.pdcraft.zenezing.domain.festive.PadShapeMode
import com.pdcraft.zenezing.domain.festive.SnowMode
import com.pdcraft.zenezing.domain.festive.StageBackground
import com.pdcraft.zenezing.domain.gesture.GestureDirection
import com.pdcraft.zenezing.domain.gesture.GestureMath
import com.pdcraft.zenezing.domain.gesture.GestureSpan
import com.pdcraft.zenezing.domain.gesture.Macro
import com.pdcraft.zenezing.domain.gesture.SlideEffect
import com.pdcraft.zenezing.domain.json.Json
import com.pdcraft.zenezing.domain.json.JsonParse
import com.pdcraft.zenezing.domain.json.parseJson
import com.pdcraft.zenezing.domain.json.writeJson
import com.pdcraft.zenezing.domain.presets.FactoryPresets
import com.pdcraft.zenezing.domain.settings.AnimationRate
import com.pdcraft.zenezing.domain.settings.AppLanguage
import com.pdcraft.zenezing.domain.settings.Settings
import com.pdcraft.zenezing.domain.settings.ThemeMode
import com.pdcraft.zenezing.domain.statefile.StateFile
import com.pdcraft.zenezing.domain.statefile.StateFileCodec
import com.pdcraft.zenezing.domain.statefile.StateFileDecode
import com.pdcraft.zenezing.domain.touch.PadLayoutMode
import com.pdcraft.zenezing.domain.touch.PianoView
import com.pdcraft.zenezing.services.statefile.impl.JvmStateFileSystem
import com.pdcraft.zenezing.services.statefile.impl.PrivateStateFileStore
import com.pdcraft.zenezing.services.statefile.impl.PrivateStateFileStore.Companion.FILE_NAME
import java.io.File
import java.lang.reflect.Modifier
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/** [FULL_STATE_FILE], the file of an older build: read whole, and with each of its nodes damaged in turn. */
@Suppress("FunctionName")
class StateFileNodesTests {
    private val rows = ParameterCatalogue.rows
    private val factory = FactoryPresets.defaultLibrary()
    private val dir: File = createTempDirectory("statefile-nodes").toFile()
    private val full: Json = parsed(FULL_STATE_FILE)
    private val fullLeaves: Map<String, Json> by lazy { leaves(full) }

    @AfterTest
    fun deleteDir() {
        dir.deleteRecursively()
    }

    private fun parsed(text: String): Json = assertIs<JsonParse.Parsed>(parseJson(text)).value

    private fun written(file: StateFile): Json = parsed(StateFileCodec.encode(file, rows, factory).decodeToString())

    // A key renamed or dropped in the code is missing from what is written back; a new one is there too many: add it to the file.
    @Test
    fun FullFile_IsReadWithoutAProblem_AndWrittenBackByteForByte() =
        runTest {
            File(dir, FILE_NAME).writeText(FULL_STATE_FILE)
            val run = AppRun(this, JvmStateFileSystem(dir))
            assertEquals(emptyList(), run.logs.filter { "Difference" in it || "Damage" in it || "LeftOut" in it })
            assertEquals(fullLeaves, leaves(parsed(run.export())))
            assertEquals(writeJson(full), run.export())
            assertTrue(run.import(FULL_STATE_FILE))
            assertEquals(writeJson(full), run.export())
            run.kill()
        }

    // The writer leaves out a setting at its default, so the test above cannot see a new one.
    @Test
    fun FullFile_HasEverySettingAndPhoneRow_AwayFromItsDefault() {
        val decoded = StateFileCodec.decode(FULL_STATE_FILE.encodeToByteArray(), rows, factory)
        val file = assertIs<StateFileDecode.Valid>(decoded).file
        for (field in Settings::class.java.declaredFields.filterNot { Modifier.isStatic(it.modifiers) }) {
            field.isAccessible = true
            assertNotEquals(field.get(Settings()), field.get(file.settings), "add the setting ${field.name} to FULL_STATE_FILE")
        }
        for (row in rows) if (row.saved == RowSaved.Phone) assertNotEquals(row.default, file.phoneRows[row.key], row.key)
    }

    // What a file holds for a choice, a key or a list item: never renamed or reused. A new one is added here.
    @Test
    fun EverySavedName_IsTheOneOfVersion2() {
        val offOn = listOf("off", "on")
        val choices =
            mapOf(
                "delay.mode" to listOf("tape", "ping_pong"),
                "filter.mode" to listOf("manual", "swell"),
                "output.lowcut" to offOn,
                "output.limiter" to listOf("off", "minus_1_db", "minus_3_db", "minus_6_db"),
                "input.damping_curve" to listOf("fade", "hold_third", "hold_two_thirds"),
                "input.pad_buses" to listOf("bus_1", "bus_4", "bus_9"),
            )
        val saved = rows.filter { it.unit == ParameterUnit.Choice && it.saved != RowSaved.Never }
        assertEquals(choices, saved.associate { row -> row.key to row.choices.map { it.wireKey } })
        assertEquals(listOf("dark", "light", "christmas"), ThemeMode.entries.map { it.wireKey })
        assertEquals(listOf("short", "medium", "long", "extra_long"), GestureSpan.entries.map { it.wireKey })
        assertEquals(listOf("off", "crosshair", "magic_trail"), SlideEffect.entries.map { it.wireKey })
        assertEquals(listOf("off", "glow", "pop", "by_hits", "glow_by_hits"), PadShapeMode.entries.map { it.wireKey })
        assertEquals(listOf("system", "hu", "en"), AppLanguage.entries.map { it.wireKey })
        assertEquals(listOf("every_hit", "hits_and_background"), SnowMode.entries.map { it.wireKey })
        assertEquals(listOf("drawn", "painted_village", "moonlit_cabin"), StageBackground.entries.map { it.wireKey })
        val layouts =
            listOf(
                "grid_3x3", "major_15", "pentatonic", "hijaz", "onoleo", "aegean",
                "wicki_compact", "wicki_full", "harmonic_compact", "harmonic_full", "piano",
            )
        assertEquals(layouts, PadLayoutMode.entries.map { it.wireKey })
        assertEquals(listOf("wide", "dense", "two_rows"), PianoView.entries.map { it.wireKey })
        assertEquals(listOf(15, 30, 45, 60, 90), AnimationRate.entries.map { it.hz })
        assertEquals(listOf("up", "down", "left", "right"), GestureDirection.entries.map { it.key })
        assertEquals(listOf("space", "magic", "crunch", "tone"), Macro.entries.map { it.key })
        val cards =
            listOf(
                "instrument", "shape", "gestures", "pitch", "input", "filter", "input_eq", "lofi", "distortion", "delay", "chorus",
                "shimmer", "reverb", "output_eq", "compressor", "output",
            )
        assertEquals(cards, FxCardId.entries.map { it.key })
    }

    /** What is put in a node's place; [damage]: no build writes it, so an import is refused. */
    private class Change(val name: String, val damage: Boolean, val text: String?, val readsAsDefault: Boolean = true)

    private val removed = Change("removed", damage = false, text = null)
    private val ofAnyType =
        listOf(Json.Null, Json.Bool(true), Json.Num(1.0), Json.Str("no_such"), Json.Arr(emptyList()), Json.Obj(emptyMap()))

    /** Every way to spoil the node [value] at [path]. */
    private fun changesOf(path: List<Any>, value: Json): List<Change> {
        val key = path.last()
        val changes = arrayListOf(removed)
        for (other in ofAnyType) {
            // A Release is a number or a text.
            val sameType = other::class == value::class || (key == "release" && (other is Json.Num || other is Json.Str))
            if (!sameType) changes.add(Change("as ${writeJson(other)}", damage = true, text = writeJson(other)))
        }
        if (value is Json.Num) changes.add(Change("as 1e999", damage = true, text = "1e999"))
        // Another age's value; a name, an id and the version have none.
        val isChoice = value is Json.Str && key !in listOf("id", "bank", "nameText", "activeId", "format")
        if (isChoice) changes.add(Change("as an unknown choice", damage = false, text = "\"no_such\""))
        if (value is Json.Num && key != "version") {
            for (far in listOf("1e12", "-1e12")) changes.add(Change("as $far", damage = false, text = far, readsAsDefault = false))
        }
        return changes
    }

    @Test
    fun EachNodeInTurnRemovedNullOrOfAWrongType_TheRestIsKept_AndAnImportTakesDifferencesOnly() =
        runTest {
            var cases = 0
            for ((path, value) in nodes(full)) {
                for (change in changesOf(path, value)) {
                    checkChange(path, change)
                    cases++
                }
            }
            assertTrue(cases > 2_000, "$cases cases")
        }

    private suspend fun checkChange(path: List<Any>, change: Change) {
        val case = "${path.joinToString(".")} ${change.name}"
        // The mark stands in for a text the writer would refuse (1e999).
        val text = writeJson(changed(full, path) { change.text?.let { Json.Str(MARK) } }).replace("\"$MARK\"", change.text.orEmpty())
        val isHeader = path.size == 1 && path[0] in listOf("format", "version")
        val isRequired = isHeader || (path.last() in listOf("id", "bank") && path.size == 4)

        File(dir, FILE_NAME).writeText(text)
        val logs = ArrayList<String>()
        // The factory file is not part of this test, and its absence is logged too.
        val store = PrivateStateFileStore(JvmStateFileSystem(dir), rows, log = { if ("file=$FILE_NAME" in it) logs.add(it) })
        val file = store.load().file
        val import = StateFileCodec.decodeImport(text.encodeToByteArray(), rows, factory)
        if (change.damage || isRequired) {
            assertIs<StateFileDecode.Refused>(import, case)
        } else {
            assertEquals(file, assertIs<StateFileDecode.Valid>(import, case).file, case)
        }
        assertEquals(isHeader, logs.any { "refused" in it }, "$case: $logs")
        if (isHeader) {
            assertEquals(StateFileCodec.defaults(rows, factory), file, case)
        } else {
            assertEquals(change.damage || isRequired, logs.any { "Damage" in it }, "$case: $logs")
            checkRest(path, change, leaves(written(file)), case)
        }
    }

    /**
     * That [found] has all the full file has but what [path] stands for, and there the default. What a number out of range reads as:
     * the E10 and E11 cases of StateFileIntegrationTests.
     */
    private fun checkRest(path: List<Any>, change: Change, found: Map<String, Json>, case: String) {
        val lost = lostWith(path)
        fun Map<String, Json>.rest() = filterKeys { key -> lost.none { key == it || key.startsWith("$it.") || key.startsWith("$it[") } }
        assertEquals(fullLeaves.rest(), found.rest(), case)
        if (!change.readsAsDefault) return
        assertEquals(defaultAt(path), found.under(labelOf(path)), case)
        val row = rows.firstOrNull { it.key == path.last() && path[0] == "presets" }
        if (row != null) assertEquals(row.toJson(row.default), found[labelOf(path)], case)
    }

    private fun Map<String, Json>.under(label: String) = filterKeys { it == label || it.startsWith("$label.") || it.startsWith("$label[") }

    /** What is written at [path] once its value is lost; nothing for a setting, a phone row, a whole Sound or a list item. */
    private fun defaultAt(path: List<Any>): Map<String, Json> {
        val label = labelOf(path)
        val isInSound = path.size > SOUND_DEPTH && path.last() is String && path.last() !in listOf("id", "bank")
        return when {
            label == "presets" || label == "presets.activeId" -> mapOf("presets.activeId" to Json.Str(factory.activeId.value))
            // An amount's default is its target's.
            path.last() == "amount" -> {
                val isBend = fullLeaves[labelOf(path.dropLast(1) + "target")] == Json.Str("pitch_bend")
                val amount = if (isBend) GestureMath.PITCH_BEND_DEFAULT_SEMITONES else GestureMath.MACRO_AMOUNT_DEFAULT_PERCENT
                mapOf(label to Json.Num(amount.toDouble()))
            }
            isInSound -> bareSounds.getValue(path[SOUND_DEPTH - 1] as Int).under(label)
            else -> emptyMap()
        }
    }

    /** By its place in the list: what is written when that Sound has its id and bank alone. */
    private val bareSounds: Map<Int, Map<String, Json>> by lazy {
        val sounds = nodes(full).filter { (path, _) -> path.size == SOUND_DEPTH && path[0] == "presets" }
        sounds.associate { (path, _) ->
            val bare = changed(full, path) { sound -> Json.Obj((sound as Json.Obj).fields.filterKeys { it == "id" || it == "bank" }) }
            val decoded = StateFileCodec.decode(writeJson(bare).encodeToByteArray(), rows, factory)
            path.last() as Int to leaves(written(assertIs<StateFileDecode.Valid>(decoded).file))
        }
    }

    /** The labels of all that a loss of [path] may change. */
    private fun lostWith(path: List<Any>): List<String> {
        val label = labelOf(path)
        val key = path.last()
        val isSound = path.size == SOUND_DEPTH || (path.size == 4 && (key == "id" || key == "bank"))
        return when {
            // Another Sound plays, and the factory Sound that comes back may take a favourite's place.
            isSound -> listOf(labelOf(path.take(3)), "presets.activeId", "presets.presets[own-1].pinned")
            // The range of the amount is the target's.
            key == "target" -> listOf(labelOf(path.dropLast(1)))
            key == "play.layer_medium_from" -> listOf(label, "settings.play.layer_loud_from")
            path == listOf("presets", "presets") -> listOf("presets")
            else -> listOf(label)
        }
    }

    // The tree of the file: a path is the keys and list places from the root.

    private fun nodes(json: Json, path: List<Any> = emptyList()): List<Pair<List<Any>, Json>> =
        when (json) {
            is Json.Obj -> json.fields.flatMap { (key, value) -> listOf(path + key to value) + nodes(value, path + key) }
            is Json.Arr -> json.items.flatMapIndexed { i, item -> listOf(path + i to item) + nodes(item, path + i) }
            is Json.Bool, is Json.Num, is Json.Str, Json.Null -> emptyList()
        }

    /** [json] with what [change] gives for the node at [path], null = without it. */
    private fun changed(json: Json, path: List<Any>, change: (Json) -> Json?): Json {
        fun next(child: Json): Json? = if (path.size == 1) change(child) else changed(child, path.drop(1), change)
        return when (json) {
            is Json.Obj ->
                Json.Obj(json.fields.mapNotNull { (key, value) -> (if (key == path[0]) next(value) else value)?.let { key to it } }.toMap())
            is Json.Arr -> Json.Arr(json.items.mapIndexedNotNull { i, item -> if (i == path[0]) next(item) else item })
            is Json.Bool, is Json.Num, is Json.Str, Json.Null -> error("no node at $path")
        }
    }

    /** A list item's name: a Sound's id, a tab's key; so a lost item does not move the others. */
    private fun itemName(item: Json): String =
        when (item) {
            is Json.Obj -> (item.fields.getValue("id") as Json.Str).value
            is Json.Str -> item.value
            is Json.Arr, is Json.Bool, is Json.Num, Json.Null -> error("no name for $item")
        }

    /** Every value of [json] by its label. */
    private fun leaves(json: Json): Map<String, Json> = LinkedHashMap<String, Json>().also { addLeaves(json, "", it) }

    private fun addLeaves(json: Json, label: String, into: MutableMap<String, Json>) {
        when (json) {
            is Json.Obj -> for ((key, value) in json.fields) addLeaves(value, if (label.isEmpty()) key else "$label.$key", into)
            is Json.Arr -> for (item in json.items) addLeaves(item, "$label[${itemName(item)}]", into)
            is Json.Bool, is Json.Num, is Json.Str, Json.Null -> into[label] = json
        }
    }

    private fun labelOf(path: List<Any>): String {
        var at = full
        var label = ""
        for (step in path) {
            when (val json = at) {
                is Json.Obj -> {
                    label = "$label.$step".removePrefix(".")
                    at = json.fields.getValue(step as String)
                }
                is Json.Arr -> {
                    at = json.items[step as Int]
                    label = "$label[${itemName(at)}]"
                }
                is Json.Bool, is Json.Num, is Json.Str, Json.Null -> error("no node at $path")
            }
        }
        return label
    }

    private companion object {
        const val MARK = "@changed@"

        /** The length of a Sound's path: `presets`, `presets`, its place. */
        const val SOUND_DEPTH = 3
    }
}
