package com.pdcraft.zenezing.services.statefile.impl

import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.catalogue.ParameterRow
import com.pdcraft.zenezing.domain.presets.FactoryPresets
import com.pdcraft.zenezing.domain.settings.Settings
import com.pdcraft.zenezing.domain.settings.ThemeMode
import com.pdcraft.zenezing.domain.statefile.StateFile
import com.pdcraft.zenezing.domain.statefile.StateFileCodec
import com.pdcraft.zenezing.services.assets.api.AssetRead
import com.pdcraft.zenezing.services.assets.api.AssetSource
import com.pdcraft.zenezing.services.statefile.impl.PrivateStateFileStore.Companion.BACKUP_FILE_NAME
import com.pdcraft.zenezing.services.statefile.impl.PrivateStateFileStore.Companion.BAD_FILE_NAME
import com.pdcraft.zenezing.services.statefile.impl.PrivateStateFileStore.Companion.FILE_NAME
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@Suppress("FunctionName")
class PrivateStateFileStoreTests {
    private val rows = ParameterCatalogue.rows
    private val factory = FactoryPresets.defaultLibrary()
    private val defaults = StateFileCodec.defaults(rows, factory)
    private val fs = InMemoryFileSystem()
    private val logs = ArrayList<String>()

    private fun stateWith(theme: ThemeMode): StateFile = defaults.copy(settings = Settings(theme))

    private fun textOf(file: StateFile): String = StateFileCodec.encode(file, rows, factory).decodeToString()

    /** A new process: another store over the same files. */
    private fun store() = PrivateStateFileStore(fs, rows, log = logs::add)

    @Test
    fun NoFile_GivesTheDefaults_AndWritesNothing() = runTest {
        assertEquals(defaults, store().load().file)
        assertEquals(emptyMap(), fs.files)
    }

    @Test
    fun SaveAndReload_FromMain() = runTest {
        val store = store()
        store.load()
        assertTrue(store.save(stateWith(ThemeMode.Dark)))
        assertEquals(setOf(FILE_NAME), fs.files.keys)
        assertEquals(stateWith(ThemeMode.Dark), store().load().file)
    }

    @Test
    fun LoadedMain_IsTheBackupOnce_NotAtEverySave() = runTest {
        fs.files[FILE_NAME] = textOf(stateWith(ThemeMode.Dark))
        val store = store()
        store.load()
        assertTrue(store.save(stateWith(ThemeMode.Light)))
        assertTrue(store.save(stateWith(ThemeMode.Christmas)))
        assertEquals(textOf(stateWith(ThemeMode.Dark)), fs.files[BACKUP_FILE_NAME])
        assertEquals(textOf(stateWith(ThemeMode.Christmas)), fs.files[FILE_NAME])
    }

    @Test
    fun DamagedMain_LoadsTheBackup_IsMovedToBadBeforeTheFirstWrite_AndTheBackupStays() = runTest {
        val backup = textOf(stateWith(ThemeMode.Dark))
        fs.files[FILE_NAME] = "{corrupt json!!!"
        fs.files[BACKUP_FILE_NAME] = backup
        val store = store()
        assertEquals(stateWith(ThemeMode.Dark), store.load().file)
        assertEquals("{corrupt json!!!", fs.files[FILE_NAME])

        assertTrue(store.save(stateWith(ThemeMode.Light)))
        assertEquals("{corrupt json!!!", fs.files[BAD_FILE_NAME])
        assertEquals(backup, fs.files[BACKUP_FILE_NAME])
        assertEquals(textOf(stateWith(ThemeMode.Light)), fs.files[FILE_NAME])
    }

    @Test
    fun DamagedMain_WithoutBackup_GivesTheDefaults() = runTest {
        fs.files[FILE_NAME] = textOf(defaults).replace("\"version\":2", "\"version\":1")
        val store = store()
        assertEquals(defaults, store.load().file)
        assertTrue(store.save(stateWith(ThemeMode.Light)))
        assertEquals(setOf(BAD_FILE_NAME, FILE_NAME), fs.files.keys)
    }

    // A read that failed is no missing file: the stored data survives the next write.
    @Test
    fun UnreadableMain_LoadsTheBackupOrDefaults_AndIsMovedToBad() = runTest {
        val main = textOf(stateWith(ThemeMode.Dark))
        for (backup in listOf(null, textOf(stateWith(ThemeMode.Light)))) {
            fs.files.clear()
            fs.files[FILE_NAME] = main
            backup?.let { fs.files[BACKUP_FILE_NAME] = it }
            fs.unreadable = FILE_NAME
            val store = store()
            assertEquals(if (backup == null) defaults else stateWith(ThemeMode.Light), store.load().file)
            assertTrue(store.save(stateWith(ThemeMode.Christmas)))
            assertEquals(main, fs.files[BAD_FILE_NAME])
        }
    }

    // The next file is read all the same, and the one whose reading threw is kept.
    @Test
    fun MainWhoseReadingThrows_LoadsTheBackup_AndIsMovedToBad() = runTest {
        val main = textOf(stateWith(ThemeMode.Dark))
        fs.files[FILE_NAME] = main
        fs.files[BACKUP_FILE_NAME] = textOf(stateWith(ThemeMode.Light))
        val throwing =
            object : AbstractList<ParameterRow>() {
                override val size = rows.size

                override fun get(index: Int): ParameterRow {
                    check(fs.lastRead != FILE_NAME) { "ZENEZING test: decode failed" }
                    return rows[index]
                }
            }
        val store = PrivateStateFileStore(fs, throwing, log = logs::add)
        assertEquals(stateWith(ThemeMode.Light), store.load().file)
        assertTrue(store.save(stateWith(ThemeMode.Christmas)))
        assertEquals(main, fs.files[BAD_FILE_NAME])
    }

    @Test
    fun DamagedMain_ThatCannotBeMoved_IsNotOverwritten() = runTest {
        fs.files[FILE_NAME] = "{"
        val store = store()
        store.load()
        fs.failure = "disk"
        assertFalse(store.save(stateWith(ThemeMode.Dark)))
        assertEquals(mapOf(FILE_NAME to "{"), fs.files)
        fs.failure = null
        assertTrue(store.save(stateWith(ThemeMode.Dark)))
        assertEquals("{", fs.files[BAD_FILE_NAME])
    }

    // The process ended between the move to .bad and the write.
    @Test
    fun MissingMain_WithBackup_LoadsTheBackup() = runTest {
        fs.files[BACKUP_FILE_NAME] = textOf(stateWith(ThemeMode.Dark))
        assertEquals(stateWith(ThemeMode.Dark), store().load().file)
    }

    @Test
    fun NewerAppsFile_GivesTheDefaults_AndIsNeverTouched() = runTest {
        val newer = textOf(stateWith(ThemeMode.Dark)).replace("\"version\":2", "\"version\":3")
        fs.files[FILE_NAME] = newer
        fs.files[BACKUP_FILE_NAME] = textOf(stateWith(ThemeMode.Light))
        val before = fs.files.toMap()
        val store = store()
        assertEquals(defaults, store.load().file)
        assertTrue(store.save(stateWith(ThemeMode.Christmas)))
        assertEquals(before, fs.files)
        assertTrue(logs.any { "newer version 3" in it })
    }

    @Test
    fun FailedWrite_IsFalse_KeepsTheOldFile_AndIsLoggedOnce() = runTest {
        val old = textOf(stateWith(ThemeMode.Dark))
        fs.files[FILE_NAME] = old
        val store = store()
        store.load()
        fs.failure = "disk"
        assertFalse(store.save(stateWith(ThemeMode.Light)))
        assertFalse(store.save(stateWith(ThemeMode.Light)))
        assertEquals(old, fs.files[FILE_NAME])
        assertEquals(1, logs.count { "write failed" in it })
        assertEquals(1, logs.count { "backup failed" in it })
        fs.failure = null
        assertTrue(store.save(stateWith(ThemeMode.Light)))
        assertEquals(old, fs.files[BACKUP_FILE_NAME])
    }

    @Test
    fun BackupMade_ThenFailedWrites_IsNotMadeAgain() = runTest {
        val old = textOf(stateWith(ThemeMode.Dark))
        fs.files[FILE_NAME] = old
        val store = store()
        store.load()
        fs.failure = "disk"
        fs.failsOnly = "$FILE_NAME.tmp"
        assertFalse(store.save(stateWith(ThemeMode.Light)))
        assertEquals(old, fs.files[BACKUP_FILE_NAME])
        val writes = fs.writes
        assertFalse(store.save(stateWith(ThemeMode.Light)))
        assertEquals(writes + 1, fs.writes)
        assertEquals(old, fs.files[FILE_NAME])
    }

    // A setting changed and set back.
    @Test
    fun SameContentAsTheMainFile_IsNotWrittenAgain() = runTest {
        fs.files[FILE_NAME] = textOf(stateWith(ThemeMode.Dark))
        val store = store()
        assertTrue(store.save(store.load().file))
        assertEquals(0, fs.writes)
        assertTrue(store.save(stateWith(ThemeMode.Light)))
        val writes = fs.writes
        assertTrue(store.save(stateWith(ThemeMode.Light)))
        assertEquals(writes, fs.writes)
    }

    @Test
    fun NewerBackup_BesideADamagedMain_NothingIsTouched() = runTest {
        fs.files[FILE_NAME] = "{"
        fs.files[BACKUP_FILE_NAME] = textOf(stateWith(ThemeMode.Dark)).replace("\"version\":2", "\"version\":3")
        val before = fs.files.toMap()
        val store = store()
        assertEquals(defaults, store.load().file)
        assertTrue(store.save(stateWith(ThemeMode.Christmas)))
        assertTrue(store.save(stateWith(ThemeMode.Light)))
        assertEquals(before, fs.files)
    }

    @Test
    fun BundledFactoryFile_ReadAtEveryStart() = runTest {
        val bundled = """{"presets":[{"id":"factory-cello","pinned":true,"bank":"cello","rows":{"reverb.mix":22}}]}"""
        val assets =
            AssetSource { if (it == FactoryPresets.ASSET_PATH) AssetRead.Bytes(bundled.encodeToByteArray()) else AssetRead.Missing }
        fs.files[FILE_NAME] = textOf(stateWith(ThemeMode.Dark))
        val load = PrivateStateFileStore(fs, rows, assets).load()
        assertEquals(22f, load.factory.activePreset().rows["reverb.mix"])
        assertEquals(load.factory, load.file.library)
        assertEquals(ThemeMode.Dark, load.file.settings.theme)
    }

    @Test
    fun NoReadableFactoryFile_GivesTheDefaultLibrary_AndSaysSo() = runTest {
        for (read in listOf(AssetRead.Missing, AssetRead.Unreadable)) {
            logs.clear()
            val load = PrivateStateFileStore(fs, rows, AssetSource { read }, logs::add).load()
            assertEquals(factory, load.factory)
            assertEquals("ZENEZING statefile: file=${FactoryPresets.ASSET_PATH} Damage at : no factory Sound", logs.first())
        }
    }

    private class InMemoryFileSystem : StateFileSystem {
        val files = LinkedHashMap<String, String>()
        var unreadable: String? = null
        var failure: String? = null

        /** The one file [failure] is for; null = every file. */
        var failsOnly: String? = null
        var writes = 0
        var lastRead: String? = null

        private fun failureOf(name: String): String? = failure.takeIf { failsOnly == null || failsOnly == name }

        override fun read(name: String, maxBytes: Int): FileReadResult {
            lastRead = name
            val content = files[name] ?: return FileReadResult.Missing
            return if (name == unreadable) FileReadResult.Error("EIO") else FileReadResult.Ok(content.encodeToByteArray())
        }

        override fun write(name: String, bytes: ByteArray): String? {
            writes++
            val failure = failureOf(name)
            files[name] = if (failure == null) bytes.decodeToString() else ""
            return failure
        }

        override fun rename(from: String, to: String): String? =
            failureOf(from) ?: null.also { files[to] = checkNotNull(files.remove(from)) }

        override fun delete(name: String) {
            files.remove(name)
        }
    }
}
