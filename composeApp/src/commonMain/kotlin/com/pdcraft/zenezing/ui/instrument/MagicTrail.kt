package com.pdcraft.zenezing.ui.instrument

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.pdcraft.zenezing.domain.festive.FestiveRules
import com.pdcraft.zenezing.domain.time.millisToNanos
import kotlin.math.min
import kotlin.math.sqrt

/** The magic trail's dots in a ring of fixed slots, each a spawn time, start place and serial; where a dot is follows from them. */
// main thread only. A full ring overwrites its oldest dot rather than grow; the drift comes from FestiveRules, so a slot holds no motion.
class MagicTrail(val capacity: Int, val seed: Int) {
    private val spawnNs = LongArray(capacity)
    private val startXPx = FloatArray(capacity)
    private val startYPx = FloatArray(capacity)
    private val serials = IntArray(capacity)
    private var nextSlot = 0
    private var nextSerial = 0

    /** The slots that hold a dot, live or faded: the ring fills from slot 0 and then stays full. */
    var filled = 0
        private set

    // The driving finger's last place, written on the touch path, and the path's end where the last dot went, written on grid steps.
    private var hasFinger = false
    private var fingerId = 0L
    private var fingerXPx = 0f
    private var fingerYPx = 0f
    private var hasPath = false
    private var pathId = 0L
    private var pathXPx = 0f
    private var pathYPx = 0f

    // The slide's dots run in bursts: from the path's start or the first move after the finger stood still, for a burst's length.
    private var burstStartNs = 0L
    private var lastMoveNs = 0L

    // The finger's moves as snapshot state: the event that wakes a frame loop waiting while the finger rests.
    private val moveCount = mutableIntStateOf(0)

    /** The driving finger's moves so far; a snapshot read, so a waiting loop sees the next one. */
    val moves: Int get() = moveCount.intValue

    /** The finger [pointerId] that drives the slide is at ([xPx], [yPx]). */
    fun finger(pointerId: Long, xPx: Float, yPx: Float) {
        moveCount.intValue++
        hasFinger = true
        fingerId = pointerId
        fingerXPx = xPx
        fingerYPx = yPx
    }

    /** The slide ended: the next finger starts a new path. */
    fun lift() {
        hasFinger = false
        hasPath = false
    }

    /**
     * A grid step at [nowNs]: dots every [spacingPx] along the path the finger took since the last step, at most [capacity] of them,
     * while the burst lasts; a new finger only starts its path and its burst.
     */
    fun step(nowNs: Long, spacingPx: Float) {
        if (!hasFinger) return
        if (hasPath && pathId == fingerId) {
            spawnAlong(nowNs, spacingPx)
        } else {
            hasPath = true
            pathId = fingerId
            pathXPx = fingerXPx
            pathYPx = fingerYPx
            burstStartNs = nowNs
            lastMoveNs = nowNs
        }
    }

    private fun spawnAlong(nowNs: Long, spacingPx: Float) {
        val dx = fingerXPx - pathXPx
        val dy = fingerYPx - pathYPx
        val lengthPx = sqrt(dx * dx + dy * dy)
        val dots = (lengthPx / spacingPx).toInt()
        if (dots == 0) return
        if (nowNs - lastMoveNs >= REARM_NS) burstStartNs = nowNs
        lastMoveNs = nowNs
        // The path's end moves by whole spacings, so the rest carries into the next step; a fast fling spreads the ring's dots over it.
        val usedShare = dots * spacingPx / lengthPx
        val placed = if (nowNs - burstStartNs < BURST_NS) min(dots, capacity) else 0
        for (k in 1..placed) {
            val share = usedShare * k / placed
            spawn(nowNs, pathXPx + dx * share, pathYPx + dy * share)
        }
        pathXPx += dx * usedShare
        pathYPx += dy * usedShare
    }

    private fun spawn(nowNs: Long, xPx: Float, yPx: Float) {
        val slot = nextSlot
        spawnNs[slot] = nowNs
        startXPx[slot] = xPx
        startYPx[slot] = yPx
        serials[slot] = nextSerial++
        nextSlot = (slot + 1) % capacity
        if (filled < capacity) filled++
    }

    /** No dot shows at [nowNs]. */
    fun isDone(nowNs: Long): Boolean {
        for (slot in 0 until filled) if (nowNs - spawnNs[slot] < LIFE_NS) return false
        return true
    }

    /** How far the dot in [slot] is through its life at [nowNs], 0..1. */
    fun progress(slot: Int, nowNs: Long): Float = ((nowNs - spawnNs[slot]).toFloat() / LIFE_NS).coerceIn(0f, 1f)

    /**
     * The dot's opacity at [nowNs]: from [FestiveRules.MAGIC_TRAIL_START_ALPHA] at its spawn up to 1 over
     * [FestiveRules.MAGIC_TRAIL_FADE_IN_MS], then down to 0 at [FestiveRules.MAGIC_TRAIL_MS], [FestiveRules.MAGIC_TRAIL_FADE_OUT_BOOST]
     * times as strong on the way.
     */
    fun alpha(slot: Int, nowNs: Long): Float {
        val ageNs = nowNs - spawnNs[slot]
        if (ageNs < FADE_IN_NS) {
            val share = (ageNs.toFloat() / FADE_IN_NS).coerceAtLeast(0f)
            return FestiveRules.MAGIC_TRAIL_START_ALPHA + (1f - FestiveRules.MAGIC_TRAIL_START_ALPHA) * share
        }
        val fadeOutShare = ((ageNs - FADE_IN_NS).toFloat() / (LIFE_NS - FADE_IN_NS)).coerceAtMost(1f)
        return (FestiveRules.MAGIC_TRAIL_FADE_OUT_BOOST * (1f - fadeOutShare)).coerceAtMost(1f)
    }

    /** The dot's place at [nowNs], flown up to [reachPx] from its start. */
    fun xPx(slot: Int, nowNs: Long, reachPx: Float): Float =
        startXPx[slot] + reachPx * FestiveRules.trailDotDx(seed, serials[slot], progress(slot, nowNs))

    fun yPx(slot: Int, nowNs: Long, reachPx: Float): Float =
        startYPx[slot] + reachPx * FestiveRules.trailDotDy(seed, serials[slot], progress(slot, nowNs))

    /** The dot's radius at [nowNs] for a base radius [radiusPx]: from its start size, it grows over its life, slowly at first. */
    fun radiusPx(slot: Int, nowNs: Long, radiusPx: Float): Float {
        val p = progress(slot, nowNs)
        return radiusPx * (FestiveRules.MAGIC_TRAIL_START_SIZE + FestiveRules.MAGIC_TRAIL_GROWTH * p * p)
    }

    /** The dot's colour among [count] palette colours, the same for its whole life. */
    fun pick(slot: Int, count: Int): Int = FestiveRules.trailDotPick(seed, serials[slot], count)

    private companion object {
        val LIFE_NS = millisToNanos(FestiveRules.MAGIC_TRAIL_MS.toLong())
        val FADE_IN_NS = millisToNanos(FestiveRules.MAGIC_TRAIL_FADE_IN_MS.toLong())
        val BURST_NS = millisToNanos(FestiveRules.MAGIC_TRAIL_BURST_MS.toLong())
        val REARM_NS = millisToNanos(FestiveRules.MAGIC_TRAIL_REARM_MS.toLong())
    }
}

// A trail dot's soft edge (owner 2026-12-18): concentric circles, few since up to MAGIC_TRAIL_DOTS of them draw every grid step.
private const val SOFT_DOT_BANDS = 3
private val SOFT_DOT_ALPHAS = glowBandAlphas(1f, SOFT_DOT_BANDS)

/**
 * The dots of [trail] at [nowNs], each in its pick of [colors], grown from [radiusPx], flown up to [reachPx], bright in the middle
 * and fading to its edge; faded ones skipped.
 */
internal fun DrawScope.drawMagicTrail(trail: MagicTrail, nowNs: Long, radiusPx: Float, reachPx: Float, colors: List<Color>) {
    for (slot in 0 until trail.filled) {
        val alpha = trail.alpha(slot, nowNs)
        if (alpha <= 0f) continue
        val centre = Offset(trail.xPx(slot, nowNs, reachPx), trail.yPx(slot, nowNs, reachPx))
        val radius = trail.radiusPx(slot, nowNs, radiusPx)
        val color = colors[trail.pick(slot, colors.size)]
        for (band in 0 until SOFT_DOT_BANDS) {
            drawCircle(color, radius = radius * (band + 1) / SOFT_DOT_BANDS, center = centre, alpha = alpha * SOFT_DOT_ALPHAS[band])
        }
    }
}
