package com.pdcraft.zenezing.services.presets.impl

import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.presets.FactoryPresets
import com.pdcraft.zenezing.domain.presets.PresetCodec
import com.pdcraft.zenezing.domain.presets.PresetDecodeResult
import com.pdcraft.zenezing.domain.presets.PresetName
import com.pdcraft.zenezing.services.assets.api.AssetRead
import com.pdcraft.zenezing.services.assets.api.AssetSource
import com.pdcraft.zenezing.services.presets.api.PresetLoadSource
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

@Suppress("FunctionName")
class FilePresetStoreTests {
    private val rows = ParameterCatalogue.rows

    @Test
    fun FirstStart_WithoutFile_WritesFactoryLibraryWithMidHandpanActive() = runTest {
        val fs = InMemoryPresetFileSystem()
        val logs = ArrayList<String>()
        val store = FilePresetStore(fs, rows, log = logs::add)

        val result = store.load()
        assertEquals(PresetLoadSource.Factory, result.source)
        assertEquals(FactoryPresets.defaultLibrary().presets.size, result.library.presets.size)
        assertEquals(FactoryPresets.ID_MID_HANDPAN, result.library.activeId)
        assertTrue(result.library.presets.all { it.pinned })
        assertTrue(fs.exists(FilePresetStore.FILE_NAME))
        assertTrue(logs.any { it.startsWith("ZENEZING presets: loaded source=factory") })
    }

    @Test
    fun RoundTrip_SaveAndReload_FromMain() = runTest {
        val fs = InMemoryPresetFileSystem()
        val store = FilePresetStore(fs, rows)
        val initial = store.load().library
        val edited =
            initial.copy(
                activeId = FactoryPresets.ID_SAPE,
                presets = initial.presets.map { if (it.id == FactoryPresets.ID_SAPE) it.copy(rows = mapOf("delay.mix" to 35f)) else it },
            )
        assertTrue(store.save(edited, sequence = 1L))

        val reloaded = FilePresetStore(fs, rows).load()
        assertEquals(PresetLoadSource.Main, reloaded.source)
        assertEquals(edited, reloaded.library)
    }

    @Test
    fun NewerSchema_UntouchedOnSave() = runTest {
        val fs = InMemoryPresetFileSystem()
        val rawNewer =
            """{"schemaVersion":2,"activeId":"factory-mid-handpan","presets":[{"id":"factory-mid-handpan","nameKind":"factory","nameBank":"mid-handpan","pinned":true,"bank":"mid-handpan"}]}"""
        fs.files[FilePresetStore.FILE_NAME] = rawNewer
        val store = FilePresetStore(fs, rows)

        val loaded = store.load()
        assertEquals(PresetLoadSource.Main, loaded.source)
        assertTrue(loaded.library.readOnlyNewerSchema)

        val modified = loaded.library.copy(presets = listOf(loaded.library.presets.first().copy(name = PresetName.Typed("Edited"))))
        assertTrue(store.save(modified, sequence = 1L))
        assertEquals(rawNewer, fs.files[FilePresetStore.FILE_NAME])
        assertFalse(fs.exists(FilePresetStore.BACKUP_FILE_NAME))
    }

    @Test
    fun CorruptMainWithGoodBackup_LoadsBackup_SavesCorruptAsBad_AndNextSaveKeepsGoodBackup() = runTest {
        val fs = InMemoryPresetFileSystem()
        val goodLib =
            FactoryPresets.defaultLibrary().let { lib ->
                lib.copy(
                    presets = lib.presets.map { if (it.id == lib.activeId) it.copy(rows = mapOf("reverb.mix" to 40f)) else it },
                )
            }
        val goodBackupJson = PresetCodec.encodeLibrary(goodLib)
        val corruptMain = "{corrupt json!!!"
        fs.files[FilePresetStore.FILE_NAME] = corruptMain
        fs.files[FilePresetStore.BACKUP_FILE_NAME] = goodBackupJson

        val logs = ArrayList<String>()
        val store = FilePresetStore(fs, rows, log = logs::add)
        val loaded = store.load()
        assertEquals(PresetLoadSource.Backup, loaded.source)
        assertEquals(40f, loaded.library.activePreset().rows["reverb.mix"])
        assertEquals(corruptMain, fs.files[FilePresetStore.BAD_FILE_NAME])
        assertTrue(logs.any { it.contains("corrupt main kept as") })
        assertTrue(logs.any { it.contains("loaded source=backup") })

        // Next save writes new valid main WITHOUT overwriting the good .bak with the corrupt main.
        val nextLib =
            loaded.library.copy(
                presets =
                    loaded.library.presets.map {
                        if (it.id == loaded.library.activeId) it.copy(rows = mapOf("reverb.mix" to 55f)) else it
                    },
            )
        assertTrue(store.save(nextLib, sequence = 1L))
        assertEquals(goodBackupJson, fs.files[FilePresetStore.BACKUP_FILE_NAME])
        val mainAfterSave =
            assertIs<PresetDecodeResult.Valid>(
                PresetCodec.decodeLibrary(fs.files.getValue(FilePresetStore.FILE_NAME), rows),
            ).library
        assertEquals(55f, mainAfterSave.activePreset().rows["reverb.mix"])
    }

    @Test
    fun SequenceGuard_StaleWriteNeverReplacesNewer() = runTest {
        val fs = InMemoryPresetFileSystem()
        val store = FilePresetStore(fs, rows)
        val base = store.load().library
        val v1 = base.copy(presets = base.presets.map { if (it.id == base.activeId) it.copy(rows = mapOf("delay.mix" to 10f)) else it })
        val v2 = base.copy(presets = base.presets.map { if (it.id == base.activeId) it.copy(rows = mapOf("delay.mix" to 80f)) else it })

        assertTrue(store.save(v2, sequence = 2L))
        // Stale sequence 1 is ignored.
        assertTrue(store.save(v1, sequence = 1L))

        val reloaded = FilePresetStore(fs, rows).load().library
        assertEquals(80f, reloaded.activePreset().rows["delay.mix"])
    }

    @Test
    fun BundledFactoryAsset_UsedWhenPresent() = runTest {
        val fs = InMemoryPresetFileSystem()
        val customFactory =
            FactoryPresets.defaultLibrary().let { lib ->
                lib.copy(
                    presets = lib.presets.map { if (it.id == lib.activeId) it.copy(rows = mapOf("reverb.mix" to 22f)) else it },
                )
            }
        val assetBytes = PresetCodec.encodeLibrary(customFactory).encodeToByteArray()
        val assets = AssetSource { path -> if (path == FactoryPresets.ASSET_PATH) AssetRead.Bytes(assetBytes) else AssetRead.Missing }

        val loaded = FilePresetStore(fs, rows, assetSource = assets).load()
        assertEquals(PresetLoadSource.Factory, loaded.source)
        assertEquals(22f, loaded.library.activePreset().rows["reverb.mix"])
    }

    @Test
    fun FactoryRead_EveryStart_EvenWhenTheMainFileLoads() = runTest {
        val fs = InMemoryPresetFileSystem()
        fs.files[FilePresetStore.FILE_NAME] = PresetCodec.encodeLibrary(FactoryPresets.defaultLibrary())
        val customFactory =
            FactoryPresets.defaultLibrary().let { lib ->
                lib.copy(
                    presets = lib.presets.map { if (it.id == lib.activeId) it.copy(rows = mapOf("reverb.mix" to 22f)) else it },
                )
            }
        val assetBytes = PresetCodec.encodeLibrary(customFactory).encodeToByteArray()
        val assets = AssetSource { path -> if (path == FactoryPresets.ASSET_PATH) AssetRead.Bytes(assetBytes) else AssetRead.Missing }

        val loaded = FilePresetStore(fs, rows, assetSource = assets).load()
        assertEquals(PresetLoadSource.Main, loaded.source)
        assertEquals(22f, loaded.factory.activePreset().rows["reverb.mix"])
    }

    private class InMemoryPresetFileSystem : PresetFileSystem {
        val files = LinkedHashMap<String, String>()

        override fun exists(name: String): Boolean = name in files

        override fun readText(name: String, maxBytes: Int): FileReadResult {
            val content = files[name] ?: return FileReadResult.Missing
            return if (content.encodeToByteArray().size > maxBytes) FileReadResult.TooLarge else FileReadResult.Ok(content)
        }

        override fun writeAtomic(targetName: String, tempName: String, content: String): String? {
            files[targetName] = content
            files.remove(tempName)
            return null
        }

        override fun copyFile(sourceName: String, destName: String): String? {
            val content = files[sourceName] ?: return "source missing"
            files[destName] = content
            return null
        }
    }
}
