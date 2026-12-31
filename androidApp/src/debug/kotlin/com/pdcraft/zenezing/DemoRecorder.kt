package com.pdcraft.zenezing

import android.util.Log
import android.view.MotionEvent
import android.view.Window
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.pdcraft.zenezing.domain.demo.DemoGrid
import com.pdcraft.zenezing.domain.demo.DemoTake
import com.pdcraft.zenezing.domain.demo.DemoTakeResult
import com.pdcraft.zenezing.domain.demo.DemoWindowMove
import com.pdcraft.zenezing.domain.demo.DemoWindowTouch
import com.pdcraft.zenezing.domain.demo.lengthMs
import com.pdcraft.zenezing.domain.demo.recordedTake
import com.pdcraft.zenezing.domain.demo.writeDemoTake
import com.pdcraft.zenezing.domain.touch.GridHitTest
import java.io.IOException
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val RECORD_KEY = "demo_record"

// A take ends after this long without a finger on the pads; a shorter take than the least is a stray touch.
private const val END_AFTER_MS = 4_000L
private const val LEAST_TAKE_MS = 3_000L

// Written while the pads are on top of every layer and view (`UiMarkers.kt`), and when that ends.
private const val PADS_SHOWN_LINE = "ZENEZING ui: instrument showing=1"
private const val PADS_HIDDEN_LINE = "ZENEZING ui: instrument showing=0"

/**
 * Debug builds, start extra `--ez demo_record true`: writes what is played on the 3 × 3 pads as demo takes, one file per take. Returns
 * the reader of the `ZENEZING ui:` lines, which tell where the pads are; null without the extra. [onDemoLayout] tells the demo's layout
 * from a scale, whose pads stand in the same places. The take files are written on [loader].
 */
internal fun startDemoRecorder(
    activity: ComponentActivity,
    loader: CoroutineDispatcher,
    onDemoLayout: () -> Boolean,
): ((String) -> Unit)? {
    if (!activity.intent.getBooleanExtra(RECORD_KEY, false)) return null
    val recorder = DemoRecorder(activity, loader, onDemoLayout)
    val window = activity.window
    window.callback = TouchTap(window.callback, recorder::onTouch)
    return recorder::onUiLine
}

/** Hands each touch event to the app first, so the note is on its way before [onTouch] copies the numbers. */
private class TouchTap(app: Window.Callback, private val onTouch: (MotionEvent) -> Unit) : WindowCallbackWrapper(app) {
    override fun dispatchTouchEvent(event: MotionEvent): Boolean = super.dispatchTouchEvent(event).also { onTouch(event) }
}

/** The takes of one Activity; main thread only, but for turning a take into its file. */
private class DemoRecorder(
    private val activity: ComponentActivity,
    private val loader: CoroutineDispatcher,
    private val onDemoLayout: () -> Boolean,
) {
    // Null while the pads cannot be recorded: a layout without nine pads, or no place yet.
    private var grid: DemoGrid? = null
    private var padsShown = false

    // The open take: the grid at its first touch, its lifted touches, and the fingers still down.
    private var takeGrid: DemoGrid? = null
    private val lifted = ArrayList<DemoWindowTouch>()
    private val held = ArrayList<HeldFinger>()
    private var ending: Job? = null

    fun onUiLine(line: String) {
        when {
            line.startsWith(GRID_LINE_PREFIX) -> grid = demoGrid(line, activity.window)
            line == PADS_SHOWN_LINE -> padsShown = true
            line == PADS_HIDDEN_LINE -> padsShown = false
        }
    }

    fun onTouch(event: MotionEvent) {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> down(event)
            MotionEvent.ACTION_MOVE -> move(event)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val id = event.getPointerId(event.actionIndex)
                lift(event.eventTime) { it.id == id }
            }
            MotionEvent.ACTION_CANCEL -> lift(event.eventTime) { true }
        }
    }

    private fun down(event: MotionEvent) {
        val index = event.actionIndex
        val xPx = event.getX(index)
        val yPx = event.getY(index)
        val pads = grid.takeIf { padsShown && onDemoLayout() } ?: return
        if (pads.padAt(xPx, yPx) == GridHitTest.NO_HIT) return
        ending?.cancel()
        if (takeGrid == null) takeGrid = pads
        held.add(HeldFinger(event.getPointerId(index), event.eventTime, xPx, yPx))
    }

    // An event carries the places since the last one (its history), then the newest.
    private fun move(event: MotionEvent) {
        for (finger in held) {
            val index = event.findPointerIndex(finger.id)
            if (index < 0) continue
            for (past in 0 until event.historySize) {
                finger.moveTo(event.getHistoricalEventTime(past), event.getHistoricalX(index, past), event.getHistoricalY(index, past))
            }
            finger.moveTo(event.eventTime, event.getX(index), event.getY(index))
        }
    }

    private fun lift(atMs: Long, isLifted: (HeldFinger) -> Boolean) {
        val fingers = held.filter(isLifted)
        if (fingers.isEmpty()) return
        fingers.mapTo(lifted) { it.liftedAt(atMs) }
        held.removeAll(fingers)
        if (held.isEmpty()) {
            ending =
                activity.lifecycleScope.launch {
                    delay(END_AFTER_MS)
                    endTake()
                }
        }
    }

    private fun endTake() {
        val pads = takeGrid ?: return
        val touches = lifted.toList()
        val padsMoved = pads != grid
        takeGrid = null
        lifted.clear()
        // Its own job: the next touch cancels only the wait.
        activity.lifecycleScope.launch {
            val result = if (padsMoved) "Take not saved: the pads moved" else withContext(loader) { save(touches, pads) }
            Log.i(EngineHolder.TAG, "ZENEZING demo: $result")
            Toast.makeText(activity.applicationContext, result, Toast.LENGTH_SHORT).show()
        }
    }

    // What became of the take, for the log and the toast.
    private fun save(touches: List<DemoWindowTouch>, pads: DemoGrid): String =
        when (val result = recordedTake(touches, pads)) {
            DemoTakeResult.Refused -> "Take not saved: over the format's limits (${touches.size} touches)"
            is DemoTakeResult.Playable ->
                when {
                    result.take.lengthMs < LEAST_TAKE_MS -> "Take not saved: too short (${result.take.lengthMs} ms)"
                    else -> write(result.take)
                }
        }

    private fun write(take: DemoTake): String {
        val file = takeFile(activity, "demo-${LocalDateTime.now().format(FILE_TIME)}.txt")
        return try {
            file.writeText(writeDemoTake(take))
            "Take saved: ${file.name} (${take.lengthMs} ms, ${take.touches.size} touches)"
        } catch (e: IOException) {
            Log.w(EngineHolder.TAG, "ZENEZING demo: take not written", e)
            "Take not saved: write failed"
        }
    }

    /** A finger down on a pad: its down, and the moves since. */
    private class HeldFinger(val id: Int, private val downMs: Long, private val xPx: Float, private val yPx: Float) {
        private val moves = ArrayList<DemoWindowMove>()

        fun moveTo(atMs: Long, xPx: Float, yPx: Float) {
            moves.add(DemoWindowMove(atMs - downMs, xPx, yPx))
        }

        fun liftedAt(liftMs: Long): DemoWindowTouch = DemoWindowTouch(downMs, id, xPx, yPx, moves.toList(), liftMs)
    }

    private companion object {
        val FILE_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.ROOT)
    }
}
