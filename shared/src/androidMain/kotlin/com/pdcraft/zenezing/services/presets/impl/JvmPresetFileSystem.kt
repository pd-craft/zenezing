package com.pdcraft.zenezing.services.presets.impl

import com.pdcraft.zenezing.domain.catalogue.ParameterRow
import com.pdcraft.zenezing.services.assets.api.AssetSource
import com.pdcraft.zenezing.services.presets.api.PresetLog
import com.pdcraft.zenezing.services.presets.api.PresetStore
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/** Creates an Android/JVM [FilePresetStore] rooted at [directory]. */
fun createFilePresetStore(
    directory: File,
    catalogueRows: List<ParameterRow>,
    assetSource: AssetSource? = null,
    log: PresetLog? = null,
): PresetStore = FilePresetStore(JvmPresetFileSystem(directory), catalogueRows, assetSource, log)

/** Android/JVM [PresetFileSystem] writing UTF-8 without BOM via temp file, fsync, and atomic rename. */
private class JvmPresetFileSystem(private val directory: File) : PresetFileSystem {
    override fun exists(name: String): Boolean = File(directory, name).isFile

    override fun readText(name: String, maxBytes: Int): FileReadResult {
        val file = File(directory, name)
        return when {
            !file.exists() -> FileReadResult.Missing
            !file.isFile -> FileReadResult.Error("not a regular file")
            file.length() > maxBytes.toLong() -> FileReadResult.TooLarge
            else ->
                try {
                    FileReadResult.Ok(file.readBytes().decodeToString())
                } catch (e: IOException) {
                    FileReadResult.Error(e.message ?: "IOException")
                }
        }
    }

    override fun writeAtomic(targetName: String, tempName: String, content: String): String? {
        if (!directory.exists() && !directory.mkdirs()) {
            return "could not create directory"
        }
        val tempFile = File(directory, tempName)
        val targetFile = File(directory, targetName)
        return try {
            FileOutputStream(tempFile).use { stream ->
                stream.write(content.encodeToByteArray())
                stream.fd.sync()
            }
            if (tempFile.renameTo(targetFile)) {
                null
            } else {
                // Fallback when target exists on filesystems where renameTo does not overwrite atomically.
                targetFile.delete()
                if (tempFile.renameTo(targetFile)) null else "rename failed"
            }
        } catch (e: IOException) {
            tempFile.delete()
            e.message ?: "IOException"
        }
    }

    override fun copyFile(sourceName: String, destName: String): String? {
        val source = File(directory, sourceName)
        if (!source.isFile) return "source missing"
        val dest = File(directory, destName)
        val temp = File(directory, "$destName.tmp")
        return try {
            source.inputStream().use { input ->
                FileOutputStream(temp).use { stream ->
                    val _ = input.copyTo(stream)
                    stream.fd.sync()
                }
            }
            if (temp.renameTo(dest)) {
                null
            } else {
                dest.delete()
                if (temp.renameTo(dest)) null else "rename failed"
            }
        } catch (e: IOException) {
            temp.delete()
            e.message ?: "IOException"
        }
    }
}
