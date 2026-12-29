package com.pdcraft.zenezing.ui.instrument

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import com.pdcraft.zenezing.domain.festive.FestiveRules
import com.pdcraft.zenezing.domain.settings.AnimationRate
import com.pdcraft.zenezing.domain.time.millisToNanos
import com.pdcraft.zenezing.ui.resources.Res
import com.pdcraft.zenezing.ui.resources.celebration_banner_ho
import com.pdcraft.zenezing.ui.resources.celebration_banner_jingle
import com.pdcraft.zenezing.ui.resources.celebration_banner_merry
import com.pdcraft.zenezing.ui.resources.celebration_banner_snow
import com.pdcraft.zenezing.ui.theme.StageLook
import kotlin.math.ceil
import org.jetbrains.compose.resources.stringResource

private const val RIDE_DONE = 1f

// The sleigh's ride: its progress (0..1) at each grid step from its first, over FestiveRules.SLEIGH_RIDE_MS.
private suspend fun rideSleigh(progress: MutableFloatState, pace: State<GridPace>) {
    val rideNs = millisToNanos(FestiveRules.SLEIGH_RIDE_MS.toLong())
    val startNs = nextGridStep(NO_FRAME, pace.value)
    var nowNs = startNs
    progress.floatValue = 0f
    while (progress.floatValue < RIDE_DONE) {
        nowNs = nextGridStep(nowNs, pace.value)
        progress.floatValue = FestiveRules.sleighProgress((nowNs - startNs).toFloat() / rideNs)
    }
}

// The banner's lines, in FestiveRules.bannerLine order.
@Composable
private fun bannerTexts(): Array<String> =
    arrayOf(
        stringResource(Res.string.celebration_banner_merry),
        stringResource(Res.string.celebration_banner_ho),
        stringResource(Res.string.celebration_banner_snow),
        stringResource(Res.string.celebration_banner_jingle),
    )

/**
 * The festive stage's sleigh in [look]: its ride with its banner at each new [celebration], on the Stage view's area. It steps on the
 * animation grid at [animationRate].
 */
// Takes no touch. Frames run only while the sleigh rides; it draws in its own graphics layer, so a ride's step re-records only the sleigh.
// One input each (look, celebration): a holder would group unrelated ones.
@Composable
internal fun FestiveStage(
    look: StageLook,
    celebration: Int,
    modifier: Modifier = Modifier,
    animationRate: AnimationRate = AnimationRate.DEFAULT,
) {
    val density = LocalDensity.current
    val flakePx = with(density) { look.flakeSize.toPx() }
    val trailSizePx = with(density) { look.trailSize.toPx() }
    val sleighWidthPx = with(density) { look.sleighWidth.toPx() }
    val sleigh = remember(look, sleighWidthPx, density) { sleighImage(ceil(sleighWidthPx).toInt(), look, density) }
    // Internal state: the sleigh's ride, and the celebration last ridden (the one showing at first composition counts as ridden, so a
    // rotation starts no ride).
    val currentPace = rememberGridPace(animationRate)
    val ride = remember { mutableFloatStateOf(RIDE_DONE) }
    val ridden = remember { IntArray(1).also { it[0] = celebration } }
    LaunchedEffect(celebration) {
        if (celebration <= ridden[0]) return@LaunchedEffect
        ridden[0] = celebration
        rideSleigh(ride, currentPace)
    }
    // The banner's text is laid out and its ribbon drawn once per celebration, here in composition, never in a frame.
    val textMeasurer = rememberTextMeasurer()
    val bannerText = bannerTexts()[FestiveRules.bannerLine(celebration)]
    val banner =
        remember(bannerText, look, density, textMeasurer) {
            bannerImage(textMeasurer.measure(bannerText, look.bannerTextStyle), look, density)
        }
    Spacer(
        modifier
            .fillMaxSize()
            .graphicsLayer()
            .drawBehind {
                val progress = ride.floatValue
                if (progress < RIDE_DONE) {
                    // Over the mound: the runner a largest flake above its top.
                    val bottomPx = size.height - snowMoundPx(flakePx) - flakePx * FestiveRules.FLAKE_SIZE_MAX
                    drawSleigh(sleigh, banner, look, progress, bottomPx, trailSizePx)
                }
            },
    )
}
