package com.dpcraft.zenezing.ui.instrument

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.dpcraft.zenezing.domain.presets.PresetDocument
import com.dpcraft.zenezing.domain.presets.PresetId
import com.dpcraft.zenezing.domain.presets.PresetName
import com.dpcraft.zenezing.ui.components.FavouriteButton
import com.dpcraft.zenezing.ui.markers.UiLog
import com.dpcraft.zenezing.ui.markers.rememberUiLineWriter
import com.dpcraft.zenezing.ui.markers.uiTarget
import com.dpcraft.zenezing.ui.resources.Res
import com.dpcraft.zenezing.ui.resources.bank_loading
import com.dpcraft.zenezing.ui.resources.favourite_desc
import com.dpcraft.zenezing.ui.resources.preset_default_name
import com.dpcraft.zenezing.ui.theme.AppTheme
import org.jetbrains.compose.resources.stringResource

/**
 * The favourite Sounds (up to four pinned presets) in list order, [columns] to a row: one row under the pads in portrait, 2 x 2 in
 * the phone landscape side column. Reads no store: callers pass the pinned presets and [activeId] from the universal preset state, and
 * [loading] while that Sound's bank loads (its button then shows a spinner).
 */
@Suppress("LongParameterList") // Flat favourites slot parameters; shown is the headroom preview hook.
@Composable
fun FavouritesRow(
    pinnedPresets: List<PresetDocument>,
    activeId: PresetId?,
    onSelect: (PresetId) -> Unit,
    uiLog: UiLog?,
    columns: Int,
    loading: Boolean,
    modifier: Modifier = Modifier,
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
                    val label = shown(resolvePresetName(preset.name))
                    FavouriteButton(
                        label = label,
                        description = shown(stringResource(Res.string.favourite_desc, number, label)),
                        selected = preset.id == activeId,
                        slot = index,
                        onClick = { onSelect(preset.id) },
                        modifier = Modifier.weight(1f).uiTarget(writeUiLine, "presetButton$index"),
                        loadingDescription =
                            if (loading && preset.id == activeId) shown(stringResource(Res.string.bank_loading)) else null,
                    )
                }
            }
        }
    }
}

/** Resolves a [PresetName] key to display text in the current UI language. */
@Composable
fun resolvePresetName(name: PresetName): String =
    when (name) {
        is PresetName.Typed -> name.text
        is PresetName.Default -> stringResource(Res.string.preset_default_name, name.number.toString())
        is PresetName.Factory -> {
            val choice = BANK_CHOICES.firstOrNull { it.id == name.bank }
            if (choice != null) stringResource(choice.name) else name.bank.value
        }
    }
