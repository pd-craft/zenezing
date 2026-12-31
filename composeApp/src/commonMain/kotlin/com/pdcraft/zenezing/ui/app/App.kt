package com.pdcraft.zenezing.ui.app

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import com.pdcraft.zenezing.domain.cpu.CpuLoad
import com.pdcraft.zenezing.domain.demo.DemoLayout
import com.pdcraft.zenezing.domain.festive.StageBackground
import com.pdcraft.zenezing.domain.festive.padShapeStyle
import com.pdcraft.zenezing.domain.presets.PresetLibrary
import com.pdcraft.zenezing.domain.settings.Settings
import com.pdcraft.zenezing.domain.touch.HitStrength
import com.pdcraft.zenezing.domain.touch.PadIndex
import com.pdcraft.zenezing.domain.touch.PadTiling
import com.pdcraft.zenezing.domain.touch.PianoShown
import com.pdcraft.zenezing.services.audio.api.NoteSender
import com.pdcraft.zenezing.services.state.api.Action
import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.Back
import com.pdcraft.zenezing.services.state.api.BankState
import com.pdcraft.zenezing.services.state.api.DemoCause
import com.pdcraft.zenezing.services.state.api.HitCounter
import com.pdcraft.zenezing.services.state.api.hitVolumeDb
import com.pdcraft.zenezing.services.state.api.Layer
import com.pdcraft.zenezing.services.state.api.PlayView
import com.pdcraft.zenezing.services.state.api.OpenLayer
import com.pdcraft.zenezing.services.state.api.SelectBank
import com.pdcraft.zenezing.services.state.api.SelectPreset
import com.pdcraft.zenezing.services.state.api.Sounds
import com.pdcraft.zenezing.services.state.api.previewPad
import com.pdcraft.zenezing.services.state.api.State
import com.pdcraft.zenezing.services.state.api.consumesBack
import com.pdcraft.zenezing.services.state.api.demoOffered
import com.pdcraft.zenezing.services.state.api.isBankLoading
import com.pdcraft.zenezing.services.state.api.isDemoLayout
import com.pdcraft.zenezing.services.state.api.isShownBy
import com.pdcraft.zenezing.services.state.api.shownPadNotes
import com.pdcraft.zenezing.services.state.api.shownPiano
import com.pdcraft.zenezing.services.state.api.SetDemoPlaying
import com.pdcraft.zenezing.services.state.api.SetPadLayout
import com.pdcraft.zenezing.services.state.api.SetPianoView
import com.pdcraft.zenezing.services.state.api.SetShowNoteLabels
import com.pdcraft.zenezing.services.state.api.ShowView
import com.pdcraft.zenezing.services.state.api.ShownPiano
import com.pdcraft.zenezing.ui.components.Divider
import com.pdcraft.zenezing.ui.components.DividerAxis
import com.pdcraft.zenezing.ui.fx.FxListScreen
import com.pdcraft.zenezing.ui.help.HelpScreen
import com.pdcraft.zenezing.ui.instrument.BankPickerOverlay
import com.pdcraft.zenezing.ui.instrument.bankName
import com.pdcraft.zenezing.ui.instrument.StageImages
import com.pdcraft.zenezing.ui.instrument.StagePicture
import com.pdcraft.zenezing.ui.instrument.StageScene
import com.pdcraft.zenezing.ui.instrument.CpuReadout
import com.pdcraft.zenezing.ui.instrument.DemoButton
import com.pdcraft.zenezing.ui.instrument.FestiveSnow
import com.pdcraft.zenezing.ui.instrument.FlashFrameWriter
import com.pdcraft.zenezing.ui.instrument.HitTotal
import com.pdcraft.zenezing.ui.instrument.InstrumentHeader
import com.pdcraft.zenezing.ui.instrument.InstrumentPadArea
import com.pdcraft.zenezing.ui.instrument.PadLayoutPickerOverlay
import com.pdcraft.zenezing.ui.instrument.PadsOverlay
import com.pdcraft.zenezing.ui.instrument.SnowPlace
import com.pdcraft.zenezing.ui.instrument.FavouritesRow
import com.pdcraft.zenezing.ui.instrument.bankSpinnerInHeader
import com.pdcraft.zenezing.ui.markers.UiLog
import com.pdcraft.zenezing.ui.markers.focusMarker
import com.pdcraft.zenezing.ui.markers.instrumentMarker
import com.pdcraft.zenezing.ui.settings.AboutScreen
import com.pdcraft.zenezing.ui.settings.AppInfo
import com.pdcraft.zenezing.ui.settings.SettingsScreen
import com.pdcraft.zenezing.ui.settings.StateFileActions
import com.pdcraft.zenezing.ui.theme.AppTheme
import com.pdcraft.zenezing.ui.theme.WindowLook
import com.pdcraft.zenezing.ui.theme.WindowSizeClassBucket
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlin.math.roundToInt

/** Default preview hit strength before any pad has been played: the loudest medium-layer hit at the default layer starts. */
internal const val DEFAULT_PITCH_PREVIEW_STRENGTH = Settings.DEFAULT_LOUD_FROM - 1

/**
 * The app root: [state] and [dispatch] from the store holder, [notes] the pads' way to the engine;
 * [backHandler] is the platform back hook. [uiLog] writes diagnostic `ZENEZING ui:` lines (debug and measure builds; null in release).
 * [traceScreen] gets each layer's open and close by its name (the trace's `C1`; a no-op while the trace is off); [traceFlash] the pads'
 * first drawn flash frames (the trace's `F1`; null while the trace is off). [hits] is the store's hit counter, read by the festive
 * effects. [windowLook] applies the theme's system bars. [cpuLoad] feeds the CPU readout (debug and measure builds; null in release).
 * [stateFile] runs Settings' Export state and Import state (debug and measure builds; null in release). [stageImages] holds the owner's
 * Stage images this build carries and decodes them (`available` is empty when there are none). [onDemoPads] hears where the 3 × 3 pads
 * stand in the window, for the demo song's player (null while they do not show); [onDemoButtonDown] hears a finger's down on the song's
 * Stage button, so that touch does not count as the real touch that stops the song. [loader] is the shell's background dispatcher, where
 * the About page reads its licence text.
 */
@Suppress("CyclomaticComplexMethod", "LongParameterList", "LongMethod", "ModifierMissing")
// App shell root receives store slices and platform hooks directly and owns its adaptive scaffold.
@Composable
fun App(
    state: State,
    dispatch: (Action) -> Unit,
    notes: NoteSender,
    appInfo: AppInfo,
    loader: CoroutineDispatcher,
    uiLog: UiLog?,
    traceScreen: (screen: String, open: Boolean) -> Unit,
    traceFlash: FlashFrameWriter?,
    backHandler: @Composable (enabled: Boolean, onBack: () -> Unit) -> Unit,
    hits: HitCounter,
    windowLook: WindowLook,
    stageImages: StageImages,
    onDemoPads: (DemoLayout?) -> Unit,
    onDemoButtonDown: () -> Unit,
    cpuLoad: Flow<CpuLoad>? = null,
    stateFile: StateFileActions? = null,
) {
    val currentTraceScreen by rememberUpdatedState(traceScreen)
    if (uiLog != null) {
        val windowInfo = LocalWindowInfo.current
        LaunchedEffect(windowInfo, uiLog) { snapshotFlow { windowInfo.isWindowFocused }.collect { uiLog.write(focusMarker(it)) } }
    }
    val adaptiveInfo = currentWindowAdaptiveInfoV2()
    val sizeClass = windowSizeClassBucket(adaptiveInfo.windowSizeClass)
    AppTheme(sizeClass = sizeClass, themeMode = state.settings.theme, windowLook = windowLook) {
        val theme = AppTheme.values
        // The one back handler; consumesBack is also the reducer's rule for Back, so the two cannot disagree.
        backHandler(consumesBack(state)) { dispatch(Back(ActionSource.User)) }
        for (layer in state.layers) {
            key(layer) {
                DisposableEffect(Unit) {
                    currentTraceScreen(layer.name, true)
                    onDispose { currentTraceScreen(layer.name, false) }
                }
            }
        }
        var rootPosition by remember { mutableStateOf(Offset.Zero) }
        // The Stage backdrop's bounds in the root while the window-wide snow falls in front of it (null: no Stage scene shows).
        var stageBackdropBounds by remember { mutableStateOf<Rect?>(null) }
        val onStageBackdropPlace = remember { { bounds: Rect? -> stageBackdropBounds = bounds } }
        // Last played hit strength for Pitch preview (never updated by preview itself); starts at medium layer full level.
        val lastHitStrength = remember { mutableIntStateOf(DEFAULT_PITCH_PREVIEW_STRENGTH) }
        // A new list only when the bank or the layout changes, so the pad canvas rebuilds its drawing only then.
        val padNotes = remember(state.engineBank, state.settings.padLayout) { shownPadNotes(state) }
        // What the piano shows (none on a layout of pads). Its keys take the window whatever its size.
        val pianoShown = shownPiano(state)
        val piano = pianoShown is ShownPiano.Keys
        val pickerOpen = Layer.BankPicker in state.layers
        val padLayoutOpen = Layer.PadLayoutPicker in state.layers
        val page = openPage(state.layers)
        // Read here, not in the gear's lambda: a lambda that holds the State is new on each slide step and recomposes the header.
        val settingsOpen = Layer.Settings in state.layers
        // A side pane would cover part of the keys, so on the piano the pages are full screen at any width.
        val pageFullScreen = sizeClass == WindowSizeClassBucket.Compact || piano
        // The piano's strip holds the favourites from 600 dp of width; a split window gives them their own row at the bottom.
        val favouritesInStrip = piano && sizeClass != WindowSizeClassBucket.Compact
        // No pop-up or full-screen layer over the instrument: the snow and the Stage scene run only then (animations never tick under
        // a cover).
        val uncovered = !pickerOpen && !padLayoutOpen && !(page != null && pageFullScreen)
        val stageShown = state.playView == PlayView.Stage && uncovered
        // The snow's area: the whole window in every view (Settings' full-screen snow) or the Stage scene only. A played hit starts a
        // run there when none falls (a new run number); the snow ends it once faded and reads the number itself, so a run recomposes
        // only the snow.
        val stageLook = theme.stage
        val snowRun = remember { mutableIntStateOf(0) }
        val snowing = remember { mutableStateOf(false) }
        // Played hits, counted for the garland overlay: it flashes a bulb on each new count.
        val garlandHit = remember { mutableIntStateOf(0) }
        val currentSnowRun = remember { { snowRun.intValue } }
        val currentGarlandHit = remember { { garlandHit.intValue } }
        val onSnowEnd = remember { { snowing.value = false } }
        val hitTotal = remember(hits) { HitTotal { hits.total } }
        val cycleHits = remember(hits) { HitTotal { hits.cycleHits } }
        // The pad shape from the Settings slice, one instance per Settings value: the canvas compares it by instance.
        val shapeMode = state.settings.padShape.forLayout(state.settings.padLayout)
        val formInMs = state.settings.formInMs
        val formOutMs = state.settings.formOutMs
        val formHits = state.settings.formHits
        val padShape =
            remember(shapeMode, formInMs, formOutMs, formHits) { padShapeStyle(shapeMode, formInMs, formOutMs, formHits) }
        var lastPreviewedPitch by remember { mutableStateOf(state.pitch) }
        var lastPreviewedSwitchRev by remember { mutableStateOf(state.presets.switchRevision) }
        LaunchedEffect(state.pitch, state.presets.switchRevision) {
            if (state.presets.switchRevision != lastPreviewedSwitchRev) {
                lastPreviewedSwitchRev = state.presets.switchRevision
                lastPreviewedPitch = state.pitch
            } else if (state.pitch != lastPreviewedPitch) {
                lastPreviewedPitch = state.pitch
                withFrameNanos { }
                playPreviewPad(notes, previewPad(state), state.settings, lastHitStrength.intValue, hitVolumeDb(state))
            }
        }
        // The one snow layer (FestiveSnow): over the window here, or in the Stage scene's area (SnowPlace.InScene) by the Settings switch.
        val snowLayer: @Composable () -> Unit = {
            if (stageLook != null) {
                FestiveSnow(
                    look = stageLook,
                    snowRun = currentSnowRun,
                    onSnowEnd = onSnowEnd,
                    cycleHits = cycleHits,
                    hitTotal = hitTotal,
                    mode = state.settings.snowMode,
                    animationRate = state.settings.animationRate,
                )
            }
        }
        // Drawn first, so behind the window's content: above the page background, below every control. A sibling of the safe-area
        // root below, so it covers the whole window. The Stage backdrop comes first: the snow falls in front of it.
        if (stageLook != null && stageShown && state.settings.fullScreenSnow) {
            StagePicture(stageLook, state.settings.stageBackground, stageImages, Modifier.placedAt { stageBackdropBounds })
        }
        if (uncovered && state.settings.fullScreenSnow) snowLayer()
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .keepScreenOn()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .onGloballyPositioned { rootPosition = it.positionInRoot() },
        ) {
            val presetLibrary = (state.presets.sounds as? Sounds.Loaded)?.library
            val pinnedPresets = remember(presetLibrary) { presetLibrary?.pinnedPresets().orEmpty() }
            // The favourites in the piano's strip or in the row under the pads: one row, its place and width set by the caller.
            val favouritesRow: @Composable (columns: Int, modifier: Modifier) -> Unit = { columns, rowModifier ->
                FavouritesRow(
                    pinnedPresets = pinnedPresets,
                    activeId = presetLibrary?.activeId,
                    loading = isBankLoading(state.bank),
                    onSelect = { dispatch(SelectPreset(it, ActionSource.User)) },
                    uiLog = uiLog,
                    columns = columns,
                    pianoStrip = favouritesInStrip,
                    modifier = rowModifier,
                )
            }
            val metrics = adaptiveWindowMetrics(adaptiveInfo, safeWidthDp = maxWidth.value, safeHeightDp = maxHeight.value)
            val headerHeightDp = theme.sizes.controlRowWithCaption.value
            val arrangement =
                arrangementFor(
                    windowInfo = metrics,
                    headerHeightDp = headerHeightDp,
                    sideMarginDp = theme.sizes.sideMargin.value,
                    minFxPanelHeightDp = theme.sizes.minFxPanelHeight.value,
                    gestureInsetDp = sideGestureInset().value,
                    maxGridSideDp = maxGridSide(theme.pad.maxPadSide, theme.pad.gap).value,
                    touchTargetDp = theme.sizes.touchTarget.value,
                    instrumentScale = instrumentScale(state.playView),
                    roofDp = theme.roofHeight.value,
                    bottomReserveDp = if (pinnedPresets.isNotEmpty()) theme.sizes.favouritesRow.value else 0f,
                    piano = piano,
                )
            val viewOpen = state.playView != PlayView.Stage
            val ownFavouritesRow = pinnedPresets.isNotEmpty() && !favouritesInStrip
            val pianoHeights = shownPianoHeights(pianoShown, maxHeight, favouritesRow = ownFavouritesRow)
            // A phone's piano leaves the view no room: a Stage that is not on screen starts no snow.
            val stageOnScreen = stageShown && (!piano || pianoHeights.viewDp > 0f)
            val snowShown = if (state.settings.fullScreenSnow) uncovered else stageOnScreen
            val onPlay =
                remember(stageLook, snowShown, theme.garland) {
                    val snows = stageLook != null && snowShown
                    if (!snows && theme.garland == null) {
                        null
                    } else {
                        {
                            garlandHit.intValue++
                            if (snows && !snowing.value) {
                                snowing.value = true
                                snowRun.intValue++
                            }
                        }
                    }
                }
            val instrumentPlayable =
                !pickerOpen &&
                    !padLayoutOpen &&
                    !(viewOpen && arrangement.usesFullScreenFxOverlay()) &&
                    !(page != null && pageFullScreen)
            if (uiLog != null) {
                DisposableEffect(instrumentPlayable, uiLog) {
                    if (instrumentPlayable) uiLog.write(instrumentMarker(showing = true))
                    onDispose { if (instrumentPlayable) uiLog.write(instrumentMarker(showing = false)) }
                }
            }
            var pickerAnchor by remember { mutableStateOf(IntOffset.Zero) }
            // The picker's chosen row: the bank loading, ready or failed; null (no row) before the first request.
            val currentBank = (state.bank as? BankState.Requested)?.bankId
            val currentBankName = bankName(currentBank)
            val onOpenInstrument = { dispatch(OpenLayer(Layer.BankPicker, ActionSource.User)) }
            AppScaffold(
                arrangement = arrangement,
                safeWidth = maxWidth,
                safeHeight = maxHeight,
                viewOpen = viewOpen,
                instrumentScale = instrumentScale(state.playView),
                instrumentFullWidth = state.settings.padLayout.tiling != PadTiling.Rect,
                pianoHeights = pianoHeights,
                header = {
                    InstrumentHeader(
                        view = state.playView,
                        showQuick = PlayView.Quick.isShownBy(state.settings),
                        showPro = PlayView.Pro.isShownBy(state.settings),
                        padTiling = state.settings.padLayout.tiling,
                        padLayoutOpen = padLayoutOpen,
                        settingsOpen = page != null,
                        onShowView = { dispatch(ShowView(it, ActionSource.User)) },
                        onTogglePadLayout = {
                            if (padLayoutOpen) {
                                dispatch(Back(ActionSource.User))
                            } else {
                                dispatch(OpenLayer(Layer.PadLayoutPicker, ActionSource.User))
                            }
                        },
                        onToggleSettings = {
                            if (page != null && page != Layer.Settings) dispatch(Back(ActionSource.User))
                            if (settingsOpen) {
                                dispatch(Back(ActionSource.User))
                            } else {
                                dispatch(OpenLayer(Layer.Settings, ActionSource.User))
                            }
                        },
                        favourites = {
                            // One share per favourite, as each view button has one: the strip's views and favourites are equally wide.
                            if (favouritesInStrip && pinnedPresets.isNotEmpty()) {
                                favouritesRow(PresetLibrary.MAX_PINNED_PRESETS, Modifier.weight(pinnedPresets.size.toFloat()))
                            }
                        },
                        showPianoView = pianoShown is ShownPiano.Keys && pianoShown.shown != PianoShown.Kit,
                        pianoView = state.settings.pianoView,
                        onShowPianoView = { dispatch(SetPianoView(it, ActionSource.User)) },
                        pianoStrip = piano,
                        loadingInHeader = bankSpinnerInHeader(pinnedPresets, presetLibrary?.activeId, state.bank),
                        uiLog = uiLog,
                        modifier =
                            Modifier.onGloballyPositioned { coords ->
                                val pos = coords.positionInRoot()
                                pickerAnchor =
                                    IntOffset(
                                        x = (pos.x - rootPosition.x).roundToInt(),
                                        y = (pos.y - rootPosition.y + coords.size.height).roundToInt(),
                                    )
                            },
                    )
                },
                viewArea = {
                    Crossfade(
                        targetState = state.playView,
                        modifier = Modifier.fillMaxSize(),
                        animationSpec = theme.motion.spec(theme.motion.viewFadeMs),
                    ) { view ->
                        when (view) {
                            PlayView.Stage -> {
                                if (stageShown && stageLook != null && theme.garland != null) {
                                    val fullScreenSnow = state.settings.fullScreenSnow
                                    val snowPlace =
                                        remember(fullScreenSnow, snowLayer) {
                                            if (fullScreenSnow) {
                                                SnowPlace.OverWindow(onStageBackdropPlace)
                                            } else {
                                                SnowPlace.InScene(snowLayer)
                                            }
                                        }
                                    StageScene(
                                        look = stageLook,
                                        background = state.settings.stageBackground,
                                        images = stageImages,
                                        // The ledge is the pads' overlay's, which the piano's keys do not take.
                                        ledgeInset = theme.garland.above * (if (piano) 0f else 1f),
                                        celebration = state.celebration,
                                        animationRate = state.settings.animationRate,
                                        snowPlace = snowPlace,
                                    )
                                }
                                if (demoOffered(state)) {
                                    DemoButton(
                                        playing = state.demoPlaying,
                                        onSetPlaying = { dispatch(SetDemoPlaying(it, DemoCause.PlayButton)) },
                                        onTouchDown = onDemoButtonDown,
                                        uiLog = uiLog,
                                    )
                                }
                            }
                            PlayView.Quick ->
                                FxListScreen(
                                    state = state,
                                    dispatch = dispatch,
                                    uiLog = uiLog,
                                    view = PlayView.Quick,
                                    currentBankName = currentBankName,
                                    onOpenInstrument = onOpenInstrument,
                                    piano = piano,
                                )
                            PlayView.Pro ->
                                FxListScreen(
                                    state = state,
                                    dispatch = dispatch,
                                    uiLog = uiLog,
                                    view = PlayView.Pro,
                                    currentBankName = currentBankName,
                                    onOpenInstrument = onOpenInstrument,
                                )
                        }
                    }
                },
                favourites =
                    if (ownFavouritesRow) {
                        { columns -> favouritesRow(columns, Modifier) }
                    } else {
                        null
                    },
                instrument = {
                    Box {
                        InstrumentPadArea(
                            bank = state.bank,
                            padLayout = state.settings.padLayout,
                            padNotes = padNotes,
                            showNoteLabels = state.settings.showNoteLabels,
                            minVelocity = state.settings.minVelocity,
                            maxVelocity = state.settings.maxVelocity,
                            mediumFrom = state.settings.mediumFrom,
                            loudFrom = state.settings.loudFrom,
                            hitVolumeDb = hitVolumeDb(state),
                            notes = notes,
                            dispatch = dispatch,
                            traceFlash = traceFlash,
                            uiLog = uiLog,
                            gesture = state.gesture,
                            gestureSpan = state.settings.gestureSpan,
                            onHitStrength = { lastHitStrength.intValue = it },
                            hits = hits,
                            onPlay = onPlay,
                            padShape = padShape,
                            sparkles = state.settings.sparkles,
                            modifier = demoPadPlaces(state.settings.padLayout, onDemoPads),
                            animationRate = state.settings.animationRate,
                            slideEffect = state.settings.slideEffect,
                            piano = pianoShown,
                        )
                        // The pads' overlay lays out a pad grid: the keys take neither the icicles nor the garland.
                        if (!piano && (theme.icicles != null || theme.garland != null)) {
                            PadsOverlay(
                                mode = state.settings.padLayout,
                                icicles = theme.icicles,
                                garland = theme.garland,
                                snowRun = currentSnowRun,
                                celebration = state.celebration,
                                hits = currentGarlandHit,
                                hitTotal = hitTotal,
                                animationRate = state.settings.animationRate,
                                modifier = Modifier.matchParentSize(),
                            )
                        }
                        if (cpuLoad != null && state.settings.cpuReadout) {
                            CpuReadout(cpuLoad, Modifier.align(Alignment.TopStart).padding(theme.spacing.small))
                        }
                    }
                },
                overlay = {
                    if (page != null) {
                        PageOverlay(
                            state = state,
                            page = page,
                            fullScreen = pageFullScreen,
                            alignStart = arrangement == ScreenArrangement.ExpandedLandscape,
                            appInfo = appInfo,
                            loader = loader,
                            onPreviewNote = { playPreviewPad(notes, previewPad(state), state.settings, it, hitVolumeDb(state)) },
                            dispatch = dispatch,
                            uiLog = uiLog,
                            stateFile = stateFile,
                            stageImages = stageImages.available,
                        )
                    }
                    if (pickerOpen) {
                        BankPickerOverlay(
                            currentBank = currentBank,
                            anchorOffset = pickerAnchor,
                            onPick = { bank ->
                                dispatch(SelectBank(bank, ActionSource.User))
                                dispatch(Back(ActionSource.User))
                            },
                            onDismiss = { dispatch(Back(ActionSource.User)) },
                            uiLog = uiLog,
                        )
                    }
                    if (padLayoutOpen) {
                        PadLayoutPickerOverlay(
                            showNoteLabels = state.settings.showNoteLabels,
                            anchorOffset = pickerAnchor,
                            layouts = {
                                PadLayoutChoices(
                                    current = state.settings.padLayout,
                                    uiLog = uiLog,
                                    onPick = { layout ->
                                        dispatch(SetPadLayout(layout, ActionSource.User))
                                        dispatch(Back(ActionSource.User))
                                    },
                                )
                            },
                            onShowNoteLabels = { dispatch(SetShowNoteLabels(it, ActionSource.User)) },
                            onDismiss = { dispatch(Back(ActionSource.User)) },
                            uiLog = uiLog,
                        )
                    }
                },
            )
        }
    }
}

/** Adaptive host of the open [page]: full-screen layer on compact width, side pane opposite the pads on medium/expanded. */
@Suppress("LongParameterList") // Internal shell helper forwarding state and platform callbacks.
@Composable
private fun PageOverlay(
    state: State,
    page: Layer,
    fullScreen: Boolean,
    alignStart: Boolean,
    appInfo: AppInfo,
    loader: CoroutineDispatcher,
    onPreviewNote: (strength: Int) -> Unit,
    dispatch: (Action) -> Unit,
    uiLog: UiLog?,
    stateFile: StateFileActions?,
    stageImages: List<StageBackground>,
) {
    val content: @Composable () -> Unit = {
        when (page) {
            Layer.Settings ->
                SettingsScreen(
                    state = state,
                    dispatch = dispatch,
                    onPreviewNote = onPreviewNote,
                    uiLog = uiLog,
                    stateFile = stateFile,
                    stageImages = stageImages,
                )
            Layer.About ->
                AboutScreen(appInfo = appInfo, onBack = { dispatch(Back(ActionSource.User)) }, uiLog = uiLog, loader = loader)
            Layer.Help ->
                HelpScreen(
                    onBack = { dispatch(Back(ActionSource.User)) },
                    onPlayDemo = if (isDemoLayout(state)) ({ dispatch(SetDemoPlaying(on = true, DemoCause.HelpPage)) }) else null,
                    uiLog = uiLog,
                )
            // Pop-ups, which openPage never returns.
            Layer.BankPicker, Layer.PadLayoutPicker -> Unit
        }
    }
    if (fullScreen) {
        Box(Modifier.fillMaxSize()) { content() }
    } else {
        Box(Modifier.fillMaxSize(), contentAlignment = if (alignStart) Alignment.CenterStart else Alignment.CenterEnd) {
            Row(Modifier.fillMaxHeight().widthIn(max = AppTheme.values.sizes.settingsPaneMaxWidth)) {
                if (!alignStart) Divider(axis = DividerAxis.Vertical)
                Box(Modifier.weight(1f).fillMaxHeight()) { content() }
                if (alignStart) Divider(axis = DividerAxis.Vertical)
            }
        }
    }
}

/**
 * Plays [pad] at hit [strength] with their layer starts and the Input Volume's packed dB ends [hitVolumeDb], as a pad hit plays: the one
 * way a setting previews its sound (pitch, velocity range).
 */
private fun playPreviewPad(notes: NoteSender, pad: PadIndex, settings: Settings, strength: Int, hitVolumeDb: Int) {
    val gain = HitStrength.gain(strength, hitVolumeDb)
    val layer = HitStrength.layer(strength, HitStrength.packLayerStarts(settings.mediumFrom, settings.loudFrom))
    val _ = notes.noteOn(pad, layer, gain, eventTimeNanos = 0L)
}

// Lays the node out at [bounds] in the root (null: nothing), read at layout so a move re-lays it out without recomposing the app.
// The node is the root's direct child, so the root's coordinates are its parent's. It takes the whole window: the theme's Surface passes
// the window's size down as the minimum, and Compose centres a node that reports less, which would shift the picture.
private fun Modifier.placedAt(bounds: () -> Rect?): Modifier =
    layout { measurable, constraints ->
        val at = bounds()
        if (at == null) {
            layout(0, 0) {}
        } else {
            val placeable = measurable.measure(Constraints.fixed(at.width.roundToInt(), at.height.roundToInt()))
            layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(at.left.roundToInt(), at.top.roundToInt()) }
        }
    }
