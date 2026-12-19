package com.dpcraft.zenezing.ui.app

import com.dpcraft.zenezing.ui.instrument.PAD_LAYOUT_CAPTION_MIN_WIDTH_DP
import com.dpcraft.zenezing.ui.instrument.padLayoutCaptionShown
import com.dpcraft.zenezing.ui.theme.WindowSizeClassBucket
import com.dpcraft.zenezing.ui.theme.themeValuesFor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@Suppress("FunctionName")
class WindowLayoutTests {
    private val compactTheme = themeValuesFor(WindowSizeClassBucket.Compact)
    private val headerDp = compactTheme.sizes.controlRowWithCaption.value
    private val sideMarginDp = compactTheme.sizes.sideMargin.value
    private val minFxDp = compactTheme.sizes.minFxPanelHeight.value

    // The app's reserve with a pinned Sound: the favourites row under the pads.
    private val bottomDp = compactTheme.sizes.favouritesRow.value

    private fun arrangement(metrics: AdaptiveWindowMetrics): ScreenArrangement =
        arrangementFor(
            windowInfo = metrics,
            headerHeightDp = headerDp,
            sideMarginDp = sideMarginDp,
            minFxPanelHeightDp = minFxDp,
            bottomReserveDp = bottomDp,
        )

    @Test
    fun Arrangement_PhonePortraitTallUsesInlineFxPanel() {
        // Pixel 7 portrait safe area (~411 x 866 dp): instrument 379 dp, free height 866 - 64 - 379 - 108 = 315 dp >= 200 dp.
        val result =
            arrangement(
                AdaptiveWindowMetrics(
                    widthBucket = WindowSizeClassBucket.Compact,
                    compactHeight = false,
                    widthDp = 411f,
                    heightDp = 866f,
                    isTabletop = false,
                ),
            )
        assertEquals(ScreenArrangement.PhonePortrait, result)
        assertFalse(result.usesFullScreenFxOverlay())
    }

    @Test
    fun Arrangement_SmallPhonePortraitUsesFullScreenFxFallback() {
        // 360 x 568 dp safe area (small 16:9 phone): instrument 328 dp, free height 176 dp < 200 dp.
        val result =
            arrangement(
                AdaptiveWindowMetrics(
                    widthBucket = WindowSizeClassBucket.Compact,
                    compactHeight = false,
                    widthDp = 360f,
                    heightDp = 568f,
                    isTabletop = false,
                ),
            )
        assertEquals(ScreenArrangement.PhonePortraitFullScreenFx, result)
        assertTrue(result.usesFullScreenFxOverlay())
    }

    @Test
    fun Arrangement_PhonePortraitAtExactMinimumUsesInline() {
        // 360 dp wide -> instrument 328 dp; header 64 dp + instrument 328 dp + minFx 200 dp + reserve 64 dp (favourites row) = 656 dp.
        val atMin =
            arrangement(
                AdaptiveWindowMetrics(
                    widthBucket = WindowSizeClassBucket.Compact,
                    compactHeight = false,
                    widthDp = 360f,
                    heightDp = 656f,
                    isTabletop = false,
                ),
            )
        val belowMin =
            arrangement(
                AdaptiveWindowMetrics(
                    widthBucket = WindowSizeClassBucket.Compact,
                    compactHeight = false,
                    widthDp = 360f,
                    heightDp = 655.9f,
                    isTabletop = false,
                ),
            )
        assertEquals(ScreenArrangement.PhonePortrait, atMin)
        assertEquals(ScreenArrangement.PhonePortraitFullScreenFx, belowMin)
    }

    @Test
    fun Arrangement_PhoneLandscapeUsesCompactHeightSideColumn() {
        val result =
            arrangement(
                AdaptiveWindowMetrics(
                    widthBucket = WindowSizeClassBucket.Expanded,
                    compactHeight = true,
                    widthDp = 866f,
                    heightDp = 387f,
                    isTabletop = false,
                ),
            )
        assertEquals(ScreenArrangement.PhoneLandscape, result)
    }

    @Test
    fun Arrangement_MediumPortraitUsesLargePortrait() {
        val result =
            arrangement(
                AdaptiveWindowMetrics(
                    widthBucket = WindowSizeClassBucket.Medium,
                    compactHeight = false,
                    widthDp = 700f,
                    heightDp = 960f,
                    isTabletop = false,
                ),
            )
        assertEquals(ScreenArrangement.LargePortrait, result)
    }

    @Test
    fun Arrangement_ExpandedPortraitUsesLargePortrait() {
        val result =
            arrangement(
                AdaptiveWindowMetrics(
                    widthBucket = WindowSizeClassBucket.Expanded,
                    compactHeight = false,
                    widthDp = 840f,
                    heightDp = 1280f,
                    isTabletop = false,
                ),
            )
        assertEquals(ScreenArrangement.LargePortrait, result)
    }

    @Test
    fun Arrangement_ExpandedLandscapeUsesTwoPaneSideBySide() {
        val result =
            arrangement(
                AdaptiveWindowMetrics(
                    widthBucket = WindowSizeClassBucket.Expanded,
                    compactHeight = false,
                    widthDp = 1280f,
                    heightDp = 800f,
                    isTabletop = false,
                ),
            )
        assertEquals(ScreenArrangement.ExpandedLandscape, result)
    }

    @Test
    fun Arrangement_TabletopOverridesWidthAndHeight() {
        val result =
            arrangement(
                AdaptiveWindowMetrics(
                    widthBucket = WindowSizeClassBucket.Expanded,
                    compactHeight = false,
                    widthDp = 900f,
                    heightDp = 800f,
                    isTabletop = true,
                ),
            )
        assertEquals(ScreenArrangement.Tabletop, result)
    }

    @Test
    fun Arrangement_PhonePortraitAccountsForBottomReserve() {
        // 360 dp wide -> instrument 328 dp; header 64 + instrument 328 + minFx 200 + bottomReserve 64 (favourites row) = 656 dp.
        val bottomReserve = compactTheme.sizes.favouritesRow.value
        val atMin =
            arrangementFor(
                windowInfo = AdaptiveWindowMetrics(WindowSizeClassBucket.Compact, false, 360f, 656f, false),
                headerHeightDp = headerDp,
                sideMarginDp = sideMarginDp,
                minFxPanelHeightDp = minFxDp,
                bottomReserveDp = bottomReserve,
            )
        val belowMin =
            arrangementFor(
                windowInfo = AdaptiveWindowMetrics(WindowSizeClassBucket.Compact, false, 360f, 655.9f, false),
                headerHeightDp = headerDp,
                sideMarginDp = sideMarginDp,
                minFxPanelHeightDp = minFxDp,
                bottomReserveDp = bottomReserve,
            )
        assertEquals(ScreenArrangement.PhonePortrait, atMin)
        assertEquals(ScreenArrangement.PhonePortraitFullScreenFx, belowMin)
    }

    @Test
    fun PadLayoutCaption_HiddenOnPhonePortraitHeaders() {
        assertFalse(padLayoutCaptionShown(360f))
        assertFalse(padLayoutCaptionShown(411f))
    }

    @Test
    fun PadLayoutCaption_ShownFromTheMinimumWidth() {
        assertTrue(padLayoutCaptionShown(PAD_LAYOUT_CAPTION_MIN_WIDTH_DP))
        assertFalse(padLayoutCaptionShown(PAD_LAYOUT_CAPTION_MIN_WIDTH_DP - 0.1f))
    }

    @Test
    fun MaxGridSide_MatchesThreePadCells() {
        val expanded = themeValuesFor(WindowSizeClassBucket.Expanded)
        assertEquals(
            (expanded.pad.maxPadSide + expanded.pad.gap) * 3,
            maxGridSide(expanded.pad.maxPadSide, expanded.pad.gap),
        )
    }
}
