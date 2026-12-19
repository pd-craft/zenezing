package com.pdcraft.zenezing.domain.presets

import com.pdcraft.zenezing.domain.bank.FIRST_BANK
import com.pdcraft.zenezing.domain.catalogue.FxCardId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

@Suppress("FunctionName")
class FactoryPresetsTests {
    private val factory = FactoryPresets.defaultLibrary()
    private val own =
        PresetDocument(
            id = PresetId("own"),
            name = PresetName.Default(1),
            pinned = false,
            bank = FIRST_BANK,
            visibleFxTabs = setOf(FxCardId.Input, FxCardId.Output),
        )

    @Test
    fun FillUp_PreC9FileWithThreeFavourites_AppendsTheFourthAfterOwnSounds() {
        val file = PresetLibrary(activeId = FactoryPresets.ID_MID_HANDPAN, presets = factory.presets.take(3) + own)

        val filled = FactoryPresets.fillUpFavourites(file, factory)

        val expectedIds =
            listOf(
                FactoryPresets.ID_MID_HANDPAN,
                FactoryPresets.ID_SAPE,
                FactoryPresets.ID_ELECTRO_FLUTE,
                own.id,
                FactoryPresets.ID_MID_HANDPAN_SHIMMER,
            )
        assertEquals(expectedIds, filled.presets.map { it.id })
        assertEquals(factory.presets.map { it.id }, filled.pinnedPresets().map { it.id })
        assertEquals(factory.presets.last(), filled.presets.last())
    }

    @Test
    fun FillUp_UnpinnedFactoryFavourite_IsPinnedInPlace() {
        val file =
            PresetLibrary(
                activeId = FactoryPresets.ID_MID_HANDPAN,
                presets =
                    listOf(
                        factory.presets[0],
                        factory.presets[1],
                        factory.presets[2].copy(pinned = false),
                        factory.presets[3].copy(pinned = false),
                    ),
            )

        val filled = FactoryPresets.fillUpFavourites(file, factory)

        assertEquals(file.presets.map { it.id }, filled.presets.map { it.id })
        assertEquals(PresetLibrary.MAX_PINNED_PRESETS, filled.pinnedPresets().size)
    }

    @Test
    fun FillUp_AlreadyFourPinned_ReturnsTheSameLibrary() {
        assertSame(factory, FactoryPresets.fillUpFavourites(factory, factory))
    }

    @Test
    fun FillUp_IdAlreadyPresent_NeverDuplicated() {
        val typed = own.copy(name = PresetName.Typed("Mine"))
        val file =
            PresetLibrary(
                activeId = typed.id,
                presets =
                    factory.presets.take(3) + factory.presets[3].copy(pinned = false) + typed,
            )

        val filled = FactoryPresets.fillUpFavourites(file, factory)

        assertEquals(file.presets.size, filled.presets.size)
        assertEquals(filled.presets.size, filled.presets.map { it.id }.toSet().size)
    }

    @Test
    fun FillUp_NoPinnedSound_AppendsFourFavouritesInFactoryOrder() {
        val file = PresetLibrary(activeId = own.id, presets = listOf(own))

        val filled = FactoryPresets.fillUpFavourites(file, factory)

        assertEquals(factory.presets.map { it.id }, filled.pinnedPresets().map { it.id })
        assertEquals(1 + PresetLibrary.MAX_PINNED_PRESETS, filled.presets.size)
    }

    @Test
    fun FillUp_ReadOnlyNewerSchema_ReturnsTheSameLibrary() {
        val file =
            PresetLibrary(activeId = own.id, presets = listOf(own)).copy(
                schemaVersion = PresetLibrary.CURRENT_SCHEMA_VERSION + 1,
                readOnlyNewerSchema = true,
            )

        assertSame(file, FactoryPresets.fillUpFavourites(file, factory))
    }
}
