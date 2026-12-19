package com.dpcraft.zenezing.effects.audio

import com.dpcraft.zenezing.services.audio.api.NoteSender
import com.dpcraft.zenezing.services.assets.api.AssetSource
import com.dpcraft.zenezing.services.audio.api.LoadedBank
import com.dpcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.dpcraft.zenezing.services.audio.api.FakeAudioEngine
import com.dpcraft.zenezing.services.state.impl.ACTION_LOG_CAPACITY
import com.dpcraft.zenezing.services.state.api.BankLoaded
import com.dpcraft.zenezing.services.state.impl.CountingScheduler
import com.dpcraft.zenezing.services.state.api.PreNoteFlush
import com.dpcraft.zenezing.services.state.api.ResultReleaser
import com.dpcraft.zenezing.services.state.api.ResultSink
import com.dpcraft.zenezing.services.state.api.State
import com.dpcraft.zenezing.services.state.impl.Store
import com.dpcraft.zenezing.services.state.impl.TickingClock
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope

/**
 * The holder's wiring for tests: store, fake engine, loader and sink, the result reader on a test main dispatcher. Flushes are the
 * test's.
 */
class SinkRig(test: TestScope, assets: AssetSource, loaderDispatcher: CoroutineDispatcher = StandardTestDispatcher(test.testScheduler)) {
    val engine = FakeAudioEngine()
    // The rig's engine, so the frees of results never dispatched show in its calls.
    val store =
        Store(
            State.initial(ParameterCatalogue.rows),
            CountingScheduler(),
            TickingClock(),
            ACTION_LOG_CAPACITY,
            mainThreadCheck = null,
            resultReleaser = ResultReleaser { if (it is BankLoaded) (it.bank as? LoadedBank)?.free(engine) },
        )
    val log = ArrayList<String>()
    private val main = StandardTestDispatcher(test.testScheduler)
    private val scope = CoroutineScope(test.backgroundScope.coroutineContext + main)
    val loader = BankLoader(assets, engine, ResultSink(store::send), scope, loaderDispatcher) { log.add(it) }
    val sink = AudioSink(engine, ParameterCatalogue.rows, loader, store::dispatch, scope) { log.add(it) }
    val notes = NoteSender(store.state, PreNoteFlush { if (store.isDirty) store.flush() }, engine)

    init {
        store.subscribe(sink)
        scope.launch { store.readResults() }
        // As the holder's first start.
        sink.onStreamStarted()
    }
}
