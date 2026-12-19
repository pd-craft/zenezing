package com.pdcraft.zenezing.ui.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.max
import androidx.compose.ui.zIndex
import com.pdcraft.zenezing.domain.presets.PresetLibrary
import com.pdcraft.zenezing.ui.instrument.IcicleLine
import com.pdcraft.zenezing.ui.theme.AppTheme

private const val PHONE_LANDSCAPE_MAX_INSTRUMENT_SHARE = 0.55f
private const val LARGE_PORTRAIT_MAX_INSTRUMENT_SHARE = 0.55f
private const val EXPANDED_LANDSCAPE_MAX_INSTRUMENT_SHARE = 0.52f

/**
 * Adaptive layout shell placing the [header] row, the [viewArea] (the Play view: Stage empty, Quick or Pro), the pads ([instrument]),
 * the [favourites] row (null: none pinned) and the [overlay] according to [arrangement]. Reads no store: callers pass state slices and
 * callbacks into the slots. The pads keep their size and place whatever the view: the view area takes the room above or beside them.
 * In a full-screen view on a small phone ([viewOpen]) the view covers the area between the header and the favourites row.
 * [instrumentFullWidth]: on a portrait phone the instrument spans the whole width (a hex layout's honeycomb fills it), its height
 * unchanged. The pad grid keeps at least the side system-gesture inset from the window's side edges.
 */
@Suppress("LongParameterList", "LongMethod") // Slot-based app shell covering all six adaptive window arrangements.
@Composable
fun AppScaffold(
    arrangement: ScreenArrangement,
    safeWidth: Dp,
    safeHeight: Dp,
    viewOpen: Boolean,
    header: @Composable () -> Unit,
    viewArea: @Composable (fullScreen: Boolean) -> Unit,
    instrument: @Composable () -> Unit,
    favourites: (@Composable (columns: Int) -> Unit)?,
    overlay: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    instrumentFullWidth: Boolean = false,
) {
    val theme = AppTheme.values
    val sideMargin = theme.sizes.sideMargin
    val gestureInset = sideGestureInset()
    val gridMargin = max(sideMargin, gestureInset)
    val spacing = theme.spacing
    val maxGridSide = maxGridSide(theme.pad.maxPadSide, theme.pad.gap)
    val headerHeight = theme.sizes.controlRowWithCaption
    val favouritesHeight = theme.sizes.favouritesRow * (if (favourites != null) 1f else 0f)
    val bottomSlotHeight = theme.sizes.bottomSlotHeight
    // The view area with the top icicle line hung from its top edge (Christmas only; Studio composes no line).
    val middle: @Composable (fullScreen: Boolean) -> Unit = { fullScreen ->
        Box(Modifier.fillMaxSize()) {
            viewArea(fullScreen)
            val icicles = theme.icicles
            if (icicles != null) IcicleLine(icicles, Modifier.align(Alignment.TopCenter).padding(top = spacing.small))
        }
    }

    Box(modifier.fillMaxSize()) {
        when (arrangement) {
            ScreenArrangement.PhonePortrait, ScreenArrangement.PhonePortraitFullScreenFx -> {
                val instrumentSide =
                    (safeWidth - gridMargin * 2)
                        .coerceAtMost(maxGridSide)
                        .coerceAtMost(
                            (safeHeight - headerHeight - favouritesHeight).coerceAtLeast(theme.sizes.touchTarget),
                        )
                        .coerceAtLeast(theme.sizes.touchTarget)
                PhonePortraitLayout(
                    instrumentSide = instrumentSide,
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
                val instrumentSide =
                    safeHeight
                        .coerceAtMost(safeWidth * PHONE_LANDSCAPE_MAX_INSTRUMENT_SHARE)
                        .coerceAtMost(maxGridSide)
                PhoneLandscapeLayout(
                    instrumentSide = instrumentSide,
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
                val instrumentSide =
                    (safeWidth - gridMargin * 2)
                        .coerceAtMost(safeHeight * LARGE_PORTRAIT_MAX_INSTRUMENT_SHARE)
                        .coerceAtMost(maxGridSide)
                LargePortraitLayout(
                    instrumentSide = instrumentSide,
                    bottomSlotHeight = bottomSlotHeight,
                    header = header,
                    viewArea = middle,
                    instrument = instrument,
                    favourites = favourites,
                )
            }
            ScreenArrangement.ExpandedLandscape -> {
                val instrumentSide =
                    safeHeight
                        .coerceAtMost(safeWidth * EXPANDED_LANDSCAPE_MAX_INSTRUMENT_SHARE)
                        .coerceAtMost(maxGridSide)
                ExpandedLandscapeLayout(
                    instrumentSide = instrumentSide,
                    sideMargin = sideMargin,
                    gridMargin = gridMargin,
                    paneGap = spacing.small,
                    header = header,
                    viewArea = middle,
                    instrument = instrument,
                    favourites = favourites,
                )
            }
            ScreenArrangement.Tabletop ->
                TabletopLayout(
                    gridMargin = gridMargin,
                    maxGridSide = maxGridSide,
                    header = header,
                    viewArea = middle,
                    instrument = instrument,
                    favourites = favourites,
                )
        }
        if (viewOpen && arrangement.usesFullScreenFxOverlay()) {
            Box(Modifier.fillMaxSize().padding(top = headerHeight, bottom = favouritesHeight)) {
                middle(true)
            }
        }
        overlay()
    }
}

@Suppress("LongParameterList") // Internal arrangement slot helper.
@Composable
private fun PhonePortraitLayout(
    instrumentSide: Dp,
    instrumentFullWidth: Boolean,
    gestureInset: Dp,
    header: @Composable () -> Unit,
    // A full-screen view on a small phone covers this copy: it composes nothing, so no hidden view runs a transition.
    viewCovered: Boolean,
    viewArea: @Composable (fullScreen: Boolean) -> Unit,
    instrument: @Composable () -> Unit,
    favourites: (@Composable (columns: Int) -> Unit)?,
) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth()) { header() }
        Box(Modifier.fillMaxWidth().weight(1f).zIndex(1f)) { if (!viewCovered) viewArea(false) }
        val slot =
            if (instrumentFullWidth) {
                Modifier.fillMaxWidth().padding(horizontal = gestureInset).height(instrumentSide)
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
    viewArea: @Composable (fullScreen: Boolean) -> Unit,
    instrument: @Composable () -> Unit,
    favourites: (@Composable (columns: Int) -> Unit)?,
) {
    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.padding(start = gridMargin).size(instrumentSide), contentAlignment = Alignment.Center) {
            instrument()
        }
        Column(Modifier.weight(1f).fillMaxHeight().padding(start = paneGap, end = sideMargin)) {
            Box(Modifier.fillMaxWidth()) { header() }
            Box(Modifier.fillMaxWidth().weight(1f).zIndex(1f)) { viewArea(false) }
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
    viewArea: @Composable (fullScreen: Boolean) -> Unit,
    instrument: @Composable () -> Unit,
    favourites: (@Composable (columns: Int) -> Unit)?,
) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth()) { header() }
        Box(Modifier.fillMaxWidth().weight(1f).zIndex(1f)) { viewArea(false) }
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
    viewArea: @Composable (fullScreen: Boolean) -> Unit,
    instrument: @Composable () -> Unit,
    favourites: (@Composable (columns: Int) -> Unit)?,
) {
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth()) { header() }
        Row(Modifier.fillMaxWidth().weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).fillMaxHeight().padding(start = sideMargin, end = paneGap)) {
                Box(Modifier.fillMaxWidth().weight(1f).zIndex(1f)) { viewArea(false) }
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
private fun TabletopLayout(
    gridMargin: Dp,
    maxGridSide: Dp,
    header: @Composable () -> Unit,
    viewArea: @Composable (fullScreen: Boolean) -> Unit,
    instrument: @Composable () -> Unit,
    favourites: (@Composable (columns: Int) -> Unit)?,
) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.fillMaxWidth().weight(1f)) {
            Box(Modifier.fillMaxWidth()) { header() }
            Box(Modifier.fillMaxWidth().weight(1f).zIndex(1f)) { viewArea(false) }
        }
        Column(
            Modifier.fillMaxWidth().weight(1f).padding(horizontal = gridMargin),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.sizeIn(maxWidth = maxGridSide, maxHeight = maxGridSide).aspectRatio(1f),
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
private fun sideGestureInset(): Dp {
    val insets = WindowInsets.systemGestures.exclude(WindowInsets.safeDrawing)
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    return with(density) { maxOf(insets.getLeft(density, direction), insets.getRight(density, direction)).toDp() }
}
