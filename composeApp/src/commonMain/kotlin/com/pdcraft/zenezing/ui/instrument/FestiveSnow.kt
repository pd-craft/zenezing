package com.pdcraft.zenezing.ui.instrument

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.MutableLongState
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import com.pdcraft.zenezing.domain.festive.FestiveRules
import com.pdcraft.zenezing.domain.festive.SnowMode
import com.pdcraft.zenezing.domain.settings.AnimationRate
import com.pdcraft.zenezing.domain.time.nanosToMillis
import com.pdcraft.zenezing.ui.components.FlakeForm
import com.pdcraft.zenezing.ui.components.flakeImage
import com.pdcraft.zenezing.ui.theme.StageLook
import kotlinx.coroutines.delay
import kotlin.math.ceil

// The snowfall's fixed seed: the same flakes every run, so screen recordings compare.
private const val SNOW_SEED = 1225

// Slots for the living flakes: at most 12 count-driven ones fall at once (FestiveRules.flakeTarget), and each played hit adds one, each
// living at most 1.5 falls (about 22 s at the top speed on a 900 dp screen); a full field drops a new flake.
private const val SNOW_SLOTS = 96

/** A total of the played hits, read in draw and frame code: the session's (the garland) or since the last celebration (the snow). */
internal fun interface HitTotal {
    fun total(): Long
}

// Grid steps while the snow falls or fades, from the hit that started the run. Later hits show as a new total read here in frame code:
// an event per hit would recompose per hit, and these frames run anyway.
@Suppress("LongParameterList") // The run's inputs: the field, the two hit totals and the mode, the frame clock and opacity, the pace.
private suspend fun fall(
    field: SnowField,
    cycleHits: State<HitTotal>,
    hitTotal: State<HitTotal>,
    seenHits: MutableLongState,
    mode: State<SnowMode>,
    frameNs: MutableLongState,
    fallingAlpha: MutableFloatState,
    pace: State<GridPace>,
) {
    var nowNs = nextGridStep(NO_FRAME, pace.value)
    var lastHitNs = nowNs
    hitFlakes(field, nowNs, hitTotal.value, seenHits, cycleHits.value)
    fallingAlpha.floatValue = 1f
    while (fallingAlpha.floatValue > 0f) {
        nowNs = nextGridStep(nowNs, pace.value)
        if (hitFlakes(field, nowNs, hitTotal.value, seenHits, cycleHits.value) > 0L) lastHitNs = nowNs
        field.end(nowNs)
        val sinceHitNs = nowNs - lastHitNs
        if (mode.value.backgroundSnow && FestiveRules.isSnowing(sinceHitNs)) field.spawn(nowNs, cycleHits.value.total())
        fallingAlpha.floatValue = FestiveRules.snowAlpha(sinceHitNs)
        frameNs.longValue = nowNs
    }
}

// The hits played since the last step, from the session total: each is counted once, and none is lost between two runs, since the total
// seen is set at the layer's first composition and moves on at every step. One flake per new hit; returns the number of new hits.
internal fun hitFlakes(
    field: SnowField,
    nowNs: Long,
    hits: HitTotal,
    seenHits: MutableLongState,
    cycleHits: HitTotal,
): Long {
    val total = hits.total()
    val newHits = total - seenHits.longValue
    seenHits.longValue = total
    if (newHits > 0L) {
        val cycle = cycleHits.total()
        repeat(newHits.toInt()) { field.hit(nowNs, cycle) }
    }
    return newHits
}

// Landed snow only: the faded-out falling flakes go, then grid steps only while a flake fades out, none between.
private suspend fun lie(field: SnowField, frameNs: MutableLongState, pace: State<GridPace>) {
    if (field.isEmpty()) return
    var nowNs = lyingStep(field, frameNs, NO_FRAME, pace)
    field.dropFalling(nowNs)
    while (!field.isEmpty()) {
        val fadeNs = field.nextFadeNs()
        var seenNs = nowNs
        if (fadeNs > nowNs) {
            delay(nanosToMillis(fadeNs - nowNs) + 1)
            seenNs = NO_FRAME
        }
        nowNs = lyingStep(field, frameNs, seenNs, pace)
    }
}

// One grid step of the landed snow: the flakes whose life ended go, the rest redraw at its time.
private suspend fun lyingStep(field: SnowField, frameNs: MutableLongState, seenNs: Long, pace: State<GridPace>): Long {
    val nowNs = nextGridStep(seenNs, pace.value)
    field.end(nowNs)
    frameNs.longValue = nowNs
    return nowNs
}

/**
 * The falling snow in [look], over the area the host places it in (the whole window or the Stage scene): from its top in each [snowRun]
 * (a new number per run, 0 before the first), settling in a mound at its bottom, and ended by [onSnowEnd] once faded after the last hit;
 * thicker and faster with [cycleHits], the hits since the last celebration. Each new hit of [hitTotal], the session's, starts a flake,
 * and the background snow falls only in a [mode] that has it. Steps on the animation grid at [animationRate].
 */
// Takes no touch. Frames run only while snow falls or fades; it draws in its own graphics layer, so a snow step re-records only the snow,
// not the controls over it.
// One input each (look, snow run and its end event, hit counts, mode): a holder would group unrelated inputs. One method: the snow's loop
// and its draw share the remembered state.
@Suppress("LongParameterList")
@Composable
internal fun FestiveSnow(
    look: StageLook,
    snowRun: () -> Int,
    onSnowEnd: () -> Unit,
    cycleHits: HitTotal,
    hitTotal: HitTotal,
    mode: SnowMode,
    modifier: Modifier = Modifier,
    animationRate: AnimationRate = AnimationRate.DEFAULT,
) {
    val density = LocalDensity.current
    val flakePx = with(density) { look.flakeSize.toPx() }
    val flakes =
        remember(look, flakePx, density) {
            Array(FLAKE_FORMS) { form ->
                Array(FestiveRules.FLAKE_SIZES) { step ->
                    val side = ceil(flakePx * FestiveRules.flakeScale(step)).toInt().coerceAtLeast(1)
                    flakeImage(FlakeForm.entries[form], side, look.snowColor, density)
                }
            }
        }
    // Internal state: the flakes, the frame time they are drawn at, the falling snow's opacity (written per grid step only while it falls)
    // and the session's hits counted so far, set at the first composition: the hits played while the layer is not composed are not counted.
    val field = remember { SnowField(SNOW_SLOTS, SNOW_SEED) }
    val latestCycleHits = rememberUpdatedState(cycleHits)
    val latestHitTotal = rememberUpdatedState(hitTotal)
    val latestMode = rememberUpdatedState(mode)
    val latestSnowEnd = rememberUpdatedState(onSnowEnd)
    val latestSnowRun = rememberUpdatedState(snowRun)
    val frameNs = remember { mutableLongStateOf(0L) }
    val fallingAlpha = remember { mutableFloatStateOf(0f) }
    val seenHits = remember { mutableLongStateOf(hitTotal.total()) }
    val currentPace = rememberGridPace(animationRate)
    // A new run starts only after the last one ended (onSnowEnd), so a new key never cuts a fall short.
    val run = snowRun()
    // The run this layer has already run: a layer composed again after a finished run does not replay it.
    val ranRun = remember { IntArray(1).also { it[0] = run } }
    LaunchedEffect(run) {
        if (run > ranRun[0]) {
            ranRun[0] = run
            fall(field, latestCycleHits, latestHitTotal, seenHits, latestMode, frameNs, fallingAlpha, currentPace)
            latestSnowEnd.value()
        } else if (latestSnowRun.value() == ranRun[0]) {
            // A first launch with a run it did not play (the layer was left mid-run): its switch ends now (a no-op when off).
            latestSnowEnd.value()
        }
        lie(field, frameNs, currentPace)
    }
    Spacer(
        modifier
            .fillMaxSize()
            .onSizeChanged { field.resize(it.height.toFloat(), density.density, flakePx) }
            .graphicsLayer()
            .drawBehind {
                drawSnowField(field, frameNs.longValue, flakes, fallingAlpha = fallingAlpha.floatValue, baseAlpha = look.snowAlpha)
            },
    )
}
