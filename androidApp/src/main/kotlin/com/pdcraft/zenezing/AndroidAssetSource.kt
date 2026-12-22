package com.pdcraft.zenezing

import android.content.res.AssetManager
import android.util.Log
import com.pdcraft.zenezing.services.assets.api.AssetRead
import com.pdcraft.zenezing.services.assets.api.AssetSource
import java.io.FileNotFoundException
import java.io.IOException

/** The APK's assets (the bank samples and the factory file). Loader and state file threads. */
class AndroidAssetSource(private val assets: AssetManager) : AssetSource {
    @Suppress("SwallowedException") // Missing optional asset (e.g. a bank's medium layer) maps to AssetRead.Missing.
    override fun read(path: String): AssetRead =
        try {
            AssetRead.Bytes(assets.open(path).use { it.readBytes() })
        } catch (e: FileNotFoundException) {
            AssetRead.Missing
        } catch (e: IOException) {
            Log.w(TAG, "ZENEZING bank: unreadable asset $path", e)
            AssetRead.Unreadable
        }

    private companion object {
        const val TAG = "ZENEZING"
    }
}
