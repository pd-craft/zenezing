package com.pdcraft.zenezing

import android.app.Activity

/** Release and measure builds record nothing; the recorder is in the debug build's own sources. */
@Suppress("FunctionOnlyReturningConstant", "UnusedParameter") // The debug build's function of this name does the work.
internal fun startDemoRecorder(activity: Activity): ((String) -> Unit)? = null
