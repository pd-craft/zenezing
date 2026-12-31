package com.pdcraft.zenezing.ui.instrument

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.pdcraft.zenezing.domain.gesture.GestureMath
import com.pdcraft.zenezing.domain.gesture.GestureSpan
import com.pdcraft.zenezing.domain.gesture.SlideEffect
import com.pdcraft.zenezing.domain.settings.AnimationRate
import com.pdcraft.zenezing.ui.theme.AppColors
import com.pdcraft.zenezing.ui.theme.AppPadGeometry
import com.pdcraft.zenezing.ui.theme.AppTheme
import kotlinx.coroutines.flow.first

// Magic trail dots at once: a slide of 300 dp per second spawns some 40 in their 2.1 s at the default theme's
// spacing; a full ring drops the oldest.
private const val MAGIC_TRAIL_DOTS = 40

// The magic trail's fixed seed: the same drift every run, so screen recordings compare.
private const val MAGIC_TRAIL_SEED = 1225

/** What a slide shows over a touch canvas: the drawn gesture (the live one copied on the animation grid's steps) and the magic trail. */
// main thread only
internal class SlideOverlay {
    /** The magic trail's dots; the touch path writes the driving finger's place into it. */
    val trail = MagicTrail(MAGIC_TRAIL_DOTS, MAGIC_TRAIL_SEED)

    /** The grid step the trail's dots are drawn at. */
    var trailFrameNs by mutableLongStateOf(NO_FRAME)
        private set

    /** The gesture the crosshair is drawn for, null while none is live. */
    var shownGesture by mutableStateOf<GestureView?>(null)
        private set

    /** The live gesture copied on each grid step it changed by, and its end on the first step after it. */
    // A resting finger's view does not change: then no frames until it does.
    suspend fun showGesture(gesture: () -> GestureView?, pace: State<GridPace>) {
        var seenNs = NO_FRAME
        do {
            if (gesture() == shownGesture) {
                snapshotFlow { gesture() }.first { it != shownGesture }
                seenNs = NO_FRAME
            }
            seenNs = nextGridStep(seenNs, pace.value)
            val now = gesture()
            if (now != shownGesture) shownGesture = now
        } while (now != null)
    }

    /** The magic trail while a slide is live and until its last dot fades: dots along the finger's path on each grid step. */
    // While no dot shows and the finger rests, no frames: the loop waits for the finger's next move or the lift.
    suspend fun showTrail(gesture: () -> GestureView?, spacingPx: Float, pace: State<GridPace>) {
        var seenNs = NO_FRAME
        var showing = false
        do {
            seenNs = nextGridStep(seenNs, pace.value)
            val movesSeen = trail.moves
            val live = gesture() != null
            if (live) trail.step(seenNs, spacingPx) else trail.lift()
            val done = trail.isDone(seenNs)
            // One frame more clears the last faded dots; then no redraw while none shows (a resting finger, a burst over).
            if (!done || showing) trailFrameNs = seenNs
            showing = !done
            if (live && done) {
                snapshotFlow { trail.moves != movesSeen || gesture() == null }.first { it }
                seenNs = NO_FRAME
            }
        } while (live || !done)
    }
}

/** A canvas's slide overlay, run with [effect] while [gesture] is live, on the grid at [animationRate]; [drawSlideOverlay] draws it. */
@Composable
internal fun rememberSlideOverlay(effect: SlideEffect, gesture: () -> GestureView?, animationRate: AnimationRate): SlideOverlay {
    val pace = rememberGridPace(animationRate)
    // One for the canvas's life: the touch loop holds its trail and does not restart when the effect changes.
    val overlay = remember { SlideOverlay() }
    val trailSpacingPx = with(LocalDensity.current) { AppTheme.values.pad.trailSpacing.toPx() }
    LaunchedEffect(gesture, effect, trailSpacingPx) {
        snapshotFlow { gesture() != null }.collect { live ->
            if (live) {
                when (effect) {
                    // No frames at all while sliding.
                    SlideEffect.Off -> Unit
                    SlideEffect.Crosshair -> overlay.showGesture(gesture, pace)
                    SlideEffect.MagicTrail -> overlay.showTrail(gesture, trailSpacingPx, pace)
                }
            }
        }
    }
    return overlay
}

/** The look of [effect]'s overlay in px, its crosshair full at [span]; made in the draw cache, so a frame allocates nothing. */
internal class SlidePaint(density: Density, val effect: SlideEffect, span: GestureSpan, geometry: AppPadGeometry, colors: AppColors) {
    val fullTravel = with(density) { (GestureMath.ZONE_DP + span.spanDp).dp.toPx() }
    val lineWidth = with(density) { geometry.gestureLineWidth.toPx() }
    val crosshairAlpha = geometry.gestureCrosshairAlpha
    val travelWidth = with(density) { geometry.gestureTrailWidth.toPx() }
    val gestureColor = colors.padGesture
    val dotRadius = with(density) { geometry.trailDotRadius.toPx() }
    val dotReach = with(density) { geometry.trailReach.toPx() }
    val dotColors = colors.trailDots
}

/** What [overlay] shows now, in [paint]; reads its state in draw, so a step redraws only the calling layer. */
internal fun DrawScope.drawSlideOverlay(overlay: SlideOverlay, paint: SlidePaint) {
    when (paint.effect) {
        SlideEffect.Off -> Unit
        SlideEffect.Crosshair -> overlay.shownGesture?.let { drawGesture(it, paint) }
        SlideEffect.MagicTrail -> drawMagicTrail(overlay.trail, overlay.trailFrameNs, paint.dotRadius, paint.dotReach, paint.dotColors)
    }
}

// A thin crosshair over the full travel at the hit point and a trail to the lanes' point (the finger's travel, not its exact place).
private fun DrawScope.drawGesture(view: GestureView, paint: SlidePaint) {
    val hit = Offset(view.hitXDp.dp.toPx(), view.hitYDp.dp.toPx())
    val full = paint.fullTravel
    drawLine(paint.gestureColor, Offset(hit.x - full, hit.y), Offset(hit.x + full, hit.y), paint.lineWidth, alpha = paint.crosshairAlpha)
    drawLine(paint.gestureColor, Offset(hit.x, hit.y - full), Offset(hit.x, hit.y + full), paint.lineWidth, alpha = paint.crosshairAlpha)
    val travel = Offset(hit.x + view.x * full, hit.y - view.y * full)
    drawLine(paint.gestureColor, hit, travel, paint.travelWidth, cap = StrokeCap.Round)
}
