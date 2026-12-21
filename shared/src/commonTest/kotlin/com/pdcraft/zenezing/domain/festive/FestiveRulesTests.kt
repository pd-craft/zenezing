package com.pdcraft.zenezing.domain.festive

import com.pdcraft.zenezing.domain.festive.FestiveRules.HITS_PER_CELEBRATION
import com.pdcraft.zenezing.domain.festive.FestiveRules.HITS_PER_FLAKE
import com.pdcraft.zenezing.domain.touch.HitStrength
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

@Suppress("FunctionName")
class FestiveRulesTests {
    @Test
    fun HaloLevel_RisesPerHitAndStaysAtTheTop() {
        assertEquals(0f, FestiveRules.haloLevel(0))
        assertEquals(1f / FestiveRules.HALO_FULL_HITS, FestiveRules.haloLevel(1))
        assertEquals(1f, FestiveRules.haloLevel(FestiveRules.HALO_FULL_HITS))
        assertEquals(1f, FestiveRules.haloLevel(FestiveRules.HALO_FULL_HITS + 1))
    }

    @Test
    fun HaloOpacity_FullAtTheStart_FloorAtTheTop() {
        assertEquals(1f, FestiveRules.haloOpacity(0f))
        assertEquals(FestiveRules.HALO_FLOOR, FestiveRules.haloOpacity(1f), absoluteTolerance = 1e-6f)
        assertEquals((1f + FestiveRules.HALO_FLOOR) / 2f, FestiveRules.haloOpacity(0.5f), absoluteTolerance = 1e-6f)
    }

    // A hit's frames end with its last visible part: flash, halo or shape; the burst has its own length, 0 without the look or sparkles.
    @Test
    fun HitEffectMs_TheLongestVisiblePart_BurstOnlyWhenOn() {
        val flashMs = 220
        assertEquals(flashMs, FestiveRules.hitEffectMs(flashMs, festive = false, shapeMs = 4_200f))
        assertEquals(FestiveRules.HALO_MS, FestiveRules.hitEffectMs(flashMs, festive = true, shapeMs = 0f))
        assertEquals(1_500, FestiveRules.hitEffectMs(flashMs, festive = true, shapeMs = 1_499.5f))
        assertEquals(4_200, FestiveRules.hitEffectMs(flashMs, festive = true, shapeMs = 4_200f))
        assertEquals(2_000, FestiveRules.hitEffectMs(2_000, festive = true, shapeMs = 0f))
        assertEquals(FestiveRules.SPARKLE_MS, FestiveRules.burstMs(festive = true, sparkles = true))
        assertEquals(0, FestiveRules.burstMs(festive = true, sparkles = false))
        assertEquals(0, FestiveRules.burstMs(festive = false, sparkles = true))
    }

    @Test
    fun HaloStrength_RisesThenFades_ZeroOutsideItsTime() {
        assertEquals(0f, FestiveRules.haloStrength(0f))
        assertEquals(0.5f, FestiveRules.haloStrength(FestiveRules.HALO_RISE_MS / 2f), absoluteTolerance = 1e-6f)
        assertEquals(1f, FestiveRules.haloStrength(FestiveRules.HALO_RISE_MS.toFloat()), absoluteTolerance = 1e-6f)
        val fadeMiddle = (FestiveRules.HALO_RISE_MS + FestiveRules.HALO_MS) / 2f
        assertEquals(0.5f, FestiveRules.haloStrength(fadeMiddle), absoluteTolerance = 1e-6f)
        assertEquals(0f, FestiveRules.haloStrength(FestiveRules.HALO_MS.toFloat()))
        assertEquals(0f, FestiveRules.haloStrength(FestiveRules.SPARKLE_MS.toFloat()))
    }

    @Test
    fun FlakeLife_InsideItsRange_BothShortAndLongOnes() {
        var short = 0
        var long = 0
        for (serial in 0 until FLAKES) {
            val life = FestiveRules.flakeLife(SEED, serial)
            assertTrue(life >= FestiveRules.FLAKE_LIFE_MIN && life < FestiveRules.FLAKE_LIFE_MAX, "flake $serial life $life")
            if (life < 1f) short++ else long++
        }
        assertTrue(short > 0 && long > 0, "short $short long $long")
    }

    @Test
    fun FlakeFade_FullUntilItsLastSeconds_ThenDownToZero() {
        val fadeNs = FestiveRules.FLAKE_FADE_MS * NS_PER_MS
        assertEquals(1f, FestiveRules.flakeFade(2 * fadeNs))
        assertEquals(1f, FestiveRules.flakeFade(fadeNs))
        assertEquals(0.5f, FestiveRules.flakeFade(fadeNs / 2), absoluteTolerance = 1e-6f)
        assertEquals(0f, FestiveRules.flakeFade(0L))
        assertEquals(0f, FestiveRules.flakeFade(-fadeNs))
    }

    @Test
    fun SparkleCount_ByStrength_FromTheSoftestToTheStrongest() {
        assertEquals(FestiveRules.SPARKLE_MIN, FestiveRules.sparkleCount(0))
        assertEquals(FestiveRules.SPARKLE_MAX, FestiveRules.sparkleCount(HitStrength.MAX))
        assertEquals(FestiveRules.SPARKLE_MAX, FestiveRules.sparkleCount(HitStrength.MAX + 1))
        val middle = FestiveRules.sparkleCount(HitStrength.MAX / 2)
        assertTrue(middle > FestiveRules.SPARKLE_MIN && middle < FestiveRules.SPARKLE_MAX, "middle $middle")
    }

    @Test
    fun SnowLevel_RisesPerHitAndWrapsAtTheCelebration() {
        assertEquals(0f, FestiveRules.snowLevel(0L))
        assertEquals((HITS_PER_CELEBRATION - 1f) / HITS_PER_CELEBRATION, FestiveRules.snowLevel(HITS_PER_CELEBRATION - 1L))
        assertEquals(0f, FestiveRules.snowLevel(HITS_PER_CELEBRATION.toLong()))
        assertEquals(1f / HITS_PER_CELEBRATION, FestiveRules.snowLevel(HITS_PER_CELEBRATION + 1L))
    }

    @Test
    fun Celebration_EveryFullCycle_WithItsIndex() {
        assertFalse(FestiveRules.isCelebrationHit(0L))
        assertFalse(FestiveRules.isCelebrationHit(HITS_PER_CELEBRATION - 1L))
        assertTrue(FestiveRules.isCelebrationHit(HITS_PER_CELEBRATION.toLong()))
        assertFalse(FestiveRules.isCelebrationHit(HITS_PER_CELEBRATION + 1L))
        assertEquals(1, FestiveRules.celebrationIndex(HITS_PER_CELEBRATION.toLong()))
        assertEquals(1, FestiveRules.celebrationIndex(2L * HITS_PER_CELEBRATION - 1L))
        assertEquals(2, FestiveRules.celebrationIndex(2L * HITS_PER_CELEBRATION))
    }

    @Test
    fun FlakeTarget_OnePlusOnePerTenHits_BackToOneAtTheCelebration() {
        assertEquals(1, FestiveRules.flakeTarget(0L))
        assertEquals(1, FestiveRules.flakeTarget(HITS_PER_FLAKE - 1L))
        assertEquals(2, FestiveRules.flakeTarget(HITS_PER_FLAKE.toLong()))
        assertEquals(12, FestiveRules.flakeTarget(HITS_PER_CELEBRATION - 1L))
        assertEquals(1, FestiveRules.flakeTarget(HITS_PER_CELEBRATION.toLong()))
    }

    @Test
    fun FlakeSpeed_InsideItsSpread_FasterAtTheTopLevel() {
        val slowest = FestiveRules.FLAKE_SPEED_BASE_DP_S * (1f - FestiveRules.FLAKE_SPEED_SPREAD)
        val fastest = FestiveRules.FLAKE_SPEED_TOP_DP_S * (1f + FestiveRules.FLAKE_SPEED_SPREAD)
        for (serial in 0 until FLAKES) {
            val base = FestiveRules.flakeSpeedDpS(SEED, serial, 0L)
            val top = FestiveRules.flakeSpeedDpS(SEED, serial, HITS_PER_CELEBRATION - 1L)
            assertTrue(base >= slowest * TOLERANCE && top <= fastest / TOLERANCE, "flake $serial $base $top")
            assertTrue(top > base, "flake $serial")
            assertEquals(base, FestiveRules.flakeSpeedDpS(SEED, serial, HITS_PER_CELEBRATION.toLong()))
        }
    }

    @Test
    fun SnowAlpha_FullUntilTheStop_ThenFadesToZero() {
        val stopNs = FestiveRules.SNOW_STOP_MS * NS_PER_MS
        val fadeNs = FestiveRules.SNOW_FADE_MS * NS_PER_MS
        assertEquals(1f, FestiveRules.snowAlpha(0L))
        assertEquals(1f, FestiveRules.snowAlpha(stopNs))
        assertEquals(0.5f, FestiveRules.snowAlpha(stopNs + fadeNs / 2), absoluteTolerance = 1e-6f)
        assertEquals(0f, FestiveRules.snowAlpha(stopNs + fadeNs))
        assertEquals(0f, FestiveRules.snowAlpha(stopNs + 2 * fadeNs))
        assertTrue(FestiveRules.isSnowing(stopNs - 1))
        assertTrue(!FestiveRules.isSnowing(stopNs))
    }

    @Test
    fun FlakeSizes_EveryStepUsed_FromTheSmallestToTheLargestScale() {
        val used = BooleanArray(FestiveRules.FLAKE_SIZES)
        for (serial in 0 until FLAKES) used[FestiveRules.flakeSize(SEED, serial)] = true
        assertTrue(used.all { it }, "size steps ${used.toList()}")
        assertEquals(FestiveRules.FLAKE_SIZE_MIN, FestiveRules.flakeScale(0))
        assertEquals(FestiveRules.FLAKE_SIZE_MAX, FestiveRules.flakeScale(FestiveRules.FLAKE_SIZES - 1))
    }

    @Test
    fun FlakeForms_EveryFormUsed_InRange() {
        val used = BooleanArray(FORMS)
        for (serial in 0 until FLAKES) used[FestiveRules.flakeForm(SEED, serial, FORMS)] = true
        assertTrue(used.all { it }, "forms ${used.toList()}")
        assertEquals(0, FestiveRules.flakeForm(SEED, 0, 1))
    }

    @Test
    fun FlakeX_StaysOnTheStage_SpreadsAcross_AndRepeats() {
        for (serial in 0 until FLAKES) {
            for (step in 0..TIME_STEPS) {
                val x = FestiveRules.flakeX(SEED, serial, step * TIME_STEP_NS)
                assertTrue(x >= 0f && x < 1f, "flake $serial x $x")
                assertEquals(x, FestiveRules.flakeX(SEED, serial, step * TIME_STEP_NS))
            }
        }
        val left = (0 until FLAKES).count { FestiveRules.flakeX(SEED, it, 0L) < 0.5f }
        assertTrue(left in FLAKES / 4..FLAKES * 3 / 4, "left half holds $left of $FLAKES")
        assertNotEquals(FestiveRules.flakeX(SEED, 0, 0L), FestiveRules.flakeX(SEED + 1, 0, 0L))
    }

    // Owner 2026-12-17: each flake turns very slowly, its own speed and way; the same flake at the same time has the same angle.
    @Test
    fun FlakeAngle_ZeroAtStart_SpeedInRange_BothWays_AndRepeats() {
        var clockwise = 0
        for (serial in 0 until FLAKES) {
            assertEquals(0f, abs(FestiveRules.flakeAngleDeg(SEED, serial, 0L)))
            val perSecond = FestiveRules.flakeAngleDeg(SEED, serial, NS_PER_S)
            assertTrue(
                abs(perSecond) >= FestiveRules.FLAKE_TURN_MIN_DEG_S && abs(perSecond) <= FestiveRules.FLAKE_TURN_MAX_DEG_S,
                "flake $serial turns $perSecond deg/s",
            )
            assertEquals(perSecond * 2f, FestiveRules.flakeAngleDeg(SEED, serial, 2 * NS_PER_S), absoluteTolerance = ANGLE_TOLERANCE)
            assertEquals(perSecond, FestiveRules.flakeAngleDeg(SEED, serial, NS_PER_S))
            if (perSecond > 0f) clockwise++
        }
        assertTrue(clockwise in FLAKES / 4..FLAKES * 3 / 4, "$clockwise of $FLAKES turn clockwise")
    }

    @Test
    fun LandHeight_InsideTheMound_HigherInTheMiddleThanAtTheEdges() {
        var middle = 0f
        var edges = 0f
        for (serial in 0 until FLAKES) {
            val height = FestiveRules.landHeight(SEED, serial)
            assertTrue(height >= 0f && height < 1f, "flake $serial height $height")
            val x = FestiveRules.flakeX(SEED, serial, 0L)
            if (x > 0.3f && x < 0.7f) middle = maxOf(middle, height) else edges = maxOf(edges, height)
        }
        assertTrue(middle > edges, "middle $middle edges $edges")
    }

    @Test
    fun Sparkles_StartAtTheCentre_AndEndInsideTheBurst() {
        for (i in 0 until SPARKLES) {
            // abs: a zero reach times a negative sine is -0.
            assertEquals(0f, abs(FestiveRules.sparkleDx(SEED, i, SPARKLES, 0f)))
            assertEquals(0f, abs(FestiveRules.sparkleDy(SEED, i, SPARKLES, 0f)))
            val dx = FestiveRules.sparkleDx(SEED, i, SPARKLES, 1f)
            val dy = FestiveRules.sparkleDy(SEED, i, SPARKLES, 1f)
            val reach = sqrt(dx * dx + dy * dy)
            assertTrue(reach >= FestiveRules.SPARKLE_MIN_REACH * TOLERANCE && reach <= 1f / TOLERANCE, "sparkle $i reach $reach")
        }
    }

    private companion object {
        const val SEED = 1225
        const val HALF_LIFE_REACH = 0.17677670f
        const val FLAKES = 64
        const val FORMS = 3
        const val SPARKLES = 14
        const val TIME_STEPS = 40
        const val TIME_STEP_NS = 370_000_000L
        const val TOLERANCE = 0.999f
        const val NS_PER_MS = 1_000_000L
        const val NS_PER_S = 1_000_000_000L
        const val ANGLE_TOLERANCE = 0.001f
    }

    // A trail dot's colour is a random pick over the whole palette, the same for the same dot (owner 2026-12-18, wave 8 P30).
    @Test
    fun TrailDotPick_SpreadsOverThePalette_SameDotSameColour() {
        val picks = List(600) { FestiveRules.trailDotPick(SEED, it, 6) }
        assertEquals((0 until 6).toSet(), picks.toSet())
        for (count in 1..6) for (serial in 0 until 100) assertTrue(FestiveRules.trailDotPick(SEED, serial, count) in 0 until count)
        assertEquals(picks[7], FestiveRules.trailDotPick(SEED, 7, 6))
        assertTrue(picks.groupingBy { it }.eachCount().values.all { it in 60..140 }, picks.groupingBy { it }.eachCount().toString())
    }

    // A hit flashes one garland bulb picked from the hit total: every bulb comes up, about evenly, and a total always picks the same one.
    @Test
    fun GarlandBulb_SpreadsOverAllBulbs_SameTotalSameBulb() {
        val bulbs = 21
        val picks = List(2_100) { FestiveRules.garlandBulb(it + 1L, bulbs) }
        assertEquals((0 until bulbs).toSet(), picks.toSet())
        assertTrue(picks.groupingBy { it }.eachCount().values.all { it in 50..150 }, picks.groupingBy { it }.eachCount().toString())
        assertEquals(picks[41], FestiveRules.garlandBulb(42L, bulbs))
        for (count in 1..bulbs) for (total in 0L until 100L) assertTrue(FestiveRules.garlandBulb(total, count) in 0 until count)
    }

    // A trail dot eases in: 0.5^2.5 of its reach at half its life, all of it at the end, slowest at the start (wave 8 P30).
    @Test
    fun TrailDotReach_SlowAtTheStart_FastAtTheEnd() {
        for (serial in 0 until 50) {
            val full = FestiveRules.trailDotReach(SEED, serial, 1f)
            assertTrue(full in 0.55f..1f, "dot $serial reach $full")
            assertEquals(0f, FestiveRules.trailDotReach(SEED, serial, 0f))
            assertEquals(full * HALF_LIFE_REACH, FestiveRules.trailDotReach(SEED, serial, 0.5f), 1e-5f)
            val early = FestiveRules.trailDotReach(SEED, serial, 0.1f)
            val late = full - FestiveRules.trailDotReach(SEED, serial, 0.9f)
            assertTrue(late > 5f * early, "dot $serial: the last tenth moves more than the first")
        }
    }

    @Test
    fun BannerLine_FirstCelebrationOnTheFirstLine_CyclesThroughTheLines() {
        assertEquals(0, FestiveRules.bannerLine(1))
        assertEquals(1, FestiveRules.bannerLine(2))
        assertEquals(FestiveRules.BANNER_LINES - 1, FestiveRules.bannerLine(FestiveRules.BANNER_LINES))
        assertEquals(0, FestiveRules.bannerLine(1 + FestiveRules.BANNER_LINES))
    }

    // The ride ends exactly at 1, which ends its loop, and never runs backwards.
    @Test
    fun SleighProgress_StartsAtZeroEndsExactlyAtOne_NeverBacks() {
        assertEquals(0f, FestiveRules.sleighProgress(0f))
        assertEquals(1f, FestiveRules.sleighProgress(1f))
        var previous = 0f
        for (step in 1..100) {
            val progress = FestiveRules.sleighProgress(step / 100f)
            assertTrue(progress >= previous, "step $step: $progress after $previous")
            previous = progress
        }
    }

    // The speed is 1 + SLEIGH_RIDE_SLOW cos(2 pi t): at the middle 1 - SLEIGH_RIDE_SLOW of the average, faster at the start.
    @Test
    fun SleighProgress_SlowsInTheMiddle_FastAtTheEnds() {
        val h = 0.001f
        fun speed(t: Float): Float = (FestiveRules.sleighProgress(t + h) - FestiveRules.sleighProgress(t - h)) / (2f * h)
        assertEquals(1f - FestiveRules.SLEIGH_RIDE_SLOW, speed(0.5f), 0.01f)
        assertTrue(speed(0.05f) > 1f, "speed at the start ${speed(0.05f)}")
    }
}
