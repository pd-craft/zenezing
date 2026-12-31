package com.pdcraft.zenezing

import android.app.Activity
import kotlinx.coroutines.CoroutineDispatcher

/** Release and measure builds record nothing; the recorder is in the debug build's own sources. */
@Suppress("FunctionOnlyReturningConstant", "UnusedParameter") // The debug build's function of this name does the work.
internal fun startDemoRecorder(activity: Activity, loader: CoroutineDispatcher, onDemoLayout: () -> Boolean): ((String) -> Unit)? = null
