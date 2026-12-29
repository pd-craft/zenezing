package com.pdcraft.zenezing.effects.audio

import com.pdcraft.zenezing.domain.bank.BankDefinition
import com.pdcraft.zenezing.domain.bank.BankFailure
import com.pdcraft.zenezing.domain.bank.NO_FILE
import com.pdcraft.zenezing.domain.bank.SampleClip
import com.pdcraft.zenezing.services.audio.api.LoadedBank
import com.pdcraft.zenezing.domain.bank.bankFiles
import com.pdcraft.zenezing.domain.bank.bankLayout
import com.pdcraft.zenezing.domain.bank.resonatorHz
import com.pdcraft.zenezing.domain.bank.resonatorStrings
import com.pdcraft.zenezing.domain.catalogue.EngineParameter
import com.pdcraft.zenezing.domain.catalogue.EngineTable
import com.pdcraft.zenezing.domain.catalogue.EngineTarget
import com.pdcraft.zenezing.domain.catalogue.ParameterId
import com.pdcraft.zenezing.domain.catalogue.ParameterRow
import com.pdcraft.zenezing.domain.catalogue.engineValue
import com.pdcraft.zenezing.domain.pitch.PitchMath
import com.pdcraft.zenezing.services.audio.api.AudioEngine
import com.pdcraft.zenezing.services.audio.api.ClipHandle
import com.pdcraft.zenezing.services.audio.api.DecodedClip
import com.pdcraft.zenezing.services.audio.api.LayerClip
import com.pdcraft.zenezing.services.state.api.Action
import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.BankApplied
import com.pdcraft.zenezing.services.state.api.BankLoadFailed
import com.pdcraft.zenezing.services.state.api.BankState
import com.pdcraft.zenezing.services.state.api.ChangeSubscriber
import com.pdcraft.zenezing.services.state.api.State
import com.pdcraft.zenezing.services.state.api.bendSemitones
import com.pdcraft.zenezing.services.state.api.output
import com.pdcraft.zenezing.domain.touch.PadLayoutMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** While retired clips wait for their last voice: how often the engine is asked to free the ones it has let go of. */
internal const val RETIRE_COLLECT_INTERVAL_MS = 1000L

/**
 * The audio sink, the store's effect handler for the engine (main thread): a changed row → one `setParam` per engine target and lane
 * (an effect's on/off is its rows' values, so it follows the store's effect activity); a bank request → a load; a loaded bank → its
 * clips registered, the bank set on the pad layout ([BankApplied], or [BankLoadFailed]), the old bank retired, the Resonator tuned to
 * its notes; a pad layout switch → the bank in the engine remapped over the same clips (the Resonator keeps its tuning); an output
 * that came back after the engine refused commands → all of it sent once more.
 */
// After warm-up a row change allocates nothing (SinkAllocationTests): it runs on the note path when NoteSender flushes.
class AudioSink(
    private val engine: AudioEngine,
    rows: List<ParameterRow>,
    private val loader: BankLoader,
    private val dispatch: (Action) -> Unit,
    /** Main dispatcher: the retire collector. */
    private val scope: CoroutineScope,
    private val log: BankLog,
) : ChangeSubscriber {
    // A row that drives no engine parameter (ParameterRow.drivesEngine) has none: its change pushes nothing.
    private val targets: Array<List<EngineTarget>> =
        Array(rows.size) {
            if (!rows[it].drivesEngine) {
                emptyList()
            } else {
                requireNotNull(EngineTable.targets[rows[it].key]) { "ZENEZING store: row ${rows[it].key} drives no engine parameter" }
            }
        }

    // main thread only, like every member below: the clips of the bank in the engine, retired when the next one is set.
    private var liveClips: List<ClipHandle> = emptyList()
    private var liveBank: BankDefinition? = null
    private var liveLayout = PadLayoutMode.Grid3x3
    private var activeStrings: IntArray? = null

    // Clips retired and not yet freed; the collector runs while above 0 and the stream runs (only a render lets go of a clip).
    private var retiring = 0

    // Clips whose retire a full command queue refused: the engine holds them until it is asked again.
    private val refusedRetires = ArrayList<ClipHandle>()

    // The engine's count of refused commands at the last resend.
    private var refusedSeen = 0L
    private var streamRunning = false
    private var collector: Job? = null

    override fun onParameterChanged(id: ParameterId, state: State) {
        val rowTargets = targets[id.index]
        if (rowTargets.isEmpty()) return
        val row = state.rows[id.index]
        // One output for all pads: a pad parameter gets it on each of its lanes (one per pad bus), any other on lane 0.
        val value = output(state, id)
        for (t in 0 until rowTargets.size) {
            val target = rowTargets[t]
            val engineValue = engineValue(row, target.map, value)
            for (lane in 0 until EngineTable.lanes[target.parameter.value]) engine.setParam(target.parameter, lane, engineValue)
        }
    }

    override fun onBankChanged(state: State) {
        when (val bank = state.bank) {
            is BankState.Loading -> loader.load(bank.bankId, bank.request)
            is BankState.Loaded -> apply(bank, state)
            BankState.None, is BankState.Ready, is BankState.Failed -> Unit
        }
    }

    // No decode and no register or retire: one setBank over the clips already in the engine; ringing voices keep theirs.
    override fun onSettingsChanged(state: State) {
        val layout = state.settings.padLayout
        if (layout != liveLayout) setLayout(layout)
    }

    private fun setLayout(layout: PadLayoutMode) {
        val bank = liveBank ?: return
        val set = engine.setBank(engineLayout(bank, bankFiles(bank), liveClips, layout))
        if (set) liveLayout = layout
        log.write("ZENEZING bank: layout id=${bank.id.value} layout=${layout.wireKey} set=$set")
    }

    override fun onPitchChanged(state: State) {
        engine.setParam(EngineParameter.MASTER_PITCH_SHIFT, 0, PitchMath.globalShiftRatio(state.pitch))
        // The slide's pitch bend rides on the live, smoothed fine tune: every ringing note bends, and the Resonator with them.
        engine.setParam(EngineParameter.MASTER_FINE_TUNE, 0, PitchMath.fineTuneRatio(state.pitch.fineTuneCents) * bendRatio(state))
        val strings = activeStrings ?: return
        applyResonatorTuning(strings, state)
    }

    /**
     * The holder's stream started, or runs again or still after a resume: sends everything again if the engine refused commands since
     * the last time, frees what it let go of and resumes the collector while retired clips remain.
     */
    fun onStreamStarted(state: State) {
        streamRunning = true
        val refused = engine.droppedCommands()
        if (refused != refusedSeen) {
            // Before the resend, so commands refused during it are sent again at the next start or resume.
            refusedSeen = refused
            resend(state)
        }
        if (retiring > 0) collect()
    }

    // The engine only counts what it refused, so everything goes again; the whole fits its empty queue (AudioSinkTests).
    private fun resend(state: State) {
        for (row in targets.indices) onParameterChanged(ParameterId(row), state)
        onPitchChanged(state)
        // Before the retires, as in apply: no pad may still name a clip that is let go of.
        setLayout(state.settings.padLayout)
        val again = refusedRetires.toList()
        refusedRetires.clear()
        retire(again)
    }

    /** The holder's stream stopped: no render lets go of a clip until the next start, so the collector stops. */
    fun onStreamStopped() {
        streamRunning = false
        collector?.cancel()
    }

    private fun apply(loaded: BankState.Loaded, state: State) {
        val layout = state.settings.padLayout
        val handles = setBank(loaded, layout) ?: return
        val bank = loaded.bank as LoadedBank
        val id = bank.definition.id
        // The bank is in the engine: Ready before any later call can throw, so the state never stays Loaded.
        val old = liveClips
        liveClips = handles
        liveBank = bank.definition
        liveLayout = layout
        dispatch(BankApplied(loaded.request, ActionSource.Engine))
        // Queued after the new bank: the old clips' ringing voices finish, new notes take the new clips.
        retire(old)
        tuneResonator(bank.definition, state)
        engine.touchClips()
        collect()
        // The take tools wait for this line; its format: the header comment of BankLog.
        log.write("ZENEZING bank: ready id=${id.value} clips=${handles.size} bytes=${engine.clipMemoryBytes()}")
        engine.traceBank(id.value)
    }

    private fun tuneResonator(bank: BankDefinition, state: State) {
        val strings = resonatorStrings(bank).toIntArray()
        activeStrings = strings
        applyResonatorTuning(strings, state)
    }

    // Zero-allocation loop: PreNoteFlush can run onPitchChanged inside the note-path hot zone.
    private fun applyResonatorTuning(strings: IntArray, state: State) {
        val bend = bendRatio(state)
        for (string in 0 until strings.size) {
            engine.setParam(EngineParameter.RESONATOR_TUNE, string, resonatorHz(strings[string], state.pitch) * bend)
        }
    }

    private fun bendRatio(state: State): Float {
        val bend = bendSemitones(state)
        return if (bend == 0f) 1f else PitchMath.semitonesToRatio(bend.toDouble())
    }

    /**
     * Registers [loaded]'s clips and sets its layout: their handles, or null when the engine refused either or one of its calls threw;
     * then the bank has failed, what was registered is retired and the clips not handed over are freed (a throw goes on to the store).
     */
    private fun setBank(loaded: BankState.Loaded, layout: PadLayoutMode): List<ClipHandle>? {
        val bank = loaded.bank as LoadedBank
        val clips = bank.clips
        val handles = ArrayList<ClipHandle>(clips.size)
        // The engine takes each clip offered in every case (a refused one is freed there), the one whose call threw included.
        var offered = 0
        var finished = false
        var set = false
        try {
            collectOnce()
            for (clip in clips) {
                offered++
                handles.add(engine.registerClip(clip))
            }
            set = ClipHandle.NONE !in handles && engine.setBank(engineLayout(bank.definition, bank.files, handles, layout))
            finished = true
        } finally {
            if (!set) {
                val reason = if (finished) BankFailure.EngineFull else BankFailure.EngineError
                fail(loaded, handles, clips.subList(offered, clips.size), reason)
            }
        }
        return if (set) handles else null
    }

    // [handles]: the engine's handle of each of [files] (= bankFiles of [bank]), in their order.
    private fun engineLayout(
        bank: BankDefinition,
        files: List<SampleClip>,
        handles: List<ClipHandle>,
        layout: PadLayoutMode,
    ): List<LayerClip> =
        bankLayout(bank, files, layout).map {
            if (it.fileIndex == NO_FILE) LayerClip.SILENT else LayerClip(handles[it.fileIndex], it.gain, it.shiftSemitones)
        }

    private fun fail(loaded: BankState.Loaded, registered: List<ClipHandle>, notOffered: List<DecodedClip>, reason: BankFailure) {
        val id = loaded.bank.id
        // First, so the state leaves Loaded even when a call below throws as well.
        dispatch(BankLoadFailed(id, reason, loaded.request, ActionSource.Engine))
        retire(registered.filter { it != ClipHandle.NONE })
        for (clip in notOffered) engine.freeClip(clip)
        collect()
        log.write("ZENEZING bank: failed id=${id.value} reason=${reason.name} clips=${registered.size}")
    }

    private fun retire(handles: List<ClipHandle>) {
        val refused = handles.filterNot(engine::retireClip)
        retiring += handles.size - refused.size
        refusedRetires.addAll(refused)
        if (refused.isNotEmpty()) log.write("ZENEZING bank: retire refused clips=${refused.size}")
    }

    /**
     * Frees what the engine has let go of now, and keeps asking every [RETIRE_COLLECT_INTERVAL_MS] while retired clips remain and the
     * stream runs.
     */
    private fun collect() {
        collectOnce()
        if (retiring == 0 || !streamRunning || collector?.isActive == true) return
        collector =
            scope.launch {
                while (retiring > 0) {
                    delay(RETIRE_COLLECT_INTERVAL_MS)
                    collectOnce()
                }
            }
    }

    // The count only gates the collector timer; it never goes below 0.
    private fun collectOnce() {
        retiring = (retiring - engine.collectRetired()).coerceAtLeast(0)
    }
}
