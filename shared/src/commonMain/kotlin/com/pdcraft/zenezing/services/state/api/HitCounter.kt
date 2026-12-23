package com.pdcraft.zenezing.services.state.api

import com.pdcraft.zenezing.domain.festive.SONG_HISTORY
import com.pdcraft.zenezing.domain.festive.endsWithSong
import com.pdcraft.zenezing.domain.pitch.NO_MIDI
import com.pdcraft.zenezing.domain.touch.PadIndex

/**
 * Hits played this session, per pad and in total, and the newest hits' notes in order; only the store counts. Read in draw and frame
 * code and by StateFilePersistence.
 */
// main thread only. Beside State, not in it: a hit publishes no state (no copy, no reduce, no flush next to the note path).
class HitCounter internal constructor(padCount: Int) {
    private val counts = IntArray(padCount)
    private val sinceCelebrationCounts = IntArray(padCount)

    // The ring endsWithSong reads, and the notes played since it was cleared.
    private val songNotes = IntArray(SONG_HISTORY)
    private var songNoteCount = 0

    /** Every hit this session; a layout change keeps it. */
    var total: Long = 0L
        private set

    /** Hits on all pads since the last celebration (or since the session began); a layout change keeps it. */
    var cycleHits: Long = 0L
        private set

    /** Hits on [pad] since the session or the last layout change began. */
    fun count(pad: PadIndex): Int = counts[pad.value]

    /** Hits on [pad] since the last celebration (or since the session or the last layout change began, if later). */
    fun sinceCelebration(pad: PadIndex): Int = sinceCelebrationCounts[pad.value]

    /** Counts a played hit on [pad]; returns the new [cycleHits]. */
    internal fun countHit(pad: PadIndex): Long {
        counts[pad.value]++
        sinceCelebrationCounts[pad.value]++
        total++
        return ++cycleHits
    }

    /** Adds a played hit's [note] before pitch; true when it ends a Christmas song. That song or a hit without a note clears the notes. */
    internal fun endsSong(note: Int): Boolean {
        if (note == NO_MIDI) {
            songNoteCount = 0
            return false
        }
        songNotes[songNoteCount % SONG_HISTORY] = note
        songNoteCount++
        val ended = endsWithSong(songNotes, songNoteCount)
        if (ended) songNoteCount = 0
        return ended
    }

    /** A celebration: the counts since the last one, of all pads and of each, start again; a song under way goes on. */
    internal fun celebrated() {
        cycleHits = 0L
        sinceCelebrationCounts.fill(0)
    }

    /** A layout change: a pad index now means another note, so its counts start again, and a song under way is dropped. */
    internal fun resetPads() {
        counts.fill(0)
        sinceCelebrationCounts.fill(0)
        songNoteCount = 0
    }
}
