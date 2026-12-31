package com.pdcraft.zenezing.ui.instrument

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.IntOffset
import com.pdcraft.zenezing.domain.touch.PadTiling
import com.pdcraft.zenezing.ui.components.AnchoredPopover
import com.pdcraft.zenezing.ui.components.GlyphIcon
import com.pdcraft.zenezing.ui.components.Grid3x3Icon
import com.pdcraft.zenezing.ui.components.HexColsIcon
import com.pdcraft.zenezing.ui.components.HexRowsIcon
import com.pdcraft.zenezing.ui.components.ToggleRow
import com.pdcraft.zenezing.ui.markers.UiLog
import com.pdcraft.zenezing.ui.markers.rememberUiLineWriter
import com.pdcraft.zenezing.ui.markers.uiTarget
import com.pdcraft.zenezing.ui.resources.Res
import com.pdcraft.zenezing.ui.resources.common_off
import com.pdcraft.zenezing.ui.resources.common_on
import com.pdcraft.zenezing.ui.resources.pad_layout_note_names
import org.jetbrains.compose.resources.stringResource

/** [tiling]'s line glyph for the header's layout button; the piano's is the grid, as the view button beside it shows keys. */
@Composable
internal fun PadLayoutGlyph(tiling: PadTiling, modifier: Modifier = Modifier) {
    GlyphIcon(art = padLayoutIcon(tiling), modifier = modifier)
}

private fun padLayoutIcon(tiling: PadTiling): ImageVector =
    when (tiling) {
        PadTiling.Rect -> Grid3x3Icon
        PadTiling.HexPointy -> HexRowsIcon
        PadTiling.HexFlat -> HexColsIcon
        PadTiling.Keys -> Grid3x3Icon
    }

/**
 * The open pad layout picker below [anchorOffset] ([AnchoredPopover]): the [layouts] slot (the app shell's layout choice) and the
 * note-name switch. The switch calls [onShowNoteLabels] and keeps the menu open; an outside tap calls [onDismiss].
 */
@Suppress("LongParameterList") // Overlay slot parameters passed from the app shell.
@Composable
internal fun PadLayoutPickerOverlay(
    showNoteLabels: Boolean,
    anchorOffset: IntOffset,
    layouts: @Composable () -> Unit,
    onShowNoteLabels: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    uiLog: UiLog?,
    modifier: Modifier = Modifier,
    shown: (String) -> String = { it },
) {
    AnchoredPopover(anchorOffset, onDismiss, modifier) {
        PadLayoutMenu(layouts, showNoteLabels, onShowNoteLabels, uiLog, shown)
    }
}

@Composable
private fun PadLayoutMenu(
    layouts: @Composable () -> Unit,
    showNoteLabels: Boolean,
    onShowNoteLabels: (Boolean) -> Unit,
    uiLog: UiLog?,
    shown: (String) -> String,
) {
    val line = rememberUiLineWriter(uiLog)
    Column {
        layouts()
        ToggleRow(
            label = shown(stringResource(Res.string.pad_layout_note_names)),
            stateText = shown(stringResource(if (showNoteLabels) Res.string.common_on else Res.string.common_off)),
            checked = showNoteLabels,
            onCheckedChange = onShowNoteLabels,
            modifier = Modifier.uiTarget(line, "padLayoutNoteNames"),
        )
    }
}
