package com.pdcraft.zenezing.ui.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.pdcraft.zenezing.domain.presets.PresetLibrary
import com.pdcraft.zenezing.services.state.api.PlayView
import com.pdcraft.zenezing.ui.instrument.IcicleLine
import com.pdcraft.zenezing.ui.theme.AppTheme

// Pro is for tuning effects, not for playing: its pads give room to the effect list and stay playable.
internal const val PRO_INSTRUMENT_SCALE = 0.8f

/** Share of the arrangement's instrument side the pads take in [view]. */
internal fun instrumentScale(view: PlayView): Float =
    when (view) {
        PlayView.Pro -> PRO_INSTRUMENT_SCALE
        PlayView.Stage, PlayView.Quick -> 1f
    }

/**
 * Adaptive layout shell placing the [header] row, the [viewArea] (the Play view: Stage, Quick or Pro), the pads ([instrument]),
 * the [favourites] row (null: none pinned) and the [overlay] according to [arrangement]. Reads no store: callers pass state slices and
 * callbacks into the slots. The pads keep their place whatever the view and take [instrumentScale] of the arrangement's instrument side:
 * the view area takes the room above or beside them. In a full-screen view on a small phone ([viewOpen]) the view covers the area
 * between the header and the favourites row.
 * [instrumentFullWidth]: on a portrait phone the instrument spans the whole width (a hex layout's honeycomb fills it), its height
 * unchanged. The pad grid keeps at least the larger side's system-gesture inset from the window's side edges; the piano's keys keep each
 * side's own inset.
 * [pianoHeights]: the view area's and the keys' heights in [ScreenArrangement.Piano], where the favourites row, when given, is the
 * bottom row (in a split window; a strip holds them otherwise). Other arrangements do not read it.
 */
@Suppress("LongParameterList", "LongMethod") // Slot-based app shell covering all seven adaptive window arrangements.
@Composable
internal fun AppScaffold(
    arrangement: ScreenArrangement,
    safeWidth: Dp,
    safeHeight: Dp,
    viewOpen: Boolean,
    instrumentScale: Float,
    header: @Composable () -> Unit,
    viewArea: @Composable () -> Unit,
    instrument: @Composable () -> Unit,
    favourites: (@Composable (columns: Int) -> Unit)?,
    overlay: @Composable () -> Unit,
    pianoHeights: PianoHeights,
    modifier: Modifier = Modifier,
    instrumentFullWidth: Boolean = false,
) {
    val theme = AppTheme.values
    val sideMargin = theme.sizes.sideMargin
    val sideInsets = sideGestureInsets()
    val gestureInset = sideInsets.larger
    val gridMargin = gridMarginDp(sideMargin.value, gestureInset.value).dp
    val spacing = theme.spacing
    val maxGridSide = maxGridSide(theme.pad.maxPadSide, theme.pad.gap)
    val headerHeight = theme.sizes.controlRowWithCaption
    val favouritesHeight = theme.sizes.favouritesRow * (if (favourites != null) 1f else 0f)
    val bottomSlotHeight = theme.sizes.bottomSlotHeight
    // The pads' side of this arrangement, from the function the arrangement rule uses too (WindowLayout.kt). Tabletop has none:
    // it fits its pads by weights (TabletopLayout), so it never asks.
    fun padsSide(): Dp =
        instrumentSide(
            arrangement,
            safeWidthDp = safeWidth.value,
            safeHeightDp = safeHeight.value,
            sideMarginDp = sideMargin.value,
            gestureInsetDp = gestureInset.value,
            maxGridSideDp = maxGridSide.value,
            headerDp = headerHeight.value,
            favouritesHeightDp = favouritesHeight.value,
            touchTargetDp = theme.sizes.touchTarget.value,
            instrumentScale = instrumentScale,
        ).dp
    // The view area under its roof, the top icicle line (Christmas only; Studio composes no line): the view starts at the ledge's lower
    // edge and is clipped there, so no text scrolls over the ledge, the line's icicles hang into the view, and the Stage scene and its
    // snow start at the ledge.
    val middle: @Composable () -> Unit = {
        Box(Modifier.fillMaxSize()) {
            val icicles = theme.icicles
            val underRoof =
                if (icicles == null) Modifier else Modifier.padding(top = theme.roofHeight).clipToBounds()
            Box(Modifier.fillMaxSize().then(underRoof)) { viewArea() }
            if (icicles != null) IcicleLine(icicles, Modifier.align(Alignment.TopCenter).padding(top = spacing.roofGap))
        }
    }

    Box(modifier.fillMaxSize()) {
        when (arrangement) {
            ScreenArrangement.PhonePortrait, ScreenArrangement.PhonePortraitFullScreenFx -> {
                PhonePortraitLayout(
                    instrumentSide = padsSide(),
                    instrumentScale = instrumentScale,
                    instrumentFullWidth = instrumentFullWidth,
                    gestureInset = gestureInset,
                    header = header,
                    viewCovered = viewOpen && arrangement.usesFullScreenFxOverlay(),
                    viewArea = middle,
                    instrument = instrument,
                    favourites = favourites,
                )
            }
            ScreenArrangement.PhoneLandscape -> {
                PhoneLandscapeLayout(
                    instrumentSide = padsSide(),
                    sideMargin = sideMargin,
                    gridMargin = gridMargin,
                    paneGap = spacing.small,
                    header = header,
                    viewArea = middle,
                    instrument = instrument,
                    favourites = favourites,
                )
            }
            ScreenArrangement.LargePortrait -> {
                LargePortraitLayout(
                    instrumentSide = padsSide(),
                    bottomSlotHeight = bottomSlotHeight,
                    header = header,
                    viewArea = middle,
                    instrument = instrument,
                    favourites = favourites,
                )
            }
            ScreenArrangement.ExpandedLandscape -> {
                ExpandedLandscapeLayout(
                    instrumentSide = padsSide(),
                    sideMargin = sideMargin,
                    gridMargin = gridMargin,
                    paneGap = spacing.small,
                    header = header,
                    viewArea = middle,
                    instrument = instrument,
                    favourites = favourites,
                )
            }
            ScreenArrangement.Piano ->
                PianoLayout(
                    keysHeight = pianoHeights.keysDp.dp,
                    viewShown = pianoHeights.viewDp > 0f,
                    sideInsets = sideInsets,
                    header = header,
                    viewArea = middle,
                    instrument = instrument,
                    favourites = favourites,
                )
            ScreenArrangement.Tabletop ->
                TabletopLayout(
                    gridMargin = gridMargin,
                    maxGridSide = maxGridSide,
                    instrumentScale = instrumentScale,
                    header = header,
                    viewArea = middle,
                    instrument = instrument,
                    favourites = favourites,
                )
        }
        if (viewOpen && arrangement.usesFullScreenFxOverlay()) {
            Box(Modifier.fillMaxSize().padding(top = headerHeight, bottom = favouritesHeight)) {
                middle()
            }
        }
        overlay()
    }
}

@Suppress("LongParameterList") // Internal arrangement slot helper.
@Composable
private fun PhonePortraitLayout(
    instrumentSide: Dp,
    instrumentScale: Float,
    instrumentFullWidth: Boolean,
    gestureInset: Dp,
    header: @Composable () -> Unit,
    // A full-screen view on a small phone covers this copy: it composes nothing, so no hidden view runs a transition.
    viewCovered: Boolean,
    viewArea: @Composable () -> Unit,
    instrument: @Composable () -> Unit,
    favourites: (@Composable (columns: Int) -> Unit)?,
) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth()) { header() }
        Box(Modifier.fillMaxWidth().weight(1f).zIndex(1f)) { if (!viewCovered) viewArea() }
        val slot =
            if (instrumentFullWidth) {
                Modifier.padding(horizontal = gestureInset).fillMaxWidth(instrumentScale).height(instrumentSide)
            } else {
                Modifier.size(instrumentSide)
            }
        Box(slot, contentAlignment = Alignment.Center) {
            instrument()
        }
        if (favourites != null) Box(Modifier.fillMaxWidth()) { favourites(PresetLibrary.MAX_PINNED_PRESETS) }
    }
}

@Suppress("LongParameterList") // Internal arrangement slot helper.
@Composable
private fun PhoneLandscapeLayout(
    instrumentSide: Dp,
    sideMargin: Dp,
    gridMargin: Dp,
    paneGap: Dp,
    header: @Composable () -> Unit,
    viewArea: @Composable () -> Unit,
    instrument: @Composable () -> Unit,
    favourites: (@Composable (columns: Int) -> Unit)?,
) {
    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.padding(start = gridMargin).size(instrumentSide), contentAlignment = Alignment.Center) {
            instrument()
        }
        Column(Modifier.weight(1f).fillMaxHeight().padding(start = paneGap, end = sideMargin)) {
            Box(Modifier.fillMaxWidth()) { header() }
            Box(Modifier.fillMaxWidth().weight(1f).zIndex(1f)) { viewArea() }
            if (favourites != null) favourites(2)
        }
    }
}

@Suppress("LongParameterList") // Internal arrangement slot helper.
@Composable
private fun LargePortraitLayout(
    instrumentSide: Dp,
    bottomSlotHeight: Dp,
    header: @Composable () -> Unit,
    viewArea: @Composable () -> Unit,
    instrument: @Composable () -> Unit,
    favourites: (@Composable (columns: Int) -> Unit)?,
) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth()) { header() }
        Box(Modifier.fillMaxWidth().weight(1f).zIndex(1f)) { viewArea() }
        Box(Modifier.size(instrumentSide), contentAlignment = Alignment.Center) { instrument() }
        if (favourites != null) Box(Modifier.fillMaxWidth()) { favourites(PresetLibrary.MAX_PINNED_PRESETS) }
        Spacer(Modifier.height(bottomSlotHeight))
    }
}

@Suppress("LongParameterList") // Internal arrangement slot helper.
@Composable
private fun ExpandedLandscapeLayout(
    instrumentSide: Dp,
    sideMargin: Dp,
    gridMargin: Dp,
    paneGap: Dp,
    header: @Composable () -> Unit,
    viewArea: @Composable () -> Unit,
    instrument: @Composable () -> Unit,
    favourites: (@Composable (columns: Int) -> Unit)?,
) {
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth()) { header() }
        Row(Modifier.fillMaxWidth().weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).fillMaxHeight().padding(start = sideMargin, end = paneGap)) {
                Box(Modifier.fillMaxWidth().weight(1f).zIndex(1f)) { viewArea() }
                if (favourites != null) favourites(PresetLibrary.MAX_PINNED_PRESETS)
            }
            Box(Modifier.padding(end = gridMargin).size(instrumentSide), contentAlignment = Alignment.Center) {
                instrument()
            }
        }
    }
}

@Suppress("LongParameterList") // Internal arrangement slot helper.
@Composable
private fun PianoLayout(
    keysHeight: Dp,
    viewShown: Boolean,
    sideInsets: SideInsets,
    header: @Composable () -> Unit,
    viewArea: @Composable () -> Unit,
    instrument: @Composable () -> Unit,
    favourites: (@Composable (columns: Int) -> Unit)?,
) {
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth()) { header() }
        Box(Modifier.fillMaxWidth().weight(1f)) { if (viewShown) viewArea() }
        // The keys keep clear of the system Back zone by each side's own inset. The zone is at the physical edges, so the sides are
        // absolute, not start/end; the strip and the view keep the full width.
        Box(
            Modifier.fillMaxWidth().height(keysHeight).absolutePadding(left = sideInsets.left, right = sideInsets.right),
            contentAlignment = Alignment.Center,
        ) { instrument() }
        if (favourites != null) Box(Modifier.fillMaxWidth()) { favourites(PresetLibrary.MAX_PINNED_PRESETS) }
    }
}

@Suppress("LongParameterList") // Internal arrangement slot helper.
@Composable
private fun TabletopLayout(
    gridMargin: Dp,
    maxGridSide: Dp,
    instrumentScale: Float,
    header: @Composable () -> Unit,
    viewArea: @Composable () -> Unit,
    instrument: @Composable () -> Unit,
    favourites: (@Composable (columns: Int) -> Unit)?,
) {
    // The halves stay equal (the fold splits them): a smaller Pro instrument leaves room in its own half, not in the view's.
    val scaledMaxSide = maxGridSide * instrumentScale
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.fillMaxWidth().weight(1f)) {
            Box(Modifier.fillMaxWidth()) { header() }
            Box(Modifier.fillMaxWidth().weight(1f).zIndex(1f)) { viewArea() }
        }
        Column(
            Modifier.fillMaxWidth().weight(1f).padding(horizontal = gridMargin),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Box(
                    Modifier
                        .fillMaxSize(instrumentScale)
                        .wrapContentSize()
                        .sizeIn(maxWidth = scaledMaxSide, maxHeight = scaledMaxSide)
                        .aspectRatio(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    instrument()
                }
            }
            if (favourites != null) favourites(PresetLibrary.MAX_PINNED_PRESETS)
        }
    }
}

// Under gesture navigation the system takes side swipes above the bottom-most 200 dp the pad canvas excludes (Android 10+); Pixel 7,
// 2026-12-16: 29.7 dp per side, 0 under 3-button navigation. Measured from the safe area, which the app root already pads in.
@Composable
private fun sideGestureInsets(): SideInsets {
    val insets = WindowInsets.systemGestures.exclude(WindowInsets.safeDrawing)
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    return with(density) {
        SideInsets(left = insets.getLeft(density, direction).toDp(), right = insets.getRight(density, direction).toDp())
    }
}

/** The larger side's gesture inset: the pad grid keeps it clear of both window edges. */
@Composable
internal fun sideGestureInset(): Dp = sideGestureInsets().larger

/** The gesture inset of each window edge, in dp; the piano's keys keep each side's own, the pads the [larger]. */
private data class SideInsets(val left: Dp, val right: Dp) {
    val larger: Dp get() = maxOf(left, right)
}
