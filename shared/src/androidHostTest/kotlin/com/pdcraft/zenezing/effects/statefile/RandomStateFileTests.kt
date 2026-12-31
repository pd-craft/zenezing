package com.pdcraft.zenezing.effects.statefile

import com.pdcraft.zenezing.domain.bank.BANK_PIANO
import com.pdcraft.zenezing.domain.bank.BankId
import com.pdcraft.zenezing.domain.bank.FIRST_BANK
import com.pdcraft.zenezing.domain.catalogue.Effect
import com.pdcraft.zenezing.domain.catalogue.FxCardId
import com.pdcraft.zenezing.domain.catalogue.MacroStrengths
import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.catalogue.ParameterRow
import com.pdcraft.zenezing.domain.catalogue.ParameterUnit
import com.pdcraft.zenezing.domain.catalogue.RowSaved
import com.pdcraft.zenezing.domain.catalogue.clamp
import com.pdcraft.zenezing.domain.festive.HitEnvelope
import com.pdcraft.zenezing.domain.festive.PadShapeStyle
import com.pdcraft.zenezing.domain.gesture.GestureDirection
import com.pdcraft.zenezing.domain.gesture.GestureMath
import com.pdcraft.zenezing.domain.gesture.GestureRelease
import com.pdcraft.zenezing.domain.gesture.GestureSlot
import com.pdcraft.zenezing.domain.gesture.GestureSlots
import com.pdcraft.zenezing.domain.gesture.GestureTarget
import com.pdcraft.zenezing.domain.gesture.Macro
import com.pdcraft.zenezing.domain.gesture.MacroPositions
import com.pdcraft.zenezing.domain.json.JsonProblem
import com.pdcraft.zenezing.domain.pitch.PitchMath
import com.pdcraft.zenezing.domain.pitch.PitchState
import com.pdcraft.zenezing.domain.presets.FactoryPresets
import com.pdcraft.zenezing.domain.presets.PresetDocument
import com.pdcraft.zenezing.domain.presets.PresetId
import com.pdcraft.zenezing.domain.presets.PresetLibrary
import com.pdcraft.zenezing.domain.presets.PresetName
import com.pdcraft.zenezing.domain.presets.clampPresetName
import com.pdcraft.zenezing.domain.presets.withinPinLimit
import com.pdcraft.zenezing.domain.settings.Settings
import com.pdcraft.zenezing.domain.statefile.StateFile
import com.pdcraft.zenezing.domain.statefile.StateFileCodec
import com.pdcraft.zenezing.domain.statefile.StateFileDecode
import com.pdcraft.zenezing.domain.touch.HitStrength
import com.pdcraft.zenezing.services.state.api.BankState
import com.pdcraft.zenezing.services.state.api.StateImported
import com.pdcraft.zenezing.services.statefile.impl.JvmStateFileSystem
import com.pdcraft.zenezing.services.statefile.impl.PrivateStateFileStore
import com.pdcraft.zenezing.services.statefile.impl.PrivateStateFileStore.Companion.FILE_NAME
import java.io.File
import java.lang.reflect.Modifier
import kotlin.enums.enumEntries
import kotlin.io.path.createTempDirectory
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/** Any state the app can hold comes back from its file as it was, and gives the same text again (E19 of the state file's cases). */
@Suppress("FunctionName")
class RandomStateFileTests {
    private val rows = ParameterCatalogue.rows
    private val factory = FactoryPresets.defaultLibrary()
    private val dir: File = createTempDirectory("statefile-random").toFile()

    @AfterTest
    fun deleteDir() {
        dir.deleteRecursively()
    }

    /** What can be heard or seen of [sound], every row filled in and -0 as 0: a list, whose floats are compared bit by bit. */
    private fun contentOf(sound: PresetDocument): List<Any> =
        listOf(sound.id, sound.name, sound.pinned, sound.bank, sound.visibleFxTabs, sound.pitch) +
            rows.filter { it.saved == RowSaved.Sound }.map { (sound.rows[it.key] ?: it.default) + 0f } +
            GestureDirection.entries.map(sound.gestures::of).flatMap { listOf(it.target, it.amount + 0f, it.release) } +
            Macro.entries.map { sound.macros.of(it) + 0f } +
            // Resonator has no card, so its strength is never written.
            (Effect.entries - Effect.Resonator).map { sound.macroStrengths.percent(it) + 0f }

    @Test
    fun E19_AnyState_ReadsBackAsItWas_AndSavingItAgainGivesTheSameBytes() =
        runTest {
            val settings = ArrayList<Settings>()
            val values = rows.associate { it.key to HashSet<Float>() }
            forEachSeed(STATES) { seed ->
                val file = RandomStates(Random(seed), rows, factory).next()
                val bytes = StateFileCodec.encode(file, rows, factory)
                File(dir, FILE_NAME).writeBytes(bytes)
                val logs = ArrayList<String>()
                val store = PrivateStateFileStore(JvmStateFileSystem(dir), rows, log = { if ("file=$FILE_NAME" in it) logs.add(it) })
                val read = store.load().file
                assertEquals(emptyList(), logs)
                assertEquals(file.settings, read.settings)
                assertEquals(file.phoneRows, read.phoneRows)
                assertEquals(file.library.activeId, read.library.activeId)
                val sounds = file.library.presets.associateBy({ it.id }, ::contentOf)
                assertEquals(sounds, read.library.presets.associateBy({ it.id }, ::contentOf))
                val again = StateFileCodec.encode(read, rows, factory)
                assertEquals(bytes.decodeToString(), again.decodeToString())

                settings.add(file.settings)
                for (row in rows) file.phoneRows[row.key]?.let(values.getValue(row.key)::add)
                for (sound in file.library.presets) for ((key, value) in sound.rows) values.getValue(key).add(value)
            }
            checkReach(settings, values)
        }

    /** [check] for each seed; whatever goes wrong in it, a throw included, names the seed. */
    @Suppress("TooGenericExceptionCaught") // It is passed on.
    private inline fun forEachSeed(count: Int, check: (Int) -> Unit) {
        for (seed in 0 until count) {
            try {
                check(seed)
            } catch (failure: Throwable) {
                throw AssertionError("seed $seed: $failure", failure)
            }
        }
    }

    // Else a new setting or row would be left out of the proof.
    private fun checkReach(settings: List<Settings>, values: Map<String, Set<Float>>) {
        for (field in Settings::class.java.declaredFields.filterNot { Modifier.isStatic(it.modifiers) }) {
            field.isAccessible = true
            assertTrue(settings.map(field::get).distinct().size > 1, "RandomStates never changes the setting ${field.name}")
        }
        for (row in rows.filter { it.saved != RowSaved.Never }) {
            val reached = values.getValue(row.key)
            val due = if (row.unit == ParameterUnit.Choice) row.choices.indices.map { it.toFloat() } else listOf(row.min, row.max)
            assertTrue(reached.containsAll(due), "${row.key}: not every one of $due")
        }
    }

    @Test
    fun AnyImportedState_SurvivesARestart() =
        runTest {
            forEachSeed(IMPORTS) { seed ->
                val file = RandomStates(Random(seed), rows, factory).next()
                val run = AppRun(this, JvmStateFileSystem(dir))
                run.act(StateImported(file.settings, file.phoneRows, file.library))
                val seen = run.seen()
                run.close()
                val next = AppRun(this, JvmStateFileSystem(dir))
                assertEquals(seen, next.seen())
                next.kill()
            }
        }

    // The parser's own cases are StateFileCodecTests'; this is any damage, through the whole app.
    @Test
    fun RandomDamage_TheAppStarts_AndAnImportIsTakenWholeOrNotAtAll() =
        runTest {
            var taken = 0
            forEachSeed(DAMAGED) { seed ->
                val random = Random(seed)
                val bytes = damaged(StateFileCodec.encode(RandomStates(random, rows, factory).next(), rows, factory), random)

                // As the private file: the app starts, plays, and finds the same after a restart.
                clearDir()
                File(dir, FILE_NAME).writeBytes(bytes)
                val start = AppRun(this, JvmStateFileSystem(dir))
                assertIs<BankState.Ready>(start.state.bank)
                start.hit()
                val started = start.seen()
                start.close()
                val restart = AppRun(this, JvmStateFileSystem(dir))
                assertEquals(started, restart.seen())
                restart.kill()

                // As an import.
                clearDir()
                val run = AppRun(this, JvmStateFileSystem(dir))
                val before = run.state
                if (run.import(bytes)) {
                    taken++
                    val read = assertIs<StateFileDecode.Valid>(StateFileCodec.decode(bytes, rows, factory))
                    assertEquals(emptyList(), read.problems.filter { it.kind == JsonProblem.Kind.Damage })
                    val seen = run.seen()
                    run.close()
                    val next = AppRun(this, JvmStateFileSystem(dir))
                    assertEquals(seen, next.seen())
                    next.kill()
                } else {
                    assertTrue(before === run.state)
                    run.kill()
                }
            }
            // Both ways out were reached, else the damage is too weak or too strong to prove anything.
            assertTrue(taken in 1 until DAMAGED, "$taken of $DAMAGED imports taken")
        }

    private fun clearDir() = dir.listFiles().orEmpty().forEach { it.deleteRecursively() }

    /** [bytes] with one to three random damages: in every other file values replaced, else bytes changed, cut, doubled or put in. */
    private fun damaged(bytes: ByteArray, random: Random): ByteArray {
        val replacesValues = random.nextBoolean()
        return (1..random.nextInt(1, 4)).fold(bytes) { result, _ ->
            if (replacesValues) withValueReplaced(result.decodeToString(), random).encodeToByteArray() else withBytesDamaged(result, random)
        }
    }

    private fun withBytesDamaged(bytes: ByteArray, random: Random): ByteArray {
        if (bytes.isEmpty()) return bytes
        val from = random.nextInt(bytes.size)
        val to = minOf(bytes.size, from + random.nextInt(1, 40))
        val head = bytes.copyOfRange(0, from)
        val tail = bytes.copyOfRange(to, bytes.size)
        return when (random.nextInt(5)) {
            0 -> head + junk(to - from, random) + tail
            1 -> head + tail
            2 -> bytes.copyOfRange(0, to) + bytes.copyOfRange(from, bytes.size)
            3 -> head + junk(random.nextInt(1, 40), random) + bytes.copyOfRange(from, bytes.size)
            else -> head
        }
    }

    // Any bytes are nearly always refused as no UTF-8; JSON's own characters get past that.
    private fun junk(size: Int, random: Random): ByteArray =
        if (random.nextInt(4) == 0) random.nextBytes(size) else ByteArray(size) { JSON_CHARS.random(random).code.toByte() }

    // Still well-formed JSON, but for the deep nesting: the damage reaches the readers behind the parser.
    private fun withValueReplaced(text: String, random: Random): String {
        val value = Regex("""(?<=:)(-?[0-9.eE+-]+|true|false|"[^"\\]*")""").findAll(text).toList().randomOrNull(random) ?: return text
        return text.replaceRange(value.range, VALUES.random(random))
    }

    private companion object {
        const val STATES = 300
        const val IMPORTS = 40
        const val DAMAGED = 200
        const val JSON_CHARS = """{}[]:,"\ -+.0123456789eEtrufalsn"""
        val VALUES = listOf("null", "-1", "0", "1e999", "-1e38", "99999999999", "true", "\"\"", "\"x\"", "[]", "{}", "[".repeat(5_000))
    }
}

/** States with any valid value in every saved place, the ends of each range and -0 often among them. */
private class RandomStates(private val random: Random, private val rows: List<ParameterRow>, private val factory: PresetLibrary) {
    private val banks = listOf(FIRST_BANK, BANK_PIANO, BankId("gone \"bank\""))

    fun next(): StateFile {
        val phoneRows = rows.filter { it.saved == RowSaved.Phone }.associate { it.key to value(it) + 0f }
        return StateFile(settings(), phoneRows, library())
    }

    private inline fun <reified T : Enum<T>> entry(): T = enumEntries<T>().random(random)

    private fun float(min: Float, max: Float): Float =
        when (random.nextInt(6)) {
            0 -> min
            1 -> max
            2 -> (-0f).coerceIn(min, max)
            3 -> Float.MIN_VALUE.coerceIn(min, max)
            else -> (min + random.nextFloat() * (max - min)).coerceIn(min, max)
        }

    private fun value(row: ParameterRow): Float = row.clamp(float(row.min, row.max))

    private fun settings(): Settings {
        val max = random.nextInt(Settings.MIN_MAX_VELOCITY, HitStrength.MAX + 1)
        val medium = random.nextInt(HitStrength.MIN + 1, HitStrength.MAX)
        return Settings(
            theme = entry(),
            minVelocity = random.nextInt(HitStrength.MIN, max + 1),
            maxVelocity = max,
            mediumFrom = medium,
            loudFrom = random.nextInt(medium + 1, HitStrength.MAX + 1),
            showFxTabs = random.nextBoolean(),
            padLayout = entry(),
            pianoView = entry(),
            showNoteLabels = random.nextBoolean(),
            gestureSpan = entry(),
            slideEffect = entry(),
            padShape = entry(),
            formInMs = random.nextInt(HitEnvelope.FORM_IN_MIN_MS, HitEnvelope.FORM_IN_MAX_MS + 1),
            formOutMs = random.nextInt(HitEnvelope.FORM_OUT_MIN_MS, HitEnvelope.FORM_OUT_MAX_MS + 1),
            formHits = random.nextInt(PadShapeStyle.FORM_HITS_MIN, PadShapeStyle.FORM_HITS_MAX + 1),
            sparkles = random.nextBoolean(),
            cpuReadout = random.nextBoolean(),
            animationRate = entry(),
            showPro = random.nextBoolean(),
            fullScreenSnow = random.nextBoolean(),
            snowMode = entry(),
            stageBackground = entry(),
            demoPlayed = random.nextBoolean(),
            language = entry(),
        )
    }

    /** Any characters, lone surrogates and control characters among them. */
    private fun text(): String {
        val length = 1 + random.nextInt(14)
        return CharArray(length) { if (random.nextBoolean()) CHARS.random(random) else random.nextInt(0x10000).toChar() }.concatToString()
    }

    // The factory Sounds all stay in their order, as no control deletes or moves one; own Sounds stand anywhere among them.
    private fun library(): PresetLibrary {
        val own = List(random.nextInt(5)) { text() }.filter { it.isNotBlank() }.distinct().map(::PresetId)
        val sounds = factory.presets.mapTo(ArrayList()) { if (random.nextInt(3) == 0) it else sound(it.id) }
        for (id in own) sounds.add(random.nextInt(sounds.size + 1), sound(id))
        val presets = withinPinLimit(sounds)
        return PresetLibrary(presets.random(random).id, presets)
    }

    private fun sound(id: PresetId): PresetDocument {
        val typed = clampPresetName(text()).takeIf { it.isNotEmpty() }?.let(PresetName::Typed)
        return PresetDocument(
            id = id,
            name = listOfNotNull(typed, PresetName.Default(random.nextInt(1, Int.MAX_VALUE)), PresetName.Factory).random(random),
            pinned = random.nextBoolean(),
            bank = banks.random(random),
            rows = rows.filter { it.saved == RowSaved.Sound && random.nextInt(8) != 0 }.associate { it.key to value(it) },
            visibleFxTabs = FxCardId.entries.filterTo(HashSet()) { random.nextBoolean() },
            pitch =
                PitchState(
                    transpose = random.nextInt(PitchMath.MIN_TRANSPOSE, PitchMath.MAX_TRANSPOSE + 1),
                    octave = random.nextInt(PitchMath.MIN_OCTAVE, PitchMath.MAX_OCTAVE + 1),
                    fineTuneCents = random.nextInt(PitchMath.MIN_FINE_TUNE_CENTS, PitchMath.MAX_FINE_TUNE_CENTS + 1),
                ),
            gestures = GestureDirection.entries.fold(GestureSlots.OFF) { slots, direction -> slots.with(direction, slot()) },
            macros = Macro.entries.fold(MacroPositions()) { macros, macro -> macros.with(macro, float(0f, 1f)) },
            // Resonator has no card, so its strength is never written.
            macroStrengths =
                (Effect.entries - Effect.Resonator).fold(MacroStrengths.FULL) { strengths, effect ->
                    strengths.with(effect, float(0f, MacroStrengths.FULL_PERCENT))
                },
        )
    }

    private fun slot(): GestureSlot {
        val target =
            when (random.nextInt(3)) {
                0 -> GestureTarget.Off
                1 -> GestureTarget.MacroTarget(entry())
                else -> GestureTarget.PitchBend(reverse = random.nextBoolean())
            }
        val glide = GestureRelease.Glide(random.nextInt(GestureMath.GLIDE_MIN_MS, GestureMath.GLIDE_MAX_MS + 1))
        val release = listOf(GestureRelease.Off, GestureRelease.Hold, glide).random(random)
        return GestureSlot(target, float(0f, GestureMath.amountTop(target)), release)
    }

    private companion object {
        @Suppress("StringShouldBeRawString") // A raw string has no control characters or lone surrogates.
        val CHARS = "\"\\/\b\n\r\t\u0000\u001F\u007F\u2028\uD83C\uDFB9\uFEFF {}[]:,aÁű".toList()
    }
}
