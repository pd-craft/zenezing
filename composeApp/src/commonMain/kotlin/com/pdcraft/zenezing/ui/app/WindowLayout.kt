package com.pdcraft.zenezing.ui.app

import androidx.compose.material3.adaptive.WindowAdaptiveInfo
import androidx.compose.ui.unit.Dp
import androidx.window.core.layout.WindowSizeClass
import com.pdcraft.zenezing.domain.touch.PadConfig
import com.pdcraft.zenezing.ui.theme.WindowSizeClassBucket

/** Screen arrangement picked by [arrangementFor] from the adaptive window metrics and safe-area size. */
enum class ScreenArrangement {
    /** Phone portrait: header · inline FX panel (when open) · bottom-anchored instrument square. */
    PhonePortrait,

    /** Small phone portrait (free height below theme minimum): FX panel opens full screen with Done. */
    PhonePortraitFullScreenFx,

    /** Phone landscape (compact height): instrument square on one side · header + FX panel in side column. */
    PhoneLandscape,

    /** Tablet / unfolded portrait (medium or expanded width): merged header · FX pane top · capped instrument square bottom. */
    LargePortrait,

    /** Tablet landscape (expanded width, width >= height): merged header · FX pane + capped instrument square side by side. */
    ExpandedLandscape,

    /** Foldable half-opened tabletop: header + FX pane in upper half · instrument square in lower half. */
    Tabletop,
}

/** Pure window metrics used by [arrangementFor] so unit tests cover every device class without Compose runtime. */
data class AdaptiveWindowMetrics(
    val widthBucket: WindowSizeClassBucket,
    val compactHeight: Boolean,
    val widthDp: Float,
    val heightDp: Float,
    val isTabletop: Boolean,
)

/** Maps Material 3 adaptive [windowSizeClass] to the app's width bucket (600 / 840 dp breakpoints). */
fun windowSizeClassBucket(windowSizeClass: WindowSizeClass): WindowSizeClassBucket =
    when {
        windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND) -> WindowSizeClassBucket.Expanded
        windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND) -> WindowSizeClassBucket.Medium
        else -> WindowSizeClassBucket.Compact
    }

/** Extracts [AdaptiveWindowMetrics] from [windowInfo] and the measured safe-area size ([safeWidthDp] × [safeHeightDp]). */
fun adaptiveWindowMetrics(windowInfo: WindowAdaptiveInfo, safeWidthDp: Float, safeHeightDp: Float): AdaptiveWindowMetrics =
    AdaptiveWindowMetrics(
        widthBucket = windowSizeClassBucket(windowInfo.windowSizeClass),
        compactHeight = !windowInfo.windowSizeClass.isHeightAtLeastBreakpoint(WindowSizeClass.HEIGHT_DP_MEDIUM_LOWER_BOUND),
        widthDp = safeWidthDp,
        heightDp = safeHeightDp,
        isTabletop = windowInfo.windowPosture.isTabletop,
    )

/**
 * Chooses the screen arrangement for [windowInfo] given the header height, horizontal side margin, minimum inline FX panel height,
 * and the favourites row's bottom reserve (all in dp). Pure function: tabletop wins first, then compact height (phone landscape),
 * then tablet/unfolded layouts, then phone portrait with full-screen FX fallback when free height above the instrument square is
 * below [minFxPanelHeightDp].
 */
fun arrangementFor(
    windowInfo: AdaptiveWindowMetrics,
    headerHeightDp: Float,
    sideMarginDp: Float,
    minFxPanelHeightDp: Float,
    bottomReserveDp: Float = 0f,
): ScreenArrangement =
    when {
        windowInfo.isTabletop -> ScreenArrangement.Tabletop
        windowInfo.compactHeight -> ScreenArrangement.PhoneLandscape
        windowInfo.widthBucket == WindowSizeClassBucket.Expanded && windowInfo.widthDp >= windowInfo.heightDp ->
            ScreenArrangement.ExpandedLandscape
        windowInfo.widthBucket != WindowSizeClassBucket.Compact -> ScreenArrangement.LargePortrait
        else -> {
            val instrumentSideDp = (windowInfo.widthDp - 2f * sideMarginDp).coerceAtLeast(0f)
            val freeHeightDp = windowInfo.heightDp - headerHeightDp - instrumentSideDp - bottomReserveDp
            if (freeHeightDp < minFxPanelHeightDp) {
                ScreenArrangement.PhonePortraitFullScreenFx
            } else {
                ScreenArrangement.PhonePortrait
            }
        }
    }


/** True when the FX panel opens as a full-screen overlay covering the instrument (small phone fallback). */
fun ScreenArrangement.usesFullScreenFxOverlay(): Boolean = this == ScreenArrangement.PhonePortraitFullScreenFx

/** Maximum square grid side allowed by [maxPadSide] and [padGap] for the pad grid. */
fun maxGridSide(
    maxPadSide: Dp,
    padGap: Dp,
    rows: Int = PadConfig.ROWS,
    columns: Int = PadConfig.COLUMNS,
): Dp = (maxPadSide + padGap) * maxOf(rows, columns)
