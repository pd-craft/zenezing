package com.pdcraft.zenezing.ui.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.toSize
import com.pdcraft.zenezing.domain.demo.DemoLayout
import com.pdcraft.zenezing.domain.touch.PadLayoutMode
import com.pdcraft.zenezing.ui.instrument.padLayout
import com.pdcraft.zenezing.ui.theme.AppTheme

/**
 * The pad area's modifier that tells [onChange] where its 3 × 3 pads stand in the window, and null once they do not show ([mode] is
 * another layout, or the area is gone). Each call comes a composition after the pads took that place, so after the frame that drew them.
 */
@Composable
internal fun demoPadPlaces(mode: PadLayoutMode, onChange: (DemoLayout?) -> Unit): Modifier {
    var area by remember { mutableStateOf(Rect.Zero) }
    val currentOnChange by rememberUpdatedState(onChange)
    val geometry = AppTheme.values.pad
    val density = LocalDensity.current
    val gapPx = with(density) { geometry.gap.toPx() }
    val maxPadSidePx = with(density) { geometry.maxPadSide.toPx() }
    // Remembered: the caller recomposes on each step of a slide.
    val places =
        remember(mode, area, gapPx, maxPadSidePx, density) {
            if (mode != PadLayoutMode.Grid3x3 || area.isEmpty) null else demoLayout(area, gapPx, maxPadSidePx, density.density)
        }
    DisposableEffect(places) {
        currentOnChange(places)
        onDispose { currentOnChange(null) }
    }
    return Modifier.onGloballyPositioned { area = Rect(it.positionInWindow(), it.size.toSize()) }
}

/** The 3 × 3 pads of a pad area at [area] in the window, by the pad canvas's own [padLayout] (`PadCanvas.kt`, its layout remember). */
internal fun demoLayout(area: Rect, gapPx: Float, maxPadSidePx: Float, pxPerDp: Float): DemoLayout {
    val pads = padLayout(width = area.width, height = area.height, gap = gapPx, maxPadSide = maxPadSidePx)
    return DemoLayout(
        padLeftPx = List(pads.padCount) { area.left + pads.centreX(it) - pads.padWidth / 2f },
        padTopPx = List(pads.padCount) { area.top + pads.centreY(it) - pads.padHeight / 2f },
        padWidthPx = pads.padWidth,
        padHeightPx = pads.padHeight,
        pxPerDp = pxPerDp,
    )
}
