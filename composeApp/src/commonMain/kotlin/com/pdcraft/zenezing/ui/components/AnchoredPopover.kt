package com.pdcraft.zenezing.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import com.pdcraft.zenezing.ui.theme.AppTheme

/**
 * A pop-up menu over a scrim, its top-start at [anchorOffset] (pixels from the top start of the area this pop-up fills): [content] on
 * the menu's panel; an outside tap calls [onDismiss] and is consumed, so no pad plays under it; the panel scrolls when the window below
 * the anchor is too short. A dropdown under a header button is this with a [RadioList] inside; one in a row is
 * [DropdownChoice].
 */
@Composable
internal fun AnchoredPopover(
    anchorOffset: IntOffset,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val theme = AppTheme.values
    val top = with(LocalDensity.current) { anchorOffset.y.toDp() }
    Box(modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(theme.colors.scrim)
                .pointerInput(onDismiss) { detectTapGestures { onDismiss() } },
        )
        // Top padding rather than an offset, so the window below the anchor bounds the menu.
        Box(
            Modifier
                .padding(top = top)
                .offset { IntOffset(anchorOffset.x, 0) }
                .padding(horizontal = theme.spacing.small)
                .verticalScroll(rememberScrollState()),
        ) {
            Surface(shape = theme.controls.shape, color = theme.colors.background) {
                Column(Modifier.padding(vertical = theme.spacing.small)) { content() }
            }
        }
    }
}
