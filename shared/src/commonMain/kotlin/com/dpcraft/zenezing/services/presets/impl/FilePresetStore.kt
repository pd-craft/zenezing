package com.dpcraft.zenezing.services.presets.impl

import com.dpcraft.zenezing.domain.catalogue.ParameterRow
import com.dpcraft.zenezing.domain.presets.FactoryPresets
import com.dpcraft.zenezing.domain.presets.PresetCodec
import com.dpcraft.zenezing.domain.presets.PresetDecodeResult
import com.dpcraft.zenezing.domain.presets.PresetLibrary
import com.dpcraft.zenezing.services.assets.api.AssetRead
import com.dpcraft.zenezing.services.assets.api.AssetSource
import com.dpcraft.zenezing.services.presets.api.PresetLoadResult
import com.dpcraft.zenezing.services.presets.api.PresetLoadSource
import com.dpcraft.zenezing.services.presets.api.PresetLog
import com.dpcraft.zenezing.services.presets.api.PresetStore

/** Minimal file-system abstraction for [FilePresetStore], allowing pure host tests without platform IO. */
internal sealed interface FileReadResult {
    data class Ok(val text: String) : FileReadResult

    data object Missing : FileReadResult

    data object TooLarge : FileReadResult

    data class Error(val reason: String) : FileReadResult
}

/** File-system operations for one private directory holding `presets.v1.json` and its siblings. */
internal interface PresetFileSystem {
    fun exists(name: String): Boolean

    fun readText(name: String, maxBytes: Int): FileReadResult

    fun writeAtomic(targetName: String, tempName: String, content: String): String?

    fun copyFile(sourceName: String, destName: String): String?
}

/**
 * File-backed [PresetStore] with atomic temp+rename writes, `.bak` rotation only from a parsed main file,
 * corrupt main preservation as `.bad`, load fallback (`main` → `.bak` → factory), and sequence-guarded serial writes.
 * The bundled factory file is read at every start and never written.
 */
// Loader thread only (single serial IO dispatcher).
class FilePresetStore internal constructor(
    private val fs: PresetFileSystem,
    private val catalogueRows: List<ParameterRow>,
    private val assetSource: AssetSource? = null,
    private val log: PresetLog? = null,
) : PresetStore {
    private var mainFileParsed = false
    private var readOnlyNewerSchema = false
    private var lastWrittenSequence = -1L

    override suspend fun load(): PresetLoadResult {
        val factory = readFactory()
        val mainResult = tryLoad(FILE_NAME, isMain = true)
        return if (mainResult != null) {
            mainFileParsed = true
            readOnlyNewerSchema = mainResult.readOnlyNewerSchema
            val roSuffix = if (readOnlyNewerSchema) " readOnly=true" else ""
            log?.log("ZENEZING presets: loaded source=main count=${mainResult.presets.size} schema=${mainResult.schemaVersion}$roSuffix")
            PresetLoadResult(mainResult, PresetLoadSource.Main, factory)
        } else {
            loadBackupOrFactory(factory)
        }
    }

    private fun readFactory(): PresetLibrary {
        val factoryBytes = (assetSource?.read(FactoryPresets.ASSET_PATH) as? AssetRead.Bytes)?.bytes
        return FactoryPresets.parseOrDefault(factoryBytes, catalogueRows)
    }

    private fun loadBackupOrFactory(factory: PresetLibrary): PresetLoadResult {
        mainFileParsed = false
        val backupResult = tryLoad(BACKUP_FILE_NAME, isMain = false)
        return if (backupResult != null) {
            readOnlyNewerSchema = backupResult.readOnlyNewerSchema
            val roSuffix = if (readOnlyNewerSchema) " readOnly=true" else ""
            log?.log(
                "ZENEZING presets: loaded source=backup count=${backupResult.presets.size} schema=${backupResult.schemaVersion}$roSuffix"
            )
            PresetLoadResult(backupResult, PresetLoadSource.Backup, factory)
        } else {
            readOnlyNewerSchema = false
            log?.log("ZENEZING presets: loaded source=factory count=${factory.presets.size}")
            val _ = writeFile(factory, sequence = 0L)
            PresetLoadResult(factory, PresetLoadSource.Factory, factory)
        }
    }

    override suspend fun save(library: PresetLibrary, sequence: Long): Boolean =
        if (readOnlyNewerSchema || library.readOnlyNewerSchema || sequence <= lastWrittenSequence) {
            true
        } else {
            writeFile(library, sequence)
        }

    private fun tryLoad(fileName: String, isMain: Boolean): PresetLibrary? {
        val text =
            when (val read = fs.readText(fileName, PresetLibrary.MAX_FILE_BYTES)) {
                FileReadResult.Missing -> null
                FileReadResult.TooLarge -> {
                    handleCorrupt(fileName, isMain, "exceeds ${PresetLibrary.MAX_FILE_BYTES} bytes")
                    null
                }
                is FileReadResult.Error -> {
                    log?.log("ZENEZING presets: read failed file=$fileName reason=${read.reason}")
                    null
                }
                is FileReadResult.Ok -> read.text
            }
        return if (text == null) {
            null
        } else {
            when (val decoded = PresetCodec.decodeLibrary(text, catalogueRows)) {
                is PresetDecodeResult.Valid -> decoded.library
                is PresetDecodeResult.Invalid -> {
                    handleCorrupt(fileName, isMain, decoded.reason)
                    null
                }
            }
        }
    }

    private fun handleCorrupt(fileName: String, isMain: Boolean, reason: String) {
        if (isMain) {
            val copyErr = fs.copyFile(fileName, BAD_FILE_NAME)
            val badNote = if (copyErr == null) "kept as $BAD_FILE_NAME" else "copy to $BAD_FILE_NAME failed ($copyErr)"
            log?.log("ZENEZING presets: corrupt main $badNote reason=$reason")
        } else {
            log?.log("ZENEZING presets: corrupt backup file=$fileName reason=$reason")
        }
    }

    private fun writeFile(library: PresetLibrary, sequence: Long): Boolean {
        val content = PresetCodec.encodeLibrary(library)
        // Rotate .bak only from a main file that parsed cleanly, so a corrupt main never overwrites a good backup.
        if (mainFileParsed && fs.exists(FILE_NAME)) {
            val bakError = fs.copyFile(FILE_NAME, BACKUP_FILE_NAME)
            if (bakError != null) {
                log?.log("ZENEZING presets: backup rotation failed reason=$bakError")
            }
        }
        val writeError = fs.writeAtomic(FILE_NAME, TEMP_FILE_NAME, content)
        if (writeError != null) {
            log?.log("ZENEZING presets: write failed seq=$sequence reason=$writeError")
            return false
        }
        lastWrittenSequence = sequence
        mainFileParsed = true
        return true
    }

    companion object {
        const val FILE_NAME = PresetLibrary.FILE_NAME
        const val TEMP_FILE_NAME = "$FILE_NAME.tmp"
        const val BACKUP_FILE_NAME = "$FILE_NAME.bak"
        const val BAD_FILE_NAME = "$FILE_NAME.bad"
    }
}
