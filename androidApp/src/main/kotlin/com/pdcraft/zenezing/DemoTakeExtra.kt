package com.pdcraft.zenezing

import android.app.Activity
import android.content.Context
import android.util.Log
import com.pdcraft.zenezing.domain.catalogue.ParameterId
import com.pdcraft.zenezing.services.state.api.GestureState
import com.pdcraft.zenezing.services.state.api.State
import com.pdcraft.zenezing.services.state.api.bendSemitones
import com.pdcraft.zenezing.services.state.api.output
import java.io.File
import kotlin.math.abs
import kotlinx.coroutines.flow.StateFlow

private const val TAKE_KEY = "demo_take"

/** The take file [name] in the app's own external files directory, where adb can push and pull it. */
internal fun takeFile(context: Context, name: String): File = File(context.getExternalFilesDir(null), name)

/** Debug builds: the take file the start extra `--es demo_take <file name>` names, played in place of the app's own; null without it. */
internal fun namedTake(activity: Activity): File? = activity.intent.getStringExtra(TAKE_KEY)?.let { takeFile(activity, it) }

/**
 * One log line per slide: its largest vertical travel, how many travels the store showed, and each sent value at rest and at the peak.
 * Never returns.
 */
internal suspend fun logSlides(states: StateFlow<State>) {
    var rest = states.value
    var peak = rest
    var travels = 0
    states.collect { state ->
        if (state.gesture is GestureState.Touching) {
            if (state.gesture.y != peak.gesture.y) travels++
            if (abs(state.gesture.y) > abs(peak.gesture.y)) peak = state
        } else {
            if (travels > 0) {
                val moved = "travel=${peak.gesture.y} travels=$travels${changes(rest, peak)}"
                Log.i(EngineHolder.TAG, "ZENEZING demo: slide $moved")
            }
            rest = state
            peak = state
            travels = 0
        }
    }
}

private fun changes(rest: State, peak: State): String =
    buildString {
        append(" bend=").append(bendSemitones(rest)).append("->").append(bendSemitones(peak))
        for (index in rest.rows.indices) {
            val id = ParameterId(index)
            if (output(rest, id) != output(peak, id)) {
                append(' ').append(rest.rows[index].key).append('=').append(output(rest, id)).append("->").append(output(peak, id))
            }
        }
    }
