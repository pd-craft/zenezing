package com.pdcraft.zenezing.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.RangeSliderState
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import com.pdcraft.zenezing.ui.theme.AppTheme
import com.pdcraft.zenezing.ui.theme.SliderGlow
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The whole range a two-thumb slider at [start]..[end] sets: the upper end within [minUpperBound]..[maxBound], the lower within
 * [minBound]..the upper end less [minGap] ([minUpperBound] at least [minBound] + [minGap]).
 */
@Suppress("LongParameterList") // The thumbs' two values and the four bounds that hold them, all primitives.
fun coercedRange(start: Float, end: Float, minBound: Int, maxBound: Int, minUpperBound: Int, minGap: Int = 0): IntRange {
    val upper = end.roundToInt().coerceIn(minUpperBound, maxBound)
    return start.roundToInt().coerceIn(minBound, upper - minGap)..upper
}

/**
 * Two whole values on one bar: label and formatted value in the slider row's look, a hint, a Material 3 [RangeSlider] over
 * [minBound]..[maxBound] with the upper thumb floored at [minUpperBound] and the lower kept [minGap] below it, and end labels.
 * Releasing either thumb invokes [onReleasePreview] with the bound that was last moved. A screen reader hears the thumbs as
 * [startDescription] and [endDescription].
 * Each thumb (Material's value line) glows like [SliderRow]'s value line.
 */
@Suppress("LongParameterList", "LongMethod") // Flat texts and bounds avoid a holder allocation per recomposition.
@Composable
fun RangeSliderRow(
    label: String,
    hint: String,
    valueText: String,
    minBoundText: String,
    maxBoundText: String,
    startDescription: String,
    endDescription: String,
    minValue: Int,
    maxValue: Int,
    minBound: Int,
    maxBound: Int,
    minUpperBound: Int,
    onRangeChange: (min: Int, max: Int) -> Unit,
    onReleasePreview: (strength: Int) -> Unit,
    modifier: Modifier = Modifier,
    minGap: Int = 0,
) {
    val theme = AppTheme.values
    val spacing = theme.spacing
    var lastMovedMax by remember { mutableStateOf(true) }
    val rangeState =
        remember(minBound, maxBound) {
            RangeSliderState(
                startValue = minValue.toFloat(),
                endValue = maxValue.toFloat(),
                trackRange = minBound.toFloat()..maxBound.toFloat(),
            )
        }
    SideEffect { syncRangeState(rangeState, minValue.toFloat(), maxValue.toFloat()) }
    val bounds = minBound.toFloat()..maxBound.toFloat()
    // The whole values between the ends, as a screen reader steps them.
    val steps = maxBound - minBound - 1
    val glow = theme.controls.sliderGlow
    // Own sources so the glowing thumbs still narrow while pressed, as Material's default thumbs do with its sources.
    val startThumbSource = remember { MutableInteractionSource() }
    val endThumbSource = remember { MutableInteractionSource() }
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = spacing.medium, vertical = spacing.rowPadding),
        verticalArrangement = Arrangement.spacedBy(spacing.labelGap),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.small)) {
            Text(label, Modifier.weight(1f), style = theme.text.barLabel)
            Text(
                valueText,
                Modifier.widthIn(min = theme.sizes.sliderValueWidth),
                style = theme.text.readout,
                textAlign = TextAlign.End,
            )
        }
        Text(hint, style = theme.text.hint)
        // Clipped: a thumb's glow at either end stays on the slider.
        Box(Modifier.clipToBounds()) {
            RangeSlider(
                state = rangeState,
                onValueChange = { range ->
                    val next = coercedRange(range.start, range.endInclusive, minBound, maxBound, minUpperBound, minGap)
                    syncRangeState(rangeState, next.first.toFloat(), next.last.toFloat())
                    val deltaMin = abs(next.first - minValue)
                    val deltaMax = abs(next.last - maxValue)
                    if (deltaMax > deltaMin) lastMovedMax = true else if (deltaMin > deltaMax) lastMovedMax = false
                    if (next.first != minValue || next.last != maxValue) onRangeChange(next.first, next.last)
                },
                onValueChangeFinished = {
                    val preview = if (lastMovedMax) rangeState.endValue.roundToInt() else rangeState.startValue.roundToInt()
                    onReleasePreview(preview)
                },
                // Material's thumbs speak its own words in the phone's language; the two nodes below speak the app's.
                modifier = Modifier.fillMaxWidth().clearAndSetSemantics {},
                startThumbInteractionSource = startThumbSource,
                endThumbInteractionSource = endThumbSource,
                startThumb = { GlowingThumb(startThumbSource, glow) },
                endThumb = { GlowingThumb(endThumbSource, glow) },
            )
            Row(Modifier.matchParentSize()) {
                Box(
                    Modifier.weight(1f).fillMaxHeight().semantics {
                        contentDescription = startDescription
                        stateDescription = valueText
                        progressBarRangeInfo = ProgressBarRangeInfo(minValue.toFloat(), bounds, steps)
                        setProgress { target ->
                            val next = coercedRange(target, maxValue.toFloat(), minBound, maxBound, minUpperBound, minGap)
                            onRangeChange(next.first, next.last)
                            onReleasePreview(next.first)
                            true
                        }
                    },
                )
                Box(
                    Modifier.weight(1f).fillMaxHeight().semantics {
                        contentDescription = endDescription
                        stateDescription = valueText
                        progressBarRangeInfo = ProgressBarRangeInfo(maxValue.toFloat(), bounds, steps)
                        setProgress { target ->
                            val next = coercedRange(minValue.toFloat(), target, minBound, maxBound, minUpperBound, minGap)
                            onRangeChange(next.first, next.last)
                            onReleasePreview(next.last)
                            true
                        }
                    },
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.small)) {
            Text(minBoundText, Modifier.weight(1f), style = theme.text.hint)
            Text(maxBoundText, Modifier.weight(1f), style = theme.text.hint, textAlign = TextAlign.End)
        }
    }
}

// Material's default thumb with the value line glow behind it, centred on the thumb, where the theme gives one.
@Composable
private fun GlowingThumb(interactionSource: MutableInteractionSource, glow: SliderGlow?) {
    SliderDefaults.Thumb(
        interactionSource = interactionSource,
        modifier =
            if (glow == null) {
                Modifier
            } else {
                Modifier.drawWithCache {
                    val paint = lineGlowPaint(glow)
                    onDrawBehind { drawLineGlow(size.width / 2f, paint) }
                }
            },
    )
}

private fun syncRangeState(rangeState: RangeSliderState, start: Float, end: Float) {
    if (end >= rangeState.endValue) {
        rangeState.endValue = end
        rangeState.startValue = start
    } else {
        rangeState.startValue = start
        rangeState.endValue = end
    }
}
