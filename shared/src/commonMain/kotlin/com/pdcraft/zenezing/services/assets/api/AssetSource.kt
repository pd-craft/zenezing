package com.pdcraft.zenezing.services.assets.api

/** The app's bundled files (Android assets; a fake in tests). Loader and state file threads. */
fun interface AssetSource {
    /** The whole file at [path], relative to the assets root. */
    fun read(path: String): AssetRead
}

/** What [AssetSource.read] found. */
sealed interface AssetRead {
    class Bytes(val bytes: ByteArray) : AssetRead

    data object Missing : AssetRead

    /** It exists but could not be read; the source has logged why. */
    data object Unreadable : AssetRead
}
