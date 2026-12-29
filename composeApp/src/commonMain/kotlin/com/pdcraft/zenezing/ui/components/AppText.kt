package com.pdcraft.zenezing.ui.components

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import com.pdcraft.zenezing.ui.theme.AppTheme

/**
 * A screen's text in its [role]'s theme style; a [TextRole.Heading] or [TextRole.Title] is also a heading to a screen reader. Fixed text
 * wraps, never cut, so [maxLines] is only for a caller that must bound it.
 */
@Composable
internal fun AppText(text: String, role: TextRole, modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE) {
    val spoken = if (role == TextRole.Heading || role == TextRole.Title) modifier.semantics { heading() } else modifier
    Text(text, spoken, style = styleOf(role), maxLines = maxLines)
}

@Composable
@ReadOnlyComposable
private fun styleOf(role: TextRole): TextStyle {
    val text = AppTheme.values.text
    return when (role) {
        TextRole.Display -> text.display
        TextRole.Title -> text.title
        TextRole.Heading -> text.heading
        TextRole.Label -> text.label
        TextRole.Body -> text.body
        TextRole.Hint -> text.hint
        TextRole.Caption -> text.caption
        TextRole.Signature -> text.signature
    }
}
