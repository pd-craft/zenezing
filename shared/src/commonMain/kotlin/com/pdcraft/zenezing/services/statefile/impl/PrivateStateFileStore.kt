package com.pdcraft.zenezing.services.statefile.impl

import com.pdcraft.zenezing.domain.catalogue.ParameterRow
import com.pdcraft.zenezing.domain.json.JsonProblem
import com.pdcraft.zenezing.domain.presets.FactoryPresets
import com.pdcraft.zenezing.domain.presets.PresetLibrary
import com.pdcraft.zenezing.domain.statefile.StateFile
import com.pdcraft.zenezing.domain.statefile.StateFileCodec
import com.pdcraft.zenezing.domain.statefile.StateFileDecode
import com.pdcraft.zenezing.domain.statefile.problemLines
import com.pdcraft.zenezing.services.assets.api.AssetRead
import com.pdcraft.zenezing.services.assets.api.AssetSource
import com.pdcraft.zenezing.services.statefile.api.StateFileLoad
import com.pdcraft.zenezing.services.statefile.api.StateFileLog
import com.pdcraft.zenezing.services.statefile.api.StateFileStore

/** What [StateFileSystem.read] found. */
internal sealed interface FileReadResult {
    class Ok(val bytes: ByteArray) : FileReadResult

    data object Missing : FileReadResult

    data class Error(val reason: String) : FileReadResult
}

/**
 * The single steps of the store's file work in one private directory, so a test can fail or stop at each. A step that can fail
 * returns the reason, null = done.
 */
internal interface StateFileSystem {
    fun read(name: String, maxBytes: Int): FileReadResult

    /** Creates or truncates [name], writes [bytes] and syncs them to the storage; a failure may leave a part. */
    fun write(name: String, bytes: ByteArray): String?

    /** Puts [from] in the place of [to] in one step; a failure leaves both as they were. */
    fun rename(from: String, to: String): String?

    fun delete(name: String)
}

/**
 * [StateFileStore] over one private file. Load order: main, `.bak`, defaults. The first write after a load keeps the main file it
 * replaces: as `.bak` when it loaded, as `.bad` when it did not. A newer app's file is never touched.
 */
// State file thread only (one serial IO dispatcher).
class PrivateStateFileStore internal constructor(
    private val fs: StateFileSystem,
    private val catalogueRows: List<ParameterRow>,
    private val assetSource: AssetSource? = null,
    private val log: StateFileLog? = null,
) : StateFileStore {
    /** What the next write replaces. */
    private enum class MainFile { NothingToKeep, Loaded, Damaged, Newer }

    private var mainFile = MainFile.NothingToKeep

    /** What the main file holds as far as known: the backup's source, and a save of the same content writes nothing. */
    private var mainContent: ByteArray? = null
    private var factory: PresetLibrary = FactoryPresets.defaultLibrary()
    private var writeFailureLogged = false

    override suspend fun load(): StateFileLoad {
        factory = readFactory()
        val mainRead = readFile(FILE_NAME)
        val main = decode(FILE_NAME, mainRead)
        val backup =
            if (main == null || main is StateFileDecode.Refused) decode(BACKUP_FILE_NAME, readFile(BACKUP_FILE_NAME)) else null
        mainContent = (mainRead as? FileReadResult.Ok)?.bytes?.takeIf { main is StateFileDecode.Valid }
        mainFile =
            when {
                main is StateFileDecode.Newer || backup is StateFileDecode.Newer -> MainFile.Newer
                main is StateFileDecode.Valid -> MainFile.Loaded
                main is StateFileDecode.Refused -> MainFile.Damaged
                else -> MainFile.NothingToKeep
            }
        val (source, file) =
            when {
                main is StateFileDecode.Valid -> "main" to main.file
                backup is StateFileDecode.Valid -> "backup" to backup.file
                else -> "defaults" to StateFileCodec.defaults(catalogueRows, factory)
            }
        log?.log("ZENEZING statefile: loaded source=$source presets=${file.library.presets.size}")
        return StateFileLoad(file, factory)
    }

    private fun readFactory(): PresetLibrary {
        val problems = ArrayList<JsonProblem>()
        val bytes = (assetSource?.read(FactoryPresets.ASSET_PATH) as? AssetRead.Bytes)?.bytes ?: ByteArray(0)
        val library = FactoryPresets.parseOrDefault(bytes, catalogueRows, problems)
        logProblems(FactoryPresets.ASSET_PATH, problems.filter { it.kind != JsonProblem.Kind.LeftOut })
        return library
    }

    private fun logProblems(file: String, problems: List<JsonProblem>) {
        for (line in problemLines(file, problems)) log?.log(line)
    }

    override suspend fun save(file: StateFile): Boolean {
        val content = StateFileCodec.encode(file, catalogueRows, factory)
        if (mainFile == MainFile.Newer || content.contentEquals(mainContent)) return true
        val failure =
            if (content.size > StateFileCodec.MAX_FILE_BYTES) {
                "exceeds ${StateFileCodec.MAX_FILE_BYTES} bytes"
            } else {
                keepMain() ?: replace(FILE_NAME, content)
            }
        if (failure == null) {
            mainFile = MainFile.NothingToKeep
            mainContent = content
        } else if (!writeFailureLogged) {
            log?.log("ZENEZING statefile: write failed reason=$failure")
        }
        writeFailureLogged = failure != null
        return failure == null
    }

    /** Null when the main file may be replaced. A failed backup does not stop the write, which itself keeps the old file until its end. */
    private fun keepMain(): String? =
        when (mainFile) {
            MainFile.Loaded -> {
                val failure = mainContent?.let { replace(BACKUP_FILE_NAME, it) }
                if (failure == null) {
                    mainFile = MainFile.NothingToKeep
                } else if (!writeFailureLogged) {
                    log?.log("ZENEZING statefile: backup failed reason=$failure")
                }
                null
            }
            MainFile.Damaged -> {
                val failure = fs.rename(FILE_NAME, BAD_FILE_NAME)
                if (failure == null) mainFile = MainFile.NothingToKeep
                failure
            }
            MainFile.NothingToKeep, MainFile.Newer -> null
        }

    /** [name] holds its old content or the whole of [content], never less, wherever this stops. */
    private fun replace(name: String, content: ByteArray): String? {
        val temp = "$name.tmp"
        val failure = fs.write(temp, content) ?: fs.rename(temp, name)
        if (failure != null) fs.delete(temp)
        return failure
    }

    private fun readFile(name: String): FileReadResult = fs.read(name, StateFileCodec.MAX_FILE_BYTES)

    /** Null when there is no such file. */
    @Suppress("TooGenericExceptionCaught") // Whatever the reading of a file throws, that file is damaged and the next one is tried.
    private fun decode(name: String, read: FileReadResult): StateFileDecode? {
        val decoded =
            when (read) {
                FileReadResult.Missing -> null
                is FileReadResult.Error -> StateFileDecode.Refused("read failed: ${read.reason}")
                is FileReadResult.Ok ->
                    try {
                        StateFileCodec.decode(read.bytes, catalogueRows, factory)
                    } catch (e: Exception) {
                        StateFileDecode.Refused("decode failed: $e")
                    }
            }
        when (decoded) {
            is StateFileDecode.Refused -> log?.log("ZENEZING statefile: refused file=$name reason=${decoded.reason}")
            is StateFileDecode.Newer -> log?.log("ZENEZING statefile: kept file=$name newer version ${decoded.version}, nothing is saved")
            is StateFileDecode.Valid -> logProblems(name, decoded.problems)
            null -> Unit
        }
        return decoded
    }

    internal companion object {
        const val FILE_NAME = StateFileCodec.FILE_NAME
        const val BACKUP_FILE_NAME = "$FILE_NAME.bak"
        const val BAD_FILE_NAME = "$FILE_NAME.bad"
    }
}
