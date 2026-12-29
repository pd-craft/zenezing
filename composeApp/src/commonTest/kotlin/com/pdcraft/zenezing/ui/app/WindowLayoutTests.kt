package com.pdcraft.zenezing.ui.app

import com.pdcraft.zenezing.ui.instrument.PAD_LAYOUT_CAPTION_MIN_WIDTH_DP
import com.pdcraft.zenezing.ui.instrument.padLayoutCaptionShown
import com.pdcraft.zenezing.ui.theme.WindowSizeClassBucket
import com.pdcraft.zenezing.ui.theme.themeValuesFor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// Plain dp inputs of a Compact phone (AppTheme.kt sizes, maxPadSide 140 and gap 8); each expected value is worked out in its test.
private const val DP_TOLERANCE = 0.001f
private const val MARGIN_DP = 16f
private const val HEADER_DP = 64f
private const val FAVOURITES_DP = 64f
private const val TOUCH_TARGET_DP = 48f
private const val MAX_GRID_SIDE_DP = 444f // (140 + 8) * 3
private const val GESTURE_INSET_DP = 29.7f // Pixel 7, gesture navigation (AppScaffold.kt sideGestureInset)
private const val CHRISTMAS_ROOF_DP = 8.5f // roof gap 4 dp + icicle ledge 4.5 dp

@Suppress("FunctionName")
class WindowLayoutTests {
    private val compactTheme = themeValuesFor(WindowSizeClassBucket.Compact)
    private val headerDp = compactTheme.sizes.controlRowWithCaption.value
    private val sideMarginDp = compactTheme.sizes.sideMargin.value
    private val minFxDp = compactTheme.sizes.minFxPanelHeight.value

    // The app's reserve with a pinned Sound: the favourites row under the pads.
    private val bottomDp = compactTheme.sizes.favouritesRow.value

    private fun arrangement(
        metrics: AdaptiveWindowMetrics,
        gestureInsetDp: Float = 0f,
        instrumentScale: Float = 1f,
        roofDp: Float = 0f,
    ): ScreenArrangement =
        arrangementFor(
            windowInfo = metrics,
            headerHeightDp = headerDp,
            sideMarginDp = sideMarginDp,
            minFxPanelHeightDp = minFxDp,
            gestureInsetDp = gestureInsetDp,
            maxGridSideDp = MAX_GRID_SIDE_DP,
            touchTargetDp = TOUCH_TARGET_DP,
            instrumentScale = instrumentScale,
            roofDp = roofDp,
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
        val atMin = arrangement(AdaptiveWindowMetrics(WindowSizeClassBucket.Compact, false, 360f, 656f, false))
        val belowMin = arrangement(AdaptiveWindowMetrics(WindowSizeClassBucket.Compact, false, 360f, 655.9f, false))
        assertEquals(ScreenArrangement.PhonePortrait, atMin)
        assertEquals(ScreenArrangement.PhonePortraitFullScreenFx, belowMin)
    }

    @Test
    fun Arrangement_GestureInsetKeepsQuickInlineAbovePads() {
        // 360 dp wide, gesture navigation: pads 360 - 2 * 29.7 = 300.6 dp; free height 629 - 64 - 300.6 - 64 = 200.4 dp >= 200 dp.
        val inline =
            arrangement(
                AdaptiveWindowMetrics(WindowSizeClassBucket.Compact, false, 360f, 629f, false),
                gestureInsetDp = GESTURE_INSET_DP,
            )
        // 600 dp: free height 171.4 dp < 200 dp, the view covers the pads.
        val tooLow =
            arrangement(
                AdaptiveWindowMetrics(WindowSizeClassBucket.Compact, false, 360f, 600f, false),
                gestureInsetDp = GESTURE_INSET_DP,
            )
        assertEquals(ScreenArrangement.PhonePortrait, inline)
        assertEquals(ScreenArrangement.PhonePortraitFullScreenFx, tooLow)
    }

    @Test
    fun Arrangement_ChristmasRoofTakesRoomAbovePads() {
        // The same 360 x 629 dp window: free height 200.4 dp less the roof's 8.5 dp = 191.9 dp < 200 dp.
        val result =
            arrangement(
                AdaptiveWindowMetrics(WindowSizeClassBucket.Compact, false, 360f, 629f, false),
                gestureInsetDp = GESTURE_INSET_DP,
                roofDp = CHRISTMAS_ROOF_DP,
            )
        assertEquals(ScreenArrangement.PhonePortraitFullScreenFx, result)
    }

    @Test
    fun Arrangement_ProScaleLeavesInlineFxWhereQuickNeedsFullScreen() {
        // 360 x 580 dp with gesture navigation: Quick's free height 580 - 64 - 300.6 - 64 = 151.4 dp < 200 dp; Pro's pads
        // 300.6 * 0.8 = 240.48 dp leave 211.52 dp >= 200 dp.
        val window = AdaptiveWindowMetrics(WindowSizeClassBucket.Compact, false, 360f, 580f, false)
        val quick = arrangement(window, gestureInsetDp = GESTURE_INSET_DP)
        val pro = arrangement(window, gestureInsetDp = GESTURE_INSET_DP, instrumentScale = PRO_INSTRUMENT_SCALE)
        assertEquals(ScreenArrangement.PhonePortraitFullScreenFx, quick)
        assertEquals(ScreenArrangement.PhonePortrait, pro)
    }

    @Test
    fun Arrangement_TabletopWithPhoneWidthPassesTheRuleWithoutAnError() {
        // A half-opened window of phone width: the rule answers Tabletop before it asks for a pads side, which Tabletop has none of.
        val result =
            arrangement(
                AdaptiveWindowMetrics(WindowSizeClassBucket.Compact, false, 360f, 800f, true),
                gestureInsetDp = GESTURE_INSET_DP,
                instrumentScale = PRO_INSTRUMENT_SCALE,
            )
        assertEquals(ScreenArrangement.Tabletop, result)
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

    private fun sideOf(
        arrangement: ScreenArrangement,
        widthDp: Float,
        heightDp: Float,
        gestureInsetDp: Float = 0f,
        instrumentScale: Float = 1f,
    ): Float =
        instrumentSide(
            arrangement = arrangement,
            safeWidthDp = widthDp,
            safeHeightDp = heightDp,
            sideMarginDp = MARGIN_DP,
            gestureInsetDp = gestureInsetDp,
            maxGridSideDp = MAX_GRID_SIDE_DP,
            headerDp = HEADER_DP,
            favouritesHeightDp = FAVOURITES_DP,
            touchTargetDp = TOUCH_TARGET_DP,
            instrumentScale = instrumentScale,
        )

    @Test
    fun InstrumentSide_PlainPortraitIsTheWidthLessTheSideMargins() {
        // 360 - 2 * 16 = 328 dp; the grid cap 444 dp and the height 640 - 64 - 64 = 512 dp do not bind.
        assertEquals(328f, sideOf(ScreenArrangement.PhonePortrait, 360f, 640f), DP_TOLERANCE)
    }

    @Test
    fun InstrumentSide_GestureInsetLargerThanTheSideMarginNarrowsThePads() {
        // Inset 29.7 dp > margin 16 dp: 360 - 2 * 29.7 = 300.6 dp. An inset of 8 dp is below the margin: 328 dp.
        assertEquals(300.6f, sideOf(ScreenArrangement.PhonePortrait, 360f, 640f, gestureInsetDp = GESTURE_INSET_DP), DP_TOLERANCE)
        assertEquals(328f, sideOf(ScreenArrangement.PhonePortrait, 360f, 640f, gestureInsetDp = 8f), DP_TOLERANCE)
    }

    @Test
    fun InstrumentSide_PortraitCapsAtTheGridAndTheHeight() {
        // Grid cap: 444 dp binds over 800 - 32 = 768 dp.
        assertEquals(444f, sideOf(ScreenArrangement.PhonePortrait, 800f, 1000f), DP_TOLERANCE)
        // Height: 200 - 64 - 64 = 72 dp; below 150 dp high the pads stop at the touch target, 48 dp (150 - 128 = 22 dp).
        assertEquals(72f, sideOf(ScreenArrangement.PhonePortrait, 360f, 200f), DP_TOLERANCE)
        assertEquals(48f, sideOf(ScreenArrangement.PhonePortrait, 360f, 150f), DP_TOLERANCE)
    }

    @Test
    fun InstrumentSide_ProScalesThePadsSide() {
        // Pro: 300.6 dp (360 wide, gesture inset 29.7 dp) times 0.8 = 240.48 dp.
        assertEquals(
            240.48f,
            sideOf(ScreenArrangement.PhonePortrait, 360f, 640f, gestureInsetDp = GESTURE_INSET_DP, instrumentScale = PRO_INSTRUMENT_SCALE),
            DP_TOLERANCE,
        )
    }

    @Test
    fun InstrumentSide_OtherArrangementsKeepTheirShares() {
        // Phone landscape: 600 * 0.55 = 330 dp, under the height 900 dp and the cap 444 dp.
        assertEquals(330f, sideOf(ScreenArrangement.PhoneLandscape, 600f, 900f), DP_TOLERANCE)
        // Large portrait: 500 - 32 = 468 dp, 700 * 0.55 = 385 dp binds.
        assertEquals(385f, sideOf(ScreenArrangement.LargePortrait, 500f, 700f), DP_TOLERANCE)
        // Expanded landscape: 700 * 0.52 = 364 dp binds under the height 800 dp and the cap 444 dp.
        assertEquals(364f, sideOf(ScreenArrangement.ExpandedLandscape, 700f, 800f), DP_TOLERANCE)
    }

    @Test
    fun FreeHeightAbovePads_ChristmasRoofLowersTheViewAreaNotThePads() {
        // 629 - 64 header - 300.6 dp pads - 64 favourites row = 200.4 dp; the roof takes 8.5 dp more: 191.9 dp.
        assertEquals(200.4f, freeHeightAbovePadsDp(629f, HEADER_DP, 300.6f, FAVOURITES_DP, roofDp = 0f), DP_TOLERANCE)
        assertEquals(191.9f, freeHeightAbovePadsDp(629f, HEADER_DP, 300.6f, FAVOURITES_DP, CHRISTMAS_ROOF_DP), DP_TOLERANCE)
        // The same window with the roof: the pads are still 300.6 dp (the roof is no input of the side).
        assertEquals(300.6f, sideOf(ScreenArrangement.PhonePortrait, 360f, 629f, gestureInsetDp = GESTURE_INSET_DP), DP_TOLERANCE)
    }
}
