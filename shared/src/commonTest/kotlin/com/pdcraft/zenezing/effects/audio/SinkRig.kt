package com.pdcraft.zenezing.effects.audio

import com.pdcraft.zenezing.services.audio.api.NoteSender
import com.pdcraft.zenezing.services.assets.api.AssetSource
import com.pdcraft.zenezing.services.audio.api.LoadedBank
import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.services.audio.api.FakeAudioEngine
import com.pdcraft.zenezing.services.state.impl.ACTION_LOG_CAPACITY
import com.pdcraft.zenezing.services.state.api.BankLoaded
import com.pdcraft.zenezing.services.state.impl.CountingScheduler
import com.pdcraft.zenezing.services.state.api.PreNoteFlush
import com.pdcraft.zenezing.services.state.api.ResultReleaser
import com.pdcraft.zenezing.services.state.api.ResultSink
import com.pdcraft.zenezing.services.state.api.State
import com.pdcraft.zenezing.services.state.impl.Store
import com.pdcraft.zenezing.services.state.impl.TickingClock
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
