package com.pdcraft.zenezing.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.DrawResult
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import com.pdcraft.zenezing.ui.theme.AppTheme

/**
 * Compact pill-ended filled-bar drag-only parameter slider: label left, fixed-width high-contrast formatted value + unit right.
 * Plain tap never jumps; vertical drag yields to parent scroll; horizontal drag past touch slop moves relative to drag start;
 * double tap within the theme's double-tap limits (`AppMotion`, `AppSizes`) calls [onReset] when provided. [livePositionProvider],
 * read at draw time, draws a thin marker at the sounding value while a slide moves the row (NaN: no marker; the bar keeps showing
 * the saved [position]). [steps] > 1: the drag stops at that many evenly spaced positions, both ends included. An optional [hint]
 * sits under the bar. The bar takes the theme's drag fill while dragged. The value line, where the fill ends, glows where the theme
 * gives a slider glow. Zero per-frame work.
 * [compact]: for bars side by side: caption-size text and the smallest side padding, so the longest label and value fit half a card;
 * no room of its own above and below, the caller spaces the lines.
 * A screen reader moves by [readerSteps] stops, the drag's own unless given; two stops stick (its step rounds back onto the same one).
 */
@Suppress("LongParameterList", "LongMethod") // Flat: no per-drag state holder; the drag and the semantics read the same providers.
@Composable
internal fun SliderRow(
    label: String,
    valueText: String,
    position: Float,
    onPositionChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    trackModifier: Modifier = Modifier,
    livePositionProvider: () -> Float = { Float.NaN },
    onReset: (() -> Unit)? = null,
    steps: Int = 0,
    readerSteps: Int = steps,
    hint: String? = null,
    compact: Boolean = false,
) {
    val theme = AppTheme.values
    val outerPadding =
        if (compact) {
            PaddingValues(horizontal = theme.spacing.labelGap)
        } else {
            PaddingValues(horizontal = theme.spacing.medium, vertical = theme.spacing.rowPadding)
        }
    val shape = RoundedCornerShape(theme.radii.pill)
    var dragging by remember { mutableStateOf(false) }
    val currentPosition by rememberUpdatedState(position)
    val currentOnChange by rememberUpdatedState(onPositionChange)
    val currentSteps by rememberUpdatedState(steps)
    val currentOnReset by rememberUpdatedState(onReset)
    val touchSlopPx = LocalViewConfiguration.current.touchSlop
    val maxDoubleTapDistPx = with(LocalDensity.current) { theme.sizes.doubleTapMaxDistance.toPx() }
    val maxDoubleTapMs = theme.motion.doubleTapMs.toLong()
    var trackWidthPx by remember { mutableFloatStateOf(0f) }
    var lastTap by remember { mutableStateOf<TapRecord?>(null) }

    Column(
        modifier.fillMaxWidth().padding(outerPadding),
        verticalArrangement = Arrangement.spacedBy(theme.spacing.labelGap),
    ) {
        Surface(
            shape = shape,
            color = if (dragging) theme.controls.sliderDragFill else theme.colors.control,
            border = theme.controls.border,
            modifier =
                trackModifier
                    .fillMaxWidth()
                    .height(theme.sizes.sliderBarHeight)
                    .onSizeChanged { trackWidthPx = it.width.toFloat() }
                    .semantics {
                        contentDescription = label
                        stateDescription = valueText
                        // Compose counts only the stops between the two ends; readerSteps counts the ends too.
                        progressBarRangeInfo = ProgressBarRangeInfo(position, 0f..1f, if (readerSteps > 1) readerSteps - 2 else 0)
                        setProgress { target ->
                            currentOnChange(steppedSliderPosition(target, currentSteps))
                            true
                        }
                    }
                    .dragOnlySliderInput(
                        touchSlopPx = touchSlopPx,
                        maxDoubleTapDistPx = maxDoubleTapDistPx,
                        maxDoubleTapMs = maxDoubleTapMs,
                        positionProvider = { currentPosition },
                        trackWidthProvider = { trackWidthPx },
                        onChange = { currentOnChange(steppedSliderPosition(it, currentSteps)) },
                        onDragging = { dragging = it },
                        onCompletedTap = { tap ->
                            val resetCallback = currentOnReset
                            if (resetCallback != null) {
                                val check = evaluateSliderTap(lastTap, tap, maxDoubleTapMs, maxDoubleTapDistPx)
                                lastTap = check.nextRecord
                                if (check.triggered) resetCallback()
                            }
                        },
                    ),
        ) {
            SliderBarContent(
                label = label,
                valueText = valueText,
                positionProvider = { currentPosition },
                livePositionProvider = livePositionProvider,
                compact = compact,
            )
        }
        if (hint != null) Text(hint, style = theme.text.hint)
    }
}

@Suppress("LongParameterList") // Private bar body: the two providers keep the drag and slide reads in draw.
@Composable
private fun SliderBarContent(
    label: String,
    valueText: String,
    positionProvider: () -> Float,
    livePositionProvider: () -> Float,
    compact: Boolean,
) {
    val theme = AppTheme.values
    val labelStyle = if (compact) theme.text.barLabel.copy(fontSize = theme.type.caption) else theme.text.barLabel
    val valueStyle = if (compact) theme.text.value.copy(fontSize = theme.type.caption) else theme.text.value
    val glow = theme.controls.sliderGlow
    val look = theme.controls.sliderLook
    // Remembered per look: the cached bar below is keyed on the skin, so it is rebuilt only when the look changes.
    val skin = remember(look) { sliderSkinFor(look) }
    val fillColor = theme.colors.sliderFill
    val liveColor = theme.colors.live
    val markerWidth = theme.sizes.sliderLiveMarkerWidth
    // A frost bar's flakes are this label's own pattern, so neighbouring sliders differ.
    val flakeSeed = label.hashCode()
    val currentLive by rememberUpdatedState(livePositionProvider)
    // Remembered: each drag step recomposes this bar (its value text changes), and a new block would rebuild the skin's layers. The
    // providers are read at draw time, so the block built first stays current.
    val drawBar: CacheDrawScope.() -> DrawResult =
        remember(skin, glow, fillColor, liveColor, markerWidth, flakeSeed) {
            {
                // Once per look and size, not per frame; the bar's Surface clips the glow to its pill, and the text draws over it.
                val glowPaint = glow?.let { lineGlowPaint(it) }
                val paint = with(skin) { prepare(flakeSeed) }
                onDrawBehind {
                    val lineX = valueLineX(size.width, positionProvider())
                    with(skin) { drawFill(paint, lineX, fillColor) }
                    if (glowPaint != null) drawLineGlow(lineX, glowPaint)
                    val livePosition = currentLive()
                    if (!livePosition.isNaN()) {
                        val markerWidthPx = markerWidth.toPx()
                        val x = (size.width - markerWidthPx) * livePosition.coerceIn(0f, 1f)
                        drawRect(color = liveColor, topLeft = Offset(x, 0f), size = Size(markerWidthPx, size.height))
                    }
                }
            }
        }
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .drawWithCache(drawBar)
                .padding(horizontal = if (compact) theme.spacing.labelGap else theme.spacing.medium),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) theme.spacing.labelGap else theme.spacing.small),
    ) {
        Text(
            text = label,
            style = labelStyle,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = valueText,
            style = valueStyle,
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.widthIn(min = theme.sizes.sliderValueWidth),
        )
    }
}

@Suppress("LongParameterList") // Internal pointerInput wrapper avoiding per-drag allocations.
private fun Modifier.dragOnlySliderInput(
    touchSlopPx: Float,
    maxDoubleTapDistPx: Float,
    maxDoubleTapMs: Long,
    positionProvider: () -> Float,
    trackWidthProvider: () -> Float,
    onChange: (Float) -> Unit,
    onDragging: (Boolean) -> Unit,
    onCompletedTap: (TapRecord) -> Unit,
): Modifier =
    pointerInput(touchSlopPx, maxDoubleTapDistPx, maxDoubleTapMs) {
        awaitPointerEventScope {
            while (true) {
                val down = awaitPointerEvent(PointerEventPass.Main)
                val first = down.changes.firstOrNull { it.pressed && !it.previousPressed } ?: continue
                val completedTap =
                    trackSingleSliderGesture(
                        first = first,
                        touchSlopPx = touchSlopPx,
                        positionProvider = positionProvider,
                        trackWidthProvider = trackWidthProvider,
                        onChange = onChange,
                        onDragging = onDragging,
                    )
                if (completedTap != null) onCompletedTap(completedTap)
            }
        }
    }

@Suppress("LongParameterList") // The gesture's start, slop, the two providers and the two callbacks.
private suspend fun AwaitPointerEventScope.trackSingleSliderGesture(
    first: PointerInputChange,
    touchSlopPx: Float,
    positionProvider: () -> Float,
    trackWidthProvider: () -> Float,
    onChange: (Float) -> Unit,
    onDragging: (Boolean) -> Unit,
): TapRecord? {
    val pointerId = first.id
    val downPos = first.position
    var axis = SliderDragAxis.Undecided
    var startPos = positionProvider()
    var dragOriginX = downPos.x
    var completedTap: TapRecord? = null
    var active = true

    try {
        while (active) {
            val event = awaitPointerEvent(PointerEventPass.Main)
            val change = event.changes.firstOrNull { it.id == pointerId }
            when {
                change == null || change.isConsumed -> active = false
                !change.pressed -> {
                    if (axis == SliderDragAxis.Undecided) {
                        completedTap = TapRecord(change.uptimeMillis, change.position.x, change.position.y)
                    }
                    active = false
                }
                axis == SliderDragAxis.Undecided -> {
                    axis = decideSliderDragAxis(change.position.x - downPos.x, change.position.y - downPos.y, touchSlopPx)
                    if (axis == SliderDragAxis.Horizontal) {
                        startPos = positionProvider()
                        dragOriginX = change.position.x
                        change.consume()
                        onDragging(true)
                    } else if (axis == SliderDragAxis.Vertical) {
                        active = false
                    }
                }
                axis == SliderDragAxis.Horizontal && change.positionChanged() -> {
                    change.consume()
                    onChange(draggedSliderPosition(startPos, change.position.x - dragOriginX, trackWidthProvider()))
                }
            }
        }
    } finally {
        // Also on cancel: the bar never stays pressed.
        if (axis == SliderDragAxis.Horizontal) onDragging(false)
    }
    return completedTap
}
