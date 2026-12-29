package com.pdcraft.zenezing.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.pdcraft.zenezing.ui.theme.AppTheme

/**
 * Draws a right-edge vertical scrollbar in the theme's colours and sizes when [scrollState] has overflow (`maxValue > 0`). Its width is
 * reserved at the end, so apply it before `verticalScroll`. Reads scroll position only in the draw phase so scrolling triggers zero
 * recomposition.
 */
@Composable
@ReadOnlyComposable
internal fun Modifier.verticalScrollbar(scrollState: ScrollState): Modifier {
    val theme = AppTheme.values
    val thumbColor = theme.colors.scrollbarThumb
    val trackColor = theme.colors.scrollbarTrack
    val width = theme.sizes.scrollbarWidth
    val minThumbHeight = theme.sizes.scrollbarMinThumb
    return drawWithContent {
        drawContent()
        val maxScroll = scrollState.maxValue
        if (maxScroll <= 0 || size.height <= 0f) return@drawWithContent
        val barWidth = width.toPx()
        val radius = CornerRadius(barWidth / 2f, barWidth / 2f)
        val x = (size.width - barWidth).coerceAtLeast(0f)
        drawRoundRect(
            color = trackColor,
            topLeft = Offset(x, 0f),
            size = Size(barWidth, size.height),
            cornerRadius = radius,
        )
        val viewport = size.height
        val total = viewport + maxScroll.toFloat()
        val thumbHeight = (viewport * (viewport / total)).coerceIn(minThumbHeight.toPx().coerceAtMost(viewport), viewport)
        val fraction = (scrollState.value.toFloat() / maxScroll.toFloat()).coerceIn(0f, 1f)
        val thumbTop = fraction * (viewport - thumbHeight)
        drawRoundRect(
            color = thumbColor,
            topLeft = Offset(x, thumbTop),
            size = Size(barWidth, thumbHeight),
            cornerRadius = radius,
        )
    }.padding(end = width)
}
