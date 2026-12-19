package com.dpcraft.zenezing.services.state.api

import com.dpcraft.zenezing.domain.bank.BankDefinition
import com.dpcraft.zenezing.domain.bank.BankFailure
import com.dpcraft.zenezing.domain.bank.BankId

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

    /** The loader reads and decodes [bank]. */
    data class Loading(val bank: BankId, override val request: RequestId) : BankState

    /**
     * Decoded and checked; the audio sink hands it to the engine in the pass that applied it (the store flushes a result's pass at once).
     */
    class Loaded(val bank: BankPayload, override val request: RequestId) : BankState

    /** In the engine: hits play. */
    data class Ready(val bank: BankId, override val request: RequestId) : BankState

    /** Did not load; the engine keeps the bank it had ([State.engineBank]), and hits still play it ([hitsPlay]). */
    data class Failed(val bank: BankId, val reason: BankFailure, override val request: RequestId) : BankState
}

/** Whether a hit plays: the requested bank is ready, or a load failed while the engine still holds a bank. Not while a bank loads. */
fun hitsPlay(state: State): Boolean =
    when (state.bank) {
        is BankState.Ready -> true
        is BankState.Failed -> state.engineBank != null
        BankState.None, is BankState.Loading, is BankState.Loaded -> false
    }
