package com.pdcraft.zenezing.ui.instrument

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onLayoutRectChanged
import androidx.compose.ui.unit.IntRect
import com.pdcraft.zenezing.domain.bank.BankFailure
import com.pdcraft.zenezing.domain.festive.PadShapeStyle
import com.pdcraft.zenezing.domain.gesture.GestureSpan
import com.pdcraft.zenezing.domain.gesture.SlideEffect
import com.pdcraft.zenezing.domain.settings.AnimationRate
import com.pdcraft.zenezing.domain.touch.HitStrength
import com.pdcraft.zenezing.domain.touch.PadIndex
import com.pdcraft.zenezing.domain.touch.PadLayoutMode
import com.pdcraft.zenezing.domain.touch.pianoBlackShare
import com.pdcraft.zenezing.services.audio.api.NoteSender
import com.pdcraft.zenezing.services.state.api.Action
import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.BankState
import com.pdcraft.zenezing.services.state.api.GestureEnded
import com.pdcraft.zenezing.services.state.api.GestureMoved
import com.pdcraft.zenezing.services.state.api.GestureStarted
import com.pdcraft.zenezing.services.state.api.GestureStopped
import com.pdcraft.zenezing.services.state.api.GestureState
import com.pdcraft.zenezing.services.state.api.GestureTick
import com.pdcraft.zenezing.services.state.api.HitCounter
import com.pdcraft.zenezing.services.state.api.PadHit
import com.pdcraft.zenezing.services.state.api.ShownPiano
import com.pdcraft.zenezing.ui.components.AppText
import com.pdcraft.zenezing.ui.components.TextRole
import com.pdcraft.zenezing.ui.markers.UiLog
import com.pdcraft.zenezing.ui.markers.gestureDriftMarker
import com.pdcraft.zenezing.ui.resources.Res
import com.pdcraft.zenezing.ui.resources.bank_failed
import com.pdcraft.zenezing.ui.resources.no_samples
import kotlin.math.abs
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Instrument slot with bank status notice overlay: the pads of [padLayout], or the piano's keys when [piano] holds them. A hit goes to
 * [notes] (note path), then a played hit to [dispatch] as [PadHit]; the hit's slide goes to [dispatch] as gesture actions and ends when
 * the canvas leaves or moves, and while [gesture] glides back each frame dispatches a [GestureTick]. A festive theme reads [hits] for
 * the pads' halos and shapes, shapes the pads by [padShape], draws [sparkles] if on, and tells [onPlay] of every played hit (the
 * snowfall's start, the garland's flash). Hit effects and the [slideEffect] step at [animationRate].
 */
@Suppress("LongParameterList") // Flat slot parameters passed from the app shell.
@Composable
internal fun InstrumentPadArea(
    bank: BankState,
    padLayout: PadLayoutMode,
    padNotes: List<Int>,
    showNoteLabels: Boolean,
    minVelocity: Int,
    maxVelocity: Int,
    /** Where the medium and the loud sample layer start ([HitStrength.layer]). */
    mediumFrom: Int,
    loudFrom: Int,
    /** The Input Volume's dB ends packed ([HitStrength.packDbRange]): the hit gain at the softest and the hardest hit. */
    hitVolumeDb: Int,
    notes: NoteSender,
    dispatch: (Action) -> Unit,
    traceFlash: FlashFrameWriter?,
    uiLog: UiLog?,
    sparkles: Boolean,
    gesture: GestureState,
    gestureSpan: GestureSpan,
    onHitStrength: (Int) -> Unit,
    hits: HitCounter,
    onPlay: (() -> Unit)?,
    padShape: PadShapeStyle,
    animationRate: AnimationRate,
    slideEffect: SlideEffect,
    piano: ShownPiano,
    modifier: Modifier = Modifier,
) {
    // Made once: the canvas calls it on the note path without restarting pointerInput when the velocity range or layer starts change.
    val onPadDown = remember(notes, dispatch, onHitStrength, onPlay) { padDownListener(notes, dispatch, onHitStrength, onPlay) }
    val hitCounts = remember(hits) { padHitCounts(hits) }
    val packed = HitStrength.packVelocityRange(minVelocity, maxVelocity) or HitStrength.packLayerStarts(mediumFrom, loudFrom)
    val currentRange = remember { mutableIntStateOf(packed) }
    SideEffect { currentRange.intValue = packed }
    val velocityRange = remember { VelocityRangeProvider { currentRange.intValue } }
    val currentVolume = remember { mutableIntStateOf(hitVolumeDb) }
    SideEffect { currentVolume.intValue = hitVolumeDb }
    val volumeRange = remember { VolumeRangeProvider { currentVolume.intValue } }
    // The canvas reads the live gesture on its touch path and on grid steps only, so the canvas itself skips a move's recomposition;
    // this function and the app root above it still recompose on each new State (cost not yet measured).
    val view = gestureView(gesture)
    val currentView = remember { mutableStateOf(view) }
    SideEffect { currentView.value = view }
    val gestureNow = remember { { currentView.value } }
    val gestures = remember(dispatch, uiLog) { gestureListener(dispatch, uiLog, gestureNow) }
    val gliding = gesture.isGliding
    val currentDispatch by rememberUpdatedState(dispatch)
    // A canvas gets no lift once it is gone: a finger down while pads and piano change places, or while both leave, would keep the slide
    // live.
    val keysShown = piano is ShownPiano.Keys
    DisposableEffect(keysShown) { onDispose { currentDispatch(GestureStopped(ActionSource.User)) } }
    // A slide's hit point holds only while its canvas stays where it is: once the canvas moves, a finger at rest lies far from the point
    // and its next move would jump to full travel. The store decides whether a slide is live: the view here may be a frame old. Made
    // anew with each canvas, whose first layout is no move.
    val onCanvasPlace = remember(keysShown) { canvasPlaceListener { currentDispatch(GestureStopped(ActionSource.User)) } }
    LaunchedEffect(gliding) {
        // Frames only while a lane glides back: the glide has no event of its own.
        while (gliding) {
            val frameNs = withFrameNanos { it }
            currentDispatch(GestureTick(frameNs, ActionSource.User))
        }
    }
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        // The exclusion takes the canvas back from the side Back zone (at most its bottom-most 200 dp per edge); the scaffold keeps the
        // grid out of the zone's side inset.
        // No throttle or debounce: the slide ends in the layout pass that moves the canvas, before the finger's next event.
        val canvasModifier =
            Modifier
                .fillMaxSize()
                .edgeGestureExclusion()
                .onLayoutRectChanged(throttleMillis = 0, debounceMillis = 0, callback = { onCanvasPlace(it.boundsInWindow) })
        when (piano) {
            ShownPiano.None -> PadCanvas(
                onPadDown, traceFlash, uiLog, padLayout, padNotes, showNoteLabels, sparkles, canvasModifier,
                velocityRange = velocityRange,
                volumeRange = volumeRange,
                gestures = gestures, gesture = gestureNow, gestureSpan = gestureSpan, hitCounts = hitCounts, shapeStyle = padShape,
                animationRate = animationRate,
                slideEffect = slideEffect,
            )
            is ShownPiano.Keys -> PianoCanvas(
                onPadDown, traceFlash, uiLog, piano.shown, pianoBlackShare(piano.shown, piano.viewOpen), padNotes, showNoteLabels,
                velocityRange = velocityRange,
                volumeRange = volumeRange,
                gestures = gestures, gesture = gestureNow, gestureSpan = gestureSpan,
                animationRate = animationRate,
                slideEffect = slideEffect,
                modifier = canvasModifier,
            )
        }
        bankErrorNotice(bank)?.let { AppText(stringResource(it), TextRole.Label) }
    }
}

/** Takes the canvas's bounds in the window at each layout and tells [onMoved] when they changed after the first. */
private fun canvasPlaceListener(onMoved: () -> Unit): (IntRect) -> Unit {
    var last = IntRect.Zero // main thread only
    return { now ->
        val moved = canvasMoved(last, now)
        last = now
        if (moved) onMoved()
    }
}

/** Whether the canvas that stood at [before] changed its place or size at [now]; an empty [before] had no key a slide could start on. */
internal fun canvasMoved(before: IntRect, now: IntRect): Boolean = !before.isEmpty && now != before

/** The pad canvas's hit: the note to [notes] (note path), its trace record, then a played hit to [dispatch] and [onPlayed]. */
internal fun padDownListener(
    notes: NoteSender,
    dispatch: (Action) -> Unit,
    onHitStrength: ((Int) -> Unit)? = null,
    onPlayed: (() -> Unit)? = null,
): PadDownListener =
    PadDownListener { pad, strength, layer, gain, heightFraction, eventTimeNanos ->
        val played = notes.noteOn(pad, layer, gain, eventTimeNanos)
        notes.traceHit(pad, strength, layer, gain, heightFraction)
        if (played) {
            onHitStrength?.invoke(strength)
            dispatch(PadHit(pad, ActionSource.User))
            onPlayed?.invoke()
        }
        played
    }

/** The canvas's view of the store's [hits]. */
private fun padHitCounts(hits: HitCounter): PadHitCounts =
    object : PadHitCounts {
        override fun count(pad: PadIndex): Int = hits.count(pad)

        override fun sinceCelebration(pad: PadIndex): Int = hits.sinceCelebration(pad)
    }

/** The canvas's slide events as gesture actions; with [uiLog] (debug and measure builds) each gesture's drift line at its lift. */
internal fun gestureListener(dispatch: (Action) -> Unit, uiLog: UiLog?, gesture: () -> GestureView?): GestureListener =
    object : GestureListener {
        // Main thread only: the finger that started the current slide, its hit point and its largest offset so far (dp), for the
        // drift line. Kept here, not read from the view, which reaches the canvas a frame after the hit.
        private var tracking = false
        private var driftPointer = 0L
        private var hitX = 0f
        private var hitY = 0f
        private var driftX = 0f
        private var driftY = 0f

        override fun onGestureStart(pointerId: Long, xDp: Float, yDp: Float) {
            if (uiLog != null && gesture() == null) {
                tracking = true
                driftPointer = pointerId
                hitX = xDp
                hitY = yDp
                driftX = 0f
                driftY = 0f
            }
            dispatch(GestureStarted(pointerId, xDp, yDp, ActionSource.User))
        }

        override fun onGestureMove(pointerId: Long, xDp: Float, yDp: Float) {
            if (tracking && pointerId == driftPointer) addDrift(xDp, yDp)
            dispatch(GestureMoved(pointerId, xDp, yDp, ActionSource.User))
        }

        override fun onGestureEnd(pointerId: Long, xDp: Float, yDp: Float) {
            if (uiLog != null && tracking && pointerId == driftPointer) {
                addDrift(xDp, yDp)
                uiLog.write(gestureDriftMarker(driftX, driftY))
                tracking = false
            }
            dispatch(GestureEnded(pointerId, ActionSource.User))
        }

        private fun addDrift(xDp: Float, yDp: Float) {
            driftX = maxOf(driftX, abs(xDp - hitX))
            driftY = maxOf(driftY, abs(yDp - hitY))
        }
    }

/** The live gesture as the canvas draws it; null while no gesture finger is down. */
private fun gestureView(gesture: GestureState): GestureView? =
    when (gesture) {
        is GestureState.Touching ->
            GestureView(gesture.finger.pointerId, gesture.finger.hitXDp, gesture.finger.hitYDp, gesture.x, gesture.y)
        is GestureState.Released -> null
    }

/** The text the instrument shows instead of playing when its bank failed; null otherwise (a loading bank shows its spinner). */
private fun bankErrorNotice(bank: BankState): StringResource? =
    when (bank) {
        BankState.None, is BankState.Loading, is BankState.Loaded, is BankState.Ready -> null
        is BankState.Failed -> if (bank.reason == BankFailure.NoSamples) Res.string.no_samples else Res.string.bank_failed
    }
