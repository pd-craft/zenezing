package com.pdcraft.zenezing.ui.instrument

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import com.pdcraft.zenezing.domain.bank.BankFailure
import com.pdcraft.zenezing.domain.bank.BankId
import com.pdcraft.zenezing.domain.festive.NoPadShape
import com.pdcraft.zenezing.domain.festive.PadShapeStyle
import com.pdcraft.zenezing.domain.gesture.GestureSpan
import com.pdcraft.zenezing.domain.gesture.SlideEffect
import com.pdcraft.zenezing.domain.presets.PresetDocument
import com.pdcraft.zenezing.domain.presets.PresetId
import com.pdcraft.zenezing.domain.settings.AnimationRate
import com.pdcraft.zenezing.domain.touch.HitStrength
import com.pdcraft.zenezing.domain.touch.PadIndex
import com.pdcraft.zenezing.domain.touch.PadLayoutMode
import com.pdcraft.zenezing.domain.touch.PadTiling
import com.pdcraft.zenezing.services.audio.api.NoteSender
import com.pdcraft.zenezing.services.state.api.Action
import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.BankState
import com.pdcraft.zenezing.services.state.api.GestureEnded
import com.pdcraft.zenezing.services.state.api.GestureMoved
import com.pdcraft.zenezing.services.state.api.GestureStarted
import com.pdcraft.zenezing.services.state.api.GestureState
import com.pdcraft.zenezing.services.state.api.GestureTick
import com.pdcraft.zenezing.services.state.api.HitCounter
import com.pdcraft.zenezing.services.state.api.PadHit
import com.pdcraft.zenezing.services.state.api.PlayView
import com.pdcraft.zenezing.ui.components.AnchoredPopover
import com.pdcraft.zenezing.ui.components.AppText
import com.pdcraft.zenezing.ui.components.ButtonStyle
import com.pdcraft.zenezing.ui.components.GearIcon
import com.pdcraft.zenezing.ui.components.GlyphIcon
import com.pdcraft.zenezing.ui.components.LoadingSpinner
import com.pdcraft.zenezing.ui.components.PageActionButton
import com.pdcraft.zenezing.ui.components.TextRole
import com.pdcraft.zenezing.ui.markers.UiLineWriter
import com.pdcraft.zenezing.ui.markers.UiLog
import com.pdcraft.zenezing.ui.markers.gestureDriftMarker
import com.pdcraft.zenezing.ui.markers.rememberUiLineWriter
import com.pdcraft.zenezing.ui.markers.uiTarget
import com.pdcraft.zenezing.ui.resources.Res
import com.pdcraft.zenezing.ui.resources.bank_failed
import com.pdcraft.zenezing.ui.resources.bank_loading
import com.pdcraft.zenezing.ui.resources.instrument_pads_button
import com.pdcraft.zenezing.ui.resources.instrument_settings_button
import com.pdcraft.zenezing.ui.resources.no_samples
import com.pdcraft.zenezing.ui.resources.view_pro
import com.pdcraft.zenezing.ui.resources.view_quick
import com.pdcraft.zenezing.ui.resources.view_stage
import com.pdcraft.zenezing.ui.resources.view_stage_after_logo
import com.pdcraft.zenezing.ui.resources.view_switch_desc
import com.pdcraft.zenezing.ui.theme.AppTheme
import kotlin.math.abs
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The Play header row: the view switch (Stage, then Quick and Pro when the Settings switches show them; the switch is hidden when only
 * Stage is left), the pad layout button (its caption from [padLayoutCaptionShown] of this row's own width, else its glyph), and the
 * Settings gear, and after it the bank spinner while [loadingInHeader] (no favourite plays). Reads no store.
 */
@Suppress("LongParameterList", "LongMethod") // Flat header slot parameters; one row of the view switch and two buttons.
@Composable
fun InstrumentHeader(
    view: PlayView,
    showQuick: Boolean,
    showPro: Boolean,
    padTiling: PadTiling,
    padLayoutOpen: Boolean,
    settingsOpen: Boolean,
    onShowView: (PlayView) -> Unit,
    onTogglePadLayout: () -> Unit,
    onToggleSettings: () -> Unit,
    loadingInHeader: Boolean,
    uiLog: UiLog?,
    modifier: Modifier = Modifier,
    shown: (String) -> String = { it },
) {
    val theme = AppTheme.values
    val uiWriter = rememberUiLineWriter(uiLog)
    val viewSwitchDesc = shown(stringResource(Res.string.view_switch_desc))
    BoxWithConstraints(modifier.fillMaxWidth()) {
        // The caption rule reads this row's own width: a header of 400 dp and more shows the caption.
        val captioned = padLayoutCaptionShown(maxWidth.value)
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = theme.spacing.small, vertical = theme.spacing.small),
            horizontalArrangement = Arrangement.spacedBy(theme.sizes.targetGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showQuick || showPro) {
                Row(
                    modifier =
                        Modifier
                            .weight(1f)
                            .selectableGroup()
                            .semantics { contentDescription = viewSwitchDesc },
                    horizontalArrangement = Arrangement.spacedBy(theme.sizes.targetGap),
                ) {
                    ViewSegment(
                        text = shown(stringResource(Res.string.view_stage)),
                        selected = view == PlayView.Stage,
                        onClick = { onShowView(PlayView.Stage) },
                        uiWriter = uiWriter,
                        tag = "viewStage",
                        textAfterLogo = shown(stringResource(Res.string.view_stage_after_logo)),
                    )
                    if (showQuick) {
                        ViewSegment(
                            text = shown(stringResource(Res.string.view_quick)),
                            selected = view == PlayView.Quick,
                            onClick = { onShowView(PlayView.Quick) },
                            uiWriter = uiWriter,
                            tag = "viewQuick",
                        )
                    }
                    if (showPro) {
                        ViewSegment(
                            text = shown(stringResource(Res.string.view_pro)),
                            selected = view == PlayView.Pro,
                            onClick = { onShowView(PlayView.Pro) },
                            uiWriter = uiWriter,
                            tag = "viewPro",
                        )
                    }
                }
            } else {
                Spacer(Modifier.weight(1f))
            }
            val padLayoutName = shown(stringResource(Res.string.instrument_pads_button))
            PageActionButton(
                text = if (captioned) padLayoutName else "",
                onClick = onTogglePadLayout,
                style = ButtonStyle.Header,
                selected = padLayoutOpen,
                leading = { PadLayoutGlyph(padTiling) },
                contentDescription = if (captioned) null else padLayoutName,
                modifier = Modifier.uiTarget(uiWriter, "padLayoutButton"),
            )
            PageActionButton(
                text = "",
                onClick = onToggleSettings,
                style = ButtonStyle.Header,
                selected = settingsOpen,
                leading = { GlyphIcon(GearIcon) },
                contentDescription = shown(stringResource(Res.string.instrument_settings_button)),
                modifier = Modifier.uiTarget(uiWriter, "settingsButton"),
            )
            if (loadingInHeader) LoadingSpinner(description = shown(stringResource(Res.string.bank_loading)))
        }
    }
}

/**
 * One view segment of the header's view switch: its [text] (with [textAfterLogo] the logo is its first letter), chosen look when
 * [selected], and its trace target [tag].
 */
@Suppress("LongParameterList") // Flat segment parameters, passed on to the button.
@Composable
private fun RowScope.ViewSegment(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    uiWriter: UiLineWriter?,
    tag: String,
    textAfterLogo: String? = null,
) {
    PageActionButton(
        text = text,
        onClick = onClick,
        style = ButtonStyle.Header,
        selected = selected,
        modifier = Modifier.weight(1f).uiTarget(uiWriter, tag),
        textAfterLogo = textAfterLogo,
    )
}

/**
 * Pad canvas slot with bank status notice overlay. A pad hit goes to [notes] (note path), then a played hit to [dispatch] as [PadHit];
 * the hit's slide goes to [dispatch] as gesture actions, and while [gesture] glides back each frame dispatches a [GestureTick]. A
 * festive theme reads [hits] for the pads' halos and shapes, shapes the pads by [padShape], draws [sparkles] if on,
 * and tells [onPlay] of every played hit (the snowfall's start, the garland's flash). Hit effects and the [slideEffect] step at [animationRate].
 */
@Suppress("LongParameterList") // Flat slot parameters passed from the app shell.
@Composable
fun InstrumentPadArea(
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
    modifier: Modifier = Modifier,
    gesture: GestureState = GestureState.NONE,
    gestureSpan: GestureSpan = GestureSpan.DEFAULT,
    onHitStrength: ((Int) -> Unit)? = null,
    hits: HitCounter? = null,
    onPlay: (() -> Unit)? = null,
    shown: (String) -> String = { it },
    padShape: PadShapeStyle = NoPadShape,
    animationRate: AnimationRate = AnimationRate.DEFAULT,
    slideEffect: SlideEffect = SlideEffect.DEFAULT,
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
    // The canvas gets no lift once it is gone: a finger down while the layout changes would keep the slide live.
    DisposableEffect(Unit) { onDispose { currentDispatch(GestureEnded(null, ActionSource.User)) } }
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
        PadCanvas(
            onPadDown, traceFlash, uiLog, padLayout, padNotes, showNoteLabels, sparkles, Modifier.fillMaxSize().edgeGestureExclusion(),
            velocityRange = velocityRange,
            volumeRange = volumeRange,
            gestures = gestures, gesture = gestureNow, gestureSpan = gestureSpan, hitCounts = hitCounts, shapeStyle = padShape,
            animationRate = animationRate,
            slideEffect = slideEffect,
        )
        bankErrorNotice(bank)?.let { AppText(shown(stringResource(it)), TextRole.Label) }
    }
}

/** Scrim and dropdown list for the open bank picker; outside tap calls [onDismiss] and consumes the touch so no pad plays under it. */
@Suppress("LongParameterList") // Overlay slot parameters passed from the app shell.
@Composable
fun BankPickerOverlay(
    currentBank: BankId?,
    anchorOffset: IntOffset,
    onPick: (BankId) -> Unit,
    onDismiss: () -> Unit,
    uiLog: UiLog?,
    modifier: Modifier = Modifier,
    shown: (String) -> String = { it },
) {
    AnchoredPopover(anchorOffset, onDismiss, modifier) {
        BankPickerMenu(banks = BANK_CHOICES, current = currentBank, onPick = onPick, uiLog = uiLog, shown = shown)
    }
}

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

/** The canvas's view of the store's [hits] (none: every count 0). */
private fun padHitCounts(hits: HitCounter?): PadHitCounts =
    object : PadHitCounts {
        override fun count(pad: PadIndex): Int = hits?.count(pad) ?: 0

        override fun sinceCelebration(pad: PadIndex): Int = hits?.sinceCelebration(pad) ?: 0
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

/** The bank the picker shows as chosen: the one loading, ready or failed; null before the first request. */
fun pickedBank(bank: BankState): BankId? =
    when (bank) {
        BankState.None -> null
        is BankState.Loading -> bank.bank
        is BankState.Loaded -> bank.bank.id
        is BankState.Ready -> bank.bank
        is BankState.Failed -> bank.bank
    }

/** True while the playing Sound's bank is not ready yet: its spinner shows (on the favourites, or in the header). */
fun isBankLoading(bank: BankState): Boolean =
    when (bank) {
        BankState.None, is BankState.Loading, is BankState.Loaded -> true
        is BankState.Ready, is BankState.Failed -> false
    }

/** The bank spinner sits in the header when the playing Sound is none of the pinned favourites (or none is pinned); else on its button. */
fun bankSpinnerInHeader(pinned: List<PresetDocument>, activeId: PresetId?, bank: BankState): Boolean =
    isBankLoading(bank) && pinned.none { it.id == activeId }

/** The text the instrument shows instead of playing when its bank failed; null otherwise (a loading bank shows its spinner). */
private fun bankErrorNotice(bank: BankState): StringResource? =
    when (bank) {
        BankState.None, is BankState.Loading, is BankState.Loaded, is BankState.Ready -> null
        is BankState.Failed -> if (bank.reason == BankFailure.NoSamples) Res.string.no_samples else Res.string.bank_failed
    }
