package com.dpcraft.zenezing.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** A panel on the page background when [fullScreen], else on the surface colour (inline beside the pads). */
@Composable
fun Panel(fullScreen: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(
        modifier = modifier,
        color = if (fullScreen) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.surface,
        content = content,
    )
}
