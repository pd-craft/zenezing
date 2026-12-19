package com.dpcraft.zenezing.services.audio.api

import com.dpcraft.zenezing.domain.bank.BankDefinition
import com.dpcraft.zenezing.domain.bank.SampleClip
import com.dpcraft.zenezing.domain.bank.bankFiles
import com.dpcraft.zenezing.services.state.api.BankPayload

/**
 * A bank decoded on the loader and checked against its manifest: [clips] are [files] (= [bankFiles] of [definition]) in engine
 * memory, owned by this object until the audio sink registers them. A result that never gets there (stale, undelivered) is
 * [free]d instead.
 */
class LoadedBank(
    override val definition: BankDefinition,
    val files: List<SampleClip>,
    val clips: List<DecodedClip>,
) : BankPayload {

    init {
        require(clips.size == files.size) { "ZENEZING bank: ${clips.size} clips for ${files.size} files" }
    }

    /** Any thread but the audio thread: frees every clip in [engine]; the last call on this object. */
    fun free(engine: AudioEngine) {
        for (clip in clips) engine.freeClip(clip)
    }
}
