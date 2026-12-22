package com.pdcraft.zenezing.services.statefile.impl

import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull

@Suppress("FunctionName")
class JvmStateFileSystemTests {
    private val dir: File = createTempDirectory("statefile").toFile()
    private val fs = JvmStateFileSystem(dir)

    @AfterTest
    fun deleteDir() {
        dir.deleteRecursively()
    }

    private fun names(): Set<String> = dir.list().orEmpty().toSet()

    private fun text(name: String): String = assertIs<FileReadResult.Ok>(fs.read(name, 100)).bytes.decodeToString()

    @Test
    fun WriteRenameDelete_ReplaceWhatIsThere() {
        assertEquals(FileReadResult.Missing, fs.read("a", 100))
        assertNull(fs.write("a", "a longer first text".encodeToByteArray()))
        assertNull(fs.write("a", "második".encodeToByteArray()))
        assertEquals("második", text("a"))
        assertNull(fs.write("b", "b".encodeToByteArray()))
        assertNull(fs.rename("a", "b"))
        assertEquals("második", text("b"))
        assertEquals(setOf("b"), names())
        fs.delete("b")
        fs.delete("missing")
        assertEquals(emptySet(), names())
    }

    // A directory with a child in the target's place: nothing replaces it.
    @Test
    fun FailedSteps_GiveTheReason_AndKeepTheTarget() {
        val kept = File(dir, "a/kept").apply { parentFile!!.mkdirs() }
        kept.writeText("x")
        assertNull(fs.write("b", "b".encodeToByteArray()))
        assertNotNull(fs.write("a", "new".encodeToByteArray()))
        assertNotNull(fs.rename("b", "a"))
        assertNotNull(fs.rename("missing", "c"))
        assertEquals("x", kept.readText())
        assertEquals("b", text("b"))
    }

    @Test
    fun UnreadableOrTooLarge_IsAnError_NotMissing() {
        File(dir, "folder").mkdirs()
        assertIs<FileReadResult.Error>(fs.read("folder", 100_000))
        assertNull(fs.write("big", "12345".encodeToByteArray()))
        assertIs<FileReadResult.Error>(fs.read("big", 4))
    }
}
