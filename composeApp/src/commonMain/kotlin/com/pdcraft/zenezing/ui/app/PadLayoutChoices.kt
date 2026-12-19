package com.pdcraft.zenezing.ui.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.pdcraft.zenezing.domain.touch.PadLayoutMode
import com.pdcraft.zenezing.ui.components.AppText
import com.pdcraft.zenezing.ui.components.RadioList
import com.pdcraft.zenezing.ui.components.TextRole
import com.pdcraft.zenezing.ui.markers.UiLog
import com.pdcraft.zenezing.ui.markers.rememberUiLineWriter
import com.pdcraft.zenezing.ui.markers.uiTarget
import com.pdcraft.zenezing.ui.resources.Res
import com.pdcraft.zenezing.ui.resources.pad_layout_chromatic
import com.pdcraft.zenezing.ui.resources.pad_layout_grid
import com.pdcraft.zenezing.ui.resources.pad_layout_group_harmonic
import com.pdcraft.zenezing.ui.resources.pad_layout_group_pads
import com.pdcraft.zenezing.ui.resources.pad_layout_group_wicki
import com.pdcraft.zenezing.ui.resources.pad_layout_large
import com.pdcraft.zenezing.ui.resources.pad_layout_melody
import com.pdcraft.zenezing.ui.theme.AppTheme
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The pad layouts by family with [current] chosen; each row is tagged `<rowTag>.<wireKey>`. The one place the layout names live. */
@Composable
internal fun PadLayoutChoices(
    current: PadLayoutMode,
    rowTag: String,
    uiLog: UiLog?,
    onPick: (PadLayoutMode) -> Unit,
    shown: (String) -> String = { it },
) {
    val theme = AppTheme.values
    val line = rememberUiLineWriter(uiLog)
    Column {
        // A family's title above its layouts; one chooser per family, the current layout chosen in its own.
        for (group in PadLayoutMode.entries.groupBy(::layoutGroup)) {
            val modes = group.value
            AppText(
                text = shown(stringResource(group.key)),
                role = TextRole.Body,
                modifier = Modifier.padding(horizontal = theme.spacing.medium, vertical = theme.spacing.small),
            )
            RadioList(
                items = modes.map { shown(layoutName(it)) },
                selected = modes.indexOf(current),
                onSelect = { onPick(modes[it]) },
                modifier = Modifier.fillMaxWidth(),
                itemModifier = { Modifier.uiTarget(line, "$rowTag.${modes[it].wireKey}") },
            )
        }
    }
}

private fun layoutGroup(mode: PadLayoutMode): StringResource =
    when (mode) {
        PadLayoutMode.Grid3x3, PadLayoutMode.Major15 -> Res.string.pad_layout_group_pads
        PadLayoutMode.WickiCompact, PadLayoutMode.WickiFull -> Res.string.pad_layout_group_wicki
        PadLayoutMode.HarmonicCompact, PadLayoutMode.HarmonicFull -> Res.string.pad_layout_group_harmonic
    }

// The pad counts come from the layouts, so a name never disagrees with what it shows.
@Composable
private fun layoutName(mode: PadLayoutMode): String {
    val pads = mode.padCount.toString()
    return when (mode) {
        PadLayoutMode.Grid3x3 -> stringResource(Res.string.pad_layout_grid, mode.lines.size.toString(), mode.lines.first().toString())
        PadLayoutMode.Major15 -> stringResource(Res.string.pad_layout_melody, pads)
        PadLayoutMode.WickiCompact, PadLayoutMode.HarmonicCompact -> stringResource(Res.string.pad_layout_large, pads)
        PadLayoutMode.WickiFull, PadLayoutMode.HarmonicFull -> stringResource(Res.string.pad_layout_chromatic, pads)
    }
}
