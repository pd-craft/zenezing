package com.pdcraft.zenezing.ui.instrument

import com.pdcraft.zenezing.domain.festive.FestiveRules
import com.pdcraft.zenezing.domain.time.millisToNanos
import com.pdcraft.zenezing.domain.time.nanosToSeconds
import com.pdcraft.zenezing.domain.time.secondsToNanos

/** The top of the landed snow's mound above the bottom, in px, for flakes of [flakePx] at scale 1; the sleigh rides above it too. */
internal fun snowMoundPx(flakePx: Float): Float = FestiveRules.MOUND_FLAKES * FestiveRules.FLAKE_SIZE_MAX * flakePx

/** The snowfall's flakes in fixed slots, each a start time, speed, landing, end, serial and kind; where a flake is follows from them. */
// main thread only. A full field drops a new flake rather than grow; places come from FestiveRules, so a slot holds no position.
@Suppress("TooManyFunctions") // One owner of the flake slots: each function is one step of a flake's life or one read of a slot.
class SnowField(val capacity: Int, val seed: Int) {
    private val startNs = LongArray(capacity)
    private val landNs = LongArray(capacity)
    private val endNs = LongArray(capacity)
    private val speedPxS = FloatArray(capacity)
    private val landYPx = FloatArray(capacity)
    private val serials = IntArray(capacity)
    private val used = BooleanArray(capacity)

    // Started by a played hit: on top of the count-driven flakes, so not counted against their target.
    private val hitFlakes = BooleanArray(capacity)
    private var nextSerial = 0
    private var lastStartNs = 0L
    private var started = false
    private var lastHitStartNs = 0L
    private var hitStarted = false

    // The snow's area, set on a size change: its height, its density, the theme's flake size and the mound's top, in px.
    private var heightPx = 0f
    private var density = 1f
    private var flakePx = 0f
    private var moundPx = 0f

    /** The snow's area is [heightPx] high at [density], flakes are [flakePx] at scale 1. */
    fun resize(heightPx: Float, density: Float, flakePx: Float) {
        this.heightPx = heightPx
        this.density = density
        this.flakePx = flakePx
        moundPx = snowMoundPx(flakePx)
    }

    /** The top of the landed snow's mound above the area's bottom, in px. */
    val moundTopPx: Float get() = moundPx

    /** Frees the flakes whose life ended by [nowNs]. */
    fun end(nowNs: Long) {
        for (i in 0 until capacity) if (used[i] && nowNs >= endNs[i]) used[i] = false
    }

    /** Frees the flakes still in the air at [nowNs]: the falling snow has faded out. */
    fun dropFalling(nowNs: Long) {
        for (i in 0 until capacity) if (used[i] && nowNs < landNs[i]) used[i] = false
    }

    /**
     * Starts a count-driven flake at [nowNs] when fewer than the target [cycleHits] hits after a celebration fall (hit flakes not
     * counted) and the last one started long enough ago.
     */
    fun spawn(nowNs: Long, cycleHits: Long) {
        if (heightPx <= 0f) return
        val target = FestiveRules.flakeTarget(cycleHits)
        // Start one flake per share of an average fall, so about the target number fall at once.
        val averageFallNs = secondsToNanos((heightPx + flakePx) / (averageSpeedDpS(cycleHits) * density))
        if (countedInAir(nowNs) < target && (!started || nowNs - lastStartNs >= averageFallNs / target)) {
            lastStartNs = nowNs
            started = true
            start(nowNs, cycleHits, byHit = false)
        }
    }

    /** A played hit at [nowNs], [cycleHits] since the last celebration: starts a flake unless one did less than a hit flake's gap ago. */
    fun hit(nowNs: Long, cycleHits: Long) {
        if (heightPx <= 0f || hitStarted && nowNs - lastHitStartNs < HIT_GAP_NS) return
        lastHitStartNs = nowNs
        hitStarted = true
        start(nowNs, cycleHits, byHit = true)
    }

    private fun countedInAir(nowNs: Long): Int {
        var count = 0
        for (i in 0 until capacity) if (used[i] && !hitFlakes[i] && nowNs < landNs[i]) count++
        return count
    }

    private fun start(nowNs: Long, cycleHits: Long, byHit: Boolean) {
        val slot = freeSlot()
        if (slot < 0) return
        val serial = nextSerial++
        val size = FestiveRules.flakeScale(FestiveRules.flakeSize(seed, serial)) * flakePx
        val speed = FestiveRules.flakeSpeedDpS(seed, serial, cycleHits) * density
        val landY = heightPx - FestiveRules.landHeight(seed, serial) * moundPx - size / 2f
        serials[slot] = serial
        startNs[slot] = nowNs
        speedPxS[slot] = speed
        landYPx[slot] = landY
        val fallNs = secondsToNanos((landY - startYPx(size)) / speed)
        landNs[slot] = nowNs + fallNs
        endNs[slot] = nowNs + (fallNs * FestiveRules.flakeLife(seed, serial)).toLong()
        hitFlakes[slot] = byHit
        used[slot] = true
    }

    private fun freeSlot(): Int {
        for (i in 0 until capacity) if (!used[i]) return i
        return -1
    }

    private fun averageSpeedDpS(cycleHits: Long): Float =
        FestiveRules.FLAKE_SPEED_BASE_DP_S +
            (FestiveRules.FLAKE_SPEED_TOP_DP_S - FestiveRules.FLAKE_SPEED_BASE_DP_S) * FestiveRules.snowLevel(cycleHits)

    /** No flake falls or lies. */
    fun isEmpty(): Boolean {
        for (i in 0 until capacity) if (used[i]) return false
        return true
    }

    /** When the next flake starts to fade out; [Long.MAX_VALUE] with none. */
    fun nextFadeNs(): Long {
        var next = Long.MAX_VALUE
        for (i in 0 until capacity) if (used[i] && endNs[i] - FADE_NS < next) next = endNs[i] - FADE_NS
        return next
    }

    /** The flake's opacity at [nowNs] by how much of its life is left. */
    fun fade(slot: Int, nowNs: Long): Float = FestiveRules.flakeFade(endNs[slot] - nowNs)

    fun isUsed(slot: Int): Boolean = used[slot]

    fun serial(slot: Int): Int = serials[slot]

    fun isLanded(slot: Int, nowNs: Long): Boolean = nowNs >= landNs[slot]

    /** How long the flake in [slot] has moved by [nowNs] (it stops when it lands). */
    fun movedNs(slot: Int, nowNs: Long): Long = minOf(nowNs, landNs[slot]) - startNs[slot]

    /** The flake's centre height in px at [nowNs] (0 = the stage top). */
    fun yPx(slot: Int, nowNs: Long): Float {
        if (nowNs >= landNs[slot]) return landYPx[slot]
        val size = FestiveRules.flakeScale(FestiveRules.flakeSize(seed, serials[slot])) * flakePx
        return startYPx(size) + speedPxS[slot] * nanosToSeconds(nowNs - startNs[slot])
    }

    // A flake starts just above the stage, so it slides in rather than pops in.
    private fun startYPx(size: Float): Float = -size / 2f

    private companion object {
        val FADE_NS = millisToNanos(FestiveRules.FLAKE_FADE_MS)
        val HIT_GAP_NS = secondsToNanos(1f / FestiveRules.HIT_FLAKES_PER_S)
    }
}
