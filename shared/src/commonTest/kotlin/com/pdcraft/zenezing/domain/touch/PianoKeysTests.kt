package com.pdcraft.zenezing.domain.touch

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PianoKeysTests {
    // White keys 100 wide in every view, rows 200 high with black keys of 120, so black keys reach 31 to both sides of their line.
    private val wide = PianoKeys(PianoShown.Wide, width = 1500f, height = ROW, blackShare = SHARE)
    private val dense = PianoKeys(PianoShown.Dense, width = 2100f, height = ROW, blackShare = SHARE)
    private val twoRows = PianoKeys(PianoShown.TwoRows, width = 1100f, height = 2 * ROW, blackShare = SHARE)
    private val kit = PianoKeys(PianoShown.Kit, width = 900f, height = ROW, blackShare = SHARE)
    private val all = listOf(wide, dense, twoRows, kit)

    @Test
    fun eachViewHasItsKeysAndPads() {
        fun pads(keys: PianoKeys) = List(keys.keyCount) { keys.padOf(it).value }
        assertEquals((0..24).toList(), pads(wide))
        assertEquals((0..35).toList(), pads(dense))
        assertEquals((12..29) + (0..17), pads(twoRows), "the upper row first, an octave higher")
        assertEquals((0..8).toList(), pads(kit))
        assertEquals(listOf(1, 1, 2, 1), all.map { it.rowCount })
    }

    @Test
    fun blackKeysAreThePianosAndAKitHasNone() {
        val octave = listOf(1, 3, 6, 8, 10)
        fun blacks(keys: PianoKeys) = (0 until keys.keyCount).filter { keys.isBlack(it) }
        assertEquals(octave + octave.map { it + 12 }, blacks(wide))
        assertEquals(octave + octave.map { it + 12 } + octave.map { it + 24 }, blacks(dense))
        val row = octave + listOf(13, 15)
        assertEquals(row + row.map { it + 18 }, blacks(twoRows))
        assertEquals(emptyList(), blacks(kit))
    }

    @Test
    fun everyTapPointPlaysItsKeyInTheMiddleOfItsStrengthRange() {
        for (keys in all) {
            for (key in 0 until keys.keyCount) {
                val x = keys.tapX(key)
                val y = keys.tapY(key)
                assertEquals(key, keys.keyAt(x, y), "${keys.shown}, key $key")
                assertEquals(0.5f, keys.heightAt(key, y), TOLERANCE, "${keys.shown}, key $key")
            }
        }
    }

    @Test
    fun keysLieWhereTheyPlay() {
        for (keys in all) {
            for (key in 0 until keys.keyCount) {
                val name = "${keys.shown}, key $key"
                val y = keys.top(key) + if (keys.isBlack(key)) 1f else keys.keyHeight(key) - 1f
                val right = keys.left(key) + keys.keyWidth(key)
                assertEquals(key, keys.keyAt(keys.left(key) + 1f, y), "$name, left side")
                assertEquals(key, keys.keyAt(right - 1f, y), "$name, right side")
                assertTrue(keys.keyAt(keys.left(key) - 1f, y) != key, "$name, left of it")
                assertTrue(keys.keyAt(right + 1f, y) != key, "$name, right of it")
            }
        }
    }

    @Test
    fun aBlackKeyLiesOverItsTwoWhiteNeighbours() {
        assertEquals(69f, wide.left(1), TOLERANCE)
        assertEquals(62f, wide.keyWidth(1), TOLERANCE)
        assertEquals(120f, wide.keyHeight(1), TOLERANCE)
        assertEquals(1, wide.keyAt(70f, 119f), "over C")
        assertEquals(1, wide.keyAt(130f, 119f), "over D")
        assertEquals(0, wide.keyAt(68f, 119f), "left of it")
        assertEquals(2, wide.keyAt(132f, 119f), "right of it")
        assertEquals(0, wide.keyAt(70f, 121f), "below it")
        assertEquals(2, wide.keyAt(130f, 121f), "below it")
    }

    @Test
    fun aTouchBetweenTwoKeysPlaysTheNearerOne() {
        assertEquals(4, wide.keyAt(299f, 1f), "E, no black key beside F")
        assertEquals(5, wide.keyAt(301f, 1f), "F")
        assertEquals(11, wide.keyAt(699f, 1f), "B, no black key beside C")
        assertEquals(12, wide.keyAt(701f, 1f), "C")
        assertEquals(0, wide.keyAt(99f, 199f), "C, below the black key")
        assertEquals(2, wide.keyAt(101f, 199f), "D, below the black key")
        assertEquals(3, kit.keyAt(399f, 1f))
        assertEquals(4, kit.keyAt(401f, 1f))
    }

    @Test
    fun theCanvasEdgeCountsAsInsideAndBeyondItNothingPlays() {
        for (keys in all) {
            val lastInRow = keys.keyCount / keys.rowCount - 1
            assertEquals(0, keys.keyAt(0f, 0f), "${keys.shown}, top left")
            assertEquals(lastInRow, keys.keyAt(keys.width, 0f), "${keys.shown}, top right")
            assertEquals(keys.keyCount - 1, keys.keyAt(keys.width, keys.height), "${keys.shown}, bottom right")
            assertEquals(NO_KEY, keys.keyAt(-0.5f, 1f))
            assertEquals(NO_KEY, keys.keyAt(keys.width + 0.5f, 1f))
            assertEquals(NO_KEY, keys.keyAt(1f, -0.5f))
            assertEquals(NO_KEY, keys.keyAt(1f, keys.height + 0.5f))
            assertEquals(NO_KEY, keys.keyAt(Float.NaN, 1f))
            assertEquals(NO_KEY, keys.keyAt(1f, Float.NaN))
        }
    }

    @Test
    fun eachOfTheTwoRowsHasItsOwnBlackKeysAndStrength() {
        assertEquals(0, twoRows.keyAt(1f, 199f), "upper row, its bottom")
        assertEquals(18, twoRows.keyAt(1f, 201f), "lower row, its top")
        assertEquals(1, twoRows.keyAt(100f, 119f), "upper row, black")
        assertEquals(19, twoRows.keyAt(100f, 319f), "lower row, black")
        assertEquals(18, twoRows.keyAt(99f, 321f), "lower row, below the black key")
        assertEquals(0f, twoRows.heightAt(0, 200f), TOLERANCE)
        assertEquals(1f, twoRows.heightAt(18, 320f), TOLERANCE)
        assertEquals(0f, twoRows.heightAt(18, 400f), TOLERANCE)
        assertEquals(0f, twoRows.heightAt(19, 320f), TOLERANCE)
    }

    @Test
    fun theBottomOfAKeyIsItsLoudestEnd() {
        fun strength(keys: PianoKeys, key: Int, y: Float) =
            HitStrength.forTouch(keys.heightAt(key, y), minVelocity = HitStrength.MIN, maxVelocity = HitStrength.MAX)
        assertEquals(HitStrength.MAX, strength(wide, key = 0, y = 200f), "white, bottom")
        assertEquals(HitStrength.MIN, strength(wide, key = 0, y = 120f), "white, where the black keys end")
        assertEquals(HitStrength.MIN, strength(wide, key = 0, y = 10f), "white, beside the black keys")
        assertEquals(HitStrength.MAX, strength(wide, key = 1, y = 120f), "black, bottom")
        assertEquals(HitStrength.MIN, strength(wide, key = 1, y = 0f), "black, top")
        assertEquals(HitStrength.MAX, strength(kit, key = 0, y = 200f), "kit, bottom")
        assertEquals(HitStrength.MIN, strength(kit, key = 0, y = 0f), "kit, top")
        assertEquals(0.25f, wide.heightAt(0, 180f), TOLERANCE, "white, a quarter up its free part")
        assertEquals(0.25f, wide.heightAt(1, 90f), TOLERANCE, "black, a quarter up its length")
        assertEquals(0.25f, kit.heightAt(0, 150f), TOLERANCE, "kit, a quarter up its length")
    }

    @Test
    fun aCanvasOfNoSizeGivesNoNaN() {
        for (shown in PianoShown.entries) {
            val keys = PianoKeys(shown, width = 0f, height = 0f, blackShare = SHARE)
            assertEquals(0, keys.keyAt(0f, 0f), "$shown")
            for (key in 0 until keys.keyCount) {
                val values =
                    listOf(
                        keys.left(key), keys.top(key), keys.keyWidth(key), keys.keyHeight(key),
                        keys.tapX(key), keys.tapY(key), keys.heightAt(key, 0f),
                    )
                assertFalse(values.any { it.isNaN() }, "$shown, key $key: $values")
            }
        }
    }

    private companion object {
        const val ROW = 200f
        const val SHARE = 0.6f
        const val TOLERANCE = 1e-4f
    }
}
