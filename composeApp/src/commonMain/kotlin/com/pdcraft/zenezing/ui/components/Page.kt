package com.pdcraft.zenezing.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.pdcraft.zenezing.ui.theme.AppTheme

/**
 * A page (Settings, About): on the page surface, a header with the [title] at the start (one line, full size) and the page's one action
 * at the end ([actionModifier] carries its trace target), a divider, then [content].
 */
@Suppress("LongParameterList") // The header's title and action, the action's trace target and style, and the body slot.
@Composable
internal fun Page(
    title: String,
    actionText: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    actionModifier: Modifier = Modifier,
    actionStyle: ButtonStyle = ButtonStyle.Primary,
    content: @Composable ColumnScope.() -> Unit,
) {
    val theme = AppTheme.values
    val spacing = theme.spacing
    Surface(modifier = modifier.fillMaxSize(), color = theme.colors.background) {
        Column(Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = spacing.medium, vertical = spacing.small),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.small),
            ) {
                Text(
                    text = title,
                    style = theme.text.title,
                    maxLines = 1,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                PageActionButton(text = actionText, onClick = onAction, modifier = actionModifier, style = actionStyle)
            }
            Divider()
            content()
        }
    }
}
