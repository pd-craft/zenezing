package com.pdcraft.zenezing

import android.util.Log
import android.view.MotionEvent
import android.view.Window
import com.pdcraft.zenezing.domain.demo.DemoLayout
import com.pdcraft.zenezing.domain.demo.DemoTakeResult
import com.pdcraft.zenezing.domain.demo.demoTouches
import com.pdcraft.zenezing.domain.demo.parseDemoTake
import com.pdcraft.zenezing.services.assets.api.AssetRead
import com.pdcraft.zenezing.services.state.api.Action
import com.pdcraft.zenezing.services.state.api.DemoCause
import com.pdcraft.zenezing.services.state.api.SetDemoPlaying
import com.pdcraft.zenezing.services.state.api.State
import com.pdcraft.zenezing.services.state.api.demoDue
import com.pdcraft.zenezing.services.state.api.demoOffered
import com.pdcraft.zenezing.services.state.api.hitsPlay
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** The app's own take (format: `DemoTake.kt`), in the APK's assets. */
internal const val DEMO_TAKE_ASSET = "demo/demo.txt"

// The quiet time before the demo starts by itself, from the pads' first frame: a player who begins first is not played over.
private const val CALM_MS = 1_000L

// The pads' places hold when they stay this long: a start from another view or page lays them out anew.
private const val PLACES_SETTLE_MS = 100L

/** What the demo song does in a state: nothing, wait for its first start, or play. */
internal enum class DemoPhase { Off, Due, Playing }

internal fun demoPhase(state: State): DemoPhase =
    when {
        state.demoPlaying -> DemoPhase.Playing
        demoDue(state) -> DemoPhase.Due
        else -> DemoPhase.Off
    }

/**
 * Plays the demo song on [window] while `State.demoPlaying` is on, and asks for its first start. Every start and stop goes to
 * [dispatch]; what must end at once (a real touch, the app left, the pads moved) lifts the demo's fingers first. [readFile] reads the
 * take's file on [loader]; [takeName] names it in the log. Main thread only.
 */
internal class DemoControl(
    private val window: Window,
    private val states: StateFlow<State>,
    private val dispatch: (Action) -> Unit,
    private val loader: CoroutineDispatcher,
    private val takeName: String,
    private val readFile: () -> AssetRead,
) {
    private val player = DemoPlayer(window)

    // What the state does not know: the pads' places in the window, and whether the window has the focus.
    private val pads = MutableStateFlow<DemoLayout?>(null)
    private val inFront = MutableStateFlow(false)
    private val padsInFront = combine(pads, inFront) { layout, front -> layout.takeIf { front } }

    // On the window only while the demo plays or its first start waits.
    private var watch: RealTouchWatch? = null

    // The touch that ends the playing demo went down on its button: the song is silent, and the State waits for the button's own action.
    private var buttonTouched = false

    /** Does what [phase] asks; the caller cancels it when the phase changes and calls it with the new one. */
    suspend fun follow(phase: DemoPhase) {
        when (phase) {
            DemoPhase.Off -> {
                unwatch()
                player.stop("state")
            }
            DemoPhase.Due ->
                padsInFront.collectLatest { layout ->
                    if (layout == null) {
                        unwatch()
                    } else {
                        watch()
                        delay(CALM_MS)
                        if (demoPhase(states.value) == DemoPhase.Due) dispatch(SetDemoPlaying(on = true, DemoCause.FirstStart))
                    }
                }
            DemoPhase.Playing -> {
                watch()
                play()
            }
        }
    }

    /** Debug builds, for a named take: starts the demo, played before or not, once a bank plays on the bare Stage and the pads show. */
    suspend fun startWhenReady() {
        states.first { hitsPlay(it) && demoOffered(it) }
        padsInFront.filterNotNull().first()
        delay(CALM_MS)
        dispatch(SetDemoPlaying(on = true, DemoCause.FirstStart))
    }

    /**
     * The places of the 3 × 3 pads in the window, null while they do not show; when they change, a playing demo ends. Called from inside
     * a layout pass, where no touch may be sent, so the demo's end is left to [play].
     */
    fun setPads(layout: DemoLayout?) {
        pads.value = layout
    }

    /** Whether the window has the focus, false from the moment the app is left: a demo ends then, a waiting start waits on. */
    fun setInFront(front: Boolean) {
        inFront.value = front
        if (front) return
        // Also when the State is off already: a stop of the reducer reaches [follow] a frame later, and a left window may get none.
        player.stop(DemoCause.LeftApp.name)
        if (states.value.demoPlaying) end(DemoCause.LeftApp)
    }

    /** A finger went down on the demo's button: called by the views from inside the watch's `dispatchTouchEvent`. */
    fun onButtonDown() {
        buttonTouched = watch != null && states.value.demoPlaying
    }

    private suspend fun play() {
        val result = readTake()
        if (result !is DemoTakeResult.Playable) {
            end(DemoCause.TakeEnd)
            return
        }
        // The state is read again: a touch may have stopped the demo while this waited.
        val layout = settledPads()
        if (!states.value.demoPlaying || buttonTouched) return
        player.play(demoTouches(result.take, layout)) { end(DemoCause.TakeEnd) }
        pads.first { it != layout }
        end(DemoCause.PadsMoved)
    }

    private suspend fun settledPads(): DemoLayout {
        while (true) {
            val layout = padsInFront.filterNotNull().first()
            delay(PLACES_SETTLE_MS)
            if (pads.value == layout) return layout
        }
    }

    private fun end(cause: DemoCause) {
        unwatch()
        player.stop(cause.name)
        dispatch(SetDemoPlaying(on = false, cause))
    }

    // Refused, with one log line, for a file that is missing or that the format refuses.
    private suspend fun readTake(): DemoTakeResult =
        withContext(loader) {
            try {
                when (val file = readFile()) {
                    is AssetRead.Bytes -> {
                        val result = parseDemoTake(file.bytes.decodeToString())
                        if (result is DemoTakeResult.Refused) Log.w(EngineHolder.TAG, "ZENEZING demo: take refused: $takeName")
                        result
                    }
                    AssetRead.Missing -> {
                        Log.w(EngineHolder.TAG, "ZENEZING demo: take not read: $takeName: missing")
                        DemoTakeResult.Refused
                    }
                    // The source has logged why.
                    AssetRead.Unreadable -> DemoTakeResult.Refused
                }
            } catch (e: IOException) {
                Log.w(EngineHolder.TAG, "ZENEZING demo: take not read: $takeName: $e")
                DemoTakeResult.Refused
            }
        }

    private fun watch() {
        if (watch != null) return
        val app = window.callback ?: return
        watch = RealTouchWatch(app).also { window.callback = it }
    }

    private fun unwatch() {
        val watching = watch ?: return
        watch = null
        buttonTouched = false
        if (window.callback === watching) window.callback = watching.app
    }

    /**
     * The first touch from the system stops the demo or its waiting start; it goes on to the app before the store hears of the stop. A
     * touch on the playing demo's button silences the song at once, but the button turns it off at the lift: turned off at the down, it
     * would be a play button by then and start the song again. A finger that slides off the button turns it off too.
     */
    private inner class RealTouchWatch(app: Window.Callback) : WindowCallbackWrapper(app) {
        override fun dispatchTouchEvent(event: MotionEvent): Boolean {
            if (watch !== this) return super.dispatchTouchEvent(event)
            if (!buttonTouched) player.stop(DemoCause.Touch.name)
            val handled = super.dispatchTouchEvent(event)
            val lifted = event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL
            if (!buttonTouched || lifted) {
                unwatch()
                dispatch(SetDemoPlaying(on = false, DemoCause.Touch))
            }
            return handled
        }
    }
}
