package com.pdcraft.zenezing.ui.instrument

import kotlin.test.Test
import kotlin.test.assertEquals

// The owner's images are 2519 × 1469 px (owner 2026-12-21).
private const val IMAGE_WIDTH_PX = 2519
private const val IMAGE_HEIGHT_PX = 1469

@Suppress("FunctionName")
class StageImageCropTests {
    // A portrait phone's Stage is taller than the image's shape: the whole height shows, the sides are cut evenly.
    @Test
    fun TallerView_KeepsTheWholeHeight_CutsBothSidesEvenly() {
        val crop = stageImageCrop(IMAGE_WIDTH_PX, IMAGE_HEIGHT_PX, viewWidthPx = 1080, viewHeightPx = 900)
        // 1080 × 1469 / 900 = 1762.7 px of the image's width at the view's scale.
        assertEquals(StageImageCrop(left = 378, top = 0, width = 1763, height = IMAGE_HEIGHT_PX), crop)
    }

    // A wide, low Stage (phone landscape): the whole width shows and the top is cut, so the image's bottom stays on the view's bottom.
    @Test
    fun WiderView_KeepsTheWholeWidth_CutsTheTopOnly() {
        val crop = stageImageCrop(IMAGE_WIDTH_PX, IMAGE_HEIGHT_PX, viewWidthPx = 2400, viewHeightPx = 600)
        // 600 × 2519 / 2400 = 629.75 px of the image's height.
        assertEquals(StageImageCrop(left = 0, top = IMAGE_HEIGHT_PX - 630, width = IMAGE_WIDTH_PX, height = 630), crop)
        assertEquals(IMAGE_HEIGHT_PX, crop.top + crop.height)
    }

    // The image's own shape shows whole; a view larger than the image (upscaled) still crops at one scale.
    @Test
    fun SameShape_ShowsTheWholeImage_AtAnySize() {
        val whole = StageImageCrop(left = 0, top = 0, width = IMAGE_WIDTH_PX, height = IMAGE_HEIGHT_PX)
        assertEquals(whole, stageImageCrop(IMAGE_WIDTH_PX, IMAGE_HEIGHT_PX, IMAGE_WIDTH_PX, IMAGE_HEIGHT_PX))
        assertEquals(whole, stageImageCrop(IMAGE_WIDTH_PX, IMAGE_HEIGHT_PX, IMAGE_WIDTH_PX * 2, IMAGE_HEIGHT_PX * 2))
        val tallUpscaled = stageImageCrop(IMAGE_WIDTH_PX, IMAGE_HEIGHT_PX, viewWidthPx = 3000, viewHeightPx = 3000)
        assertEquals(StageImageCrop(left = 525, top = 0, width = IMAGE_HEIGHT_PX, height = IMAGE_HEIGHT_PX), tallUpscaled)
    }

    // The decode subsample is the largest power of two that keeps at least the view's pixels: never below the view's size.
    @Test
    fun SampleSize_LargestPowerOfTwoKeepingTheViewsPixels() {
        val whole = StageImageCrop(left = 0, top = 0, width = IMAGE_WIDTH_PX, height = IMAGE_HEIGHT_PX)
        assertEquals(1, stageImageSampleSize(whole, viewWidthPx = 1300, viewHeightPx = 700))
        assertEquals(2, stageImageSampleSize(whole, viewWidthPx = 1259, viewHeightPx = 700))
        assertEquals(4, stageImageSampleSize(whole, viewWidthPx = 600, viewHeightPx = 300))
        val portrait = stageImageCrop(IMAGE_WIDTH_PX, IMAGE_HEIGHT_PX, viewWidthPx = 1080, viewHeightPx = 900)
        assertEquals(1, stageImageSampleSize(portrait, viewWidthPx = 1080, viewHeightPx = 900))
        val small = stageImageCrop(IMAGE_WIDTH_PX, IMAGE_HEIGHT_PX, viewWidthPx = 400, viewHeightPx = 300)
        assertEquals(4, stageImageSampleSize(small, viewWidthPx = 400, viewHeightPx = 300))
    }
}
