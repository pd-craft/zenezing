package com.pdcraft.zenezing.app

import com.pdcraft.zenezing.effects.audio.BankLog
import com.pdcraft.zenezing.services.assets.api.AssetSource
import com.pdcraft.zenezing.services.audio.api.AudioEngine
import com.pdcraft.zenezing.services.state.api.Clock
import com.pdcraft.zenezing.services.state.api.FlushScheduler
import com.pdcraft.zenezing.services.state.api.MainThreadCheck
import com.pdcraft.zenezing.services.state.api.StoreFailureHandler
import com.pdcraft.zenezing.services.statefile.api.StateFileLog
import com.pdcraft.zenezing.services.statefile.api.StateFileStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope

/** What the platform's shell, or a test rig, gives [AppCore]. */
@Suppress("LongParameterList") // One value per thing the platform decides, wired once.
class AppPorts(
    val engine: AudioEngine,
    val assets: AssetSource,
    val stateFile: StateFileStore,
    /** A supervisor on the main dispatcher (not `.immediate`) with a handler for what its jobs throw; [AppCore.close] cancels it. */
    val scope: CoroutineScope,
    /** Serial: the bank loads. */
    val loaderDispatcher: CoroutineDispatcher,
    /** Serial, and the same for each [AppCore] over one state file, so a closed one's last write ends before the next one reads. */
    val stateFileDispatcher: CoroutineDispatcher,
    /** Asks for one `flush` of [AppCore.store] in a later pass of the main thread. */
    val flushScheduler: FlushScheduler,
    val clock: Clock,
    /** 0 = no action log. */
    val actionLogCapacity: Int,
    /** Debug builds only, else null, as the store takes it. */
    val mainThreadCheck: MainThreadCheck?,
    val failures: StoreFailureHandler,
    /** Debug builds: the store checks each new state, and a refused action throws. */
    val checksState: Boolean,
    val bankLog: BankLog,
    val stateFileLog: StateFileLog,
)
