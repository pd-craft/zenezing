package com.pdcraft.zenezing.services.state.impl

import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.BankApplied
import com.pdcraft.zenezing.services.state.api.BankLoaded
import com.pdcraft.zenezing.services.state.api.BankPayload
import com.pdcraft.zenezing.services.state.api.ChangeSubscriber
import com.pdcraft.zenezing.services.state.api.Clock
import com.pdcraft.zenezing.services.state.api.FlushScheduler
import com.pdcraft.zenezing.services.state.api.MainThreadCheck
import com.pdcraft.zenezing.services.state.api.ResultReleaser
import com.pdcraft.zenezing.services.state.api.SelectBank
import com.pdcraft.zenezing.services.state.api.SetParameter
import com.pdcraft.zenezing.services.state.api.Sounds
import com.pdcraft.zenezing.services.state.api.State
import com.pdcraft.zenezing.services.state.api.StoreFailureHandler
import com.pdcraft.zenezing.domain.bank.BankDefinition
import com.pdcraft.zenezing.domain.bank.BankId
import com.pdcraft.zenezing.domain.catalogue.ParameterId
import com.pdcraft.zenezing.domain.catalogue.ParameterRow
import kotlin.test.assertIs

/** Records the rows it is told about, in order, and how often the bank changed. */
class Recorder : ChangeSubscriber {
    val ids = ArrayList<Int>()
    var bankChanges = 0

    override fun onParameterChanged(id: ParameterId, state: State) {
        ids.add(id.index)
    }

    override fun onBankChanged(state: State) {
        bankChanges++
    }
}

/** Counts flush requests. */
class CountingScheduler : FlushScheduler {
    var requests = 0

    override fun scheduleFlush() {
        requests++
    }
}

/** A clock that ticks 1 ns per read. */
class TickingClock : Clock {
    private var nowNs = 0L

    override fun nowNs(): Long = ++nowNs
}

@Suppress("LongParameterList") // One default per hook, so a test names only the one it is about.
fun testStore(
    rows: List<ParameterRow>,
    scheduler: FlushScheduler = CountingScheduler(),
    clock: Clock = TickingClock(),
    logCapacity: Int = ACTION_LOG_CAPACITY,
    mainThreadCheck: MainThreadCheck? = null,
    failures: StoreFailureHandler = StoreFailureHandler { throw it },
    checksState: Boolean = true,
    initial: State = State.initial(rows),
): Store = Store(initial, scheduler, clock, logCapacity, mainThreadCheck, ResultReleaser {}, failures, checksState)

fun Store.base(id: Int): Float = state.value.base(ParameterId(id))

fun Store.set(id: Int, value: Float, source: ActionSource = ActionSource.User) = dispatch(SetParameter(ParameterId(id), value, source))

/** The Sounds of a state after `PresetsLoaded`. */
fun State.loadedSounds(): Sounds.Loaded = assertIs<Sounds.Loaded>(presets.sounds)

/** Picks and loads a bank [id] of no samples; the engine still plays the bank before it, until [applyBank]. */
fun Store.loadBank(id: String, pitched: Boolean) {
    val payload =
        object : BankPayload {
            override val definition = BankDefinition(BankId(id), pads = emptyList(), pitched = pitched)
        }
    dispatch(SelectBank(payload.definition.id, ActionSource.User))
    dispatch(BankLoaded(payload, state.value.bank.request))
}

/** The engine plays the bank of the last [loadBank]. */
fun Store.applyBank() = dispatch(BankApplied(state.value.bank.request, ActionSource.Engine))
