package com.pdcraft.zenezing.domain.festive

// The ring of recent pad notes that endsWithSong reads: the k-th note played (k from 0) sits at index k % SONG_HISTORY.
// Longer than the longest song, so a whole song is always in the ring.
const val SONG_HISTORY = 64

// The songs' notes in order, as semitones above each song's key note. Each length is pinned by ChristmasSongsTests.
internal val CHRISTMAS_SONGS: List<IntArray> = listOf(
    // Kis karácsony, nagy karácsony: verse
    intArrayOf(
        0, -5, 0, 4, 2, 0, 2, 2, 0, -5, 0, 4, 2, 0, 2, 2,
        4, 5, 7, 0, 5, 4, 2, 2, 4, 5, 7, 0, 4, 2, 0, 0,
    ),
    // Mennyből az angyal: verse
    intArrayOf(
        0, 0, -1, 0, -5, 4, 4, 2, 4, 0, 4, 9, 7, 4, 9, 7,
        7, 7, 9, 7, 4, 5, 5, 7, 5, 2, 4, 2, 0, 4, 2, 0,
    ),
    // Hull a pelyhes: verse
    intArrayOf(
        0, 0, 7, 7, 9, 9, 7, 5, 5, 4, 4, 2, 2, 0, 0, 0,
        7, 7, 9, 9, 7, 5, 5, 4, 4, 2, 2, 0, 7, 7, 5, 5,
        4, 4, 2, 7, 7, 5, 5, 4, 4, 2, 0, 0, 7, 7, 9, 9,
        7, 5, 5, 4, 4, 2, 2, 0,
    ),
    // Jingle Bells: verse
    intArrayOf(
        -5, 4, 2, 0, -5, -5, -5, -5, 4, 2, 0, -3, -3, 5, 4, 2,
        -1, 7, 7, 5, 2, 4, -5, 4, 2, 0, -5, -5, 4, 2, 0, -3,
        -3, -3, 5, 4, 2, 7, 7, 7, 7, 9, 7, 5, 2, 0,
    ),
    // Jingle Bells: refrain, both halves
    intArrayOf(
        4, 4, 4, 4, 4, 4, 4, 7, 0, 2, 4, 5, 5, 5, 5, 5,
        4, 4, 4, 4, 4, 2, 2, 4, 2, 7, 4, 4, 4, 4, 4, 4,
        4, 7, 0, 2, 4, 5, 5, 5, 5, 5, 4, 4, 4, 4, 7, 7,
        5, 2, 0,
    ),
    // We Wish You a Merry Christmas: verse
    intArrayOf(
        -5, 0, 0, 2, 0, -1, -3, -3, -3, 2, 2, 4, 2, 0, -1, -5,
        -5, 4, 4, 5, 4, 2, 0, -3, -5, -5, -3, 2, -1, 0,
    ),
    // O Come, All Ye Faithful: verse with its refrain
    intArrayOf(
        0, 0, -5, 0, 2, -5, 4, 2, 4, 5, 4, 2, 0, 0, -1, -3,
        -1, 0, 2, 4, -1, -3, -5, -5, 7, 5, 4, 5, 4, 2, 4, 0,
        2, -1, -5, 0, 0, -1, 0, 2, 0, -5, 4, 4, 2, 4, 5, 4,
        2, 4, 5, 4, 2, 0, -1, 0, 5, 4, 2, 0, 0,
    ),
)

// [count] may exceed SONG_HISTORY (the ring has wrapped); the ring holds only the newest SONG_HISTORY notes, so each song must be shorter.
/** True when the newest [count] notes of the ring [notes] end one whole song of [CHRISTMAS_SONGS] in any key. */
fun endsWithSong(notes: IntArray, count: Int): Boolean {
    require(notes.size == SONG_HISTORY)
    for (index in CHRISTMAS_SONGS.indices) {
        if (ringEndsWith(CHRISTMAS_SONGS[index], notes, count)) return true
    }
    return false
}

// Compares from the newest note back: the newest note fixes the key, and the first mismatch ends the comparison.
private fun ringEndsWith(song: IntArray, notes: IntArray, count: Int): Boolean {
    if (count < song.size) return false
    val start = count - song.size
    val key = notes[(count - 1) % SONG_HISTORY] - song[song.size - 1]
    var j = song.size - 1
    while (j >= 0 && notes[(start + j) % SONG_HISTORY] == song[j] + key) j--
    return j < 0
}
