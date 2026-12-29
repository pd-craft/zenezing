package com.pdcraft.zenezing.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.pdcraft.zenezing.ui.theme.AppTheme

/**
 * A small spinner while a load runs, at the theme's spinner size and ring width, in [tint] (the secondary button's content colour by
 * default); [description] is its spoken text.
 */
@Composable
internal fun LoadingSpinner(
    description: String,
    modifier: Modifier = Modifier,
    tint: Color = AppTheme.values.controls.secondaryButton.content,
) {
    val sizes = AppTheme.values.sizes
    CircularProgressIndicator(
        modifier = modifier.size(sizes.loadingSpinner).semantics { contentDescription = description },
        color = tint,
        strokeWidth = sizes.loadingSpinnerStroke,
    )
}
