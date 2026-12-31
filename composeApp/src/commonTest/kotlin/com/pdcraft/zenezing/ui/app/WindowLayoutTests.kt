package com.pdcraft.zenezing.ui.app

import com.pdcraft.zenezing.domain.touch.PianoShown
import com.pdcraft.zenezing.services.state.api.ShownPiano
import com.pdcraft.zenezing.ui.instrument.PAD_LAYOUT_CAPTION_MIN_WIDTH_DP
import com.pdcraft.zenezing.ui.instrument.padLayoutCaptionShown
import com.pdcraft.zenezing.ui.theme.WindowSizeClassBucket
import com.pdcraft.zenezing.ui.theme.themeValuesFor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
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
private val ONE_ROW = ShownPiano.Keys(PianoShown.Wide, viewOpen = false)
private val TWO_ROWS = ShownPiano.Keys(PianoShown.TwoRows, viewOpen = false)

@Suppress("FunctionName")
class WindowLayoutTests {
    private val compactTheme = themeValuesFor(WindowSizeClassBucket.Compact)
    private val headerDp = compactTheme.sizes.controlRowWithCaption.value
    private val sideMarginDp = compactTheme.sizes.sideMargin.value
    private val minFxDp = compactTheme.sizes.minFxPanelHeight.value
    private val longestKeyDp = compactTheme.piano.longestKey.value

    // The app's reserve with a pinned Sound: the favourites row under the pads.
    private val bottomDp = compactTheme.sizes.favouritesRow.value

    @Suppress("LongParameterList") // One default per input a case varies.
    private fun arrangement(
        metrics: AdaptiveWindowMetrics,
        gestureInsetDp: Float = 0f,
        instrumentScale: Float = 1f,
        roofDp: Float = 0f,
        piano: ShownPiano = ShownPiano.None,
        bottomReserveDp: Float = bottomDp,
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
            piano = piano,
            longestKeyDp = longestKeyDp,
            bottomReserveDp = bottomReserveDp,
        )

    // The heights the arrangement carries in a tablet-wide window: its width and its class do not reach them.
    private fun heightsIn(windowHeightDp: Float, piano: ShownPiano.Keys, roofDp: Float = 0f, bottomReserveDp: Float = 0f): PianoHeights {
        val window = AdaptiveWindowMetrics(WindowSizeClassBucket.Expanded, false, 1280f, windowHeightDp, false)
        return assertIs<ScreenArrangement.Piano>(
            arrangement(window, roofDp = roofDp, piano = piano, bottomReserveDp = bottomReserveDp),
        ).heights
    }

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

    @Test
    fun Arrangement_PianoIsChosenWhateverTheWindow() {
        val pixelSeven = AdaptiveWindowMetrics(WindowSizeClassBucket.Medium, true, 814f, 383f, false)
        val tablet = AdaptiveWindowMetrics(WindowSizeClassBucket.Expanded, false, 1280f, 800f, false)
        val split = AdaptiveWindowMetrics(WindowSizeClassBucket.Compact, true, 400f, 383f, false)
        val tabletop = AdaptiveWindowMetrics(WindowSizeClassBucket.Medium, false, 600f, 800f, true)
        // Without the piano the Pixel 7 landscape is PhoneLandscape; with the piano every window is Piano.
        assertEquals(ScreenArrangement.PhoneLandscape, arrangement(pixelSeven))
        assertIs<ScreenArrangement.Piano>(arrangement(pixelSeven, piano = ONE_ROW))
        assertIs<ScreenArrangement.Piano>(arrangement(tablet, piano = ONE_ROW))
        assertIs<ScreenArrangement.Piano>(arrangement(split, piano = ONE_ROW))
        assertIs<ScreenArrangement.Piano>(arrangement(tabletop, piano = ONE_ROW))
    }

    @Test
    fun Arrangement_PianoRoofRaisesTheViewsFloor() {
        // 588 dp high: 588 - 64 strip = 524 dp free, the keys 320 dp, 204 dp left for the view: over the 200 dp floor in Studio.
        assertEquals(PianoHeights(viewDp = 204f, keysDp = 320f), heightsIn(588f, ONE_ROW))
        // The roof's 8.5 dp raise the floor to 208.5 dp: the same view is too low, and the keys take all.
        assertEquals(PianoHeights(viewDp = 0f, keysDp = 524f), heightsIn(588f, ONE_ROW, roofDp = CHRISTMAS_ROOF_DP))
        // 592.5 dp high leaves exactly those 208.5 dp: the view shows.
        assertEquals(PianoHeights(viewDp = 208.5f, keysDp = 320f), heightsIn(592.5f, ONE_ROW, roofDp = CHRISTMAS_ROOF_DP))
    }

    @Test
    fun Arrangement_PianoOwnFavouritesRowTakesFromTheFreeHeight() {
        // 800 dp high, the favourites in the strip: 736 dp free, the keys 320 dp, the view 416 dp.
        assertEquals(PianoHeights(viewDp = 416f, keysDp = 320f), heightsIn(800f, ONE_ROW))
        // Their own row takes 64 dp more: 672 dp free, the view 352 dp.
        assertEquals(PianoHeights(viewDp = 352f, keysDp = 320f), heightsIn(800f, ONE_ROW, bottomReserveDp = bottomDp))
        // A phone's split window, 383 dp high: 383 - 64 - 64 = 255 dp, all for the keys.
        assertEquals(PianoHeights(viewDp = 0f, keysDp = 255f), heightsIn(383f, ONE_ROW, bottomReserveDp = bottomDp))
    }

    @Test
    fun Arrangement_PianoTwoRowsTakeTwoKeyLengths() {
        // 1064 dp high: 1000 dp free. One row takes 320 dp, two rows 640 dp; the view gets the rest.
        assertEquals(PianoHeights(viewDp = 680f, keysDp = 320f), heightsIn(1064f, ONE_ROW))
        assertEquals(PianoHeights(viewDp = 360f, keysDp = 640f), heightsIn(1064f, TWO_ROWS))
    }

    @Test
    fun Arrangement_PianoOpenViewTakesHalf() {
        // Pixel 7 landscape: 383 - 64 = 319 dp free; Quick or Pro open: half each.
        val open = ShownPiano.Keys(PianoShown.Wide, viewOpen = true)
        assertEquals(PianoHeights(viewDp = 159.5f, keysDp = 159.5f), heightsIn(383f, open))
    }

    @Test
    fun PianoFreeHeight_LeavesTheStripAndAnOwnFavouritesRow() {
        // Pixel 7 landscape: 383 - 64 strip = 319 dp, the favourites in the strip.
        assertEquals(319f, pianoFreeHeightDp(383f, headerDp, 0f), DP_TOLERANCE)
        // A split window under 600 dp wide: the favourites row goes back under the keys: 383 - 64 - 64 = 255 dp.
        assertEquals(255f, pianoFreeHeightDp(383f, headerDp, bottomDp), DP_TOLERANCE)
        // A window lower than its strip has no room left, never a negative height.
        assertEquals(0f, pianoFreeHeightDp(40f, headerDp, 0f), DP_TOLERANCE)
    }

    @Test
    fun PianoHeights_PixelSevenKeysTakeAllWhenClosedAndHalfWhenOpen() {
        // 319 dp free, one row. Closed: the longest key (320 dp) is above 319 dp, so the keys take all and no view is left.
        val closed = pianoHeights(319f, rows = 1, viewOpen = false, maxKeyDp = longestKeyDp, minViewDp = minFxDp)
        assertEquals(319f, closed.keysDp, DP_TOLERANCE)
        assertEquals(0f, closed.viewDp, DP_TOLERANCE)
        // Quick or Pro open: half of 319 dp, 159.5 dp each for the keys and the view.
        val open = pianoHeights(319f, rows = 1, viewOpen = true, maxKeyDp = longestKeyDp, minViewDp = minFxDp)
        assertEquals(159.5f, open.keysDp, DP_TOLERANCE)
        assertEquals(159.5f, open.viewDp, DP_TOLERANCE)
    }

    @Test
    fun PianoHeights_TabletKeysStopAtTheLongestKeyAndTheViewTakesTheRest() {
        // Tablet: 800 - 64 = 736 dp free. Closed, one row: the keys stop at the longest key, 320 dp; the view takes 416 dp.
        val closed = pianoHeights(736f, rows = 1, viewOpen = false, maxKeyDp = longestKeyDp, minViewDp = minFxDp)
        assertEquals(longestKeyDp, closed.keysDp, DP_TOLERANCE)
        assertEquals(416f, closed.viewDp, DP_TOLERANCE)
        // Quick or Pro open: half of 736 dp, 368 dp, is over the longest key: the keys 320 dp, the view 416 dp.
        val open = pianoHeights(736f, rows = 1, viewOpen = true, maxKeyDp = longestKeyDp, minViewDp = minFxDp)
        assertEquals(longestKeyDp, open.keysDp, DP_TOLERANCE)
        assertEquals(416f, open.viewDp, DP_TOLERANCE)
    }

    @Test
    fun PianoHeights_TwoRowsKeepTheViewOnlyWhileItIsTall() {
        // Tall window, 1000 dp free: two rows of the longest key, 2 × 320 = 640 dp; the view takes the other 360 dp.
        val tall = pianoHeights(1000f, rows = 2, viewOpen = false, maxKeyDp = longestKeyDp, minViewDp = minFxDp)
        assertEquals(640f, tall.keysDp, DP_TOLERANCE)
        assertEquals(360f, tall.viewDp, DP_TOLERANCE)
        // Tablet, 736 dp free: the view would be 96 dp, under its 200 dp floor: the keys take all 736 dp and no view is shown.
        val tablet = pianoHeights(736f, rows = 2, viewOpen = false, maxKeyDp = longestKeyDp, minViewDp = minFxDp)
        assertEquals(736f, tablet.keysDp, DP_TOLERANCE)
        assertEquals(0f, tablet.viewDp, DP_TOLERANCE)
    }

    @Test
    fun PianoHeights_SplitWindowKeysUseTheirFreeHeight() {
        // Split window: 255 dp free with its own favourites row. Closed, one row: the keys take all, no view.
        val closed = pianoHeights(255f, rows = 1, viewOpen = false, maxKeyDp = longestKeyDp, minViewDp = minFxDp)
        assertEquals(255f, closed.keysDp, DP_TOLERANCE)
        assertEquals(0f, closed.viewDp, DP_TOLERANCE)
        // Quick or Pro open: half of 255 dp, 127.5 dp each for the keys and the view.
        val open = pianoHeights(255f, rows = 1, viewOpen = true, maxKeyDp = longestKeyDp, minViewDp = minFxDp)
        assertEquals(127.5f, open.keysDp, DP_TOLERANCE)
        assertEquals(127.5f, open.viewDp, DP_TOLERANCE)
    }

    @Test
    fun PianoHeights_NoFreeHeightGivesNoKeysAndNoView() {
        // Nothing to share, and no negative height reaches the keys.
        val none = pianoHeights(-10f, rows = 2, viewOpen = false, maxKeyDp = longestKeyDp, minViewDp = minFxDp)
        assertEquals(0f, none.keysDp, DP_TOLERANCE)
        assertEquals(0f, none.viewDp, DP_TOLERANCE)
    }
}
