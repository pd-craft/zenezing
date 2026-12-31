package com.pdcraft.zenezing.ui.app

import androidx.compose.material3.adaptive.WindowAdaptiveInfo
import androidx.compose.ui.unit.Dp
import androidx.window.core.layout.WindowSizeClass
import com.pdcraft.zenezing.domain.touch.PadConfig
import com.pdcraft.zenezing.domain.touch.rows
import com.pdcraft.zenezing.services.state.api.ShownPiano
import com.pdcraft.zenezing.ui.theme.WindowSizeClassBucket

/** Screen arrangement picked by [arrangementFor] from the adaptive window metrics and safe-area size. */
internal sealed interface ScreenArrangement {
    /** Phone portrait: header · inline FX panel (when open) · bottom-anchored instrument square. */
    data object PhonePortrait : ScreenArrangement

    /** Small phone portrait (free height below theme minimum): FX panel opens full screen over the area between header and favourites. */
    data object PhonePortraitFullScreenFx : ScreenArrangement

    /** Phone landscape (compact height): instrument square on one side · header + FX panel in side column. */
    data object PhoneLandscape : ScreenArrangement

    /** Tablet / unfolded portrait (medium or expanded width): merged header · FX pane top · capped instrument square bottom. */
    data object LargePortrait : ScreenArrangement

    /** Tablet landscape (expanded width, width >= height): merged header · FX pane + capped instrument square side by side. */
    data object ExpandedLandscape : ScreenArrangement

    /** Foldable half-opened tabletop: header + FX pane in upper half · instrument square in lower half. */
    data object Tabletop : ScreenArrangement

    /** Piano: the keys over the full width under one strip; the view area takes what the keys leave, both in [heights]. */
    data class Piano(val heights: PianoHeights) : ScreenArrangement
}

/** Pure window metrics used by [arrangementFor] so unit tests cover every device class without Compose runtime. */
internal data class AdaptiveWindowMetrics(
    val widthBucket: WindowSizeClassBucket,
    val compactHeight: Boolean,
    val widthDp: Float,
    val heightDp: Float,
    val isTabletop: Boolean,
)

/** Maps Material 3 adaptive [windowSizeClass] to the app's width bucket (600 / 840 dp breakpoints). */
internal fun windowSizeClassBucket(windowSizeClass: WindowSizeClass): WindowSizeClassBucket =
    when {
        windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND) -> WindowSizeClassBucket.Expanded
        windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND) -> WindowSizeClassBucket.Medium
        else -> WindowSizeClassBucket.Compact
    }

/** Extracts [AdaptiveWindowMetrics] from [windowInfo] and the measured safe-area size ([safeWidthDp] × [safeHeightDp]). */
internal fun adaptiveWindowMetrics(windowInfo: WindowAdaptiveInfo, safeWidthDp: Float, safeHeightDp: Float): AdaptiveWindowMetrics =
    AdaptiveWindowMetrics(
        widthBucket = windowSizeClassBucket(windowInfo.windowSizeClass),
        compactHeight = !windowInfo.windowSizeClass.isHeightAtLeastBreakpoint(WindowSizeClass.HEIGHT_DP_MEDIUM_LOWER_BOUND),
        widthDp = safeWidthDp,
        heightDp = safeHeightDp,
        isTabletop = windowInfo.windowPosture.isTabletop,
    )

/**
 * Chooses the screen arrangement for [windowInfo] given the header height, side margin, the pads' inputs for [instrumentSide],
 * the Christmas roof ([roofDp], 0 in Studio), the minimum inline FX panel height and the favourites row's bottom reserve (all in dp).
 * Pure function: the keys of [piano] win first, whatever the window, and get their heights ([longestKeyDp]: the length a key stops at);
 * then tabletop, then compact height (phone landscape), then tablet/unfolded layouts, then phone portrait with full-screen FX fallback
 * when the free height above the pads is below [minFxPanelHeightDp].
 */
@Suppress("LongParameterList") // Plain dp inputs the caller reads from the theme and the window: no Compose runtime here.
internal fun arrangementFor(
    windowInfo: AdaptiveWindowMetrics,
    headerHeightDp: Float,
    sideMarginDp: Float,
    minFxPanelHeightDp: Float,
    gestureInsetDp: Float,
    maxGridSideDp: Float,
    touchTargetDp: Float,
    instrumentScale: Float,
    roofDp: Float,
    piano: ShownPiano,
    longestKeyDp: Float,
    bottomReserveDp: Float = 0f,
): ScreenArrangement =
    when {
        piano is ShownPiano.Keys ->
            ScreenArrangement.Piano(
                pianoHeights(
                    freeDp = pianoFreeHeightDp(windowInfo.heightDp, headerHeightDp, bottomReserveDp),
                    rows = piano.shown.rows,
                    viewOpen = piano.viewOpen,
                    maxKeyDp = longestKeyDp,
                    // The view area's floor is the inline FX panel's, under the Christmas roof as above the pads.
                    minViewDp = minFxPanelHeightDp + roofDp,
                ),
            )
        windowInfo.isTabletop -> ScreenArrangement.Tabletop
        windowInfo.compactHeight -> ScreenArrangement.PhoneLandscape
        windowInfo.widthBucket == WindowSizeClassBucket.Expanded && windowInfo.widthDp >= windowInfo.heightDp ->
            ScreenArrangement.ExpandedLandscape
        windowInfo.widthBucket != WindowSizeClassBucket.Compact -> ScreenArrangement.LargePortrait
        else -> {
            // The pads' side the layout draws, from the same function; Tabletop returned above and has no side.
            val padsSideDp =
                instrumentSide(
                    ScreenArrangement.PhonePortrait,
                    safeWidthDp = windowInfo.widthDp,
                    safeHeightDp = windowInfo.heightDp,
                    sideMarginDp = sideMarginDp,
                    gestureInsetDp = gestureInsetDp,
                    maxGridSideDp = maxGridSideDp,
                    headerDp = headerHeightDp,
                    favouritesHeightDp = bottomReserveDp,
                    touchTargetDp = touchTargetDp,
                    instrumentScale = instrumentScale,
                )
            val freeHeightDp = freeHeightAbovePadsDp(windowInfo.heightDp, headerHeightDp, padsSideDp, bottomReserveDp, roofDp)
            if (freeHeightDp < minFxPanelHeightDp) {
                ScreenArrangement.PhonePortraitFullScreenFx
            } else {
                ScreenArrangement.PhonePortrait
            }
        }
    }


/** True when the FX panel opens as a full-screen overlay covering the instrument (small phone fallback). */
internal fun ScreenArrangement.usesFullScreenFxOverlay(): Boolean = this == ScreenArrangement.PhonePortraitFullScreenFx

/** Maximum square grid side allowed by [maxPadSide] and [padGap] for the pad grid. */
internal fun maxGridSide(
    maxPadSide: Dp,
    padGap: Dp,
    rows: Int = PadConfig.ROWS,
    columns: Int = PadConfig.COLUMNS,
): Dp = (maxPadSide + padGap) * maxOf(rows, columns)

private const val PHONE_LANDSCAPE_MAX_INSTRUMENT_SHARE = 0.55f
private const val LARGE_PORTRAIT_MAX_INSTRUMENT_SHARE = 0.55f
private const val EXPANDED_LANDSCAPE_MAX_INSTRUMENT_SHARE = 0.52f

/** The pads' grid margin in dp: the larger of the side margin and the system gesture inset. */
internal fun gridMarginDp(sideMarginDp: Float, gestureInsetDp: Float): Float = maxOf(sideMarginDp, gestureInsetDp)

// Tabletop's pads fit the lower half by the layout's weights: it has no single side, so it is never asked for one.
/** The pads' side in dp in [arrangement] with [instrumentScale] (Pro's share) applied: one side for the rule and the layout. */
@Suppress("LongParameterList") // Plain dp values the caller reads from the theme and the window: no Compose runtime here.
internal fun instrumentSide(
    arrangement: ScreenArrangement,
    safeWidthDp: Float,
    safeHeightDp: Float,
    sideMarginDp: Float,
    gestureInsetDp: Float,
    maxGridSideDp: Float,
    headerDp: Float,
    favouritesHeightDp: Float,
    touchTargetDp: Float,
    instrumentScale: Float,
): Float {
    val gridMargin = gridMarginDp(sideMarginDp, gestureInsetDp)
    val side =
        when (arrangement) {
            // Portrait: the pads keep the grid margin on both sides, stay within the height above the favourites row,
            // and never go under a touch target.
            ScreenArrangement.PhonePortrait, ScreenArrangement.PhonePortraitFullScreenFx ->
                (safeWidthDp - gridMargin * 2f)
                    .coerceAtMost(maxGridSideDp)
                    .coerceAtMost((safeHeightDp - headerDp - favouritesHeightDp).coerceAtLeast(touchTargetDp))
                    .coerceAtLeast(touchTargetDp)
            ScreenArrangement.PhoneLandscape ->
                safeHeightDp.coerceAtMost(safeWidthDp * PHONE_LANDSCAPE_MAX_INSTRUMENT_SHARE).coerceAtMost(maxGridSideDp)
            ScreenArrangement.LargePortrait ->
                (safeWidthDp - gridMargin * 2f)
                    .coerceAtMost(safeHeightDp * LARGE_PORTRAIT_MAX_INSTRUMENT_SHARE)
                    .coerceAtMost(maxGridSideDp)
            ScreenArrangement.ExpandedLandscape ->
                safeHeightDp.coerceAtMost(safeWidthDp * EXPANDED_LANDSCAPE_MAX_INSTRUMENT_SHARE).coerceAtMost(maxGridSideDp)
            ScreenArrangement.Tabletop -> error("Tabletop has no single pads side: its layout fits the pads to the lower half")
            is ScreenArrangement.Piano -> error("Piano has no pads side: its keys take the height pianoHeights leaves")
        }
    return side * instrumentScale
}

// The Christmas roof ([roofDp], 0 in Studio) lowers the view area only: it is no input of instrumentSide, so the pads keep their side.
/** The height in dp left above the pads for the view area: the safe height less header, pads, favourites row and roof. */
internal fun freeHeightAbovePadsDp(
    safeHeightDp: Float,
    headerDp: Float,
    padsSideDp: Float,
    favouritesHeightDp: Float,
    roofDp: Float,
): Float = safeHeightDp - headerDp - padsSideDp - favouritesHeightDp - roofDp
