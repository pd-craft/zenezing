package com.pdcraft.zenezing.effects.audio

import com.pdcraft.zenezing.app.AppCore
import com.pdcraft.zenezing.app.AppPorts
import com.pdcraft.zenezing.services.assets.api.AssetSource
import com.pdcraft.zenezing.services.audio.api.FakeAudioEngine
import com.pdcraft.zenezing.services.state.impl.ACTION_LOG_CAPACITY
import com.pdcraft.zenezing.services.state.impl.CountingScheduler
import com.pdcraft.zenezing.services.state.impl.TickingClock
import com.pdcraft.zenezing.services.statefile.api.FakeStateFileStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlin.coroutines.EmptyCoroutineContext

/** The app's wiring for tests: [AppCore] over fakes for its ports, on a test main dispatcher. Flushes are the test's. */
class SinkRig(
    test: TestScope,
    assets: AssetSource,
    loaderDispatcher: CoroutineDispatcher = StandardTestDispatcher(test.testScheduler),
    // Where a loader throw goes (the holder's handler in the app); none here means the test scope reports it.
    loadErrors: CoroutineExceptionHandler? = null,
) {
    // The rig's engine, so the frees of results never dispatched show in its calls.
    val engine = FakeAudioEngine()
    val log = ArrayList<String>()
    private val main = StandardTestDispatcher(test.testScheduler)
    // A supervisor, as the holder's scope: a failed load does not cancel the others, its throw goes to loadErrors.
    private val scope =
        CoroutineScope(
            test.backgroundScope.coroutineContext + SupervisorJob(test.backgroundScope.coroutineContext[Job]) + main +
                (loadErrors ?: EmptyCoroutineContext),
        )
    val core =
        AppCore(
            AppPorts(
                engine = engine,
                assets = assets,
                stateFile = FakeStateFileStore(),
                scope = scope,
                loaderDispatcher = loaderDispatcher,
                stateFileDispatcher = main,
                // Counts only: a posted flush is the test's.
                flushScheduler = CountingScheduler(),
                clock = TickingClock(),
                actionLogCapacity = ACTION_LOG_CAPACITY,
                mainThreadCheck = null,
                failures = { throw it },
                checksState = true,
                bankLog = { log.add(it) },
                stateFileLog = {},
            ),
        )
    val store = core.store
    val notes = core.notes

    init {
        // As the holder's first start.
        core.onStreamStarted()
    }
}
