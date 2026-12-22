package com.pdcraft.zenezing.services.state.impl

import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.ChangeSubscriber
import com.pdcraft.zenezing.services.state.api.Clock
import com.pdcraft.zenezing.services.state.api.FlushScheduler
import com.pdcraft.zenezing.services.state.api.MainThreadCheck
import com.pdcraft.zenezing.services.state.api.ResultReleaser
import com.pdcraft.zenezing.services.state.api.SetParameter
import com.pdcraft.zenezing.services.state.api.State
import com.pdcraft.zenezing.services.state.api.StoreFailureHandler
import com.pdcraft.zenezing.domain.catalogue.ParameterId
import com.pdcraft.zenezing.domain.catalogue.ParameterRow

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
