package com.pdcraft.zenezing

import android.view.Window
import com.pdcraft.zenezing.domain.demo.DemoGrid
import com.pdcraft.zenezing.domain.demo.DemoLayout

/** The start of the pad canvas's diagnostic line (`UiMarkers.kt`). */
internal const val GRID_LINE_PREFIX = "ZENEZING ui: grid "

private val GRID_3X3 = Regex("""${GRID_LINE_PREFIX}x=(\S+) y=(\S+) w=(\S+) h=(\S+) side=(\S+) centres=((?:[^;]+;){8}[^;]+)""")

/** The 3 × 3 pads in [window]'s pixels, from the grid line's screen pixels; null for another layout, no line, or no size yet. */
internal fun demoGrid(line: String, window: Window): DemoGrid? =
    GRID_3X3.matchEntire(line)?.let { gridOf(it.groupValues.drop(1), window) }?.takeIf { it.widthPx > 0f }

private fun gridOf(fields: List<String>, window: Window): DemoGrid {
    val (left, top, widthPx, heightPx, sidePx) = fields.dropLast(1).map(String::toFloat)
    val centres = fields.last().split(';').map { it.split(':') }
    val origin = IntArray(2).also(window.decorView::getLocationOnScreen)
    val leftPx = left - origin[0]
    val topPx = top - origin[1]
    return DemoGrid(
        layout =
            DemoLayout(
                padLeftPx = centres.map { leftPx + it[0].toFloat() - sidePx / 2f },
                padTopPx = centres.map { topPx + it[1].toFloat() - sidePx / 2f },
                padWidthPx = sidePx,
                padHeightPx = sidePx,
                pxPerDp = window.decorView.resources.displayMetrics.density,
            ),
        leftPx = leftPx,
        topPx = topPx,
        widthPx = widthPx,
        heightPx = heightPx,
    )
}
