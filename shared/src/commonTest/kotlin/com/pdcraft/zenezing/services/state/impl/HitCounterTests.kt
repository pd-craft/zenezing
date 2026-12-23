package com.pdcraft.zenezing.services.state.impl

import com.pdcraft.zenezing.domain.bank.layoutNotes
import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.festive.CHRISTMAS_SONGS
import com.pdcraft.zenezing.domain.festive.FestiveRules
import com.pdcraft.zenezing.domain.festive.FestiveRules.HITS_PER_CELEBRATION
import com.pdcraft.zenezing.domain.touch.PadConfig
import com.pdcraft.zenezing.domain.touch.PadIndex
import com.pdcraft.zenezing.domain.touch.PadLayoutMode
import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.Celebrate
import com.pdcraft.zenezing.services.state.api.PadHit
import com.pdcraft.zenezing.services.state.api.SetPadLayout
import com.pdcraft.zenezing.services.state.api.State
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertSame

@Suppress("FunctionName")
class HitCounterTests {
    private val store = testStore(ParameterCatalogue.rows)

    private fun hit(pad: Int, times: Int = 1) = repeat(times) { store.dispatch(PadHit(PadIndex(pad), ActionSource.User)) }

    private fun play(pads: List<Int>) = pads.forEach { hit(it) }

    private fun playBank(id: String, pitched: Boolean) {
        store.loadBank(id, pitched)
        store.applyBank()
    }

    private fun setLayout(layout: PadLayoutMode) = store.dispatch(SetPadLayout(layout, ActionSource.User))

    private fun assertCelebrations(expected: Int, message: String? = null) = assertEquals(expected, store.state.value.celebration, message)

    // The pads of [song] on [layout], in the first key that has all its notes there.
    private fun padsOf(song: IntArray, layout: PadLayoutMode = PadLayoutMode.Grid3x3): List<Int> {
        val notes = layoutNotes(layout)
        val key = (notes.min()..notes.max()).first { key -> song.all { it + key in notes } }
        return song.map { notes.indexOf(it + key) }
    }

    @Test
    fun PadHit_CountsPerPadAndInTotal_WithoutANewState() {
        val before = store.state.value
        hit(PAD_A, times = 3)
        hit(PAD_B)
        assertEquals(3, store.hits.count(PadIndex(PAD_A)))
        assertEquals(1, store.hits.count(PadIndex(PAD_B)))
        assertEquals(0, store.hits.count(PadIndex(PAD_C)))
        assertEquals(4L, store.hits.total)
        assertSame(before, store.state.value)
    }

    @Test
    fun PadHit_OnNoPad_IsRefused_AndCountsNothing() {
        val failures = ArrayList<Exception>()
        val release = testStore(ParameterCatalogue.rows, failures = failures::add, checksState = false)
        for (pad in listOf(-1, PadConfig.MAX_PAD_COUNT)) release.dispatch(PadHit(PadIndex(pad), ActionSource.User))
        assertEquals(0L, release.hits.total)
        assertEquals(1, failures.size)
        release.dispatch(PadHit(PadIndex(PadConfig.MAX_PAD_COUNT - 1), ActionSource.User))
        assertEquals(1L, release.hits.total)
    }

    @Test
    fun TheCelebrationHit_DispatchesCelebrateWithItsIndex() {
        for (index in 1..3) {
            hit(PAD_A, times = HITS_PER_CELEBRATION - 1)
            assertEquals(index - 1, store.state.value.celebration)
            assertEquals(HITS_PER_CELEBRATION - 1L, store.hits.cycleHits)
            hit(PAD_B)
            assertEquals(index, store.state.value.celebration)
            assertEquals(0L, store.hits.cycleHits)
            assertEquals(index.toLong() * HITS_PER_CELEBRATION, store.hits.total)
        }
    }

    @Test
    fun Celebrated_InMidCount_PutsTheNextCelebrationAFullCountAway_AndTheSnowAtItsStart() {
        hit(PAD_A, times = HITS_PER_CELEBRATION / 2)
        store.hits.celebrated()
        assertEquals(0f, FestiveRules.snowLevel(store.hits.cycleHits))
        assertEquals(1, FestiveRules.flakeTarget(store.hits.cycleHits))
        hit(PAD_A, times = HITS_PER_CELEBRATION - 1)
        assertEquals(0, store.state.value.celebration)
        hit(PAD_A)
        assertEquals(1, store.state.value.celebration)
    }

    @Test
    fun TheCelebrationHit_StartsEveryPadsCountSinceCelebrationAgain_KeepsTheCounts() {
        hit(PAD_A, times = 3)
        hit(PAD_B, times = HITS_PER_CELEBRATION - 4)
        assertEquals(3, store.hits.sinceCelebration(PadIndex(PAD_A)))
        hit(PAD_B)
        assertEquals(0, store.hits.sinceCelebration(PadIndex(PAD_A)))
        assertEquals(0, store.hits.sinceCelebration(PadIndex(PAD_B)))
        assertEquals(3, store.hits.count(PadIndex(PAD_A)))
        hit(PAD_A)
        assertEquals(1, store.hits.sinceCelebration(PadIndex(PAD_A)))
        store.dispatch(SetPadLayout(OTHER_LAYOUT, ActionSource.User))
        assertEquals(0, store.hits.sinceCelebration(PadIndex(PAD_A)))
    }

    @Test
    fun LayoutChange_ResetsThePadCounts_KeepsTheTotalAndTheCelebrationCounter() {
        hit(PAD_A, times = 5)
        store.dispatch(SetPadLayout(OTHER_LAYOUT, ActionSource.User))
        assertEquals(0, store.hits.count(PadIndex(PAD_A)))
        assertEquals(5L, store.hits.total)
        assertEquals(5L, store.hits.cycleHits)
        hit(PAD_A)
        assertEquals(1, store.hits.count(PadIndex(PAD_A)))
    }

    @Test
    fun SameLayout_KeepsThePadCounts() {
        store.dispatch(SetPadLayout(OTHER_LAYOUT, ActionSource.User))
        hit(PAD_A, times = 2)
        store.dispatch(SetPadLayout(OTHER_LAYOUT, ActionSource.User))
        assertEquals(2, store.hits.count(PadIndex(PAD_A)))
    }

    // Every song, and at once again: its last hit celebrates, no hit before it.
    @Test
    fun ASong_CelebratesOnItsLastNote_AndAgainWhenPlayedAgain() {
        playBank("tuned", pitched = true)
        var celebrations = 0
        for ((index, song) in CHRISTMAS_SONGS.withIndex()) {
            repeat(2) {
                play(padsOf(song).dropLast(1))
                assertCelebrations(celebrations, "song $index before its last note")
                hit(padsOf(song).last())
                assertCelebrations(++celebrations, "song $index")
                assertEquals(0L, store.hits.cycleHits)
            }
        }
    }

    // SONG begins on the note it ends on, so without the clearing its other notes alone would end it again.
    @Test
    fun ASongsLastNote_BeginsNoSong() {
        playBank("tuned", pitched = true)
        play(SONG_PADS)
        assertEquals(SONG_PADS.first(), SONG_PADS.last())
        play(SONG_PADS.drop(1))
        assertCelebrations(1)
    }

    @Test
    fun AfterASong_TheCountedCelebrationIsAFullCountAway() {
        playBank("tuned", pitched = true)
        hit(PAD_A, times = 10)
        play(SONG_PADS)
        assertCelebrations(1)
        hit(PAD_A, times = HITS_PER_CELEBRATION - 1)
        assertCelebrations(1)
        hit(PAD_A)
        assertCelebrations(2)
    }

    @Test
    fun ASongWithAWrongNote_CelebratesNothing() {
        playBank("tuned", pitched = true)
        val middle = SONG_PADS.size / 2
        play(SONG_PADS.take(middle) + (SONG_PADS[middle] + 1) % PadLayoutMode.Grid3x3.padCount + SONG_PADS.drop(middle + 1))
        assertCelebrations(0)
        play(SONG_PADS)
        assertCelebrations(1)
    }

    @Test
    fun ALayoutChange_InMidSong_DropsTheSong() {
        playBank("tuned", pitched = true)
        play(SONG_PADS.take(HALF))
        setLayout(OTHER_LAYOUT)
        setLayout(PadLayoutMode.Grid3x3)
        play(SONG_PADS.drop(HALF))
        assertCelebrations(0)
    }

    @Test
    fun ASong_OnAnotherLayout_IsReadFromThatLayoutsPads() {
        playBank("tuned", pitched = true)
        setLayout(OTHER_LAYOUT)
        play(SONG_PADS)
        assertCelebrations(0)
        play(padsOf(CHRISTMAS_SONGS[0], OTHER_LAYOUT))
        assertCelebrations(1)
    }

    @Test
    fun ASong_OnTheBankAndLayoutTheStoreStartsWith_Celebrates() {
        playBank("tuned", pitched = true)
        setLayout(OTHER_LAYOUT)
        val started = testStore(ParameterCatalogue.rows, initial = store.state.value)
        padsOf(CHRISTMAS_SONGS[0], OTHER_LAYOUT).forEach { started.dispatch(PadHit(PadIndex(it), ActionSource.User)) }
        assertEquals(1, started.state.value.celebration)
    }

    @Test
    fun ASong_OnAnUnpitchedOrNoBank_CelebratesNothing() {
        play(SONG_PADS)
        playBank("kit", pitched = false)
        play(SONG_PADS)
        assertCelebrations(0)
    }

    @Test
    fun AHitWithoutANote_InMidSong_DropsTheSong() {
        playBank("tuned", pitched = true)
        play(SONG_PADS.take(HALF))
        playBank("kit", pitched = false)
        hit(PAD_A)
        playBank("tuned", pitched = true)
        play(SONG_PADS.drop(HALF))
        assertCelebrations(0)
    }

    // The notes are the engine's bank's: a kit still loading silences no note, and another pitched bank plays the same ones.
    @Test
    fun ABankChange_InMidSong_KeepsTheSong_WhileTheHitsHaveNotes() {
        playBank("tuned", pitched = true)
        play(SONG_PADS.take(HALF))
        playBank("other", pitched = true)
        store.loadBank("kit", pitched = false)
        play(SONG_PADS.drop(HALF))
        assertCelebrations(1)
        store.applyBank()
        play(SONG_PADS)
        assertCelebrations(1)
    }

    @Test
    fun ACountedCelebration_InMidSong_KeepsTheSong() {
        playBank("tuned", pitched = true)
        hit(PAD_A, times = HITS_PER_CELEBRATION - HALF)
        play(SONG_PADS.take(HALF))
        assertCelebrations(1)
        play(SONG_PADS.drop(HALF))
        assertCelebrations(2)
        assertEquals(0L, store.hits.cycleHits)
    }

    @Test
    fun ASongsLastNote_ThatIsTheCountedHit_CelebratesOnce_AndEndsTheSong() {
        playBank("tuned", pitched = true)
        hit(PAD_A, times = HITS_PER_CELEBRATION - SONG_PADS.size)
        play(SONG_PADS.dropLast(1))
        assertEquals(HITS_PER_CELEBRATION - 1L, store.hits.cycleHits)
        assertCelebrations(0)
        hit(SONG_PADS.last())
        assertCelebrations(1)
        assertEquals(0L, store.hits.cycleHits)
        play(SONG_PADS.drop(1))
        assertCelebrations(1)
    }

    @Test
    fun Reduce_Celebrate_AppliesANewerIndexOnly() {
        val start = State.initial(ParameterCatalogue.rows)
        val first = assertIs<Result.Applied>(reduce(start, Celebrate(1, ActionSource.User))).state
        assertEquals(1, first.celebration)
        assertSame(Result.NoChange, reduce(first, Celebrate(1, ActionSource.User)))
        assertSame(Result.NoChange, reduce(first, Celebrate(0, ActionSource.User)))
        assertEquals(3, assertIs<Result.Applied>(reduce(first, Celebrate(3, ActionSource.User))).state.celebration)
    }

    private companion object {
        // CHRISTMAS_SONGS[0] in C on the 3 × 3 grid (rows from the top: F4 G4 A4, C4 D4 E4, G3 A3 B3).
        val SONG_PADS =
            listOf(3, 6, 3, 5, 4, 3, 4, 4, 3, 6, 3, 5, 4, 3, 4, 4, 5, 0, 1, 3, 0, 5, 4, 4, 5, 0, 1, 3, 5, 4, 3, 3)
        const val HALF = 16
        const val PAD_A = 0
        const val PAD_B = 4
        const val PAD_C = 8
        val OTHER_LAYOUT = PadLayoutMode.Major15
    }
}
