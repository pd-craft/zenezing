package com.pdcraft.zenezing.ui.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.pdcraft.zenezing.domain.touch.PadLayoutMode
import com.pdcraft.zenezing.ui.components.AppText
import com.pdcraft.zenezing.ui.components.DropdownChoice
import com.pdcraft.zenezing.ui.components.RadioList
import com.pdcraft.zenezing.ui.components.TextRole
import com.pdcraft.zenezing.ui.markers.UiLog
import com.pdcraft.zenezing.ui.markers.rememberUiLineWriter
import com.pdcraft.zenezing.ui.markers.uiTarget
import com.pdcraft.zenezing.ui.resources.Res
import com.pdcraft.zenezing.ui.resources.pad_layout_aegean
import com.pdcraft.zenezing.ui.resources.pad_layout_chromatic
import com.pdcraft.zenezing.ui.resources.pad_layout_grid
import com.pdcraft.zenezing.ui.resources.pad_layout_group_harmonic
import com.pdcraft.zenezing.ui.resources.pad_layout_group_pads
import com.pdcraft.zenezing.ui.resources.pad_layout_group_wicki
import com.pdcraft.zenezing.ui.resources.pad_layout_hijaz
import com.pdcraft.zenezing.ui.resources.pad_layout_large
import com.pdcraft.zenezing.ui.resources.pad_layout_major
import com.pdcraft.zenezing.ui.resources.pad_layout_melody
import com.pdcraft.zenezing.ui.resources.pad_layout_onoleo
import com.pdcraft.zenezing.ui.resources.pad_layout_pentatonic
import com.pdcraft.zenezing.ui.resources.pad_layout_piano
import com.pdcraft.zenezing.ui.resources.pad_layout_scale_label
import com.pdcraft.zenezing.ui.theme.AppTheme
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The 3 × 3 layouts that the 3 × 3 row's drop-down offers, the square first. */
private val threeByThreeMenu: List<PadLayoutMode> = PadLayoutMode.entries.filter { it.is3x3 }

/**
 * The pad layouts by family with [current] chosen; each row is tagged `padLayoutRow.<wireKey>`. The 3 × 3 row stands for every 3 × 3
 * layout, and its drop-down (tagged `padLayoutScale`) picks one. The one place the layout names live.
 */
@Composable
internal fun PadLayoutChoices(
    current: PadLayoutMode,
    uiLog: UiLog?,
    onPick: (PadLayoutMode) -> Unit,
    shown: (String) -> String = { it },
) {
    val theme = AppTheme.values
    val line = rememberUiLineWriter(uiLog)
    Column {
        // A family's title above its layouts; one chooser per family, the current layout chosen in its own. The scales have no row:
        // the 3 × 3 row's drop-down holds them.
        for (group in PadLayoutMode.entries.filter { rowOf(it) == it }.groupBy(::layoutGroup)) {
            val modes = group.value
            AppText(
                text = shown(stringResource(group.key)),
                role = TextRole.Body,
                modifier = Modifier.padding(horizontal = theme.spacing.medium, vertical = theme.spacing.small),
            )
            RadioList(
                items = modes.map { shown(layoutName(it)) },
                selected = modes.indexOf(rowOf(current)),
                onSelect = { onPick(if (modes[it] == PadLayoutMode.Grid3x3) threeByThreeChoice(current) else modes[it]) },
                modifier = Modifier.fillMaxWidth(),
                itemModifier = { Modifier.uiTarget(line, "padLayoutRow.${modes[it].wireKey}") },
                trailing = { index ->
                    if (modes[index] == PadLayoutMode.Grid3x3) {
                        DropdownChoice(
                            items = threeByThreeMenu.map { shown(menuName(it)) },
                            selected = threeByThreeMenu.indexOf(threeByThreeChoice(current)),
                            onSelect = { onPick(threeByThreeMenu[it]) },
                            label = shown(stringResource(Res.string.pad_layout_scale_label)),
                            modifier = Modifier.uiTarget(line, "padLayoutScale"),
                            itemModifier = { Modifier.uiTarget(line, "padLayoutRow.${threeByThreeMenu[it].wireKey}") },
                        )
                    }
                },
            )
        }
    }
}

/** The row a layout is chosen on: the 3 × 3 row for each 3 × 3 layout, its own row for any other. */
internal fun rowOf(mode: PadLayoutMode): PadLayoutMode = if (mode.is3x3) PadLayoutMode.Grid3x3 else mode

/** The 3 × 3 layout a tap on the 3 × 3 row keeps or picks, and its drop-down shows: the current one when it is 3 × 3, else the square. */
internal fun threeByThreeChoice(current: PadLayoutMode): PadLayoutMode =
    if (current.is3x3) current else PadLayoutMode.Grid3x3

private fun layoutGroup(mode: PadLayoutMode): StringResource =
    when (mode) {
        PadLayoutMode.Grid3x3, PadLayoutMode.Major15, PadLayoutMode.Pentatonic, PadLayoutMode.Hijaz,
        PadLayoutMode.Onoleo, PadLayoutMode.Aegean, PadLayoutMode.Piano -> Res.string.pad_layout_group_pads
        PadLayoutMode.WickiCompact, PadLayoutMode.WickiFull -> Res.string.pad_layout_group_wicki
        PadLayoutMode.HarmonicCompact, PadLayoutMode.HarmonicFull -> Res.string.pad_layout_group_harmonic
    }

// The drop-down names the square "Major"; the row names it by its size.
@Composable
private fun menuName(mode: PadLayoutMode): String =
    if (mode == PadLayoutMode.Grid3x3) stringResource(Res.string.pad_layout_major) else layoutName(mode)

// The pad counts come from the layouts, so a name never disagrees with what it shows.
@Composable
private fun layoutName(mode: PadLayoutMode): String {
    val pads = mode.padCount.toString()
    return when (mode) {
        PadLayoutMode.Grid3x3 -> stringResource(Res.string.pad_layout_grid, mode.lines.size.toString(), mode.lines.first().toString())
        PadLayoutMode.Major15 -> stringResource(Res.string.pad_layout_melody, pads)
        PadLayoutMode.Pentatonic -> stringResource(Res.string.pad_layout_pentatonic)
        PadLayoutMode.Hijaz -> stringResource(Res.string.pad_layout_hijaz)
        PadLayoutMode.Onoleo -> stringResource(Res.string.pad_layout_onoleo)
        PadLayoutMode.Aegean -> stringResource(Res.string.pad_layout_aegean)
        PadLayoutMode.WickiCompact, PadLayoutMode.HarmonicCompact -> stringResource(Res.string.pad_layout_large, pads)
        PadLayoutMode.WickiFull, PadLayoutMode.HarmonicFull -> stringResource(Res.string.pad_layout_chromatic, pads)
        PadLayoutMode.Piano -> stringResource(Res.string.pad_layout_piano)
    }
}
