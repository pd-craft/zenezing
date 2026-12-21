package com.pdcraft.zenezing.domain.festive

import com.pdcraft.zenezing.domain.time.millisToNanos
import com.pdcraft.zenezing.domain.time.nanosToSeconds
import com.pdcraft.zenezing.domain.touch.HitStrength
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** The festive effects' pure rules: levels from the hit counts and particle places from a seed. */
@Suppress("TooManyFunctions") // One rules object for the festive effects; their particle places share its hash.
// Levels wrap by the total's own modulus, so a celebration resets them with no reset state; particles keep only a spawn time.
object FestiveRules {
    /** Hits on all pads per snow cycle; the cycle's last hit starts a celebration, which sets the snow back to its start. */
    const val HITS_PER_CELEBRATION = 120

    /** A pad's halo reaches its top reach and its lowest opacity at this many hits, and stays there. */
    const val HALO_FULL_HITS = 100

    /** The halo's opacity from that count on, as a share of its first hit's. */
    const val HALO_FLOOR = 0.3f

    /** Each hit's effect: sparkles over [SPARKLE_MS], the halo and its emblem over the first [HALO_MS] of it, rising in [HALO_RISE_MS]. */
    const val SPARKLE_MS = 1_800

    const val HALO_MS = 1_100

    const val HALO_RISE_MS = 250

    /** Sparkles in a burst: from the softest hit's to the strongest's. */
    const val SPARKLE_MIN = 2

    const val SPARKLE_MAX = 8

    /** The shortest sparkle reach, as a fraction of the burst radius (the longest is 1). */
    const val SPARKLE_MIN_REACH = 0.55f

    /** Falling snow falls this long after the last hit, then fades out over [SNOW_FADE_MS]. */
    const val SNOW_STOP_MS = 5_000L

    const val SNOW_FADE_MS = 3_000L

    /** A flake lives this share of its fall time, between the two by its seed: a short life ends in the air, a long one lies. */
    const val FLAKE_LIFE_MIN = 0.5f

    const val FLAKE_LIFE_MAX = 1.5f

    /** A flake fades out over the last this-much of its life. */
    const val FLAKE_FADE_MS = 3_000L

    /** Played hits start a flake each, at most this many per second. */
    const val HIT_FLAKES_PER_S = 3

    /** Falling flakes at once: one, plus one per [HITS_PER_FLAKE] hits since the last celebration; played hits add theirs on top. */
    const val HITS_PER_FLAKE = 10

    /** An average flake's fall at snow level 0 and at the top level, in dp per second; each flake strays by [FLAKE_SPEED_SPREAD]. */
    // About 30 s and 15 s down a 900 dp phone screen.
    const val FLAKE_SPEED_BASE_DP_S = 30f

    const val FLAKE_SPEED_TOP_DP_S = 60f

    const val FLAKE_SPEED_SPREAD = 0.3f

    /** Flake sizes: [FLAKE_SIZES] steps from [FLAKE_SIZE_MIN] to [FLAKE_SIZE_MAX] times the theme's flake size. */
    const val FLAKE_SIZES = 4

    const val FLAKE_SIZE_MIN = 0.5f

    const val FLAKE_SIZE_MAX = 1.5f

    /** A flake's side sway, as a fraction of the stage width either way, and its cycles per second. */
    const val FLAKE_SWAY = 0.015f

    const val FLAKE_SWAY_HZ = 0.12f

    /** A falling flake turns this many degrees per second, between the two by its seed, one way or the other (owner 2026-12-17). */
    const val FLAKE_TURN_MIN_DEG_S = 5f

    const val FLAKE_TURN_MAX_DEG_S = 20f

    /** The mound of landed flakes: its middle up to this many largest-flake heights, its edges [MOUND_EDGE] of that. */
    const val MOUND_FLAKES = 1.5f

    const val MOUND_EDGE = 0.3f

    /** A magic trail dot flies apart from the finger's path and fades out over this long (owner 2026-12-18: slower, lasting longer). */
    const val MAGIC_TRAIL_MS = 2_100

    /** A magic trail dot fades in over this long rather than appear at once (owner 2026-12-18). */
    const val MAGIC_TRAIL_FADE_IN_MS = 200

    /** A magic trail dot's opacity at its spawn: a new dot is seen at once. */
    const val MAGIC_TRAIL_START_ALPHA = 0.25f

    /** A magic trail dot's fade-out is this times the linear fade, capped at 1: the late dots stronger, still 0 at its life's end. */
    const val MAGIC_TRAIL_FADE_OUT_BOOST = 1.2f

    /** A magic trail dot's radius at its spawn, in base radii. */
    const val MAGIC_TRAIL_START_SIZE = 3.25f

    /** A magic trail dot grows by this many more base radii over its life, slowly at first, on top of its spawn radius. */
    const val MAGIC_TRAIL_GROWTH = 8.75f

    /** A slide leaves trail dots this long, again after the finger stood still [MAGIC_TRAIL_REARM_MS] (owner 2026-12-18). */
    const val MAGIC_TRAIL_BURST_MS = 3_000
    const val MAGIC_TRAIL_REARM_MS = 1_000

    /** A celebration's length: the sleigh's ride across the stage and the pads' hold of their forms (`outlineHoldMs`). */
    const val SLEIGH_RIDE_MS = 5_000

    /** How much slower the sleigh rides in the middle: its speed there is 1 minus this share of the average, at the ends 1 plus it. */
    const val SLEIGH_RIDE_SLOW = 0.75f

    /** The banner lines a celebration cycles through (string resources `celebration_banner_*`, in [bannerLine] order). */
    const val BANNER_LINES = 4

    // A sparkle's angle strays from its even share of the circle by up to this fraction of one share, either way of its centre.
    private const val SPARKLE_JITTER = 0.5f
    private const val JITTER_CENTRE = 0.5f

    // A flake turns one way below this hash fraction and the other way above it, so the two ways are equally likely.
    private const val HALF = 0.5f

    private const val TWO_PI = (2.0 * PI).toFloat()
    private const val PI_F = PI.toFloat()

    // 2^-24: the top 24 hash bits as a fraction in 0..1 (exact in a Float).
    private const val UNIT_SCALE = 1f / (1 shl 24)

    // Hash streams per particle property, so one particle's properties do not correlate.
    private const val SALT_X = 0
    private const val SALT_SWAY = 1
    private const val SALT_SIZE = 2
    private const val SALT_SPEED = 3
    private const val SALT_ANGLE = 4
    private const val SALT_REACH = 5
    private const val SALT_LAND = 6
    private const val SALT_LIFE = 7
    private const val SALT_TURN = 8
    private const val SALT_TURN_WAY = 9
    private const val SALT_TRAIL = 10
    private const val SALT_TRAIL_COLOR = 11
    private const val SALT_FORM = 12
    private const val SALT_GARLAND = 13

    /** A pad's halo level after [count] hits: 0 at the first, 1 from [HALO_FULL_HITS] on. */
    fun haloLevel(count: Int): Float = min(count, HALO_FULL_HITS).toFloat() / HALO_FULL_HITS

    /** The halo's opacity at [level], as a share of the first hit's: down to [HALO_FLOOR] at the top level. */
    fun haloOpacity(level: Float): Float = 1f - (1f - HALO_FLOOR) * level

    /** The halo's strength [elapsedMs] after its hit: up from 0 over [HALO_RISE_MS], then down to 0 by [HALO_MS]. */
    fun haloStrength(elapsedMs: Float): Float =
        when {
            elapsedMs <= 0f || elapsedMs >= HALO_MS -> 0f
            elapsedMs < HALO_RISE_MS -> elapsedMs / HALO_RISE_MS
            else -> (HALO_MS - elapsedMs) / (HALO_MS - HALO_RISE_MS)
        }

    /**
     * How long a hit's effect draws, in ms: its flash ([flashMs]); with the [festive] look also its halo and the pad shape's envelope
     * ([shapeMs]). Its frames end with its last visible part; the sparkle burst runs on its own clock ([burstMs]).
     */
    fun hitEffectMs(flashMs: Int, festive: Boolean, shapeMs: Float): Int =
        if (festive) maxOf(flashMs, HALO_MS, ceil(shapeMs).toInt()) else flashMs

    /** How long a hit's sparkle burst draws, in ms: [SPARKLE_MS] with the [festive] look and [sparkles] on, else 0 (no burst). */
    fun burstMs(festive: Boolean, sparkles: Boolean): Int = if (festive && sparkles) SPARKLE_MS else 0

    /** Sparkles in a hit's burst by its [strength] (1–127). */
    fun sparkleCount(strength: Int): Int =
        SPARKLE_MIN + (SPARKLE_MAX - SPARKLE_MIN) * strength.coerceIn(0, HitStrength.MAX) / HitStrength.MAX

    /** The snow level after [total] hits: 0 right after a celebration, rising by 1 / [HITS_PER_CELEBRATION] per hit. */
    fun snowLevel(total: Long): Float = (total % HITS_PER_CELEBRATION).toFloat() / HITS_PER_CELEBRATION

    /** The hit that brought the total to [total] starts a celebration. */
    fun isCelebrationHit(total: Long): Boolean = total > 0L && total % HITS_PER_CELEBRATION == 0L

    /** The number of celebrations [total] hits have earned; the newest one's index. */
    fun celebrationIndex(total: Long): Int = (total / HITS_PER_CELEBRATION).toInt()

    /** How many flakes fall at once after [total] hits. */
    fun flakeTarget(total: Long): Int = 1 + ((total % HITS_PER_CELEBRATION) / HITS_PER_FLAKE).toInt()

    /** New flakes still start [sinceHitNs] after the last hit: until [SNOW_STOP_MS]. */
    fun isSnowing(sinceHitNs: Long): Boolean = sinceHitNs < millisToNanos(SNOW_STOP_MS)

    /** The falling snow's opacity [sinceHitNs] after the last hit: 1 while it falls, then down to 0 over [SNOW_FADE_MS]. */
    fun snowAlpha(sinceHitNs: Long): Float {
        val fadingNs = sinceHitNs - millisToNanos(SNOW_STOP_MS)
        return when {
            isSnowing(sinceHitNs) -> 1f
            fadingNs >= millisToNanos(SNOW_FADE_MS) -> 0f
            else -> 1f - fadingNs.toFloat() / millisToNanos(SNOW_FADE_MS)
        }
    }

    /** Flake [serial]'s fall speed in dp per second when it starts after [total] hits (faster as the snow level rises). */
    fun flakeSpeedDpS(seed: Int, serial: Int, total: Long): Float =
        (FLAKE_SPEED_BASE_DP_S + (FLAKE_SPEED_TOP_DP_S - FLAKE_SPEED_BASE_DP_S) * snowLevel(total)) *
            (1f + FLAKE_SPEED_SPREAD * (2f * unit(seed, serial, SALT_SPEED) - 1f))

    /** Flake [serial]'s life as a share of its fall time, [FLAKE_LIFE_MIN] until [FLAKE_LIFE_MAX]. */
    fun flakeLife(seed: Int, serial: Int): Float = FLAKE_LIFE_MIN + (FLAKE_LIFE_MAX - FLAKE_LIFE_MIN) * unit(seed, serial, SALT_LIFE)

    /** A flake's opacity [leftNs] before its life ends: 1, then down to 0 over [FLAKE_FADE_MS]. */
    fun flakeFade(leftNs: Long): Float = (leftNs.toFloat() / millisToNanos(FLAKE_FADE_MS)).coerceIn(0f, 1f)

    /** Flake [serial]'s size step, 0 until [FLAKE_SIZES]. */
    fun flakeSize(seed: Int, serial: Int): Int = min(FLAKE_SIZES - 1, (unit(seed, serial, SALT_SIZE) * FLAKE_SIZES).toInt())

    /** The size of step [size] as a factor of the theme's flake size. */
    fun flakeScale(size: Int): Float = FLAKE_SIZE_MIN + (FLAKE_SIZE_MAX - FLAKE_SIZE_MIN) * size / (FLAKE_SIZES - 1)

    /** Flake [serial]'s form, 0 until [forms]: the snowflake forms of the art, mixed evenly by serial. */
    fun flakeForm(seed: Int, serial: Int, forms: Int): Int = min(forms - 1, (unit(seed, serial, SALT_FORM) * forms).toInt())

    /** Flake [serial]'s across place, 0 until 1 of the stage width, [elapsedNs] after it started. */
    fun flakeX(seed: Int, serial: Int, elapsedNs: Long): Float {
        val sway = FLAKE_SWAY * sin(TWO_PI * (nanosToSeconds(elapsedNs) * FLAKE_SWAY_HZ + unit(seed, serial, SALT_SWAY)))
        return fraction(unit(seed, serial, SALT_X) + sway)
    }

    /** Flake [serial]'s turn in degrees [elapsedNs] after it started, clockwise when positive; 0 at its start. */
    fun flakeAngleDeg(seed: Int, serial: Int, elapsedNs: Long): Float {
        val speedDegS = FLAKE_TURN_MIN_DEG_S + (FLAKE_TURN_MAX_DEG_S - FLAKE_TURN_MIN_DEG_S) * unit(seed, serial, SALT_TURN)
        val way = if (unit(seed, serial, SALT_TURN_WAY) < HALF) -1f else 1f
        return way * speedDegS * nanosToSeconds(elapsedNs)
    }

    /** Where flake [serial] lands: its height above the snow area's floor as a share of the mound's top, higher towards the middle. */
    // By its sway-free place: the sway moves a flake by under two hundredths of the width, which the mound's shape does not show.
    fun landHeight(seed: Int, serial: Int): Float =
        unit(seed, serial, SALT_LAND) * (MOUND_EDGE + (1f - MOUND_EDGE) * sin(PI_F * unit(seed, serial, SALT_X)))

    /** Sparkle [i] of [count]'s across offset from the burst centre, in burst radii, at [progress] 0..1 of the burst (eased out). */
    fun sparkleDx(seed: Int, i: Int, count: Int, progress: Float): Float =
        sparkleReach(seed, i, progress) * cos(sparkleAngle(seed, i, count))

    /** Sparkle [i] of [count]'s down offset from the burst centre, in burst radii, at [progress] 0..1 of the burst (eased out). */
    fun sparkleDy(seed: Int, i: Int, count: Int, progress: Float): Float =
        sparkleReach(seed, i, progress) * sin(sparkleAngle(seed, i, count))

    /** Magic trail dot [serial]'s across offset from its start, in trail reaches, at [progress] 0..1 of its life (eased in). */
    fun trailDotDx(seed: Int, serial: Int, progress: Float): Float =
        trailDotReach(seed, serial, progress) * cos(TWO_PI * unit(seed, serial, SALT_TRAIL))

    /** Magic trail dot [serial]'s down offset from its start, in trail reaches, at [progress] 0..1 of its life (eased in). */
    fun trailDotDy(seed: Int, serial: Int, progress: Float): Float =
        trailDotReach(seed, serial, progress) * sin(TWO_PI * unit(seed, serial, SALT_TRAIL))

    /**
     * Magic trail dot [serial]'s distance from its start, in trail reaches, at [progress] 0..1 of its life: eased in, slow off the
     * line and ever faster to the end (p^2.5), so the fresh trail stays thin like a wand's (owner 2026-12-18, wave 8 P30), to a
     * reach of its own like a sparkle's.
     */
    fun trailDotReach(seed: Int, serial: Int, progress: Float): Float {
        val p = progress.coerceIn(0f, 1f)
        return p * p * sqrt(p) * (SPARKLE_MIN_REACH + (1f - SPARKLE_MIN_REACH) * unit(seed, serial, SALT_REACH))
    }

    /** Magic trail dot [serial]'s colour among [count] palette colours: a random pick, the same for the same dot. */
    fun trailDotPick(seed: Int, serial: Int, count: Int): Int = min((unit(seed, serial, SALT_TRAIL_COLOR) * count).toInt(), count - 1)

    /** The garland bulb (0 until [bulbs]) the hit that made the hit total [total] flashes: a random pick, the same for the same total. */
    // No seed: the total alone picks, so one session's hits light the same bulbs as another's.
    fun garlandBulb(total: Long, bulbs: Int): Int = min((unit(0, total.toInt(), SALT_GARLAND) * bulbs).toInt(), bulbs - 1)

    /** The sleigh's progress (0..1) at [t] 0..1 of its ride: slowest at the middle, its speed 1 + [SLEIGH_RIDE_SLOW] cos(2 pi t). */
    fun sleighProgress(t: Float): Float {
        val u = t.coerceIn(0f, 1f)
        return u + SLEIGH_RIDE_SLOW / TWO_PI * sin(TWO_PI * u)
    }

    /** The banner line of [celebration] (the first is 1): the lines in turn, the first celebration on line 0. */
    fun bannerLine(celebration: Int): Int = (celebration - 1).mod(BANNER_LINES)

    private fun sparkleAngle(seed: Int, i: Int, count: Int): Float =
        TWO_PI * (i + SPARKLE_JITTER * (unit(seed, i, SALT_ANGLE) - JITTER_CENTRE)) / count

    private fun sparkleReach(seed: Int, i: Int, progress: Float): Float {
        val p = progress.coerceIn(0f, 1f)
        val eased = 1f - (1f - p) * (1f - p)
        return eased * (SPARKLE_MIN_REACH + (1f - SPARKLE_MIN_REACH) * unit(seed, i, SALT_REACH))
    }

    private fun fraction(x: Float): Float = x - floor(x)

    // An integer mix (multiply-xorshift) of seed, index and property: a fraction in 0 until 1, the same for the same inputs.
    @Suppress("MagicNumber") // Mixing constants.
    private fun unit(seed: Int, i: Int, salt: Int): Float {
        var h = seed * -0x61c88647 + i * 0x27d4eb2d + salt * 0x165667b1
        h = h xor (h ushr 15)
        h *= 0x2c1b3c6d
        h = h xor (h ushr 12)
        h *= 0x297a2d39
        h = h xor (h ushr 15)
        return (h ushr 8) * UNIT_SCALE
    }
}
