package com.pdcraft.zenezing.ui.fx

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.pdcraft.zenezing.domain.catalogue.ParameterRow
import com.pdcraft.zenezing.ui.components.RangeSliderRow
import com.pdcraft.zenezing.ui.markers.UiLog
import com.pdcraft.zenezing.ui.markers.rememberUiLineWriter
import com.pdcraft.zenezing.ui.markers.uiTarget
import com.pdcraft.zenezing.ui.resources.Res
import com.pdcraft.zenezing.ui.resources.fx_input_volume_hint
import com.pdcraft.zenezing.ui.resources.fx_input_volume_label
import com.pdcraft.zenezing.ui.resources.fx_input_volume_value
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/**
 * The Input card's Volume: the rows [minRow] (softest hit) and [maxRow] (hardest hit) as one two-thumb slider in whole dB over the
 * rows' range; a min above the max shows at the max, as it plays.
 */
@Suppress("LongParameterList") // Flat row values and callbacks from the card body.
@Composable
internal fun VolumeRangeRow(
    minRow: ParameterRow,
    maxRow: ParameterRow,
    minDb: Float,
    maxDb: Float,
    glyphs: NumberGlyphs,
    onRangeChange: (minDb: Int, maxDb: Int) -> Unit,
    shown: (String) -> String,
    uiLog: UiLog?,
) {
    val maxValue = maxDb.roundToInt()
    val minValue = minDb.roundToInt().coerceAtMost(maxValue)
    val minBound = minRow.min.roundToInt()
    val maxBound = maxRow.max.roundToInt()
    val minText = shownText(wholeDb(minValue, glyphs))
    val maxText = shownText(wholeDb(maxValue, glyphs))
    RangeSliderRow(
        label = shown(stringResource(Res.string.fx_input_volume_label)),
        hint = shown(stringResource(Res.string.fx_input_volume_hint)),
        valueText = shown(stringResource(Res.string.fx_input_volume_value, minText, maxText)),
        minBoundText = shown(shownText(wholeDb(minBound, glyphs))),
        maxBoundText = shown(shownText(wholeDb(maxBound, glyphs))),
        startDescription = keyedText(labelKey(minRow)),
        endDescription = keyedText(labelKey(maxRow)),
        minValue = minValue,
        maxValue = maxValue,
        minBound = minBound,
        maxBound = maxBound,
        minUpperBound = minBound,
        onRangeChange = onRangeChange,
        // No preview: a card change plays nothing by itself.
        onReleasePreview = {},
        modifier = Modifier.uiTarget(rememberUiLineWriter(uiLog), "slider.input.volume"),
    )
}
