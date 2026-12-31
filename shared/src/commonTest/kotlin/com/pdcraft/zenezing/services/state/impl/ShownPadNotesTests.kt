package com.pdcraft.zenezing.services.state.impl

import com.pdcraft.zenezing.domain.bank.BankDefinition
import com.pdcraft.zenezing.domain.bank.BankFailure
import com.pdcraft.zenezing.domain.bank.BankId
import com.pdcraft.zenezing.domain.bank.ManifestParse
import com.pdcraft.zenezing.domain.bank.TestBank
import com.pdcraft.zenezing.domain.bank.manifestJson
import com.pdcraft.zenezing.domain.bank.parseManifest
import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.pitch.NO_MIDI
import com.pdcraft.zenezing.domain.touch.PadLayoutMode
import com.pdcraft.zenezing.services.state.api.Action
import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.BankApplied
import com.pdcraft.zenezing.services.state.api.BankLoadFailed
import com.pdcraft.zenezing.services.state.api.BankLoaded
import com.pdcraft.zenezing.services.state.api.BankPayload
import com.pdcraft.zenezing.services.state.api.RequestId
import com.pdcraft.zenezing.services.state.api.SelectBank
import com.pdcraft.zenezing.services.state.api.SetPadLayout
import com.pdcraft.zenezing.services.state.api.State
import com.pdcraft.zenezing.services.state.api.previewPad
import com.pdcraft.zenezing.services.state.api.shownPadNotes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.test.assertTrue

@Suppress("FunctionName")
class ShownPadNotesTests {
    private val start = State.initial(ParameterCatalogue.rows)

    private fun applied(state: State, action: Action): State = assertIs<Result.Applied>(reduce(state, action)).state

    private fun definition(test: TestBank): BankDefinition =
        assertIs<ManifestParse.Parsed>(parseManifest(manifestJson(test))).banks.single()

    /** [state] after [test]'s bank is requested, loaded and applied as request [request]. */
    private fun inEngine(state: State, test: TestBank, request: Long): State {
        val payload = object : BankPayload {
            override val definition = definition(test)
        }
        val loading = applied(state, SelectBank(BankId(test.id), ActionSource.User))
        val loaded = applied(loading, BankLoaded(payload, RequestId(request)))
        return applied(loaded, BankApplied(RequestId(request), ActionSource.Engine))
    }

    // No bank yet: every pad of the layout unpitched. Then the engine's bank's notes on the chosen layout, kept while another loads or
    // fails.
    @Test
    fun ShownNotes_FollowTheEngineBankAndTheLayout() {
        assertEquals(List(9) { NO_MIDI }, shownPadNotes(start))
        val tuned = inEngine(start, TestBank("t"), request = 1)
        assertEquals(listOf(65, 67, 69, 60, 62, 64, 55, 57, 59), shownPadNotes(tuned))
        val major = applied(tuned, SetPadLayout(PadLayoutMode.Major15, ActionSource.User))
        assertEquals(listOf(69, 71, 72, 74, 76, 60, 62, 64, 65, 67, 52, 53, 55, 57, 59), shownPadNotes(major))
        val loadingKit = applied(major, SelectBank(BankId("kit"), ActionSource.User))
        assertSame(major.engineBank, loadingKit.engineBank)
        val failed = applied(loadingKit, BankLoadFailed(BankId("kit"), BankFailure.InvalidClip, RequestId(2), ActionSource.Loader))
        assertSame(major.engineBank, failed.engineBank)
        val kit = inEngine(failed, TestBank("kit", pitched = false), request = 3)
        assertEquals(List(15) { NO_MIDI }, shownPadNotes(kit))
    }

    private fun onLayout(state: State, mode: PadLayoutMode): State =
        if (state.settings.padLayout == mode) state else applied(state, SetPadLayout(mode, ActionSource.User))

    // The Settings preview plays a pad the engine's bank sounds on every layout: a kit's pads are its own 9, a pitched bank's the layout's
    // centre.
    @Test
    fun PreviewPad_SoundsOnEveryLayout() {
        val kit = TestBank("kit", pitched = false)
        val kitState = inEngine(start, kit, request = 1)
        val pitchedState = inEngine(start, TestBank("t"), request = 1)
        for (mode in PadLayoutMode.entries) {
            val pad = previewPad(onLayout(kitState, mode)).value
            assertTrue(pad in 0 until definition(kit).pads.size, "$mode: the kit's preview pad $pad is not one of its pads")
            assertEquals(mode.centrePad, previewPad(onLayout(pitchedState, mode)), "$mode: a pitched bank previews the centre pad")
        }
    }
}
