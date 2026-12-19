package com.dpcraft.zenezing.services.assets.api

import com.dpcraft.zenezing.domain.bank.TestBank
import com.dpcraft.zenezing.domain.bank.manifestJson

/** Assets from a map; a path not in it is missing. Records each read path. */
class FakeAssets(private val files: Map<String, ByteArray>) : AssetSource {
    val reads = ArrayList<String>()

    override fun read(path: String): AssetRead {
        reads.add(path)
        return files[path]?.let { AssetRead.Bytes(it) } ?: AssetRead.Missing
    }
}

/** The manifest and every file of [banks]. */
fun fakeAssets(vararg banks: TestBank): FakeAssets {
    val files = HashMap<String, ByteArray>()
    files["samples/manifest.json"] = manifestJson(*banks).encodeToByteArray()
    for (bank in banks) files.putAll(bank.assets())
    return FakeAssets(files)
}
