package com.pdcraft.zenezing.services.statefile.impl

import com.pdcraft.zenezing.domain.catalogue.ParameterRow
import com.pdcraft.zenezing.services.assets.api.AssetSource
import com.pdcraft.zenezing.services.statefile.api.StateFileLog
import com.pdcraft.zenezing.services.statefile.api.StateFileStore
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/** The state file's store in [directory]. */
fun createStateFileStore(
    directory: File,
    catalogueRows: List<ParameterRow>,
    assetSource: AssetSource? = null,
    log: StateFileLog? = null,
): StateFileStore = PrivateStateFileStore(JvmStateFileSystem(directory), catalogueRows, assetSource, log)

// Each step of a call is a fault point of the tests' FaultyFileSystem: a step added here is added there.
internal class JvmStateFileSystem(private val directory: File) : StateFileSystem {
    override fun read(name: String, maxBytes: Int): FileReadResult {
        val file = File(directory, name)
        return when {
            !file.exists() -> FileReadResult.Missing
            file.length() > maxBytes.toLong() -> FileReadResult.Error("exceeds $maxBytes bytes")
            else ->
                try {
                    FileReadResult.Ok(file.readBytes())
                } catch (e: IOException) {
                    FileReadResult.Error(e.message ?: "IOException")
                }
        }
    }

    override fun write(name: String, bytes: ByteArray): String? =
        try {
            FileOutputStream(File(directory, name)).use { stream ->
                stream.write(bytes)
                stream.fd.sync()
            }
            null
        } catch (e: IOException) {
            e.message ?: "IOException"
        }

    override fun rename(from: String, to: String): String? =
        if (File(directory, from).renameTo(File(directory, to))) null else "rename failed"

    override fun delete(name: String) {
        val _ = File(directory, name).delete()
    }
}
