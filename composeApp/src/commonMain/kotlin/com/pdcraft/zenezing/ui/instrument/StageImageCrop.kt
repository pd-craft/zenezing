package com.pdcraft.zenezing.ui.instrument

import kotlin.math.max
import kotlin.math.roundToInt

/** The part of an image, in its pixels, that a Stage image shows: [left], [top], [width] × [height]. */
data class StageImageCrop(val left: Int, val top: Int, val width: Int, val height: Int)

/**
 * The part of an [imageWidthPx] × [imageHeightPx] image that fills a [viewWidthPx] × [viewHeightPx] Stage at one scale (owner
 * 2026-12-21): the image covers the view, its bottom on the view's bottom (the sky's top is cut first), centred across.
 */
fun stageImageCrop(imageWidthPx: Int, imageHeightPx: Int, viewWidthPx: Int, viewHeightPx: Int): StageImageCrop {
    val scale = max(viewWidthPx.toFloat() / imageWidthPx, viewHeightPx.toFloat() / imageHeightPx)
    val width = (viewWidthPx / scale).roundToInt().coerceIn(1, imageWidthPx)
    val height = (viewHeightPx / scale).roundToInt().coerceIn(1, imageHeightPx)
    return StageImageCrop(left = (imageWidthPx - width) / 2, top = imageHeightPx - height, width = width, height = height)
}

/** The largest power-of-two subsample of [crop] that still has at least the view's [viewWidthPx] × [viewHeightPx] pixels. */
fun stageImageSampleSize(crop: StageImageCrop, viewWidthPx: Int, viewHeightPx: Int): Int {
    var sample = 1
    while (crop.width / (sample * 2) >= viewWidthPx && crop.height / (sample * 2) >= viewHeightPx) sample *= 2
    return sample
}
