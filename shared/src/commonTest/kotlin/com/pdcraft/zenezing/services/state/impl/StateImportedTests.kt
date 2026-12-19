package com.pdcraft.zenezing.services.state.impl

import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.catalogue.ParameterId
import com.pdcraft.zenezing.domain.presets.FactoryPresets
import com.pdcraft.zenezing.domain.presets.PresetLibrary
import com.pdcraft.zenezing.domain.presets.PresetName
import com.pdcraft.zenezing.domain.settings.AnimationRate
import com.pdcraft.zenezing.domain.settings.Settings
import com.pdcraft.zenezing.domain.settings.ThemeMode
import com.pdcraft.zenezing.domain.touch.PadLayoutMode
import com.pdcraft.zenezing.services.state.api.Action
import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.PlayView
import com.pdcraft.zenezing.services.state.api.PresetsLoaded
import com.pdcraft.zenezing.services.state.api.ShowView
import com.pdcraft.zenezing.services.state.api.State
import com.pdcraft.zenezing.services.state.api.StateImported
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertSame

@Suppress("FunctionName")
class StateImportedTests {
    private val rows = ParameterCatalogue.rows
    private val factory = FactoryPresets.defaultLibrary()

    private fun id(key: String): ParameterId = ParameterCatalogue.find(rows, key)!!

    private fun applied(state: State, action: Action): State = assertIs<Result.Applied>(reduce(state, action)).state

    private fun loaded(): State = applied(State.initial(rows), PresetsLoaded(factory, factory))

    // The file's own library: its active Sound is the second one, renamed and with its own reverb mix.
    private val imported: PresetLibrary =
        factory.presets[1].let { second ->
            factory.copy(
                activeId = second.id,
                presets =
                    factory.presets.map {
                        if (it.id == second.id) it.copy(name = PresetName.Typed("Take"), rows = mapOf("reverb.mix" to 40f)) else it
                    },
            )
        }

    private val importedSettings = Settings(ThemeMode.Dark, padLayout = PadLayoutMode.WickiFull, animationRate = AnimationRate.Hz30)

    @Test
    fun StateImported_AppliesSettingsOutputRowsAndLibrary_BumpsBothRevisions() {
        val before = loaded()
        val after = applied(before, StateImported(importedSettings, lowCut = 1f, limiter = 0f, library = imported))
        assertEquals(importedSettings, after.settings)
        assertEquals(1f, after.base(id(ParameterCatalogue.KEY_OUTPUT_LOW_CUT)))
        assertEquals(0f, after.base(id(ParameterCatalogue.KEY_OUTPUT_LIMITER)))
        assertEquals(imported, after.presets.library)
        assertEquals(40f, after.base(id("reverb.mix")))
        assertEquals(before.presets.dirtyRevision + 1L, after.presets.dirtyRevision)
        assertEquals(before.presets.switchRevision + 1L, after.presets.switchRevision)
        assertSame(before.presets.factory, after.presets.factory)
    }

    // The same library and settings as loaded still count as changed: the revisions move, so persistence saves them.
    @Test
    fun StateImported_SameContentAsLoaded_IsStillApplied() {
        val before = loaded()
        val after = applied(before, StateImported(before.settings, lowCut = null, limiter = null, library = factory))
        assertEquals(before.presets.switchRevision + 1L, after.presets.switchRevision)
    }

    // A file without the two output keys reads them as their defaults (the state file format), not as the phone's current values.
    @Test
    fun StateImported_WithoutOutputRows_SetsTheirCatalogueDefaults() {
        val lowCut = id(ParameterCatalogue.KEY_OUTPUT_LOW_CUT)
        val limiter = id(ParameterCatalogue.KEY_OUTPUT_LIMITER)
        val changed = applied(loaded(), StateImported(importedSettings, lowCut = 1f, limiter = 0f, library = imported))
        val after = applied(changed, StateImported(importedSettings, lowCut = null, limiter = null, library = imported))
        assertEquals(rows[lowCut.index].default, after.base(lowCut))
        assertEquals(rows[limiter.index].default, after.base(limiter))
    }

    @Test
    fun StateImported_HidingTheViewOnScreen_ReturnsToStage() {
        val onPro = applied(loaded(), ShowView(PlayView.Pro, ActionSource.User))
        val after = applied(onPro, StateImported(Settings(showPro = false), lowCut = null, limiter = null, library = imported))
        assertEquals(PlayView.Stage, after.playView)
    }
}
