package com.pdcraft.zenezing.services.state.api

import com.pdcraft.zenezing.domain.bank.BankDefinition
import com.pdcraft.zenezing.domain.bank.BankFailure
import com.pdcraft.zenezing.domain.bank.BankId
import kotlin.jvm.JvmInline

/** Decoded bank payload carried by [BankLoaded] and [BankState.Loaded]; its concrete type belongs to the audio service. */
interface BankPayload {
    /** The bank's manifest definition. */
    val definition: BankDefinition

    val id: BankId get() = definition.id
}

/** A background request's number: its result carries it, and only the newest request of its kind is applied. */
@JvmInline
value class RequestId(val value: Long)

/**
 * The bank in force and how far its load has come; [request] is the newest bank request (0 before the first). Hits play when [hitsPlay]
 * says so.
 */
sealed interface BankState {
    val request: RequestId

    /** Before the first bank request. */
    data object None : BankState {
        override val request = RequestId(0)
    }

    /** A bank was requested: [bankId] is the one in force. */
    sealed interface Requested : BankState {
        val bankId: BankId
    }

    /** The loader reads and decodes the bank. */
    data class Loading(override val bankId: BankId, override val request: RequestId) : Requested

    /**
     * Decoded and checked; the audio sink hands it to the engine in the pass that applied it (the store flushes a result's pass at once).
     */
    class Loaded(val bank: BankPayload, override val request: RequestId) : Requested {
        override val bankId: BankId get() = bank.id
    }

    /** In the engine: hits play. */
    data class Ready(override val bankId: BankId, override val request: RequestId) : Requested

    /** Did not load; the engine keeps the bank it had ([State.engineBank]), and hits still play it ([hitsPlay]). */
    data class Failed(override val bankId: BankId, val reason: BankFailure, override val request: RequestId) : Requested
}

/** The bank the engine plays: the last one applied; a pending or failed request leaves it. */
sealed interface EngineBank {
    /** Before the first applied bank. */
    data object None : EngineBank

    /** [definition] is the bank's, as its manifest gives it. */
    data class Playing(val definition: BankDefinition) : EngineBank
}

/** Whether [bank] plays notes, not a kit's own sounds; no bank yet counts as pitched. */
internal fun isPitched(bank: EngineBank): Boolean =
    when (bank) {
        EngineBank.None -> true
        is EngineBank.Playing -> bank.definition.pitched
    }

/** Whether a hit plays: the requested bank is ready, or a load failed while the engine still holds a bank. Not while a bank loads. */
fun hitsPlay(state: State): Boolean =
    when (state.bank) {
        is BankState.Ready -> true
        is BankState.Failed -> state.engineBank is EngineBank.Playing
        BankState.None, is BankState.Loading, is BankState.Loaded -> false
    }

/** True while the playing Sound's bank is not ready yet: its spinner shows (on the favourites, or in the header). */
fun isBankLoading(bank: BankState): Boolean =
    when (bank) {
        BankState.None, is BankState.Loading, is BankState.Loaded -> true
        is BankState.Ready, is BankState.Failed -> false
    }
