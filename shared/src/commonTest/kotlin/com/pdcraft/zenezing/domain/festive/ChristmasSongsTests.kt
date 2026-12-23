package com.pdcraft.zenezing.domain.festive

import com.pdcraft.zenezing.domain.bank.layoutNotes
import com.pdcraft.zenezing.domain.touch.PadLayoutMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@Suppress("FunctionName")
class ChristmasSongsTests {
    private val keys = intArrayOf(60, 67)
    private val otherNotes = intArrayOf(64, 62, 71)

    // The notes as the store keeps them: the k-th played note at index k % SONG_HISTORY.
    private fun ringEnds(played: IntArray): Boolean {
        val ring = IntArray(SONG_HISTORY)
        for (k in played.indices) ring[k % SONG_HISTORY] = played[k]
        return endsWithSong(ring, played.size)
    }

    private fun inKey(song: IntArray, key: Int): IntArray = IntArray(song.size) { song[it] + key }

    @Test
    fun Matches_EverySong_InTwoKeys_AfterOtherNotes() {
        for (song in CHRISTMAS_SONGS) for (key in keys) {
            assertTrue(ringEnds(inKey(song, key)), "song of ${song.size} notes in key $key")
            assertTrue(ringEnds(otherNotes + inKey(song, key)), "after other notes, song of ${song.size} notes in key $key")
        }
    }

    @Test
    fun NoMatch_WrongNote_FirstMiddleOrLast() {
        for (song in CHRISTMAS_SONGS) for (at in intArrayOf(0, song.size / 2, song.size - 1)) {
            val played = inKey(song, 60)
            played[at] += 1
            assertFalse(ringEnds(played), "wrong note at $at of ${song.size}")
            // Played again without a mistake, the song starts again and matches.
            assertTrue(ringEnds(played + inKey(song, 60)), "song of ${song.size} again after a wrong note at $at")
        }
    }

    @Test
    fun NoMatch_MissingOrExtraNote() {
        for (song in CHRISTMAS_SONGS) {
            val played = inKey(song, 60)
            val middle = song.size / 2
            val missing = played.copyOfRange(0, middle) + played.copyOfRange(middle + 1, song.size)
            val extra = played.copyOfRange(0, middle) + played[middle] + played.copyOfRange(middle, song.size)
            assertFalse(ringEnds(missing), "one note missing from a song of ${song.size}")
            assertFalse(ringEnds(extra), "one note extra in a song of ${song.size}")
        }
    }

    @Test
    fun NoMatch_OneNoteShortOfItsEnd() {
        for (song in CHRISTMAS_SONGS) {
            val short = inKey(song, 60).copyOfRange(0, song.size - 1)
            assertFalse(ringEnds(short), "a song of ${song.size} notes, one short")
            assertFalse(ringEnds(otherNotes + short), "after other notes, a song of ${song.size} notes, one short")
        }
    }

    @Test
    fun Matches_RingHasWrapped() {
        // 100 notes first: the ring has wrapped, and the longest song runs over its end (index 63 to 0).
        val before = IntArray(100) { 60 + (it * 7) % 13 }
        for (song in CHRISTMAS_SONGS) assertTrue(ringEnds(before + inKey(song, 60)), "song of ${song.size} notes")
    }

    @Test
    fun FitsGrid3x3_InSomeKey() {
        val grid = layoutNotes(PadLayoutMode.Grid3x3)
        for (song in CHRISTMAS_SONGS) {
            assertTrue(grid.any { first -> song.all { note -> (note - song[0] + first) in grid } }, "song of ${song.size} notes")
        }
    }

    @Test
    fun Lengths_AreTheScoresNoteCounts() {
        assertEquals(listOf(32, 32, 56, 46, 51, 30, 61), CHRISTMAS_SONGS.map { it.size })
    }

    @Test
    fun EverySong_IsShorterThanTheRing() {
        for (song in CHRISTMAS_SONGS) assertTrue(song.size < SONG_HISTORY, "song of ${song.size} notes")
    }
}
