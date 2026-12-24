package com.pdcraft.zenezing.ui.instrument

import androidx.compose.runtime.mutableLongStateOf
import com.pdcraft.zenezing.domain.festive.FestiveRules
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@Suppress("FunctionName")
class SnowFieldTests {
    private fun field(capacity: Int = SLOTS) = SnowField(capacity, SEED).also { it.resize(HEIGHT_PX, DENSITY, FLAKE_PX) }

    private fun SnowField.used(): Int = (0 until capacity).count { isUsed(it) }

    private fun SnowField.inAir(nowNs: Long): Int = (0 until capacity).count { isUsed(it) && !isLanded(it, nowNs) }

    // One frame of falling snow, as the snow layer runs it.
    private fun SnowField.fall(nowNs: Long, total: Long) {
        end(nowNs)
        spawn(nowNs, total)
    }

    // A minute of frames at the cycle's top total: flakes fall, land and end.
    private fun SnowField.play(): Long {
        var nowNs = 0L
        repeat(FRAMES) {
            fall(nowNs, TOP_TOTAL)
            nowNs += FRAME_NS
        }
        return nowNs
    }

    @Test
    fun FirstStep_StartsOneFlake_AboveTheTop() {
        val snow = field()
        snow.fall(0L, 0L)
        assertEquals(1, snow.used())
        val slot = (0 until snow.capacity).first { snow.isUsed(it) }
        assertTrue(snow.yPx(slot, 0L) < 0f, "starts at ${snow.yPx(slot, 0L)}")
    }

    @Test
    fun FallingFlakes_NeverMoreThanTheTarget() {
        val snow = field()
        var nowNs = 0L
        repeat(FRAMES) {
            snow.fall(nowNs, TOP_TOTAL)
            assertTrue(snow.inAir(nowNs) <= FestiveRules.flakeTarget(TOP_TOTAL), "in air ${snow.inAir(nowNs)} at $nowNs")
            nowNs += FRAME_NS
        }
        assertTrue(snow.inAir(nowNs) > 1, "in air ${snow.inAir(nowNs)}")
    }

    @Test
    fun Hits_EachHitOfAStepStartsAFlake() {
        val snow = field()
        repeat(CHORD_HITS) { snow.hit(0L, TOP_TOTAL) }
        assertEquals(CHORD_HITS, snow.used())
    }

    // The chord's last finger brings the celebration, so the hits since it are 0 again; the session total goes on.
    @Test
    fun NewHits_EachStartsOneFlakeOnce_AlsoAtACelebration() {
        val snow = field()
        var total = HITS_BEFORE_THE_LAYER
        var cycle = HITS_BEFORE_THE_LAYER
        val seen = mutableLongStateOf(total)
        val step = { hitFlakes(snow, 0L, { total }, seen, { cycle }) }
        assertEquals(0L, step(), "hits before the layer")
        total += CHORD_HITS
        cycle = 0L
        assertEquals(CHORD_HITS.toLong(), step(), "the chord")
        assertEquals(0L, step(), "the chord again")
        assertEquals(CHORD_HITS, snow.used())
    }

    @Test
    fun Hits_AFullFieldDropsTheRest() {
        val snow = field(capacity = 2)
        repeat(CHORD_HITS) { snow.hit(0L, TOP_TOTAL) }
        assertEquals(2, snow.used())
    }

    @Test
    fun HitFlakesInTheAir_LeaveTheTargetToTheCount() {
        val snow = field()
        var nowNs = 0L
        repeat(FestiveRules.flakeTarget(0L) + 1) {
            snow.hit(nowNs, 0L)
            nowNs += FRAMES_PER_S * FRAME_NS
        }
        val hitFlakes = snow.used()
        snow.spawn(nowNs, 0L)
        assertEquals(hitFlakes + 1, snow.used())
    }

    @Test
    fun Flake_LivesItsShareOfItsFall_FadingOverItsLastSeconds() {
        val snow = field(capacity = 1)
        snow.fall(0L, 0L)
        val serial = snow.serial(0)
        val fadeNs = snow.nextFadeNs()
        val endNs = fadeNs + FestiveRules.FLAKE_FADE_MS * NS_PER_MS
        val fallNs = snow.movedNs(0, Long.MAX_VALUE)
        assertEquals(FestiveRules.flakeLife(SEED, serial), endNs.toFloat() / fallNs, absoluteTolerance = LIFE_TOLERANCE)
        assertEquals(1f, snow.fade(0, fadeNs))
        assertEquals(0.5f, snow.fade(0, (fadeNs + endNs) / 2), absoluteTolerance = 1e-3f)
        snow.fall(endNs - 1, 0L)
        assertEquals(serial, snow.serial(0))
        // Ended: the slot is free or holds a new flake.
        snow.fall(endNs, 0L)
        assertTrue(!snow.isUsed(0) || snow.serial(0) != serial)
    }

    @Test
    fun LandedFlakes_LieInsideTheMound() {
        val snow = field()
        val nowNs = snow.play()
        val landed = (0 until snow.capacity).filter { snow.isUsed(it) && snow.isLanded(it, nowNs) }
        assertTrue(landed.isNotEmpty(), "none landed")
        val top = HEIGHT_PX - snow.moundTopPx - FLAKE_PX * FestiveRules.FLAKE_SIZE_MAX
        for (slot in landed) {
            val y = snow.yPx(slot, nowNs)
            assertTrue(y <= HEIGHT_PX && y >= top, "slot $slot lies at $y")
            assertEquals(y, snow.yPx(slot, nowNs + FRAME_NS))
        }
    }

    @Test
    fun Stopping_DropsTheFlakesInTheAir_KeepsTheLanded() {
        val snow = field()
        val nowNs = snow.play()
        val landed = snow.used() - snow.inAir(nowNs)
        assertTrue(landed > 0 && snow.inAir(nowNs) > 0, "landed $landed in air ${snow.inAir(nowNs)}")
        snow.dropFalling(nowNs)
        assertEquals(landed, snow.used())
    }

    @Test
    fun AFullField_StartsNoFlake() {
        val snow = field(capacity = 1)
        snow.fall(0L, TOP_TOTAL)
        val serial = snow.serial(0)
        snow.hit(FRAME_NS, TOP_TOTAL)
        snow.fall(2 * FRAME_NS, TOP_TOTAL)
        assertEquals(1, snow.used())
        assertEquals(serial, snow.serial(0))
    }

    private companion object {
        // The layer's own: FestiveSnow.kt SNOW_SEED and SNOW_SLOTS.
        const val SEED = 1225
        const val SLOTS = 96
        const val HEIGHT_PX = 2400f
        const val DENSITY = 2.625f
        const val FLAKE_PX = 36f
        const val FRAME_NS = 16_666_667L
        const val FRAMES_PER_S = 60
        // Hits played in one grid step: a chord.
        const val CHORD_HITS = 3
        const val HITS_BEFORE_THE_LAYER = 7L
        // 60 s of frames: long enough for flakes to land, lie and end.
        const val FRAMES = 3_600
        const val TOP_TOTAL = FestiveRules.HITS_PER_CELEBRATION - 1L
        const val NS_PER_MS = 1_000_000L
        const val LIFE_TOLERANCE = 1e-4f
    }
}
