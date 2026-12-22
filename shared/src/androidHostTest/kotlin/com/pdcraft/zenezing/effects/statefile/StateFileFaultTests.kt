package com.pdcraft.zenezing.effects.statefile

import com.pdcraft.zenezing.domain.settings.ThemeMode
import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.SetTheme
import com.pdcraft.zenezing.services.statefile.impl.JvmStateFileSystem
import com.pdcraft.zenezing.services.statefile.impl.PrivateStateFileStore.Companion.BACKUP_FILE_NAME
import com.pdcraft.zenezing.services.statefile.impl.PrivateStateFileStore.Companion.BAD_FILE_NAME
import com.pdcraft.zenezing.services.statefile.impl.PrivateStateFileStore.Companion.FILE_NAME
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

/** A save that fails or stops at any of its points (E6, E7 of the state file's cases): the old or the new state is there, whole. */
@Suppress("FunctionName")
class StateFileFaultTests {
    private val root: File = createTempDirectory("statefile-faults").toFile()
    private var dirs = 0

    @AfterTest
    fun deleteRoot() {
        root.deleteRecursively()
    }

    private fun newDir(files: Map<String, String> = emptyMap()): File {
        val dir = File(root, "${dirs++}").apply { mkdirs() }
        for ((name, text) in files) File(dir, name).writeText(text)
        return dir
    }

    private fun File.text(name: String): String? = File(this, name).takeIf { it.isFile }?.readText()

    /** What the directory holds when the app starts. */
    private class Start(val name: String, val files: Map<String, String>, val savesFirst: Boolean = false)

    private fun TestScope.fileWith(theme: ThemeMode, delayMix: Float): String {
        val run = AppRun(this, JvmStateFileSystem(newDir()))
        run.act(SetTheme(theme, ActionSource.User))
        run.set("delay.mix", delayMix)
        return run.export().also { run.kill() }
    }

    private fun TestScope.starts(): List<Start> {
        val good = fileWith(ThemeMode.Dark, delayMix = 12.5f)
        val older = fileWith(ThemeMode.Dark, delayMix = 80f)
        val damaged = good.dropLast(1)
        return listOf(
            Start("no file", emptyMap()),
            Start("good main file", mapOf(FILE_NAME to good)),
            Start("good main file and backup", mapOf(FILE_NAME to good, BACKUP_FILE_NAME to older)),
            Start("second save of a process", mapOf(FILE_NAME to good), savesFirst = true),
            Start("left-over temp files", mapOf(FILE_NAME to good, "$FILE_NAME.tmp" to damaged, "$BACKUP_FILE_NAME.tmp" to "{")),
            Start("damaged main file", mapOf(FILE_NAME to damaged)),
            Start("damaged main file, good backup", mapOf(FILE_NAME to damaged, BACKUP_FILE_NAME to older, BAD_FILE_NAME to "earlier")),
            Start("backup only", mapOf(BACKUP_FILE_NAME to older)),
        )
    }

    private class Saved(val dir: File, val fs: FaultyFileSystem, val run: AppRun, val old: Seen, val new: Seen)

    /** Starts the app over [start], changes a setting and a Sound and pauses, with [fault] at point [at] of the save. */
    private suspend fun saveWith(test: TestScope, start: Start, fault: Fault?, at: Int): Saved {
        val dir = newDir(start.files)
        val fs = FaultyFileSystem(dir)
        val run = AppRun(test, fs)
        if (start.savesFirst) {
            run.set("chorus.mix", 9f)
            run.pause()
        }
        val old = run.seen()
        fs.arm(fault, at)
        run.act(SetTheme(ThemeMode.Light, ActionSource.User))
        run.set("delay.mix", 37.5f)
        val new = run.seen()
        run.pause()
        return Saved(dir, fs, run, old, new)
    }

    /** What a start over a copy of [dir] finds, and that this start can save again. */
    private suspend fun restart(test: TestScope, dir: File): Seen {
        val copy = newDir()
        dir.copyRecursively(copy, overwrite = true)
        val run = AppRun(test, JvmStateFileSystem(copy))
        val found = run.seen()
        run.set("reverb.mix", 41f)
        val changed = run.seen()
        run.close()
        val next = AppRun(test, JvmStateFileSystem(copy))
        assertEquals(changed, next.seen())
        next.kill()
        return found
    }

    @Test
    fun E6_E7_FaultAtAnyPointOfASave_LeavesTheOldOrTheNewStateWhole() =
        runTest {
            val kinds = HashSet<String>()
            for (start in starts()) {
                val clean = saveWith(this, start, fault = null, at = 0)
                assertEquals(clean.new, restart(this, clean.dir), start.name)
                clean.run.kill()
                val points = clean.fs.points.toList()
                for (fault in Fault.entries) {
                    for (at in points.indices) {
                        val case = "${start.name}: $fault at ${points[at]}"
                        val saved = saveWith(this, start, fault, at)
                        kinds.addAll(saved.fs.points.map { it.substringBefore(FILE_NAME).trim() })
                        checkFiles(this, start, saved, case)
                        if (fault == Fault.Fails || fault == Fault.FailsFromHere) checkRetry(this, saved, case)
                        saved.run.kill()
                    }
                }
            }
            // Else the loop proves less than it says.
            assertEquals(setOf("create", "write", "write the second half of", "sync", "rename", "renamed", "delete"), kinds)
        }

    private suspend fun checkFiles(test: TestScope, start: Start, saved: Saved, case: String) {
        val found = restart(test, saved.dir)
        assertTrue(found == saved.new || found == saved.old, "$case: neither the old nor the new state, but $found")
        if (!saved.run.hasPendingWork) assertEquals(saved.new, found, "$case: said to be saved")
        val main = start.files[FILE_NAME]
        val backup = start.files[BACKUP_FILE_NAME]
        when {
            main == null -> assertEquals(backup, saved.dir.text(BACKUP_FILE_NAME), "$case: backup")
            // The damaged file is kept, and so is the backup that loaded in its place.
            start.name.startsWith("damaged") -> {
                assertTrue(main in listOf(saved.dir.text(FILE_NAME), saved.dir.text(BAD_FILE_NAME)), "$case: damaged file")
                assertEquals(backup, saved.dir.text(BACKUP_FILE_NAME), "$case: backup")
            }
            // Never missing or half written: the good one stays until the new one takes its place, and so does the backup.
            else -> {
                assertTrue(saved.dir.text(FILE_NAME) in listOf(saved.old.text, saved.new.text), "$case: main file")
                assertTrue(saved.dir.text(BACKUP_FILE_NAME) in listOf(backup, main), "$case: backup")
            }
        }
    }

    // The disk works again: the next flush alone, with no new change, writes the newest state.
    private suspend fun checkRetry(test: TestScope, saved: Saved, case: String) {
        saved.fs.arm(null)
        saved.run.pause()
        assertFalse(saved.run.hasPendingWork, case)
        assertEquals(saved.new, restart(test, saved.dir), "$case: after the retry")
        assertEquals(emptyList(), saved.dir.list().orEmpty().filter { it == "$FILE_NAME.tmp" }, case)
    }
}
