package com.pdcraft.zenezing.ui.fx

import com.pdcraft.zenezing.domain.catalogue.FxCardId
import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.catalogue.ParameterId
import com.pdcraft.zenezing.services.state.api.staticCardsFor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@Suppress("FunctionName")
class CardLinesTests {
    private val rows = ParameterCatalogue.rows

    @Test
    fun OneColumn_EveryRowOnItsOwnLine() {
        assertEquals(
            listOf("reverb.size", "reverb.decay", "reverb.predelay", "reverb.tone", "reverb.mix", "switch:reverb.freeze"),
            linesOf(cardRowIds(FxCardId.Reverb), CardColumns.One),
        )
    }

    @Test
    fun TwoColumns_NeighbouringSlidersShareALine_AnOddOneStandsAlone() {
        assertEquals(
            listOf("reverb.size,reverb.decay", "reverb.predelay,reverb.tone", "reverb.mix", "switch:reverb.freeze"),
            linesOf(cardRowIds(FxCardId.Reverb), CardColumns.Two),
        )
    }

    @Test
    fun SwitchBetweenSliders_TheSlidersOnEachSideStartTheirOwnLines() {
        val ids = keysToIds("reverb.size", "reverb.freeze", "reverb.decay", "reverb.tone", "reverb.predelay")
        assertEquals(
            listOf("reverb.size", "switch:reverb.freeze", "reverb.decay,reverb.tone", "reverb.predelay"),
            linesOf(ids, CardColumns.Two),
        )
    }

    @Test
    fun InputVolume_ThePairIsOneRangeLineWhereItsMinStands() {
        val expected =
            listOf(
                "range:input.volume_min+input.volume_max",
                "input.damping",
                "choice:input.damping_curve",
                "input.choke",
                "choice:input.pad_buses",
            )
        assertEquals(expected, linesOf(cardRowIds(FxCardId.Input), CardColumns.One))
        assertEquals(expected, linesOf(cardRowIds(FxCardId.Input), CardColumns.Two))
    }

    @Test
    fun InputVolume_TheSlidersAfterTheRangeShareALine() {
        val ids =
            keysToIds(ParameterCatalogue.KEY_INPUT_VOLUME_MIN, ParameterCatalogue.KEY_INPUT_VOLUME_MAX, "input.damping", "input.choke")
        assertEquals(
            listOf("range:input.volume_min+input.volume_max", "input.damping,input.choke"),
            linesOf(ids, CardColumns.Two),
        )
    }

    @Test
    fun EveryRowOfEveryCard_IsOnExactlyOneLine() {
        val cards = staticCardsFor(rows)
        assertTrue(cards.any { it.rowIds.isNotEmpty() })
        for (card in cards) {
            for (columns in CardColumns.entries) {
                val covered = cardLines(rows, card.rowIds, columns).flatMap { idsOf(it, card.rowIds) }
                assertEquals(
                    card.rowIds.map { it.index }.sorted(),
                    covered.map { it.index }.sorted(),
                    "${card.id} in $columns",
                )
            }
        }
    }

    private fun cardRowIds(id: FxCardId): List<ParameterId> = staticCardsFor(rows).first { it.id == id }.rowIds

    private fun keysToIds(vararg keys: String): List<ParameterId> = keys.map { ParameterCatalogue.idOf(rows, it) }

    private fun keyOf(id: ParameterId): String = rows[id.index].key

    /** Each line as its rows' keys: a switch or a choice marked by its kind, the Input Volume's pair as one range. */
    private fun linesOf(rowIds: List<ParameterId>, columns: CardColumns): List<String> =
        cardLines(rows, rowIds, columns).map { line ->
            when (line) {
                is CardLine.Sliders -> line.indices.joinToString(",") { keyOf(rowIds[it]) }
                is CardLine.Switch -> "switch:" + keyOf(rowIds[line.index])
                is CardLine.Choice -> "choice:" + keyOf(rowIds[line.index])
                is CardLine.VolumeRange -> "range:" + keyOf(line.min) + "+" + keyOf(line.max)
            }
        }

    /** The row ids a line covers: the Input Volume's range covers both of its rows. */
    private fun idsOf(line: CardLine, rowIds: List<ParameterId>): List<ParameterId> =
        when (line) {
            is CardLine.Sliders -> line.indices.map { rowIds[it] }
            is CardLine.Switch -> listOf(rowIds[line.index])
            is CardLine.Choice -> listOf(rowIds[line.index])
            is CardLine.VolumeRange -> listOf(line.min, line.max)
        }
}
