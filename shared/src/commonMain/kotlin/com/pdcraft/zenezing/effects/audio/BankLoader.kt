package com.pdcraft.zenezing.effects.audio

import com.pdcraft.zenezing.services.assets.api.AssetRead
import com.pdcraft.zenezing.services.assets.api.AssetSource
import com.pdcraft.zenezing.domain.bank.BankDefinition
import com.pdcraft.zenezing.domain.bank.BankFailure
import com.pdcraft.zenezing.domain.bank.BankId
import com.pdcraft.zenezing.domain.bank.ManifestParse
import com.pdcraft.zenezing.domain.bank.SampleClip
import com.pdcraft.zenezing.domain.bank.TrimFrames
import com.pdcraft.zenezing.domain.bank.bankFiles
import com.pdcraft.zenezing.domain.bank.headerMatches
import com.pdcraft.zenezing.domain.bank.parseManifest
import com.pdcraft.zenezing.domain.bank.trimFrames
import com.pdcraft.zenezing.services.audio.api.AudioEngine
import com.pdcraft.zenezing.services.audio.api.ClipDecodeResult
import com.pdcraft.zenezing.services.audio.api.DecodedClip
import com.pdcraft.zenezing.services.audio.api.LoadedBank
import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.BankLoadFailed
import com.pdcraft.zenezing.services.state.api.BankLoaded
import com.pdcraft.zenezing.services.state.api.RequestId
import com.pdcraft.zenezing.services.state.api.ResultSink
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** The bundled samples' folder in the assets: the app build copies the bank export there (androidApp build script). */
internal const val SAMPLES_DIR = "samples"

/** The bank manifest in [SAMPLES_DIR]; its format: the header comment of ManifestReader. */
internal const val MANIFEST_FILE = "manifest.json"

/** Loads one bank at a time on the loader dispatcher and sends the result to the store; a newer request cancels an older load. */
class BankLoader(
    private val assets: AssetSource,
    private val engine: AudioEngine,
    private val results: ResultSink,
    private val scope: CoroutineScope,
    private val loaderDispatcher: CoroutineDispatcher,
    private val log: BankLog,
) {
    // main thread only: the newest load
    private var job: Job? = null

    /**
     * Main thread: starts loading [bank] for [request]. A cancelled load frees what it decoded; a result already sent is dropped by the
     * store as stale.
     */
    fun load(bank: BankId, request: RequestId) {
        job?.cancel()
        job = scope.launch(loaderDispatcher) { readAndSend(bank, request) }
    }

    /**
     * Loader thread: reads [bank] and sends its result. A throw (out of memory, a programmer error) ends the request as a failure first,
     * then goes on to the holder's handler; a cancelled load reports nothing.
     */
    @Suppress("TooGenericExceptionCaught") // Every throw, Errors included (out of memory), must end the request; it is passed on.
    private suspend fun readAndSend(bank: BankId, request: RequestId) {
        val read =
            try {
                readBank(bank, assets, engine)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Throwable) {
                if (currentCoroutineContext().isActive) fail(bank, request, BankFailure.UnreadableFile, failure.toString())
                throw failure
            }
        when (read) {
            is BankRead.Read -> results.send(BankLoaded(read.bank, request))
            is BankRead.Failed -> fail(bank, request, read.reason, read.detail)
        }
    }

    private fun fail(bank: BankId, request: RequestId, reason: BankFailure, detail: String) {
        log.write("ZENEZING bank: failed id=${bank.value} reason=${reason.name} $detail")
        results.send(BankLoadFailed(bank, reason, request, ActionSource.Loader))
    }
}

/** What [readBank] found. */
sealed interface BankRead {
    class Read(val bank: LoadedBank) : BankRead

    /** [detail] for the log only. */
    data class Failed(val reason: BankFailure, val detail: String) : BankRead
}

/**
 * Loader thread: bank [id] from the manifest in [assets], each sample file read once, decoded by the engine's WAV reader without its
 * trimmed frames and checked against the manifest's facts before any clip reaches the engine. Cancellable between files; decoded
 * clips are freed on every path but success.
 */
suspend fun readBank(id: BankId, assets: AssetSource, engine: AudioEngine): BankRead =
    when (val manifest = readManifest(assets)) {
        is ManifestRead.Failed -> manifest.error
        is ManifestRead.Parsed -> {
            val definition = manifest.banks.firstOrNull { it.id == id }
            if (definition == null) {
                BankRead.Failed(BankFailure.UnknownBank, "")
            } else {
                decodeBankClips(definition, assets, engine)
            }
        }
    }

private sealed interface ManifestRead {
    class Parsed(val banks: List<BankDefinition>) : ManifestRead

    class Failed(val error: BankRead.Failed) : ManifestRead
}

private fun readManifest(assets: AssetSource): ManifestRead =
    when (val manifest = assets.read("$SAMPLES_DIR/$MANIFEST_FILE")) {
        AssetRead.Missing -> ManifestRead.Failed(BankRead.Failed(BankFailure.NoSamples, "no $MANIFEST_FILE"))
        AssetRead.Unreadable -> ManifestRead.Failed(BankRead.Failed(BankFailure.UnreadableFile, MANIFEST_FILE))
        is AssetRead.Bytes ->
            when (val parse = parseManifest(manifest.bytes.decodeToString())) {
                is ManifestParse.Invalid -> ManifestRead.Failed(BankRead.Failed(BankFailure.InvalidManifest, parse.reason))
                is ManifestParse.Parsed -> ManifestRead.Parsed(parse.banks)
            }
    }

private suspend fun decodeBankClips(definition: BankDefinition, assets: AssetSource, engine: AudioEngine): BankRead {
    val files = bankFiles(definition)
    val clips = ArrayList<DecodedClip>(files.size)
    var handedOver = false
    var failure: BankRead.Failed? = null
    try {
        for (file in files) {
            currentCoroutineContext().ensureActive()
            failure = decodeFileInto(file, assets, engine, clips)
            if (failure != null) break
        }
        if (failure == null) {
            currentCoroutineContext().ensureActive()
            handedOver = true
        }
        return failure ?: BankRead.Read(LoadedBank(definition, files, clips))
    } finally {
        if (!handedOver) for (clip in clips) engine.freeClip(clip)
    }
}

private fun decodeFileInto(
    file: SampleClip,
    assets: AssetSource,
    engine: AudioEngine,
    clips: MutableList<DecodedClip>,
): BankRead.Failed? {
    val bytes =
        when (val read = assets.read("$SAMPLES_DIR/${file.file}")) {
            is AssetRead.Bytes -> read.bytes
            AssetRead.Missing, AssetRead.Unreadable -> return BankRead.Failed(BankFailure.UnreadableFile, file.file)
        }
    val trim =
        when (val frames = trimFrames(file)) {
            is TrimFrames.Trimmed -> frames
            TrimFrames.OutOfRange -> error("ZENEZING bank: ${file.file} trims passed the manifest reader")
        }
    return when (val decoded = engine.decodeClip(bytes, startTrimFrames = trim.startTrimFrames, endTrimFrames = trim.endTrimFrames)) {
        is ClipDecodeResult.Failed -> BankRead.Failed(BankFailure.InvalidClip, "${file.file} ${decoded.status.name}")
        is ClipDecodeResult.Decoded -> {
            val clip = decoded.clip
            clips.add(clip)
            if (headerMatches(file, clip.sampleRate, clip.bits, clip.channels, clip.frames)) {
                null
            } else {
                val found = "rate=${clip.sampleRate} bits=${clip.bits} channels=${clip.channels} frames=${clip.frames}"
                BankRead.Failed(BankFailure.InvalidClip, "${file.file} header $found")
            }
        }
    }
}
