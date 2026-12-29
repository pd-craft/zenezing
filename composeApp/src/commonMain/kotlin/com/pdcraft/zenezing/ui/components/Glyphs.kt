package com.pdcraft.zenezing.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.pdcraft.zenezing.ui.theme.AppTheme
import com.pdcraft.zenezing.ui.theme.LiveMarkLook

/** A line glyph at the glyph size, in [tint]: the content colour of its button by default. */
@Composable
internal fun GlyphIcon(art: ImageVector, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current) {
    Icon(imageVector = art, contentDescription = null, modifier = modifier.size(AppTheme.values.sizes.glyph), tint = tint)
}

/** The live mark's room, drawn when [shown]; the room stays when not, so a row or tab never moves as a slide starts or ends. */
internal fun Modifier.liveMark(look: LiveMarkLook, shown: Boolean): Modifier =
    size(look.size).then(if (shown) Modifier.border(look.stroke, look.color, look.shape) else Modifier)
