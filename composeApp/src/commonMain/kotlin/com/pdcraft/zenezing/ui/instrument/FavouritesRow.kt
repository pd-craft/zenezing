package com.pdcraft.zenezing.ui.instrument

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.pdcraft.zenezing.domain.bank.BankId
import com.pdcraft.zenezing.domain.presets.PresetDocument
import com.pdcraft.zenezing.domain.presets.PresetId
import com.pdcraft.zenezing.domain.presets.PresetName
import com.pdcraft.zenezing.ui.components.FavouriteButton
import com.pdcraft.zenezing.ui.markers.UiLog
import com.pdcraft.zenezing.ui.markers.rememberUiLineWriter
import com.pdcraft.zenezing.ui.markers.uiTarget
import com.pdcraft.zenezing.ui.resources.Res
import com.pdcraft.zenezing.ui.resources.bank_loading
import com.pdcraft.zenezing.ui.resources.bank_unknown
import com.pdcraft.zenezing.ui.resources.favourite_desc
import com.pdcraft.zenezing.ui.resources.preset_default_name
import com.pdcraft.zenezing.ui.theme.AppTheme
import org.jetbrains.compose.resources.stringResource

/**
 * The favourite Sounds (up to four pinned presets) in list order, [columns] to a row: one row under the pads in portrait, 2 x 2 in
 * the phone landscape side column. Reads no store: callers pass the pinned presets and [activeId] from the universal preset state, and
 * [loading] while that Sound's bank loads (its button then shows a spinner).
 */
@Suppress("LongParameterList") // Flat favourites slot parameters; shown is the headroom preview hook.
@Composable
internal fun FavouritesRow(
    pinnedPresets: List<PresetDocument>,
    activeId: PresetId?,
    onSelect: (PresetId) -> Unit,
    uiLog: UiLog?,
    columns: Int,
    loading: Boolean,
    modifier: Modifier = Modifier,
    pianoStrip: Boolean = false,
    shown: (String) -> String = { it },
) {
    if (pinnedPresets.isEmpty()) return
    val theme = AppTheme.values
    val writeUiLine = rememberUiLineWriter(uiLog)
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = theme.spacing.small, vertical = theme.spacing.labelGap)
                .selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(theme.sizes.targetGap),
    ) {
        for (rowStart in pinnedPresets.indices step columns) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(theme.sizes.targetGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val rowEnd = minOf(rowStart + columns, pinnedPresets.size)
                for (index in rowStart until rowEnd) {
                    val preset = pinnedPresets[index]
                    val number = (index + 1).toString()
                    val label = shown(resolvePresetName(preset.name, preset.bank))
                    FavouriteButton(
                        label = label,
                        description = shown(stringResource(Res.string.favourite_desc, number, label)),
                        selected = preset.id == activeId,
                        slot = index,
                        onClick = { onSelect(preset.id) },
                        modifier = Modifier.weight(1f).uiTarget(writeUiLine, "presetButton$index"),
                        loadingDescription =
                            if (loading && preset.id == activeId) shown(stringResource(Res.string.bank_loading)) else null,
                        pianoStrip = pianoStrip,
                    )
                }
            }
        }
    }
}

/** The display text, in the current UI language, of the name of a Sound that plays [bank]. */
@Composable
internal fun resolvePresetName(name: PresetName, bank: BankId): String =
    when (name) {
        is PresetName.Typed -> name.text
        is PresetName.Default -> stringResource(Res.string.preset_default_name, name.number.toString())
        PresetName.Factory -> {
            val choice = BANK_CHOICES.firstOrNull { it.id == bank }
            if (choice != null) stringResource(choice.name) else stringResource(Res.string.bank_unknown)
        }
    }
