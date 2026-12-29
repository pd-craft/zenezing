package com.pdcraft.zenezing.effects.statefile

import com.pdcraft.zenezing.domain.bank.BankFailure
import com.pdcraft.zenezing.domain.bank.BankId
import com.pdcraft.zenezing.domain.bank.FIRST_BANK
import com.pdcraft.zenezing.domain.catalogue.Effect
import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.catalogue.ParameterId
import com.pdcraft.zenezing.domain.catalogue.ParameterUnit
import com.pdcraft.zenezing.domain.catalogue.RowSaved
import com.pdcraft.zenezing.domain.gesture.Macro
import com.pdcraft.zenezing.domain.presets.FactoryPresets
import com.pdcraft.zenezing.domain.presets.PresetDocument
import com.pdcraft.zenezing.domain.presets.PresetId
import com.pdcraft.zenezing.domain.presets.PresetName
import com.pdcraft.zenezing.domain.settings.Settings
import com.pdcraft.zenezing.domain.settings.ThemeMode
import com.pdcraft.zenezing.domain.statefile.StateFileCodec
import com.pdcraft.zenezing.domain.touch.PadIndex
import com.pdcraft.zenezing.services.audio.api.FakeAudioEngine.Call
import com.pdcraft.zenezing.services.state.api.Action
import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.BankState
import com.pdcraft.zenezing.services.state.api.DemoCause
import com.pdcraft.zenezing.services.state.api.DuplicatePreset
import com.pdcraft.zenezing.services.state.api.RenamePreset
import com.pdcraft.zenezing.services.state.api.ResetAllPresets
import com.pdcraft.zenezing.services.state.api.ResetPreset
import com.pdcraft.zenezing.services.state.api.ResetToFactory
import com.pdcraft.zenezing.services.state.api.SetDemoPlaying
import com.pdcraft.zenezing.services.state.api.SetFineTuneCents
import com.pdcraft.zenezing.services.state.api.SetFormHits
import com.pdcraft.zenezing.services.state.api.SetFormInMs
import com.pdcraft.zenezing.services.state.api.SetFormOutMs
import com.pdcraft.zenezing.services.state.api.SetLayerStarts
import com.pdcraft.zenezing.services.state.api.SetMacro
import com.pdcraft.zenezing.services.state.api.SetMacroStrength
import com.pdcraft.zenezing.services.state.api.SetOctave
import com.pdcraft.zenezing.services.state.api.SetParameter
import com.pdcraft.zenezing.services.state.api.SetShowNoteLabels
import com.pdcraft.zenezing.services.state.api.SetTheme
import com.pdcraft.zenezing.services.state.api.SetTranspose
import com.pdcraft.zenezing.services.state.api.SetVelocityRange
import com.pdcraft.zenezing.services.state.api.SettingsLoaded
import com.pdcraft.zenezing.services.state.api.demoDue
import com.pdcraft.zenezing.services.state.impl.loadedSounds
import com.pdcraft.zenezing.services.statefile.impl.JvmStateFileSystem
import com.pdcraft.zenezing.services.statefile.impl.PrivateStateFileStore
import com.pdcraft.zenezing.services.statefile.impl.PrivateStateFileStore.Companion.BACKUP_FILE_NAME
import com.pdcraft.zenezing.services.statefile.impl.PrivateStateFileStore.Companion.BAD_FILE_NAME
import com.pdcraft.zenezing.services.statefile.impl.PrivateStateFileStore.Companion.FILE_NAME
import java.io.File
import java.util.Locale
import kotlin.io.path.createTempDirectory
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

/**
 * The state file through the whole app ([AppRun]) on real files: a second run over the same directory is a restart. E<n> in a test's name
 * is the state file case it covers; faults in the middle of a save: [StateFileFaultTests].
 */
@Suppress("FunctionName", "LargeClass") // One class per file of cases, so the list can be read against them.
class StateFileIntegrationTests {
    private val rows = ParameterCatalogue.rows
    private val dir: File = createTempDirectory("statefile-app").toFile()
    private val user = ActionSource.User
    private val main = File(dir, FILE_NAME)
    private val backup = File(dir, BACKUP_FILE_NAME)
    private val bad = File(dir, BAD_FILE_NAME)

    @AfterTest
    fun deleteDir() {
        dir.deleteRecursively()
    }

    private fun names(): Set<String> = dir.list().orEmpty().toSet()

    private fun TestScope.start(debug: Boolean = true, factoryFile: ByteArray = shippedFactory) =
        AppRun(this, JvmStateFileSystem(dir), factoryFile, debug)

    private fun file(settings: String = "", phoneRows: String = "", presets: String = """"presets":[]""", version: Int = 2): String =
        """{"format":"zenezing-state","version":$version,"settings":{$settings},"phoneRows":{$phoneRows},"presets":{$presets}}"""

    private fun sound(id: String, fields: String = "", bank: String = "cello"): String = """{"id":"$id","bank":"$bank"$fields}"""

    private fun sounds(vararg sounds: String, activeId: String? = null): String =
        (if (activeId == null) "" else """"activeId":"$activeId",""") + """"presets":[${sounds.joinToString(",")}]"""

    private fun soundOf(run: AppRun, id: String): PresetDocument? =
        run.state.loadedSounds().library.presets.firstOrNull { it.id.value == id }

    /** The text of a file with one changed setting, so a start from it is no start from the defaults. */
    private val darkFile = file(settings = """"look.theme":"dark"""")
    private val lightFile = file(settings = """"look.theme":"light"""")
    private val demoPlayedFile = file(settings = """"play.demo_played":true""")

    // The owner's test rows 1–4.

    @Test
    fun Owner1_SettingsPhoneRowsDelayModeAndFavourite_SurviveARestart() =
        runTest {
            val first = start()
            first.act(SetTheme(ThemeMode.Light, user))
            first.set("output.limiter", 1f)
            first.set("delay.mode", 0f)
            first.play(FactoryPresets.ID_CELLO)
            first.set("delay.mode", 1f)
            first.set("delay.time", 333.25f)
            val seen = first.seen()
            first.close()

            val second = start()
            assertEquals(seen, second.seen())
            assertEquals(ThemeMode.Light, second.state.settings.theme)
            assertEquals(listOf(1f, 1f, 333.25f), listOf("output.limiter", "delay.mode", "delay.time").map(second::value))
            assertEquals(FactoryPresets.ID_CELLO, second.state.loadedSounds().library.activeId)
            assertIs<BankState.Ready>(second.state.bank)
            // The Sound left before is as it was left too.
            second.play(FactoryPresets.ID_RECORDER)
            assertEquals(listOf(0f, 614.533f), listOf("delay.mode", "delay.time").map(second::value))
        }

    @Test
    fun Owner2_Reset_GivesTheFactorySound_AlsoAfterARestart() =
        runTest {
            val first = start()
            val untouched = first.seen()
            first.set("delay.mode", 0f)
            first.set("reverb.mix", 40f)
            first.close()

            val second = start()
            assertNotEquals(untouched, second.seen())
            second.act(ResetPreset(FactoryPresets.ID_RECORDER, user))
            assertEquals(untouched, second.seen())
            second.close()
            assertEquals(untouched, start().seen())
            assertEquals(untouched.text, main.readText())
        }

    @Test
    fun Owner2_ResetAll_GivesTheFactoryLibrary_AlsoAfterARestart_AndKeepsTheSettings() =
        runTest {
            val first = start()
            first.act(SetTheme(ThemeMode.Dark, user))
            val untouched = first.seen()
            first.set("reverb.mix", 40f)
            first.act(DuplicatePreset(FactoryPresets.ID_RECORDER, PresetId("own"), user))
            first.play(PresetId("own"))
            first.act(ResetAllPresets(user))
            assertEquals(untouched, first.seen())
            first.close()
            assertEquals(untouched, start().seen())
        }

    @Test
    fun ResetToFactory_GivesTheFirstStart_AlsoAfterARestart() =
        runTest {
            val first = start()
            val untouched = first.seen()
            first.act(SetTheme(ThemeMode.Dark, user), SetDemoPlaying(on = false, DemoCause.Touch))
            first.set("output.limiter", 0f)
            first.act(DuplicatePreset(FactoryPresets.ID_RECORDER, PresetId("own"), user))
            first.play(FactoryPresets.ID_CELLO)
            first.set("reverb.mix", 40f)
            first.close()

            val second = start()
            assertNotEquals(untouched, second.seen())
            assertFalse(demoDue(second.state))
            second.act(ResetToFactory(user))
            assertEquals(untouched, second.seen())
            assertTrue(demoDue(second.state))
            second.close()
            val third = start()
            assertEquals(untouched, third.seen())
            assertTrue(demoDue(third.state))
        }

    // The change that waits for its write must not come back after the reset, and the song it stops is due again.
    @Test
    fun ResetToFactory_WhileAChangeWaitsAndTheDemoPlays_IsWhatIsSaved() =
        runTest {
            val first = start()
            val untouched = first.seen()
            first.set("reverb.mix", 40f)
            first.act(SetDemoPlaying(on = true, DemoCause.FirstStart))
            assertTrue(first.hasPendingWork)
            first.act(ResetToFactory(user))
            assertFalse(first.state.demoPlaying)
            first.advance(SAVE_DELAY_MS)
            assertFalse(first.hasPendingWork)
            first.kill()
            assertEquals(untouched.text, main.readText())
            val second = start()
            assertEquals(untouched, second.seen())
            assertTrue(demoDue(second.state))
        }

    @Test
    fun DemoPlayed_SurvivesARestart_ResetOfAllSounds_AndItsOwnExport() =
        runTest {
            main.writeText(demoPlayedFile)
            val first = start()
            assertTrue(first.state.settings.demoPlayed)
            first.set("reverb.mix", 40f)
            first.act(ResetAllPresets(user))
            assertTrue(first.state.settings.demoPlayed)
            assertTrue(first.import(first.export()))
            assertTrue(first.state.settings.demoPlayed)
            first.close()
            assertTrue(start().state.settings.demoPlayed)
        }

    @Test
    fun DemoPlayed_IsSavedByTheFirstStart_AndASecondStartSavesNothing() =
        runTest {
            val first = start()
            assertTrue(demoDue(first.state))
            first.act(SetDemoPlaying(on = true, DemoCause.FirstStart), SetDemoPlaying(on = false, DemoCause.TakeEnd))
            assertTrue(first.hasPendingWork)
            first.close()
            assertTrue(""""play.demo_played":true""" in main.readText())

            val second = start()
            assertFalse(demoDue(second.state))
            assertFalse(second.state.demoPlaying)
            second.act(SetDemoPlaying(on = true, DemoCause.PlayButton))
            assertTrue(second.state.demoPlaying)
            assertFalse(second.hasPendingWork)
        }

    // An import replaces every setting, and one its file lacks is at its default: the phone's own value is not kept.
    @Test
    fun DemoPlayed_ImportOfAFileWithoutIt_ReadsAsNotPlayed_LikeEverySetting() =
        runTest {
            main.writeText(demoPlayedFile)
            val run = start()
            assertTrue(run.state.settings.demoPlayed)
            assertTrue(run.import(darkFile))
            assertEquals(Settings(ThemeMode.Dark, demoPlayed = false), run.state.settings)
            run.close()
            assertFalse(start().state.settings.demoPlayed)
        }

    @Test
    fun Owner3_ExportChangeImport_GivesTheExportedState_AlsoAfterARestart() =
        runTest {
            val run = start()
            run.act(SetTheme(ThemeMode.Dark, user), SetVelocityRange(20, 90, user))
            run.set("output.lowcut", 1f)
            run.play(FactoryPresets.ID_HAND_CHIMES)
            run.set("shimmer.amount", 12.75f)
            val exported = run.seen()

            run.act(SetTheme(ThemeMode.Light, user), SetVelocityRange(1, 127, user), SetShowNoteLabels(show = true, source = user))
            run.set("output.lowcut", 0f)
            run.set("output.limiter", 0f)
            run.set("shimmer.amount", 99f)
            run.play(FactoryPresets.ID_CELLO)
            run.set("filter.cutoff", 700f)
            run.act(DuplicatePreset(FactoryPresets.ID_CELLO, PresetId("own"), user))
            assertNotEquals(exported, run.seen())

            assertTrue(run.import(exported.text))
            assertEquals(exported, run.seen())
            run.close()
            assertEquals(exported, start().seen())
        }

    @Test
    fun Owner4_DamagedFile_AppStartsPlaysAndSavesAgain() =
        runTest {
            main.writeText(darkFile.dropLast(20))
            val first = start()
            assertEquals(BankState.Ready(FIRST_BANK, first.state.bank.request), first.state.bank)
            first.notes.noteOn(PadIndex(4), layer = 0, gain = 1f, eventTimeNanos = 1L)
            assertEquals(PadIndex(4), first.engine.calls.filterIsInstance<Call.NoteOn>().single().pad)
            first.set("delay.mode", 0f)
            val seen = first.seen()
            first.close()
            assertEquals(darkFile.dropLast(20), bad.readText())
            assertEquals(seen, start().seen())
        }

    // The state file cases.

    @Test
    fun E1_NoFile_GivesTheFactoryAndDefaults_AndNothingIsWrittenBeforeAChange() =
        runTest {
            val first = start()
            assertEquals(Settings(), first.state.settings)
            assertEquals(FactoryPresets.defaultLibrary(), first.state.loadedSounds().library)
            for (row in rows) if (row.saved != RowSaved.Sound) assertEquals(row.default, first.value(row.key), row.key)
            first.advance(ONE_HOUR_MS)
            first.close()
            assertEquals(emptySet(), names())

            val second = start()
            second.act(SetTheme(ThemeMode.Dark, user))
            second.close()
            assertEquals(setOf(FILE_NAME), names())
        }

    @Test
    fun E2_MainFileOfAnyRubbish_GivesTheBackup_ElseTheDefaults() =
        runTest {
            val defaults = start().seen()
            val rubbish =
                listOf(
                    "", " \n\t", "null", "[]", "3", "\"text\"", "{}", "$darkFile}", "\uFEFF", "[".repeat(20_000), "{\"a\":".repeat(20_000),
                    """{"format":"zenezing-state","version":2,"settings":${"[".repeat(5_000)}${"]".repeat(5_000)}}""",
                ).map { it.encodeToByteArray() } +
                    listOf(
                        ByteArray(3_000),
                        Random(1).nextBytes(3_000),
                        darkFile.encodeToByteArray().also { it[it.size / 2] = 0xC3.toByte() },
                        darkFile.toByteArray(Charsets.UTF_16),
                    )
            for ((index, bytes) in rubbish.withIndex()) {
                main.writeBytes(bytes)
                backup.delete()
                assertEquals(defaults, start().seen(), "rubbish $index without a backup")
                backup.writeText(lightFile)
                val run = start()
                assertEquals(ThemeMode.Light, run.state.settings.theme, "rubbish $index")
                run.set("delay.mix", 5f)
                run.close()
                assertContentEquals(bytes, bad.readBytes(), "rubbish $index is kept")
            }
        }

    @Test
    fun E2_MainFileCutAtAnyByte_GivesTheBackup_ElseTheDefaults() =
        runTest {
            val run = start()
            run.set("delay.mix", 12.5f)
            val whole = run.export().encodeToByteArray()
            backup.writeText(lightFile)
            for (length in whole.indices) {
                main.writeBytes(whole.copyOf(length))
                val loaded = PrivateStateFileStore(JvmStateFileSystem(dir), rows).load().file
                assertEquals(ThemeMode.Light, loaded.settings.theme, "cut at $length")
            }
            backup.delete()
            val factory = FactoryPresets.defaultLibrary()
            for (length in whole.indices) {
                main.writeBytes(whole.copyOf(length))
                val loaded = PrivateStateFileStore(JvmStateFileSystem(dir), rows).load().file
                assertEquals(StateFileCodec.defaults(rows, factory), loaded, "cut at $length")
            }
        }

    @Test
    fun E2_ByteOrderMark_DoesNotMakeTheFileDamaged() =
        runTest {
            main.writeText("\uFEFF$darkFile")
            backup.writeText(lightFile)
            val run = start()
            assertEquals(ThemeMode.Dark, run.state.settings.theme)
            run.set("delay.mix", 5f)
            run.close()
            assertFalse(bad.exists())
            assertEquals(ThemeMode.Dark, start().state.settings.theme)
        }

    @Test
    fun E3_BadFormatOrVersion_IsDamagedInThePrivateFile_AndRefusedOnImport() =
        runTest {
            val format = """"format":"zenezing-state","""
            val version = """"version":2,"""
            val versions = listOf("0", "-1", "1", "2.5", "1e999", "99999999999999999999", "\"2\"", "null", "true", "[2]", "{}")
            val formats = listOf("null", "2", "\"\"", "\"zenezing-presets\"", "\"Zenezing-state\"")
            val bads =
                versions.map { darkFile.replace(version, """"version":$it,""") } +
                    formats.map { darkFile.replace(format, """"format":$it,""") } +
                    darkFile.replace(version, "") + darkFile.replace(format, "")
            backup.writeText(lightFile)
            for (text in bads) {
                assertNotEquals(darkFile, text)
                main.writeText(text)
                val run = start()
                assertEquals(ThemeMode.Light, run.state.settings.theme, text)
                val before = run.state
                assertFalse(run.import(text), text)
                assertEquals(before, run.state)
                run.act(SetShowNoteLabels(show = true, source = user))
                run.close()
                assertEquals(text, bad.readText())
                assertEquals(lightFile, backup.readText())
            }
        }

    // What a newer app wrote stays, whatever is changed or imported meanwhile (the store's own test: NewerAppsFile_…).
    @Test
    fun E4_NewerMainFile_GivesTheDefaults_AndNothingIsWritten() =
        runTest {
            main.writeText(file(version = 3))
            backup.writeText(lightFile)
            val run = start()
            assertEquals(Settings(), run.state.settings)
            assertFalse(run.import(file(version = 3)))
            assertTrue(run.import(darkFile))
            run.set("delay.mix", 50f)
            run.play(FactoryPresets.ID_CELLO)
            run.close()
            assertFalse(run.hasPendingWork)
            assertEquals(setOf(FILE_NAME, BACKUP_FILE_NAME), names())
            assertEquals(listOf(file(version = 3), lightFile), listOf(main.readText(), backup.readText()))
        }

    @Test
    fun E5_DamagedAgainAndAgain_TheNewestIsKeptAsBad_AndTheGoodBackupStays() =
        runTest {
            bad.writeText("an earlier one")
            backup.writeText(darkFile)
            for (damage in listOf("{", darkFile.dropLast(1))) {
                main.writeText(damage)
                val run = start()
                assertEquals(ThemeMode.Dark, run.state.settings.theme)
                run.set("delay.mix", 5f)
                run.close()
                assertEquals(damage, bad.readText())
                assertEquals(darkFile, backup.readText())
            }
            // Both damaged.
            main.writeText("{")
            backup.writeText("}")
            val run = start()
            assertEquals(Settings(), run.state.settings)
            run.act(SetTheme(ThemeMode.Light, user))
            run.close()
            assertEquals("{", bad.readText())
            assertEquals(ThemeMode.Light, start().state.settings.theme)
        }

    // The directory in the temp file's place makes the real file system fail.
    @Test
    fun E7_FailedWrite_KeepsTheGoodFile_IsNotRetriedByItself_AndTheNextChangeWritesTheNewestState() =
        runTest {
            main.writeText(darkFile)
            val fs = FaultyFileSystem(dir)
            val run = AppRun(this, fs)
            val blocker = File(dir, "$FILE_NAME.tmp/x").apply { parentFile!!.mkdirs() }
            blocker.writeText("x")
            run.set("delay.mix", 5f)
            run.advance(SAVE_DELAY_MS)
            assertTrue(run.hasPendingWork)
            assertEquals(darkFile, main.readText())
            val tried = fs.points.size
            run.advance(ONE_HOUR_MS)
            assertEquals(tried, fs.points.size, "a failed write is not tried again before a change or a flush")

            run.pause()
            assertTrue(run.hasPendingWork)
            assertEquals(darkFile, main.readText())
            assertTrue(blocker.parentFile!!.deleteRecursively())
            run.set("delay.mix", 6f)
            run.advance(SAVE_DELAY_MS)
            assertFalse(run.hasPendingWork)
            assertEquals(run.export(), main.readText())
            assertEquals(6f, start().value("delay.mix"))
        }

    @Test
    fun E8_ManyQuickChanges_AreOneWriteOfTheLastState() =
        runTest {
            val fs = FaultyFileSystem(dir)
            val run = AppRun(this, fs)
            repeat(500) {
                run.set("delay.mix", it / 10f)
                run.advance(20L)
            }
            assertEquals(emptyList(), fs.points)
            run.advance(SAVE_DELAY_MS)
            assertEquals(1, fs.points.count { it.startsWith("renamed") })
            assertEquals(run.export(), main.readText())
            // Nothing new: a flush writes nothing, and no timer is left that would.
            run.pause()
            run.advance(ONE_HOUR_MS)
            assertEquals(1, fs.points.count { it.startsWith("renamed") })
            // A Sound switch waits as any change.
            run.play(FactoryPresets.ID_CELLO)
            assertEquals(1, fs.points.count { it.startsWith("renamed") })
            run.advance(SAVE_DELAY_MS)
            assertEquals(run.export(), main.readText())
            assertEquals(run.seen(), start().seen())
        }

    // Half an hour with a hit every two seconds, edits and Sound switches between them, then the app is left or the playing stops.
    @Test
    fun E8_NothingIsWrittenWhilePadsArePlayed_LeavingOrAQuietTimeWritesTheLastState() =
        runTest {
            for (left in listOf(true, false)) {
                val fs = FaultyFileSystem(dir)
                val run = AppRun(this, fs)
                repeat(900) {
                    if (it % 10 == 0) run.set("delay.mix", it / 10f)
                    if (it % 100 == 50) run.play(if (it % 200 == 50) FactoryPresets.ID_CELLO else FactoryPresets.ID_RECORDER)
                    run.hit()
                    run.advance(2_000L)
                }
                assertEquals(emptyList(), fs.points)
                if (left) run.pause() else run.advance(2 * QUIET_MS)
                assertEquals(1, fs.points.count { it.startsWith("renamed $FILE_NAME") })
                assertEquals(run.export(), main.readText())
                val seen = run.seen()
                run.kill()
                assertEquals(seen, start().seen())
                main.delete()
            }
        }

    // At each point of the running saves something changes, until the changes end: the file has the last state.
    @Test
    fun E8_ChangesDuringARunningSave_EndInTheFile() =
        runTest {
            for (paused in listOf(true, false)) {
                val fs = FaultyFileSystem(dir)
                val run = AppRun(this, fs)
                var changes = 0
                fs.onPoint = { point ->
                    if (changes < CHANGES_DURING_SAVES) {
                        changes++
                        run.store.dispatch(SetParameter(ParameterId(changes), 11f + changes, user))
                        if (point.startsWith("renamed")) run.store.dispatch(SetTheme(ThemeMode.entries[changes % 2], user))
                        run.store.flush()
                    }
                }
                run.set("delay.mix", 1f)
                if (paused) {
                    while (run.hasPendingWork || run.store.isDirty) run.pause()
                } else {
                    run.advance(ONE_HOUR_MS)
                }
                assertEquals(CHANGES_DURING_SAVES, changes)
                assertFalse(run.hasPendingWork)
                assertEquals(run.export(), main.readText())
                val seen = run.seen()
                run.kill()
                assertEquals(seen, start().seen())
            }
        }

    @Test
    fun E9_ValuesThatAreNotFinite_NeverReachTheStoreOrTheFile() =
        runTest {
            main.writeText(darkFile)
            val broken: List<Action> =
                listOf(Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY).flatMap { value ->
                    rows.indices.map { SetParameter(ParameterId(it), value, user) } +
                        Macro.entries.map { SetMacro(it, value, user) } +
                        Effect.entries.map { SetMacroStrength(it, value, user) } +
                        SettingsLoaded(Settings(), mapOf("output.limiter" to value))
                }
            val release = start(debug = false)
            val before = release.seen()
            for (action in broken) release.act(action)
            assertEquals(before, release.seen())
            assertEquals(4, release.refusals.size, "one report per action type: ${release.refusals}")
            release.set("delay.mix", 5f)
            release.close()
            assertFalse("NaN" in main.readText() || "nfinity" in main.readText())
            assertEquals(before.values + ("delay.mix" to 5f), start().seen().values)

            val debug = start()
            for (action in broken) assertFailsWith<IllegalStateException>("$action") { debug.store.dispatch(action) }
            assertFalse(debug.store.isDirty)
        }

    // The file's reading and the reducer give the same value for each number, whatever stands in the file.
    @Test
    fun E10_ValuesOutOfRange_AreClampedAsTheReducerClampsThem_OnStartAndImport() =
        runTest {
            for (value in listOf(-1e12f, -1f, 0.04f, 7.7f, 150f, 1e12f)) {
                val numbers = rows.filter { it.saved == RowSaved.Sound && it.unit != ParameterUnit.Choice }.map { it.key }
                fun fields(keys: List<String>, number: Any) = keys.joinToString(",") { """"$it":$number""" }
                // Where only a whole number is due, a fraction is damage, not a value out of range.
                val whole = value.toLong()
                val macros = """"macros":{${fields(Macro.entries.map { it.key }, value.toDouble())}}"""
                val strengths = """"macroStrengths":{${fields(listOf("delay", "reverb"), value.toDouble())}}"""
                val pitch = """"pitch":{${fields(listOf("transpose", "octave", "fineTuneCents"), whole)}}"""
                val values = ""","rows":{${fields(numbers, value.toDouble())}},$macros,$strengths,$pitch"""
                val text =
                    file(
                        settings = fields(listOf("festive.form_in_ms", "festive.form_out_ms", "festive.form_hits"), whole),
                        presets = sounds(sound("factory-recorder", values, bank = "recorder")),
                    )
                val acted = start()
                // The file leaves the choices out, so they are at their defaults, not at the factory Sound's.
                for (row in rows) if (row.saved == RowSaved.Sound && row.unit == ParameterUnit.Choice) acted.set(row.key, row.default)
                for (key in numbers) acted.set(key, value)
                for (macro in Macro.entries) acted.act(SetMacro(macro, value, user))
                for (effect in listOf(Effect.Delay, Effect.Reverb)) acted.act(SetMacroStrength(effect, value, user))
                val int = whole.coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong()).toInt()
                acted.act(SetTranspose(int, user), SetOctave(int, user), SetFineTuneCents(int, user))
                acted.act(SetFormInMs(int, user), SetFormOutMs(int, user), SetFormHits(int, user))
                fun numbersOf(run: AppRun) =
                    listOf(run.seen().values, run.state.settings, run.state.macros, run.state.macroStrengths, run.state.pitch)
                val expected = numbersOf(acted)

                main.writeText(text)
                assertEquals(expected, numbersOf(start()), "$value")
                assertTrue(acted.import(file()))
                assertTrue(acted.import(text), "$value")
                assertEquals(expected, numbersOf(acted), "$value")
                main.delete()
            }
        }

    @Test
    fun E10_UnknownChoicesReadAsDefault_DamageIsDroppedAlone_AndRefusesTheImport() =
        runTest {
            fun text(limiter: String, mode: String, theme: String) =
                file(
                    settings = """"look.theme":$theme,"look.note_labels":true""",
                    phoneRows = """"output.limiter":$limiter,"output.lowcut":"on"""",
                    presets = sounds(sound("factory-recorder", ""","rows":{"delay.mode":$mode,"delay.mix":25}""", bank = "recorder")),
                )
            val unknown = "\"no_such\""
            for (value in listOf(unknown, "null", "1", "[]", "{}", "true", "1e999")) {
                val file = text(value, value, value)
                main.writeText(file)
                val run = start()
                assertEquals(listOf(3f, 0f), listOf("output.limiter", "delay.mode").map(run::value), value)
                assertEquals(Settings(showNoteLabels = true), run.state.settings, value)
                assertEquals(listOf(1f, 25f), listOf("output.lowcut", "delay.mix").map(run::value), value)
                assertEquals(value == unknown, run.import(file), value)
                run.kill()
            }
        }

    @Test
    fun E10_UnknownBank_FallsBackToTheSoundsFactoryBank_WhichTheNextSaveKeeps() =
        runTest {
            main.writeText(file(presets = sounds(sound("factory-cello", bank = "gone"), activeId = "factory-cello")))
            val run = start()
            assertEquals(BankId("piano"), assertIs<BankState.Ready>(run.state.bank).bankId)
            assertTrue(run.logs.any { "failed id=gone reason=${BankFailure.UnknownBank.name}" in it })
            run.set("delay.mix", 5f)
            run.close()
            assertFalse("gone" in main.readText())
            assertEquals(BankId("piano"), soundOf(start(), "factory-cello")?.bank)
        }

    @Test
    fun E11_CrossedLimits_ReadAsTheReducerClampsThem_OnStartAndImport() =
        runTest {
            // The last pair is in order but below both defaults: read one by one, neither may be held against the other's default.
            for ((low, high) in listOf(120 to 50, 100 to 40, 127 to 1, -5 to -9, 500 to 400, 60 to 60, 20 to 30)) {
                val acted = start()
                acted.act(SetVelocityRange(low, high, user), SetLayerStarts(low, high, user))
                val expected = acted.state.settings
                val velocity = """"play.velocity_min":$low,"play.velocity_max":$high"""
                val text = file(settings = """$velocity,"play.layer_loud_from":$high,"play.layer_medium_from":$low""")
                main.writeText(text)
                assertEquals(expected, start().state.settings, "$low, $high")
                assertTrue(acted.import(file()))
                assertTrue(acted.import(text))
                assertEquals(expected, acted.state.settings, "$low, $high")
                main.delete()
            }
        }

    @Test
    fun E12_SoundsWithoutIdBankOrUniqueId_AreDropped_NotWrittenAgain_AndRefuseTheImport() =
        runTest {
            val good = sound("own", ""","nameText":"Good"""")
            val bads =
                listOf(
                    "3", "null", "[]", "{}", """{"bank":"cello"}""", """{"id":"broken"}""", """{"id":" ","bank":"cello"}""",
                    """{"id":"broken","bank":""}""", """{"id":7,"bank":"cello"}""", """{"id":"broken","bank":null}""",
                    sound("own", ""","nameText":"Second""""),
                )
            for (broken in bads) {
                val text = file(presets = sounds(good, broken, sound("last"), activeId = "broken"))
                main.writeText(text)
                val run = start()
                val library = run.state.loadedSounds().library
                assertEquals(FactoryPresets.ID_RECORDER, library.activeId, broken)
                assertEquals(listOf("own", "last"), library.presets.drop(4).map { it.id.value }, broken)
                assertEquals(PresetName.Typed("Good"), library.presets[4].name)
                assertFalse(run.import(text), broken)
                run.set("delay.mix", 5f)
                run.close()
                val written = main.readText()
                assertFalse("broken" in written || "Second" in written, written)
                assertEquals(listOf("own", "last"), start().state.loadedSounds().library.presets.drop(4).map { it.id.value })
            }
        }

    @Test
    fun E13_ChangedFactoryFile_SoundGone_SoundNew_OrderChanged() =
        runTest {
            fun factory(vararg sounds: String): ByteArray = "{${sounds(*sounds)}}".encodeToByteArray()
            val older = factory(sound("a", ""","pinned":true"""), sound("b", bank = "piano"), sound("c"))
            val first = start(factoryFile = older)
            first.play(PresetId("b"))
            first.set("delay.mix", 25f)
            first.close()

            val newer = factory(sound("new"), sound("c", ""","rows":{"reverb.mix":60}"""), sound("a", ""","rows":{"reverb.mix":70}"""))
            val second = start(factoryFile = newer)
            assertEquals(listOf("new", "c", "a", "b"), second.state.loadedSounds().library.presets.map { it.id.value })
            // The Sound that was changed is still there and plays; the untouched ones follow the new file.
            assertEquals(PresetId("b"), second.state.loadedSounds().library.activeId)
            assertEquals(25f, second.value("delay.mix"))
            assertEquals(BankId("piano"), assertIs<BankState.Ready>(second.state.bank).bankId)
            assertEquals(listOf(60f, 70f), listOf("c", "a").map { soundOf(second, it)!!.rows["reverb.mix"] })
            second.set("delay.mix", 26f)
            val seen = second.seen()
            second.close()
            assertEquals(seen, start(factoryFile = newer).seen())
        }

    // The negative zero is one a slider could give: the same sound, so no difference to save.
    @Test
    fun E14_SoundChangedAndSetBack_IsNotSaved() =
        runTest {
            val run = start()
            val untouched = run.export()
            run.set("delay.mix", 25f)
            run.act(SetMacro(Macro.Space, 0.5f, user), SetMacroStrength(Effect.Delay, 0f, user))
            run.pause()
            assertTrue("factory-recorder\",\"pinned" in main.readText())
            run.set("delay.mix", -0f)
            run.act(SetMacro(Macro.Space, -0f, user), SetMacroStrength(Effect.Delay, 100f, user))
            run.close()
            assertEquals(untouched, main.readText())
        }

    @Test
    fun E15_RowsAndKeysOfElsewhere_AreIgnoredOnLoad_AndNeverWritten() =
        runTest {
            val rows = """"rows":{"output.limiter":"off","reverb.freeze":"on","gone.row":1,"delay.mix":25}"""
            val slides = """"gestures":{"spin":{}},"macros":{"gone_macro":1},"macroStrengths":{"gone_fx":1}"""
            val others = """"visibleFxTabs":["gone_tab","delay"],$slides"""
            val text =
                file(
                    settings = """"gone.setting":1""",
                    phoneRows = """"delay.time":90,"reverb.freeze":"on","output.lowcut":"on"""",
                    presets = sounds(sound("factory-recorder", ",$rows,$others", bank = "recorder")),
                )
            main.writeText(text)
            for (imported in listOf(false, true)) {
                val run = start()
                if (imported) assertTrue(run.import(text))
                val values = listOf("output.limiter", "reverb.freeze", "delay.time", "output.lowcut", "delay.mix").map(run::value)
                assertEquals(listOf(3f, 0f, 500f, 1f, 25f), values)
                run.set("reverb.freeze", 1f)
                run.set("resonator.amount", 50f)
                run.set("delay.mix", 26f)
                run.close()
                val written = main.readText()
                assertFalse("gone" in written || "spin" in written || "freeze" in written || "resonator" in written, written)
                assertEquals(1, Regex("output.l").findAll(written).count(), written)
            }
        }

    @Test
    fun E16_NamesOfAnyText_SurviveARestartAsTheReducerKeepsThem() =
        runTest {
            val names =
                listOf(
                    "a\"b\\c/", "line\nbreak\t", "\uD83C\uDFB9".repeat(40), "\uD83C", "a\uDFB9b", "x".repeat(5_000), "  spaced  ",
                    "\u0000\u001F", "\u2028\uFEFF", "{\"id\":1}", "árvíztűrő", "null",
                )
            val run = start()
            for ((index, name) in names.withIndex()) {
                val id = PresetId("own-$index")
                run.act(DuplicatePreset(FactoryPresets.ID_CELLO, id, user), RenamePreset(id, name, user))
            }
            run.act(DuplicatePreset(FactoryPresets.ID_CELLO, PresetId("own-numbered"), user))
            // A blank name is no name: the Sound keeps the one it had.
            run.act(RenamePreset(PresetId("own-numbered"), " \n ", user))
            val kept = run.state.loadedSounds().library.presets.associate { it.id to it.name }
            assertEquals(names.size, kept.values.count { it is PresetName.Typed })
            assertEquals(PresetName.Default(1), kept[PresetId("own-numbered")])
            run.close()
            assertEquals(kept, start().state.loadedSounds().library.presets.associate { it.id to it.name })
            // An own Sound without a name shows its bank's.
            main.writeText(file(presets = sounds(sound("own"))))
            assertEquals(PresetName.Factory, soundOf(start(), "own")?.name)
        }

    @Test
    fun E17_Import_ReplacesEverything_AMissingKeyIsTheDefault() =
        runTest {
            val run = start()
            val untouched = run.seen()
            run.act(SetTheme(ThemeMode.Dark, user), SetVelocityRange(20, 90, user), SetShowNoteLabels(show = true, source = user))
            for (row in rows) run.set(row.key, if (row.default == row.max) row.min else row.max)
            run.act(SetMacro(Macro.Tone, 1f, user), DuplicatePreset(FactoryPresets.ID_RECORDER, PresetId("own"), user))
            run.pause()
            assertNotEquals(untouched.text, main.readText())
            assertTrue(run.import("""{"format":"zenezing-state","version":2}"""))
            assertEquals(untouched, run.seen())
            run.advance(SAVE_DELAY_MS)
            run.kill()
            // The process that ended with no pause had saved it.
            assertEquals(untouched, start().seen())
        }

    @Test
    fun E17_RefusedImport_ChangesNeitherStateNorFile() =
        runTest {
            main.writeText(darkFile)
            val run = start()
            run.set("delay.mix", 25f)
            run.pause()
            val state = run.state
            val before = names().associateWith { File(dir, it).readText() }
            val tooLarge = darkFile + " ".repeat(StateFileCodec.MAX_FILE_BYTES)
            val growsTooLarge = file(presets = sounds(*Array(1_000) { sound("own-$it") }))
            val damaged = file(settings = """"look.theme":null""")
            for (text in listOf("", "{", tooLarge, growsTooLarge, file(version = 3), file(version = 1), damaged)) {
                assertFalse(run.import(text), text.take(100))
                run.advance(ONE_HOUR_MS)
            }
            run.close()
            assertTrue(state === run.state)
            assertEquals(before, names().associateWith { File(dir, it).readText() })
        }

    @Test
    fun E18_Export_WithASavePending_IsTheCurrentState_TheSameInEveryLanguage() =
        runTest {
            val run = start()
            run.pause()
            run.set("delay.mix", 12.5f)
            run.set("delay.time", 1234.5678f)
            run.set("eq.in.bass", -3.25f)
            assertTrue(run.hasPendingWork)
            assertFalse(main.exists())
            val before = Locale.getDefault()
            try {
                val texts =
                    listOf("en-US", "hu-HU", "de-DE", "tr-TR", "ar-EG-u-nu-arab", "hi-IN-u-nu-deva").map {
                        Locale.setDefault(Locale.forLanguageTag(it))
                        run.export()
                    }
                assertEquals(1, texts.distinct().size, texts.toString())
                assertTrue(""""delay.mix":12.5""" in texts.first() && """"eq.in.bass":-3.25""" in texts.first(), texts.first())
                run.close()
                assertEquals(texts.first(), main.readText())
                assertEquals(run.seen(), start().seen())
            } finally {
                Locale.setDefault(before)
            }
        }

    private companion object {
        const val ONE_HOUR_MS = 3_600_000L
        const val CHANGES_DURING_SAVES = 12
    }
}
